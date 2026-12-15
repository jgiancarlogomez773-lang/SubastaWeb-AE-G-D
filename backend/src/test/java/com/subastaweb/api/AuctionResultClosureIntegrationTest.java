package com.subastaweb.api;

import com.subastaweb.application.AuctionClosingService;
import com.subastaweb.application.BidService;
import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionEventType;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Category;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.persistence.AuctionStatusEventRepository;
import com.subastaweb.persistence.CategoryRepository;
import com.subastaweb.persistence.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:results;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=10000",
        "app.closing.scheduling-enabled=true", "app.closing.interval-ms=150"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext
class AuctionResultClosureIntegrationTest {
    private static final String RESULT = "/api/v1/auctions/{id}/result";
    @Autowired MockMvc mvc;
    @Autowired AuctionRepository auctions;
    @Autowired UserRepository users;
    @Autowired CategoryRepository categories;
    @Autowired AuctionStatusEventRepository events;
    @Autowired AuctionClosingService closing;
    @Autowired BidService bids;
    @Autowired TransactionTemplate transaction;
    @Autowired JdbcTemplate jdbc;

    private User seller;
    private Category category;

    private User participant() {
        return users.save(new User("Participante privado", UUID.randomUUID() + "@example.test", "unused", Role.USER));
    }

    @BeforeEach
    void setup() {
        seller = participant();
        String key = UUID.randomUUID().toString();
        category = categories.save(new Category(key, key, true));
    }

    private Auction pending() {
        return new Auction(seller, category, "Lote público", "Artículo de prueba del cierre",
                50000, 24, AuctionStatus.PENDIENTE_REVISION);
    }

    private Auction endingAt(Instant end) {
        Auction auction = pending();
        auction.approve(end.minus(24, ChronoUnit.HOURS));
        return auctions.save(auction);
    }

    private Auction awaitClosed(Long id) throws InterruptedException {
        long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < limit) {
            Auction current = auctions.findById(id).orElseThrow();
            if (current.getStatus() == AuctionStatus.FINALIZADA) {
                assertThat(current.getClosedAt()).isAfterOrEqualTo(current.getEndsAt());
                assertThat(events.findByAuctionIdOrderByOccurredAtAscIdAsc(id))
                        .extracting(event -> event.getEventType()).containsExactly(AuctionEventType.FINALIZADA);
                return current;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("El job no cerró la subasta a tiempo");
    }

    @Test
    void scheduledClosurePublishesOnlyThePersistedWinnerAndHistoryAlias() throws Exception {
        var first = participant();
        var second = participant();
        long id = endingAt(Instant.now().plusSeconds(3)).getId();
        bids.place(id, first.getId(), 50000);
        var winner = bids.place(id, second.getId(), 51000);
        var closed = awaitClosed(id);
        assertThat(closed.getWinningBidId()).isEqualTo(winner.getId());
        assertThat(closing.closeIfDue(id, Instant.now())).isFalse();
        assertThat(awaitClosed(id).getClosedAt()).isEqualTo(closed.getClosedAt());

        mvc.perform(get("/api/v1/auctions/{id}/bids", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].alias").value("Postor 2"));
        // Comparación estricta a ambos niveles: tampoco admite campos privados adicionales.
        mvc.perform(get(RESULT, id)).andExpect(status().isOk())
                .andExpect(content().json("""
                        {"id":%d,"titulo":"Lote público","estado":"FINALIZADA","totalPujas":2,
                         "ganador":{"alias":"Postor 2","importe":51000}}
                        """.formatted(id), true));
    }

    @Test
    void scheduledClosureWithoutBidsReturnsExplicitNull() throws Exception {
        long id = endingAt(Instant.now().minusSeconds(1)).getId();
        assertThat(awaitClosed(id).getWinningBidId()).isNull();
        mvc.perform(get(RESULT, id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("FINALIZADA"))
                .andExpect(jsonPath("$.totalPujas").value(0))
                .andExpect(jsonPath("$.resultMessage").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.ganador").hasJsonPath())
                .andExpect(jsonPath("$.ganador").value(nullValue()));
    }

    @Test
    void activeEvenWithALeaderHasNoPublicWinner() throws Exception {
        long id = endingAt(Instant.now().plusSeconds(600)).getId();
        for (int i = 0; i < 2; i++) {
            if (i == 1) {
                bids.place(id, participant().getId(), 50000);
            }
            mvc.perform(get(RESULT, id)).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("AUCTION_CONFLICT"))
                    .andExpect(jsonPath("$.requestId").isNotEmpty())
                    .andExpect(jsonPath("$.ganador").doesNotHaveJsonPath())
                    .andExpect(jsonPath("$.totalPujas").doesNotHaveJsonPath());
        }
    }

    @Test
    void privateAndMissingResultsAreIndistinguishable() throws Exception {
        Auction rejected = pending();
        rejected.reject();
        for (long id : new long[] { auctions.save(pending()).getId(), auctions.save(rejected).getId(), Long.MAX_VALUE }) {
            mvc.perform(get(RESULT, id)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"))
                    .andExpect(jsonPath("$.message").value("La subasta no está disponible."))
                    .andExpect(jsonPath("$.requestId").isNotEmpty())
                    .andExpect(jsonPath("$.estado").doesNotHaveJsonPath())
                    .andExpect(jsonPath("$.ganador").doesNotHaveJsonPath());
        }
    }

    @Test
    void twoClosersAtTheDeadlineRecordOneTransition() throws Exception {
        Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS).plusSeconds(600);
        long id = endingAt(end).getId();
        var barrier = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Boolean> attempt = () -> {
                barrier.await(5, TimeUnit.SECONDS);
                return closing.closeIfDue(id, end);
            };
            var a = pool.submit(attempt);
            var b = pool.submit(attempt);
            assertThat(java.util.List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
            assertThat(awaitClosed(id).getWinningBidId()).isNull();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void schedulerWaitsForAcceptedBidToCommitAcrossDeadline() throws Exception {
        long bidderId = participant().getId();
        long id = endingAt(Instant.now().plusSeconds(2)).getId();
        String waiters = "select count(*) from information_schema.sessions where blocker_id = session_id()";
        Long winnerId = transaction.execute(tx -> {
            var accepted = bids.place(id, bidderId, 50000);
            // Mantener el bloqueo hasta observar al planificador esperando en otra conexión.
            long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(7);
            while (System.nanoTime() < limit) {
                if (jdbc.queryForObject(waiters, Integer.class) > 0) {
                    return accepted.getId();
                }
                try {
                    Thread.sleep(40);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(ex);
                }
            }
            throw new AssertionError("No se observó el cierre esperando la transacción de puja");
        });
        assertThat(awaitClosed(id).getWinningBidId()).isEqualTo(winnerId);
        mvc.perform(get(RESULT, id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.ganador.importe").value(50000));
    }

    @Test
    void missingPersistedWinnerWithAcceptedBidsDoesNotInventAResult() throws Exception {
        Instant end = Instant.now().plusSeconds(600);
        Auction auction = endingAt(end);
        bids.place(auction.getId(), participant().getId(), 50000);
        auction.close(end, null);
        auctions.save(auction);
        mvc.perform(get(RESULT, auction.getId())).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.ganador").doesNotHaveJsonPath());
    }
}
