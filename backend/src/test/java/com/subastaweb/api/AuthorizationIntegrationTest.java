package com.subastaweb.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import com.subastaweb.domain.Role;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.http.MediaType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** T1-14: pruebas negativas 401 / 403 / 404 que no exponen datos privados. */
class AuthorizationIntegrationTest extends IntegrationTestBase {

        @Test
        void adminCannotListSellerRequests() throws Exception {
                createUser("admin.mine@example.test", PASSWORD, Role.ADMIN);
                mvc.perform(get("/api/v1/auctions/mine").session(login("admin.mine@example.test", PASSWORD)))
                                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        private static final String PASSWORD = "ClaveSegura123";

        @Test
        void adminRouteWithoutSessionReturns401() throws Exception {
                mvc.perform(get("/api/v1/admin/ping"))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
        }

        @Test
        void adminRouteAsUserReturns403() throws Exception {
                createUser("user@example.test", PASSWORD, Role.USER);
                MockHttpSession session = login("user@example.test", PASSWORD);

                mvc.perform(get("/api/v1/admin/ping").session(Objects.requireNonNull(session)))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                                .andExpect(content().string(Objects.requireNonNull(
                                                org.hamcrest.Matchers.not(
                                                                org.hamcrest.Matchers.containsString(
                                                                                "user@example.test")))));
        }

        @Test
        void adminRouteAsAdminReturns200() throws Exception {
                createUser("admin@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession session = login("admin@example.test", PASSWORD);

                mvc.perform(get("/api/v1/admin/ping").session(Objects.requireNonNull(session)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("ok"));
        }

        @Test
        void adminCannotCreateAuctionRequests() throws Exception {
                createUser("admin@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession session = login("admin@example.test", PASSWORD);

                mvc.perform(multipart("/api/v1/auctions").with(csrf()).session(Objects.requireNonNull(session)))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        @Test
        void pendingAuctionsWithoutSessionReturns401() throws Exception {
                mvc.perform(get("/api/v1/admin/auctions/pending"))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
        }

        @Test
        void pendingAuctionsAsUserReturns403() throws Exception {
                createUser("user@example.test", PASSWORD, Role.USER);
                MockHttpSession session = login("user@example.test", PASSWORD);

                mvc.perform(get("/api/v1/admin/auctions/pending").session(Objects.requireNonNull(session)))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        @Test
        void pendingAuctionsAsAdminReturnsEmptyList() throws Exception {
                createUser("admin@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession session = login("admin@example.test", PASSWORD);

                mvc.perform(get("/api/v1/admin/auctions/pending").session(Objects.requireNonNull(session)))
                                .andExpect(status().isOk())
                                .andExpect(content().json("[]"));
        }

        @Test
        void unknownPrivateRouteReturns401WithoutSessionAnd404WithSession() throws Exception {
                mvc.perform(get("/api/v1/no-existe"))
                                .andExpect(status().isUnauthorized());

                createUser("user@example.test", PASSWORD, Role.USER);
                MockHttpSession session = login("user@example.test", PASSWORD);

                mvc.perform(get("/api/v1/no-existe").session(Objects.requireNonNull(session)))
                                .andExpect(status().isNotFound())
                                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                                .andExpect(jsonPath("$.requestId").isNotEmpty());
        }

        @Test
        void moderationWithoutSessionReturns401() throws Exception {
                mvc.perform(post("/api/v1/admin/auctions/1/review").with(csrf())
                                .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                .content("""
                                                {
                                                    "decision": "APROBAR",
                                                    "reviewRound": 1,
                                                    "contentVersion": 1
                                                }
                                                """))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));

                assertThatNoModerationWasRecorded();
        }

        @Test
        void moderationAsUserReturns403() throws Exception {
                createUser("user@example.test", PASSWORD, Role.USER);
                MockHttpSession session = login("user@example.test", PASSWORD);

                mvc.perform(post("/api/v1/admin/auctions/1/review").with(csrf())
                                .session(Objects.requireNonNull(session))
                                .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                .content("""
                                                {
                                                    "decision": "APROBAR",
                                                    "reviewRound": 1,
                                                    "contentVersion": 1
                                                }
                                                """))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

                assertThatNoModerationWasRecorded();
        }

        private void assertThatNoModerationWasRecorded() {
                org.assertj.core.api.Assertions.assertThat(
                                moderationReviews.count()).isZero();

                org.assertj.core.api.Assertions.assertThat(
                                statusEvents.count()).isZero();
        }
}
