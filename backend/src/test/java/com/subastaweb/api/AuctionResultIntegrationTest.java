package com.subastaweb.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.subastaweb.application.AuctionClosingJob;
import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Bid;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/** HU-14 (T4-09): resultado público de una subasta (RF-RES-01, RN-13 y RN-16). */
class AuctionResultIntegrationTest extends IntegrationTestBase {

    private static final String PASSWORD = "ClaveSegura123";

    @Autowired
    private AuctionClosingJob closingJob;

    private User seller;
    private User ana;
    private User luis;

    @BeforeEach
    void createUsers() {
        seller = createUser("vendedor@example.test", PASSWORD, Role.USER);
        ana = createUser("ana@example.test", PASSWORD, Role.USER);
        luis = createUser("luis@example.test", PASSWORD, Role.USER);
    }

    private Auction pendingAuction() {
        return auctions.save(new Auction(seller, categories.findAll().get(0), "Reloj antiguo de bolsillo",
                "Reloj en buen estado, funciona perfectamente.", 20000L, 24, AuctionStatus.PENDIENTE_REVISION));
    }

    private Auction auctionEndingAt(Instant endsAt) {
        Auction auction = pendingAuction();
        auction.approve(endsAt.minus(24, ChronoUnit.HOURS));
        return auctions.save(auction);
    }

    private void bidAt(Auction auction, User bidder, long amount, Instant placedAt) {
        bids.save(new Bid(auction.getId(), bidder.getId(), amount, placedAt));
    }

    private ResultActions result(Long auctionId) throws Exception {
        return mvc.perform(get("/api/v1/auctions/" + auctionId + "/result"));
    }

    @Test
    void visitorSeesWinnerAliasAndAmountWithoutPersonalData() throws Exception {
        Instant endsAt = Instant.now().minus(1, ChronoUnit.HOURS);
        Auction auction = auctionEndingAt(endsAt);
        bidAt(auction, ana, 20000, endsAt.minus(3, ChronoUnit.HOURS));
        bidAt(auction, luis, 21000, endsAt.minus(2, ChronoUnit.HOURS));
        bidAt(auction, ana, 25000, endsAt.minus(1, ChronoUnit.HOURS));
        closingJob.runOnce(Instant.now());

        String body = result(auction.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(auction.getId()))
                .andExpect(jsonPath("$.titulo").value("Reloj antiguo de bolsillo"))
                .andExpect(jsonPath("$.estado").value("FINALIZADA"))
                .andExpect(jsonPath("$.totalPujas").value(3))
                .andExpect(jsonPath("$.ganador.alias").value("Postor 1"))
                .andExpect(jsonPath("$.ganador.importe").value(25000))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("@example.test", "Usuario Demo", "bidderId");
    }

    @Test
    void winnerAliasMatchesTheOneInThePublicHistory() throws Exception {
        Instant endsAt = Instant.now().minus(1, ChronoUnit.HOURS);
        Auction auction = auctionEndingAt(endsAt);
        bidAt(auction, ana, 20000, endsAt.minus(3, ChronoUnit.HOURS));
        bidAt(auction, luis, 30000, endsAt.minus(2, ChronoUnit.HOURS));
        closingJob.runOnce(Instant.now());

        result(auction.getId()).andExpect(jsonPath("$.ganador.alias").value("Postor 2"));
        mvc.perform(get("/api/v1/auctions/" + auction.getId() + "/bids"))
                .andExpect(jsonPath("$.items[0].alias").value("Postor 2"));
    }

    @Test
    void finishedAuctionWithoutBidsHasNoWinner() throws Exception {
        Auction auction = auctionEndingAt(Instant.now().minus(1, ChronoUnit.HOURS));
        closingJob.runOnce(Instant.now());

        result(auction.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("FINALIZADA"))
                .andExpect(jsonPath("$.totalPujas").value(0))
                .andExpect(jsonPath("$.ganador").value(nullValue()));
    }

    @Test
    void activeAuctionDeclaresNoWinnerEvenWithBids() throws Exception {
        Auction auction = auctionEndingAt(Instant.now().plus(2, ChronoUnit.HOURS));
        bidAt(auction, ana, 20000, Instant.now().minus(1, ChronoUnit.MINUTES));

        result(auction.getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AUCTION_CONFLICT"))
                .andExpect(jsonPath("$.ganador").doesNotExist());
    }

    @Test
    void expiredAuctionHasNoResultUntilItIsClosed() throws Exception {
        Auction auction = auctionEndingAt(Instant.now().minus(1, ChronoUnit.SECONDS));

        result(auction.getId()).andExpect(status().isConflict());
    }

    @Test
    void privateAndMissingAuctionsAnswerNotFound() throws Exception {
        Auction pending = pendingAuction();

        for (Long id : List.of(pending.getId(), 999999L)) {
            result(id)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"));
        }
    }
}
