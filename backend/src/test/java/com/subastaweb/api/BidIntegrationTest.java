package com.subastaweb.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import com.subastaweb.application.AuctionClosingJob;
import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Category;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.persistence.AuctionStatusEventRepository;
import com.subastaweb.persistence.BidRepository;
import com.subastaweb.persistence.CategoryRepository;
import com.subastaweb.persistence.UserRepository;
import com.subastaweb.security.SessionUser;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Datos independientes por prueba: V5 impide borrar pujas incluso en lotes.
@SpringBootTest(properties = "spring.datasource.url=${bids.test.url:jdbc:h2:mem:bidtests;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000}")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BidIntegrationTest {
    private static final String URL = "/api/v1/auctions/{id}/bids";
    @Autowired MockMvc mvc;
    @Autowired AuctionClosingJob closing;
    @Autowired AuctionStatusEventRepository events;
    @Autowired DataSource dataSource;
    @Autowired AuctionRepository auctions;
    @Autowired BidRepository bids;
    @Autowired UserRepository users;
    @Autowired CategoryRepository categories;

    private User seller;
    private User buyer;
    private Category category;
    private Auction auction;

    private User user(Role role) {
        return users.save(new User("Usuario de prueba", UUID.randomUUID() + "@example.test", "unused", role));
    }

    @BeforeEach
    void setup() {
        seller = user(Role.USER);
        buyer = user(Role.USER);
        String name = UUID.randomUUID().toString();
        category = categories.save(new Category(name, name, true));
        auction = active(Instant.now().minusSeconds(60));
    }

    private Auction active(Instant start) {
        Auction item = new Auction(seller, category, "Artículo", "Descripción del artículo", 50000, 48,
                AuctionStatus.PENDIENTE_REVISION);
        item.approve(start);
        return auctions.save(item);
    }

    private ResultActions offer(User user, long id, String amount) throws Exception {
        return submit(user, id, "{\"amount\":" + amount + "}");
    }

    private ResultActions submit(User user, long id, String body) throws Exception {
        SessionUser principal = new SessionUser(user.getId(), user.getFullName(), user.getEmail(), user.getRole());
        var auth = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.authorities());
        return mvc.perform(post(URL, id).with(csrf()).with(authentication(auth)).contentType("application/json")
                .content(body));
    }

    @Test
    void acceptsExactMinimumAndUpdatesPublicViews() throws Exception {
        long id = auction.getId();
        offer(buyer, id, "49999").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BID_BELOW_MINIMUM"));
        submit(buyer, id, """
                {"amount":50000,"placedAt":"2000-01-01T00:00:00Z","bidderId":%d}
                """.formatted(seller.getId()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.amount").value(50000))
                .andExpect(jsonPath("$.placedAt").exists()).andExpect(jsonPath("$.bidderId").doesNotExist());
        var first = bids.findFirstByAuctionIdAndPlacedAtBeforeOrderByAmountDescPlacedAtAscIdAsc(
                id, auction.getEndsAt()).orElseThrow();
        assertThat(first.getBidderId()).isEqualTo(buyer.getId());
        assertThat(first.getPlacedAt()).isAfter(auction.getStartsAt());
        offer(buyer, id, "50999").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BID_BELOW_MINIMUM"));
        offer(buyer, id, "51000").andExpect(status().isCreated());
        mvc.perform(get("/api/v1/auctions/{id}", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.currentPrice").value(51000)).andExpect(jsonPath("$.minNextBid").value(52000));
        mvc.perform(get(URL, id)).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].amount").value(51000))
                .andExpect(jsonPath("$.items[0].bidderId").doesNotExist());
    }

    @Test
    void rejectsUnauthorizedAndSelfBids() throws Exception {
        long id = auction.getId();
        mvc.perform(post(URL, id).with(csrf())).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
        offer(user(Role.ADMIN), id, "50000").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        offer(seller, id, "50000").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SELF_BID_NOT_ALLOWED"));
        assertThat(bids.findBidderIdsInFirstBidOrder(id, auction.getEndsAt())).isEmpty();
    }

    @Test
    void rejectsInvalidAmounts() throws Exception {
        submit(buyer, auction.getId(), "{}").andExpect(status().isUnprocessableEntity());
        for (String value : List.of("null", "-1", "0", "50000.1", "\"50000\"", "true", "100000000000000",
                "999999999999999999999", "")) {
            offer(buyer, auction.getId(), value).andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        assertThat(bids.findBidderIdsInFirstBidOrder(auction.getId(), auction.getEndsAt())).isEmpty();
    }

    @Test
    void rejectsUnavailableAndOutOfWindowAuctions() throws Exception {
        offer(buyer, Long.MAX_VALUE, "50000").andExpect(status().isNotFound());
        Auction pending = auctions.save(new Auction(seller, category, "Pendiente", "Descripción del artículo",
                50000, 48, AuctionStatus.PENDIENTE_REVISION));
        assertPrivate(pending);
        for (Auction item : List.of(active(Instant.now().plusSeconds(600)),
                active(Instant.now().minus(49, ChronoUnit.HOURS)))) {
            offer(buyer, item.getId(), "50000").andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("AUCTION_CLOSED"));
        }
    }

    @Test
    void rejectsRejectedAndFinalizedAuctions() throws Exception {
        Auction rejected = new Auction(seller, category, "Rechazada", "Descripción del artículo",
                50000, 48, AuctionStatus.PENDIENTE_REVISION);
        rejected.reject();
        Auction finished = active(Instant.now().minus(49, ChronoUnit.HOURS));
        finished.close(Instant.now(), null);
        assertPrivate(auctions.save(rejected));
        offer(buyer, auctions.save(finished).getId(), "50000").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AUCTION_CLOSED"));
    }

    private void assertPrivate(Auction item) throws Exception {
        for (long id : List.of(item.getId(), Long.MAX_VALUE)) {
            offer(buyer, id, "50000").andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"))
                    .andExpect(jsonPath("$.message").value("La subasta no está disponible."));
            mvc.perform(get(URL, id)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"));
        }
        offer(seller, item.getId(), "50000").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"));
    }

    @Test
    void staleSessionCannotOffer() throws Exception {
        ReflectionTestUtils.setField(buyer, "id", Long.MAX_VALUE);
        offer(buyer, auction.getId(), "50000").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
        User promoted = user(Role.ADMIN);
        ReflectionTestUtils.setField(promoted, "role", Role.USER);
        offer(promoted, auction.getId(), "50000").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(bids.findBidderIdsInFirstBidOrder(auction.getId(), auction.getEndsAt())).isEmpty();
    }

    @Test
    void respectsConfiguredIncrementInBothDetailAndWrite() throws Exception {
        ReflectionTestUtils.setField(auction, "minIncrement", BigDecimal.valueOf(2500));
        long id = auctions.save(auction).getId();
        offer(buyer, id, "50000").andExpect(status().isCreated());
        mvc.perform(get("/api/v1/auctions/{id}", id)).andExpect(jsonPath("$.minNextBid").value(52500));
        offer(buyer, id, "52499").andExpect(status().isConflict());
        offer(buyer, id, "52500").andExpect(status().isCreated());
    }

    @Test
    void differentAmountsRespectTheCommittedMinimum() throws Exception {
        // Las dos son válidas al inicio, pero la diferencia es inferior al incremento.
        raceOffers(50000, 50999);
        mvc.perform(get(URL, auction.getId())).andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void competingBidsRecheckAnExistingLeader() throws Exception {
        offer(user(Role.USER), auction.getId(), "52000").andExpect(status().isCreated());
        raceOffers(53000, 53500);
        mvc.perform(get(URL, auction.getId())).andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[1].amount").value(52000));
    }

    private void raceOffers(long first, long second) throws Exception {
        long id = auction.getId();
        User other = user(Role.USER);
        var barrier = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var one = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return offer(buyer, id, Long.toString(first));
            });
            var two = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return offer(other, id, Long.toString(second));
            });
            var a = one.get(15, TimeUnit.SECONDS);
            var b = two.get(15, TimeUnit.SECONDS);
            boolean firstWon = a.andReturn().getResponse().getStatus() == 201;
            (firstWon ? a : b).andExpect(status().isCreated());
            (firstWon ? b : a).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("BID_BELOW_MINIMUM"));
            long winner = firstWon ? first : second;
            mvc.perform(get("/api/v1/auctions/{id}", id))
                    .andExpect(jsonPath("$.currentPrice").value(winner))
                    .andExpect(jsonPath("$.minNextBid").value(winner + 1000));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void automaticClosureRacingWithLateBidLeavesNoWinner() throws Exception {
        Auction expired = active(Instant.now().minus(49, ChronoUnit.HOURS));
        long id = expired.getId();
        var barrier = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var job = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return closing.runOnce(Instant.now());
            });
            var late = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return offer(buyer, id, "60000");
            });
            late.get(15, TimeUnit.SECONDS).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("AUCTION_CLOSED"));
            assertThat(job.get(15, TimeUnit.SECONDS)).isPositive();
            var result = auctions.findById(id).orElseThrow();
            assertThat(result.getStatus()).isEqualTo(AuctionStatus.FINALIZADA);
            assertThat(result.getWinningBidId()).isNull();
            assertThat(events.findByAuctionIdOrderByOccurredAtAscIdAsc(id)).hasSize(1);
            assertThat(bids.findBidderIdsInFirstBidOrder(id, Instant.now().plusSeconds(60))).isEmpty();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void expiresWhileWaitingForTheAuctionLock() throws Exception {
        var pool = Executors.newSingleThreadExecutor();
        try (Connection lock = dataSource.getConnection()) {
            lock.setAutoCommit(false);
            boolean pg = lock.getMetaData().getDatabaseProductName().equals("PostgreSQL");
            String waiters = pg
                    ? "select count(*) from pg_stat_activity where pg_backend_pid() = any(pg_blocking_pids(pid))"
                    : "select count(*) from information_schema.sessions where blocker_id = session_id()";
            Auction item = active(Instant.now().minus(48, ChronoUnit.HOURS).plusSeconds(3));
            long id = item.getId();
            try (var statement = lock.prepareStatement("select id from auctions where id = ? for update")) {
                statement.setLong(1, id);
                try (var row = statement.executeQuery()) {
                    assertThat(row.next()).isTrue();
                }
            }
            var waiting = pool.submit(() -> offer(buyer, id, "50000"));
            boolean blocked = false;
            try (var check = lock.createStatement()) {
                while (Instant.now().isBefore(item.getEndsAt())) {
                    try (var rows = check.executeQuery(waiters)) {
                        rows.next();
                        blocked |= rows.getInt(1) > 0;
                    }
                    Thread.sleep(blocked ? 50 : 10);
                }
            } finally {
                lock.rollback();
            }
            assertThat(blocked).as("La BD observó la puja esperando el bloqueo antes de vencer").isTrue();
            waiting.get(10, TimeUnit.SECONDS).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("AUCTION_CLOSED"));
            assertThat(bids.findBidderIdsInFirstBidOrder(id, Instant.now().plusSeconds(60))).isEmpty();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void simultaneousBiddersCannotBothWinAtTheSamePrice() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var barrier = new CyclicBarrier(2);
        long id = auction.getId();
        try {
            var results = List.of(buyer, user(Role.USER)).stream().map(user -> pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return offer(user, id, "50000").andReturn().getResponse().getStatus();
            })).toList();
            assertThat(List.of(results.get(0).get(15, TimeUnit.SECONDS), results.get(1).get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
            mvc.perform(get(URL, id)).andExpect(jsonPath("$.items.length()").value(1));
        } finally {
            pool.shutdownNow();
        }
    }
}
