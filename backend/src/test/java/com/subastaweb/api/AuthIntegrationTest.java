package com.subastaweb.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.mock.web.MockHttpSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthIntegrationTest extends IntegrationTestBase {

        @Test
        void missingAndInvalidCsrfAreRejectedBeforeRegistration() throws Exception {
                String body = registerBody("blocked@example.test");
                mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
                mvc.perform(post("/api/v1/auth/register").with(csrf().useInvalidToken())
                                .contentType(MediaType.APPLICATION_JSON).content(body))
                                .andExpect(status().isForbidden());
                assertThat(users.count()).isZero();
        }

        @Test
        void sessionTokenRotatesAtLoginAndProtectsLogout() throws Exception {
                String email = "session@example.test";
                createUser(email, PASSWORD, Role.USER);
                var session = new MockHttpSession();
                String before = sessionToken(session);
                mvc.perform(post("/api/v1/auth/login").session(session).header("X-CSRF-TOKEN", before)
                                .contentType(MediaType.APPLICATION_JSON).content(jsonOf("email", email, "password", PASSWORD)))
                                .andExpect(status().isOk());
                mvc.perform(post("/api/v1/auth/logout").session(session).header("X-CSRF-TOKEN", before))
                                .andExpect(status().isForbidden());
                mvc.perform(get("/api/v1/auth/me").session(session)).andExpect(status().isOk());
                mvc.perform(post("/api/v1/auth/logout").session(session).header("X-CSRF-TOKEN", sessionToken(session)))
                                .andExpect(status().isNoContent());
                assertThat(session.isInvalid()).isTrue();
        }

        private String sessionToken(MockHttpSession session) throws Exception {
                String body = mvc.perform(get("/api/v1/auth/csrf").session(session))
                                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty())
                                .andReturn().getResponse().getContentAsString();
                return json.readTree(body).get("token").asText();
        }

        private static final String PASSWORD = "ClaveSegura123";

        private @NonNull String registerBody(String email) throws Exception {
                return jsonOf("fullName", "Ana Pérez", "email", email, "password", PASSWORD);
        }

        @Test
        void registerCreatesUserWithHashedPassword() throws Exception {
                mvc.perform(post("/api/v1/auth/register").with(csrf())
                                .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                .content(registerBody("Ana@Example.test")))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.email").value("ana@example.test"))
                                .andExpect(jsonPath("$.role").value("USER"))
                                .andExpect(jsonPath("$.password").doesNotExist())
                                .andExpect(jsonPath("$.passwordHash").doesNotExist());

                User stored = users.findByEmail("ana@example.test").orElseThrow();
                assertThat(stored.getPasswordHash()).startsWith("$2").isNotEqualTo(PASSWORD);
        }

        @Test
        void registeredBuyersCanLoginAgainAfterLogout() throws Exception {
                String password = "Comprador2026!";
                for (int i = 1; i <= 3; i++) {
                        String email = "comprador" + i + "@example.test";
                        mvc.perform(post("/api/v1/auth/register").with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(jsonOf("fullName", "Comprador Prueba", "email", email, "password", password)))
                                        .andExpect(status().isCreated());
                        String hash = users.findByEmail(email).orElseThrow().getPasswordHash();
                        assertThat(encoder.matches(password, hash)).isTrue();
                        MockHttpSession session = login(email, password);
                        mvc.perform(post("/api/v1/auth/logout").with(csrf()).session(session))
                                        .andExpect(status().isNoContent());
                        mvc.perform(get("/api/v1/auth/me").session(login(email, password)))
                                        .andExpect(status().isOk())
                                        .andExpect(jsonPath("$.email").value(email));
                        assertThat(users.findByEmail(email).orElseThrow().getPasswordHash()).isEqualTo(hash);
                }
        }

        @Test
        void registerWithSameEmailIgnoringCaseReturns409() throws Exception {
                mvc.perform(post("/api/v1/auth/register").with(csrf())
                                .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                .content(registerBody("ana@example.test"))).andExpect(status().isCreated());

                mvc.perform(post("/api/v1/auth/register").with(csrf())
                                .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                .content(registerBody("ANA@example.TEST")))
                                .andExpect(status().isConflict())
                                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"))
                                .andExpect(jsonPath("$.requestId").isNotEmpty());
        }

        @Test
        void registerIgnoresRequestedAdminRole() throws Exception {
                String body = "{\"fullName\":\"Ana Pérez\",\"email\":\"ana@example.test\","
                                + "\"password\":\"" + PASSWORD + "\",\"role\":\"ADMIN\"}";

                mvc.perform(post("/api/v1/auth/register").with(csrf())
                                .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON)).content(body))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.role").value("USER"));
                assertThat(users.findByEmail("ana@example.test").orElseThrow().getRole()).isEqualTo(Role.USER);
        }

        @Test
        void registerWithInvalidDataReturns422() throws Exception {
                String body = jsonOf("fullName", "Ana Pérez", "email", "no-es-un-correo", "password", "123");

                mvc.perform(post("/api/v1/auth/register").with(csrf())
                                .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON)).content(body))
                                .andExpect(status().isUnprocessableEntity())
                                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                                .andExpect(jsonPath("$.details.length()").value(2));
                assertThat(users.count()).isZero();
        }

        @Test
        void loginThenMeThenLogout() throws Exception {
                createUser("ana@example.test", PASSWORD, Role.USER);

                MockHttpSession session = Objects.requireNonNull(
                                login("ANA@example.test", PASSWORD));

                mvc.perform(get("/api/v1/auth/me").session(session))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.email").value("ana@example.test"))
                                .andExpect(jsonPath("$.role").value("USER"));

                mvc.perform(post("/api/v1/auth/logout").with(csrf()).session(session))
                                .andExpect(status().isNoContent());

                mvc.perform(get("/api/v1/auth/me").session(session))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
        }

        @Test
        void loginWithWrongPasswordOrUnknownEmailReturns401() throws Exception {
                createUser("ana@example.test", PASSWORD, Role.USER);

                mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                .content(jsonOf("email", "ana@example.test", "password", "otra-clave-123")))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

                mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                .content(jsonOf("email", "nadie@example.test", "password", PASSWORD)))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }

        @Test
        void meAndLogoutWithoutSessionReturn401() throws Exception {
                mvc.perform(get("/api/v1/auth/me"))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"))
                                .andExpect(jsonPath("$.requestId").isNotEmpty());

                mvc.perform(post("/api/v1/auth/logout").with(csrf()))
                                .andExpect(status().isUnauthorized());
        }
}
