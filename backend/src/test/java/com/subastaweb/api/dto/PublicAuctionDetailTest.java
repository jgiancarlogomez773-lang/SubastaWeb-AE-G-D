package com.subastaweb.api.dto;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Category;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/** T3-13: fecha final y hora oficial del servidor en el detalle público. */
class PublicAuctionDetailTest {

    private static final Instant NOW = Instant.parse("2026-12-05T15:00:00Z");

    private static Auction pendingAuction() {
        User seller = new User("Vendedor", "vendedor@example.test", "hash", Role.USER);
        ReflectionTestUtils.setField(seller, "id", 1L);
        Category category = new Category("Hogar", "hogar", true);
        ReflectionTestUtils.setField(category, "id", 10L);
        Auction auction = new Auction(seller, category, "Reloj antiguo",
                "Reloj en buen estado y funcionando", 50000L, 24, AuctionStatus.PENDIENTE_REVISION);
        ReflectionTestUtils.setField(auction, "id", 100L);
        return auction;
    }

    @Test
    void activeAuctionExposesStartsEndsAndServerTime() {
        Auction auction = pendingAuction();
        Instant approvedAt = NOW.minusSeconds(3600);
        auction.approve(approvedAt);

        PublicAuctionDetail detail = PublicAuctionDetail.from(auction, NOW);

        assertThat(detail.status()).isEqualTo("ACTIVA");
        assertThat(detail.startsAt()).isEqualTo(approvedAt);
        assertThat(detail.endsAt()).isEqualTo(approvedAt.plus(24, ChronoUnit.HOURS));
        assertThat(detail.endsAt()).isAfter(detail.startsAt());
        assertThat(detail.serverTime()).isEqualTo(NOW);
    }

    @Test
    void serverTimeIsPresentEvenWhenAuctionHasNoDatesYet() {
        PublicAuctionDetail detail = PublicAuctionDetail.from(pendingAuction(), NOW);

        assertThat(detail.startsAt()).isNull();
        assertThat(detail.endsAt()).isNull();
        assertThat(detail.serverTime()).isEqualTo(NOW);
    }

    @Test
    void defaultFactoryUsesTheServerClock() {
        Instant before = Instant.now();

        PublicAuctionDetail detail = PublicAuctionDetail.from(pendingAuction());

        assertThat(detail.serverTime()).isBetween(before, Instant.now());
    }
}
