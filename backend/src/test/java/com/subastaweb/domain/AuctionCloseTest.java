package com.subastaweb.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** T3-14: reglas del cierre de una subasta. */
class AuctionCloseTest {

    private static final Instant NOW = Instant.parse("2026-12-05T15:00:00Z");

    private static Auction activeAuctionEndingAt(Instant endsAt) {
        User seller = new User("Vendedor", "vendedor@example.test", "hash", Role.USER);
        Category category = new Category("Hogar", "hogar", true);
        Auction auction = new Auction(seller, category, "Reloj antiguo",
                "Reloj en buen estado y funcionando", 50000L, 24, AuctionStatus.PENDIENTE_REVISION);
        auction.approve(endsAt.minus(24, ChronoUnit.HOURS));
        return auction;
    }

    @Test
    void closesExpiredAuctionWithWinner() {
        Auction auction = activeAuctionEndingAt(NOW.minusSeconds(60));

        auction.close(NOW, 77L);

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.FINALIZADA);
        assertThat(auction.getClosedAt()).isEqualTo(NOW);
        assertThat(auction.getWinningBidId()).isEqualTo(77L);
    }

    @Test
    void closesExpiredAuctionWithoutBidsLeavingWinnerNull() {
        Auction auction = activeAuctionEndingAt(NOW.minusSeconds(60));

        auction.close(NOW, null);

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.FINALIZADA);
        assertThat(auction.getClosedAt()).isNotNull();
        assertThat(auction.getWinningBidId()).isNull();
    }

    @Test
    void dueExactlyAtEndsAt() {
        Auction auction = activeAuctionEndingAt(NOW);

        assertThat(auction.isDueForClosing(NOW)).isTrue();
        assertThat(auction.isDueForClosing(NOW.minusMillis(1))).isFalse();
    }

    @Test
    void cannotCloseBeforeItExpires() {
        Auction auction = activeAuctionEndingAt(NOW.plusSeconds(60));

        assertThatThrownBy(() -> auction.close(NOW, null))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).code())
                .isEqualTo(ErrorCode.AUCTION_CONFLICT);
        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.ACTIVA);
    }

    @Test
    void cannotCloseTwice() {
        Auction auction = activeAuctionEndingAt(NOW.minusSeconds(60));
        auction.close(NOW, 77L);

        assertThatThrownBy(() -> auction.close(NOW.plusSeconds(5), 99L))
                .isInstanceOf(DomainException.class);
        assertThat(auction.getClosedAt()).isEqualTo(NOW);
        assertThat(auction.getWinningBidId()).isEqualTo(77L);
    }
}
