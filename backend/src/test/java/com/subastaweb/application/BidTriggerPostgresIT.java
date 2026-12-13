package com.subastaweb.application;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Bid;
import com.subastaweb.domain.Category;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.persistence.BidRepository;
import com.subastaweb.persistence.CategoryRepository;
import com.subastaweb.persistence.UserRepository;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

// Ejecutar explícitamente con -Dtest=BidTriggerPostgresIT contra PostgreSQL temporal con V1-V6.
@SpringBootTest(properties = {"spring.datasource.url=${bids.test.url}",
        "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true"})
@ActiveProfiles("test")
class BidTriggerPostgresIT {
    @Autowired AuctionRepository auctions;
    @Autowired BidRepository bids;
    @Autowired UserRepository users;
    @Autowired CategoryRepository categories;
    private Auction item;
    private User buyer;
    private User seller;

    @BeforeEach
    void setup() {
        String key = UUID.randomUUID().toString();
        seller = users.save(new User("Vendedor", key + "s@example.test", "unused", Role.USER));
        buyer = users.save(new User("Comprador", key + "b@example.test", "unused", Role.USER));
        var category = categories.save(new Category(key, key, true));
        item = new Auction(seller, category, "Subasta V6", "Artículo para prueba de restricciones",
                50000, 48, AuctionStatus.PENDIENTE_REVISION);
    }

    private long activeId() {
        item.approve(Instant.now().minusSeconds(60));
        return auctions.save(item).getId();
    }

    // El repositorio omite las validaciones previas del servicio y fuerza el rechazo real de V6.
    private void check(long id, User bidder, long amount, boolean hasBids, String prefix, ErrorCode expected) {
        var error = assertThrows(DataIntegrityViolationException.class, () ->
                bids.saveAndFlush(new Bid(id, bidder.getId(), amount, Instant.now())));
        assertThat(error.getMostSpecificCause()).isInstanceOfSatisfying(SQLException.class, sql -> {
            assertThat(sql.getSQLState()).isEqualTo("23514");
            assertThat(sql.getMessage()).contains(prefix + ":");
        });
        assertThat(BidService.translateConstraint(error, hasBids)).isInstanceOfSatisfying(
                DomainException.class, translated -> assertThat(translated.code()).isEqualTo(expected));
        assertThat(bids.findBidderIdsInFirstBidOrder(id, Instant.now().plusSeconds(60)))
                .hasSize(hasBids ? 1 : 0);
    }

    @Test
    void missing() {
        check(Long.MAX_VALUE, buyer, 50000, false, "BID_AUCTION_NOT_FOUND", ErrorCode.AUCTION_NOT_PUBLIC);
    }

    @Test
    void inactive() {
        item.approve(Instant.now().minus(49, ChronoUnit.HOURS));
        item.close(Instant.now(), null);
        check(auctions.save(item).getId(), buyer, 50000, false, "BID_AUCTION_NOT_ACTIVE", ErrorCode.AUCTION_CLOSED);
    }

    @Test
    void expired() {
        item.approve(Instant.now().minus(49, ChronoUnit.HOURS));
        check(auctions.save(item).getId(), buyer, 50000, false, "BID_AUCTION_EXPIRED", ErrorCode.AUCTION_CLOSED);
    }

    @Test
    void selfBid() {
        check(activeId(), seller, 50000, false, "BID_SELF", ErrorCode.SELF_BID_NOT_ALLOWED);
    }

    @Test
    void firstTooLow() {
        check(activeId(), buyer, 49999, false, "BID_TOO_LOW", ErrorCode.VALIDATION_ERROR);
    }

    @Test
    void subsequentTooLow() {
        long id = activeId();
        bids.saveAndFlush(new Bid(id, buyer.getId(), 50000, Instant.now()));
        check(id, buyer, 50999, true, "BID_TOO_LOW", ErrorCode.BID_BELOW_MINIMUM);
    }
}
