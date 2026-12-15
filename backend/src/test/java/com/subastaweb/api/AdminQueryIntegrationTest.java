package com.subastaweb.api;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionEventType;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.AuctionStatusEvent;
import com.subastaweb.domain.Category;
import com.subastaweb.domain.ModerationDecision;
import com.subastaweb.domain.ModerationReview;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import java.time.Instant;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** T4-13 (historial ADMIN) y T4-14 (usuarios ADMIN). */
class AdminQueryIntegrationTest extends IntegrationTestBase {

    private static final String PASSWORD = "ClaveSegura123";
    private static final String ADMIN_EMAIL = "admin@example.test";

    private MockHttpSession adminSession() throws Exception {
        createUser(ADMIN_EMAIL, PASSWORD, Role.ADMIN);
        return login(ADMIN_EMAIL, PASSWORD);
    }

    private Auction saveAuction(User seller, AuctionStatus auctionStatus) {
        Category category = categories.findByActiveTrueOrderByNameAsc().get(0);
        return auctions.save(new Auction(seller, category, "Reloj antiguo de bolsillo",
                "Reloj en buen estado, funciona perfectamente.", 50000, 48, auctionStatus));
    }

    // ---------- T4-13: historial ----------

    @Test
    void historyShowsDecisionsAndEventsInOrderWithoutPrivateData() throws Exception {
        User admin = createUser(ADMIN_EMAIL, PASSWORD, Role.ADMIN);
        User seller = createUser("vendedor@example.test", PASSWORD, Role.USER);
        Auction auction = saveAuction(seller, AuctionStatus.ACTIVA);
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");

        // Se guardan fuera de orden a propósito: la API debe devolverlos ordenados.
        moderationReviews.save(new ModerationReview(auction, admin, 2, 2,
                ModerationDecision.APROBAR, null, t0.plusSeconds(3600)));
        moderationReviews.save(new ModerationReview(auction, admin, 1, 1,
                ModerationDecision.RECHAZAR, "La descripción necesita más detalles", t0));
        statusEvents.save(new AuctionStatusEvent(auction, admin, AuctionEventType.RECHAZADA,
                AuctionStatus.PENDIENTE_REVISION, AuctionStatus.RECHAZADA, t0,
                "La descripción necesita más detalles"));
        statusEvents.save(new AuctionStatusEvent(auction, seller, AuctionEventType.ENVIADA,
                null, AuctionStatus.PENDIENTE_REVISION, t0.minusSeconds(60), null));

        MockHttpSession session = login(ADMIN_EMAIL, PASSWORD);

        mvc.perform(get("/api/v1/admin/auctions/" + auction.getId() + "/reviews").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.auctionId").value(auction.getId()))
                .andExpect(jsonPath("$.status").value("ACTIVA"))
                .andExpect(jsonPath("$.decisions.length()").value(2))
                .andExpect(jsonPath("$.decisions[0].reviewRound").value(1))
                .andExpect(jsonPath("$.decisions[0].decision").value("RECHAZAR"))
                .andExpect(jsonPath("$.decisions[0].reason").value("La descripción necesita más detalles"))
                .andExpect(jsonPath("$.decisions[1].reviewRound").value(2))
                .andExpect(jsonPath("$.decisions[1].decision").value("APROBAR"))
                .andExpect(jsonPath("$.decisions[0].admin.fullName").value("Usuario Demo"))
                .andExpect(jsonPath("$.decisions[0].admin.email").doesNotExist())
                .andExpect(jsonPath("$.events.length()").value(2))
                .andExpect(jsonPath("$.events[0].eventType").value("ENVIADA"))
                .andExpect(jsonPath("$.events[1].eventType").value("RECHAZADA"))
                .andExpect(content().string(Matchers.not(Matchers.containsString(ADMIN_EMAIL))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("$2a$"))));
    }

    @Test
    void historyOfAuctionWithoutDecisionsIsEmpty() throws Exception {
        User seller = createUser("vendedor@example.test", PASSWORD, Role.USER);
        Auction auction = saveAuction(seller, AuctionStatus.PENDIENTE_REVISION);
        MockHttpSession session = adminSession();

        mvc.perform(get("/api/v1/admin/auctions/" + auction.getId() + "/reviews").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decisions").isEmpty())
                .andExpect(jsonPath("$.events").isEmpty());
    }

    @Test
    void historyRequiresAdmin() throws Exception {
        User seller = createUser("vendedor@example.test", PASSWORD, Role.USER);
        Auction auction = saveAuction(seller, AuctionStatus.ACTIVA);
        MockHttpSession userSession = login("vendedor@example.test", PASSWORD);
        String path = "/api/v1/admin/auctions/" + auction.getId() + "/reviews";

        mvc.perform(get(path))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
        mvc.perform(get(path).session(userSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void historyOfUnknownAuctionReturns404() throws Exception {
        MockHttpSession session = adminSession();

        mvc.perform(get("/api/v1/admin/auctions/999999/reviews").session(session))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"));
        mvc.perform(get("/api/v1/admin/auctions/abc/reviews").session(session))
                .andExpect(status().isNotFound());
    }

    // ---------- T4-14: usuarios ----------

    @Test
    void usersArePaginatedNewestFirstWithoutCredentials() throws Exception {
        createUser(ADMIN_EMAIL, PASSWORD, Role.ADMIN);
        createUser("usuario1@example.test", PASSWORD, Role.USER);
        createUser("usuario2@example.test", PASSWORD, Role.USER);
        MockHttpSession session = login(ADMIN_EMAIL, PASSWORD);

        mvc.perform(get("/api/v1/admin/users").param("page", "0").param("size", "2").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].email").value("usuario2@example.test"))
                .andExpect(jsonPath("$.items[0].role").value("USER"))
                .andExpect(jsonPath("$.items[0].createdAt").isNotEmpty())
                .andExpect(jsonPath("$.items[0].password").doesNotExist())
                .andExpect(jsonPath("$.items[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.totalItems").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(content().string(Matchers.not(Matchers.containsString("$2a$"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("passwordHash"))));

        mvc.perform(get("/api/v1/admin/users").param("page", "1").param("size", "2").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void usersRequireAdmin() throws Exception {
        createUser("usuario1@example.test", PASSWORD, Role.USER);
        MockHttpSession userSession = login("usuario1@example.test", PASSWORD);

        mvc.perform(get("/api/v1/admin/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
        mvc.perform(get("/api/v1/admin/users").session(userSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(content().string(Matchers.not(Matchers.containsString("usuario1@example.test"))));
    }

    @Test
    void invalidPagingReturns422() throws Exception {
        MockHttpSession session = adminSession();

        mvc.perform(get("/api/v1/admin/users").param("size", "0").session(session))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("size"));
        mvc.perform(get("/api/v1/admin/users").param("page", "-1").session(session))
                .andExpect(status().isUnprocessableEntity());
    }
}
