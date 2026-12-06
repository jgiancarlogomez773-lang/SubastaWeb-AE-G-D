package com.subastaweb.api;

import com.subastaweb.application.AuctionClosingJob;
import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionEventType;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.AuctionStatusEvent;
import com.subastaweb.domain.Bid;
import com.subastaweb.domain.Category;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import com.subastaweb.persistence.BidRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** T3-14: el job cierra las subastas vencidas, elige ganador y es idempotente. */
class AuctionClosingIntegrationTest extends IntegrationTestBase {

    @Autowired
    private AuctionClosingJob closingJob;
    @Autowired
    private BidRepository bids;

    private Auction savedAuctionEndingAt(Instant endsAt, User seller) {
        Category category = categories.findAll().get(0);
        Auction auction = new Auction(seller, category, "Reloj antiguo de bolsillo",
                "Reloj en buen estado, funciona perfectamente.", 50000L, 24,
                AuctionStatus.PENDIENTE_REVISION);
        auction.approve(endsAt.minus(24, ChronoUnit.HOURS));
        return auctions.save(auction);
    }

    private List<AuctionStatusEvent> finalizedEvents(Long auctionId) {
        return statusEvents.findByAuctionIdOrderByOccurredAtAscIdAsc(auctionId).stream()
                .filter(e -> e.getEventType() == AuctionEventType.FINALIZADA)
                .toList();
    }

    @Test
    void closesExpiredAuctionPicksHighestBidAndIgnoresLateOnes() {
        User seller = createUser("vendedor@example.test", "ClaveSegura123", Role.USER);
        User ana = createUser("ana@example.test", "ClaveSegura123", Role.USER);
        User luis = createUser("luis@example.test", "ClaveSegura123", Role.USER);
        Instant endsAt = Instant.now().minus(1, ChronoUnit.HOURS);
        Auction auction = savedAuctionEndingAt(endsAt, seller);

        bids.save(new Bid(auction.getId(), ana.getId(), 60000, endsAt.minus(3, ChronoUnit.HOURS)));
        Bid winner = bids.save(new Bid(auction.getId(), luis.getId(), 70000, endsAt.minus(2, ChronoUnit.HOURS)));
        bids.save(new Bid(auction.getId(), ana.getId(), 99000, endsAt.plus(1, ChronoUnit.MINUTES)));

        int closed = closingJob.runOnce(Instant.now());

        Auction reloaded = auctions.findById(auction.getId()).orElseThrow();
        assertThat(closed).isEqualTo(1);
        assertThat(reloaded.getStatus()).isEqualTo(AuctionStatus.FINALIZADA);
        assertThat(reloaded.getClosedAt()).isNotNull();
        assertThat(reloaded.getWinningBidId()).isEqualTo(winner.getId());
        assertThat(finalizedEvents(auction.getId())).hasSize(1);
    }

    @Test
    void closesAuctionWithoutBidsWithNullWinner() {
        User seller = createUser("vendedor@example.test", "ClaveSegura123", Role.USER);
        Auction auction = savedAuctionEndingAt(Instant.now().minus(1, ChronoUnit.HOURS), seller);

        int closed = closingJob.runOnce(Instant.now());

        Auction reloaded = auctions.findById(auction.getId()).orElseThrow();
        assertThat(closed).isEqualTo(1);
        assertThat(reloaded.getStatus()).isEqualTo(AuctionStatus.FINALIZADA);
        assertThat(reloaded.getClosedAt()).isNotNull();
        assertThat(reloaded.getWinningBidId()).isNull();
    }

    @Test
    void runningTwiceGivesTheSameResult() {
        User seller = createUser("vendedor@example.test", "ClaveSegura123", Role.USER);
        User ana = createUser("ana@example.test", "ClaveSegura123", Role.USER);
        Instant endsAt = Instant.now().minus(1, ChronoUnit.HOURS);
        Auction auction = savedAuctionEndingAt(endsAt, seller);
        Bid bid = bids.save(new Bid(auction.getId(), ana.getId(), 60000, endsAt.minus(2, ChronoUnit.HOURS)));

        int first = closingJob.runOnce(Instant.now());
        Auction afterFirst = auctions.findById(auction.getId()).orElseThrow();
        Instant firstClosedAt = afterFirst.getClosedAt();
        int second = closingJob.runOnce(Instant.now().plusSeconds(30));
        Auction afterSecond = auctions.findById(auction.getId()).orElseThrow();

        assertThat(first).isEqualTo(1);
        assertThat(second).isZero();
        assertThat(afterSecond.getStatus()).isEqualTo(AuctionStatus.FINALIZADA);
        assertThat(afterSecond.getWinningBidId()).isEqualTo(bid.getId());
        assertThat(afterSecond.getClosedAt()).isEqualTo(firstClosedAt);
        assertThat(finalizedEvents(auction.getId())).hasSize(1);
    }

    @Test
    void doesNotCloseAuctionThatHasNotExpired() {
        User seller = createUser("vendedor@example.test", "ClaveSegura123", Role.USER);
        Auction auction = savedAuctionEndingAt(Instant.now().plus(2, ChronoUnit.HOURS), seller);

        int closed = closingJob.runOnce(Instant.now());

        Auction reloaded = auctions.findById(auction.getId()).orElseThrow();
        assertThat(closed).isZero();
        assertThat(reloaded.getStatus()).isEqualTo(AuctionStatus.ACTIVA);
        assertThat(reloaded.getClosedAt()).isNull();
        assertThat(finalizedEvents(auction.getId())).isEmpty();
    }
}
