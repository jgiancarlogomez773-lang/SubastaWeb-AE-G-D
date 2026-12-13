package com.subastaweb.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Bid;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

/** HU-10 (T3-09 y T3-10): registrar pujas con las reglas RN-08 a RN-12 (actas G3-01). */
class BidIntegrationTest extends IntegrationTestBase {

    private static final String PASSWORD = "ClaveSegura123";

    private User seller;
    private User ana;

    @BeforeEach
    void createUsers() {
        seller = createUser("vendedor@example.test", PASSWORD, Role.USER);
        ana = createUser("ana@example.test", PASSWORD, Role.USER);
        createUser("luis@example.test", PASSWORD, Role.USER);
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

    private Auction activeAuction() {
        return auctionEndingAt(Instant.now().plus(2, ChronoUnit.HOURS));
    }

    private ResultActions bid(MockHttpSession session, Long auctionId, String body) throws Exception {
        var request = post("/api/v1/auctions/" + auctionId + "/bids")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (session != null) {
            request.session(session);
        }
        return mvc.perform(request);
    }

    private static String amount(long value) {
        return "{\"amount\":" + value + "}";
    }

    @Test
    void firstBidEqualToStartingPriceIsAcceptedWithoutPersonalData() throws Exception {
        Auction auction = activeAuction();

        bid(login("ana@example.test", PASSWORD), auction.getId(), amount(20000))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.auctionId").value(auction.getId()))
                .andExpect(jsonPath("$.amount").value(20000))
                .andExpect(jsonPath("$.placedAt").exists())
                .andExpect(jsonPath("$.bidderId").doesNotExist());

        assertThat(bids.findAll()).singleElement()
                .satisfies(saved -> assertThat(saved.getBidderId()).isEqualTo(ana.getId()));
    }

    @Test
    void acceptedBidMovesPublicPriceAndHistory() throws Exception {
        Auction auction = activeAuction();

        bid(login("ana@example.test", PASSWORD), auction.getId(), amount(25000)).andExpect(status().isCreated());

        mvc.perform(get("/api/v1/auctions/" + auction.getId()))
                .andExpect(jsonPath("$.currentPrice").value(25000))
                .andExpect(jsonPath("$.minNextBid").value(26000));
        mvc.perform(get("/api/v1/auctions/" + auction.getId() + "/bids"))
                .andExpect(jsonPath("$.items[0].amount").value(25000));
    }

    @Test
    void rejectsFirstBidBelowStartingPrice() throws Exception {
        Auction auction = activeAuction();

        bid(login("ana@example.test", PASSWORD), auction.getId(), amount(19999))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BID_BELOW_MINIMUM"));

        assertThat(bids.findAll()).isEmpty();
    }

    @Test
    void nextBidMustExceedLeaderByAtLeastOneThousand() throws Exception {
        Auction auction = activeAuction();
        bid(login("ana@example.test", PASSWORD), auction.getId(), amount(20000)).andExpect(status().isCreated());
        MockHttpSession luis = login("luis@example.test", PASSWORD);

        bid(luis, auction.getId(), amount(20999))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BID_BELOW_MINIMUM"));
        bid(luis, auction.getId(), amount(21000)).andExpect(status().isCreated());

        assertThat(bids.findAll()).hasSize(2);
    }

    @Test
    void sellerCannotBidOnOwnAuction() throws Exception {
        Auction auction = activeAuction();

        bid(login("vendedor@example.test", PASSWORD), auction.getId(), amount(30000))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SELF_BID_NOT_ALLOWED"));

        assertThat(bids.findAll()).isEmpty();
    }

    @Test
    void anonymousCannotBid() throws Exception {
        Auction auction = activeAuction();

        bid(null, auction.getId(), amount(30000))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));

        assertThat(bids.findAll()).isEmpty();
    }

    @Test
    void adminCannotBid() throws Exception {
        createUser("admin@example.test", PASSWORD, Role.ADMIN);
        Auction auction = activeAuction();

        bid(login("admin@example.test", PASSWORD), auction.getId(), amount(30000))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        assertThat(bids.findAll()).isEmpty();
    }

    @Test
    void rejectsBidAfterEndEvenIfClosingJobHasNotRun() throws Exception {
        Auction auction = auctionEndingAt(Instant.now().minus(1, ChronoUnit.SECONDS));

        bid(login("ana@example.test", PASSWORD), auction.getId(), amount(30000))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AUCTION_CLOSED"));

        assertThat(bids.findAll()).isEmpty();
    }

    @Test
    void rejectsBidOnFinishedAuction() throws Exception {
        Instant endsAt = Instant.now().minus(1, ChronoUnit.HOURS);
        Auction auction = auctionEndingAt(endsAt);
        auction.close(Instant.now(), null);
        auctions.save(auction);

        bid(login("ana@example.test", PASSWORD), auction.getId(), amount(30000))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AUCTION_CLOSED"));
    }

    @Test
    void privateAndMissingAuctionsAnswerNotFound() throws Exception {
        Auction pending = pendingAuction();
        MockHttpSession session = login("ana@example.test", PASSWORD);

        for (Long id : List.of(pending.getId(), 999999L)) {
            bid(session, id, amount(30000))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"));
        }
    }

    @Test
    void rejectsAmountsThatAreNotWholePositivePesos() throws Exception {
        Auction auction = activeAuction();
        MockHttpSession session = login("ana@example.test", PASSWORD);

        for (String body : List.of("{}", amount(0), amount(-5000), "{\"amount\":25000.5}",
                "{\"amount\":\"mucho\"}", amount(1_000_000_000_000_000L))) {
            bid(session, auction.getId(), body)
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }

        assertThat(bids.findAll()).isEmpty();
    }

    @Test
    void simultaneousBidsForTheSameAmountKeepOnlyOne() throws Exception {
        MockHttpSession anaSession = login("ana@example.test", PASSWORD);
        MockHttpSession luisSession = login("luis@example.test", PASSWORD);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 25; round++) {
                Auction auction = activeAuction();
                CountDownLatch start = new CountDownLatch(1);
                List<Future<Integer>> results = List.of(
                        pool.submit(racingBid(start, anaSession, auction.getId())),
                        pool.submit(racingBid(start, luisSession, auction.getId())));
                start.countDown();

                assertThat(List.of(results.get(0).get(), results.get(1).get()))
                        .as("ronda %d", round)
                        .containsExactlyInAnyOrder(201, 409);
                List<Bid> saved = bids.findAll().stream()
                        .filter(b -> b.getAuctionId().equals(auction.getId())).toList();
                assertThat(saved).as("ronda %d", round).hasSize(1);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private Callable<Integer> racingBid(CountDownLatch start, MockHttpSession session, Long auctionId) {
        return () -> {
            start.await();
            return bid(session, auctionId, amount(20000)).andReturn().getResponse().getStatus();
        };
    }
}
