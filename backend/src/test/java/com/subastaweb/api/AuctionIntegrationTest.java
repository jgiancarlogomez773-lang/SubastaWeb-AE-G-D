package com.subastaweb.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import com.subastaweb.domain.AuctionStatusEvent;
import com.subastaweb.domain.AuctionEventType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import com.subastaweb.persistence.AuctionStatusEventRepository;
import com.subastaweb.persistence.ModerationReviewRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Role;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import org.springframework.http.MediaType;
import org.junit.jupiter.api.Test;
import com.subastaweb.application.AuctionService;
import com.subastaweb.domain.Auction;
import com.subastaweb.domain.ModerationDecision;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuctionIntegrationTest extends IntegrationTestBase {

        private static final String PASSWORD = "ClaveSegura123";
        private static final byte[] PNG_HEADER = imageBytes("png", 1);

        private static byte[] imageBytes(String format, int size) {
                try {
                        var out = new java.io.ByteArrayOutputStream();
                        var image = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_RGB);
                        javax.imageio.ImageIO.write(image, format, out);
                        return out.toByteArray();
                } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                }
        }
        @Autowired
        private AuctionService auctionService;
        @Autowired
        private ModerationReviewRepository moderationReviews;

        @SpyBean
        private AuctionStatusEventRepository statusEvents;

        @Test
        void truncatedImageNeverPersists() throws Exception {
                var fake = new MockMultipartFile("image", "a.png", "image/png", java.util.Arrays.copyOf(PNG_HEADER, 12));
                postAuction(userSession(), fake, "50000", firstCategoryId())
                        .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("INVALID_IMAGE"));
                assertNothingPersisted();
        }

        private ResultActions replaceImage(String url, MockHttpSession actor, int version, byte[] bytes) throws Exception {
                var data = new MockMultipartFile("data", "", "application/json",
                        json.writeValueAsBytes(java.util.Map.of("contentVersion", version)));
                return mvc.perform(multipart(org.springframework.http.HttpMethod.PATCH, url)
                        .file(data).file(new MockMultipartFile("image", "a.jpg", "image/jpeg", bytes))
                        .session(actor).with(csrf()));
        }

        @Test
        void replacementRequiresOwnerAndNewContentAndSurvivesRollback() throws Exception {
                var seller = userSession();
                postAuction(seller, png(), "50000", firstCategoryId()).andExpect(status().isCreated());
                var auction = auctions.findAll().get(0);
                Long id = auction.getId();
                String url = "/api/v1/auctions/" + id;
                var admin = createUser("review@example.test", PASSWORD, Role.ADMIN);
                createUser("other@example.test", PASSWORD, Role.USER);
                byte[] next = imageBytes("jpg", 3);
                replaceImage(url, seller, 1, next).andExpect(status().isConflict());
                auctionService.reviewAuction(id, admin.getId(), ModerationDecision.RECHAZAR,
                        "Debe mejorar la fotografía.", 1, 1);
                replaceImage(url, login("other@example.test", PASSWORD), 1, next).andExpect(status().isForbidden());
                replaceImage(url, seller, 1, new byte[0]).andExpect(status().isUnprocessableEntity());
                replaceImage(url, seller, 1, PNG_HEADER).andExpect(jsonPath("$.contentVersion").value(1))
                        .andExpect(jsonPath("$.canResubmit").value(false));
                mvc.perform(post(url + "/resubmit").session(seller).with(csrf()).param("contentVersion","1"))
                        .andExpect(status().isConflict());
                var tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
                tx.executeWithoutResult(status -> {
                        auctionService.patchRejected(auction.getSeller().getId(), id,
                                new com.subastaweb.application.UpdateAuctionCommand(null,null,null,null,null,1,next));
                        auctionImages.flush();
                        status.setRollbackOnly();
                });
                assertThat(uploadsCount()).isEqualTo(1);
                mvc.perform(get(url + "/image").session(seller)).andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().bytes(PNG_HEADER));
                replaceImage(url, seller, 1, next).andExpect(status().isOk()).andExpect(jsonPath("$.contentVersion").value(2));
                mvc.perform(get("/api/v1/auctions/mine").session(seller))
                        .andExpect(jsonPath("$[0].canResubmit").value(true));
                replaceImage(url, seller, 1, PNG_HEADER).andExpect(status().isConflict());
                assertThat(uploadsCount()).isEqualTo(1);
                assertThat(auctionImages.count()).isEqualTo(1);
                mvc.perform(get(url + "/image").session(seller)).andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().bytes(next));
                mvc.perform(get(url + "/image")).andExpect(status().isNotFound());
                mvc.perform(post(url + "/resubmit").session(seller).with(csrf()).param("contentVersion","2"))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.reviewRound").value(2))
                        .andExpect(jsonPath("$.canResubmit").value(false));
        }

        @Autowired
        private org.springframework.transaction.PlatformTransactionManager transactionManager;

        private MockHttpSession userSession() throws Exception {
                createUser("user@example.test", PASSWORD, Role.USER);
                return login("user@example.test", PASSWORD);
        }

        private ResultActions postAuction(MockHttpSession session,
                        MockMultipartFile image,
                        String price,
                        Long categoryId) throws Exception {
                return postAuction(session, image, price, categoryId, "48");
        }

        private ResultActions postAuction(MockHttpSession session,
                        MockMultipartFile image,
                        String price,
                        Long categoryId,
                        String durationHours) throws Exception {
                MockMultipartHttpServletRequestBuilder request = multipart("/api/v1/auctions");

                if (image != null) {
                        request.file(image);
                }

                request.param("title", "Reloj antiguo de bolsillo");
                request.param("description", "Reloj en buen estado, funciona perfectamente.");
                request.param("categoryId", String.valueOf(categoryId));
                request.param("startingPrice", price);
                request.param("durationHours", durationHours);

                if (session != null) {
                        request.session(session);
                }

                return mvc.perform(request.with(csrf()));
        }

        private Long firstCategoryId() {
                return categories.findByActiveTrueOrderByNameAsc().get(0).getId();
        }

        private MockMultipartFile png() {
                return new MockMultipartFile("image", "foto.png", "image/png", PNG_HEADER);
        }

        @Test
        void validRequestIsStoredAsPendingReviewWithItsImage() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId(), "48")
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.status").value("PENDIENTE_REVISION"))
                                .andExpect(jsonPath("$.startingPrice").value(50000))
                                .andExpect(jsonPath("$.durationHours").value(48));

                assertThat(auctions.findAll()).hasSize(1);
                assertThat(auctions.findAll().get(0).getStatus())
                                .isEqualTo(AuctionStatus.PENDIENTE_REVISION);

                assertThat(auctionImages.findAll()).hasSize(1);
                assertThat(auctionImages.findAll().get(0).getMimeType())
                                .isEqualTo("image/png");
                assertThat(auctionImages.findAll().get(0).getPosition())
                                .isEqualTo(1);

                assertThat(uploadsCount()).isEqualTo(1);
        }

        private void assertNothingPersisted() throws Exception {
                assertThat(auctions.count()).isZero();
                assertThat(auctionImages.count()).isZero();
                assertThat(uploadsCount()).isZero();
        }

        @Test
        void allowedDurationsAre24And48And72() throws Exception {
                MockHttpSession session = userSession();

                for (String hours : new String[] { "24", "48", "72" }) {
                        postAuction(session, png(), "50000", firstCategoryId(), hours)
                                        .andExpect(status().isCreated())
                                        .andExpect(jsonPath("$.durationHours")
                                                        .value(Integer.parseInt(hours)));
                }
        }

        @Test
        void durationOutsideAllowedValuesReturns422() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId(), "36")
                                .andExpect(status().isUnprocessableEntity())
                                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                                .andExpect(jsonPath("$.details[0].field")
                                                .value("durationHours"));

                assertNothingPersisted();
        }

        @Test
        void requestWithoutSessionReturns401() throws Exception {
                postAuction(null, png(), "50000", firstCategoryId())
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
                assertNothingPersisted();
        }

        @Test
        void invalidImageReturns422WithoutPartialPersistence() throws Exception {
                MockMultipartFile fake = new MockMultipartFile("image", "foto.png", "image/png",
                                "no soy una imagen".getBytes(StandardCharsets.UTF_8));

                postAuction(userSession(), fake, "50000", firstCategoryId())
                                .andExpect(status().isUnprocessableEntity())
                                .andExpect(jsonPath("$.code").value("INVALID_IMAGE"));

                assertNothingPersisted();
        }

        @Test
        void imageOverThreeMegabytesReturns422() throws Exception {
                byte[] big = new byte[3 * 1024 * 1024 + 1];
                System.arraycopy(PNG_HEADER, 0, big, 0, PNG_HEADER.length);
                MockMultipartFile tooBig = new MockMultipartFile("image", "grande.png", "image/png", big);

                postAuction(userSession(), tooBig, "50000", firstCategoryId())
                                .andExpect(status().isUnprocessableEntity())
                                .andExpect(jsonPath("$.code").value("INVALID_IMAGE"));

                assertNothingPersisted();
        }

        @Test
        void missingImageReturns422() throws Exception {
                postAuction(userSession(), null, "50000", firstCategoryId())
                                .andExpect(status().isUnprocessableEntity())
                                .andExpect(jsonPath("$.code").value("INVALID_IMAGE"));
                assertNothingPersisted();
        }

        @Test
        void priceBelowMinimumReturns422() throws Exception {
                postAuction(userSession(), png(), "999", firstCategoryId())
                                .andExpect(status().isUnprocessableEntity())
                                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                                .andExpect(jsonPath("$.details[0].field").value("startingPrice"));

                assertNothingPersisted();
        }

        @Test
        void nonNumericPriceReturns422() throws Exception {
                postAuction(userSession(), png(), "abc", firstCategoryId())
                                .andExpect(status().isUnprocessableEntity())
                                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
                assertNothingPersisted();
        }

        @Test
        void unknownCategoryReturns422WithoutPartialPersistence() throws Exception {
                postAuction(userSession(), png(), "50000", 999_999L)
                                .andExpect(status().isUnprocessableEntity())
                                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                                .andExpect(jsonPath("$.details[0].field").value("categoryId"));

                assertNothingPersisted();
        }

        @Test
        void adminCanSeePendingAuctionWithCurrentVersionAndFilterByTitle() throws Exception {
                // Un usuario crea una subasta pendiente.
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                // Un administrador consulta la bandeja.
                createUser("admin@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession adminSession = login("admin@example.test", PASSWORD);

                mvc.perform(get("/api/v1/admin/auctions/pending").session(Objects.requireNonNull(adminSession)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].title").value("Reloj antiguo de bolsillo"))
                                .andExpect(jsonPath("$[0].status").value("PENDIENTE_REVISION"))
                                .andExpect(jsonPath("$[0].reviewRound").value(1))
                                .andExpect(jsonPath("$[0].contentVersion").value(1));

                // El filtro por título debe encontrar la subasta.
                mvc.perform(get("/api/v1/admin/auctions/pending")
                                .param("title", "reloj antiguo")
                                .session(Objects.requireNonNull(adminSession)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1));

                // Un título que no coincide debe devolver una lista vacía.
                mvc.perform(get("/api/v1/admin/auctions/pending")
                                .param("title", "computador")
                                .session(Objects.requireNonNull(adminSession)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        void adminOnlyReceivesPendingAuctions() throws Exception {
                MockHttpSession sellerSession = userSession();
                Long categoryId = firstCategoryId();

                // Crear tres solicitudes pendientes.
                for (int i = 0; i < 3; i++) {
                        postAuction(sellerSession, png(), "50000", categoryId)
                                        .andExpect(status().isCreated());
                }

                var createdAuctions = auctions.findAll();

                assertThat(createdAuctions).hasSize(3);

                Auction approved = createdAuctions.get(0);
                Auction rejected = createdAuctions.get(1);
                Auction pending = createdAuctions.get(2);

                var admin = createUser("admin@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession adminSession = login("admin@example.test", PASSWORD);

                // Aprobar la primera solicitud.
                auctionService.reviewAuction(
                                approved.getId(),
                                admin.getId(),
                                ModerationDecision.APROBAR,
                                null,
                                1,
                                1);

                // Rechazar la segunda solicitud.
                auctionService.reviewAuction(
                                rejected.getId(),
                                admin.getId(),
                                ModerationDecision.RECHAZAR,
                                "La descripcion necesita mas detalles.",
                                1,
                                1);

                // Solo debe aparecer la tercera solicitud.
                mvc.perform(get("/api/v1/admin/auctions/pending")
                                .session(Objects.requireNonNull(adminSession)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].id").value(pending.getId()))
                                .andExpect(jsonPath("$[0].status").value("PENDIENTE_REVISION"))
                                .andExpect(jsonPath("$[0].reviewRound").value(1))
                                .andExpect(jsonPath("$[0].contentVersion").value(1));
        }

        @Test
        void adminCanFilterPendingAuctionsByTitleAndCategory() throws Exception {
                Long categoryId = firstCategoryId();

                postAuction(userSession(), png(), "50000", categoryId)
                                .andExpect(status().isCreated());

                createUser("admin@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession adminSession = login("admin@example.test", PASSWORD);

                mvc.perform(get("/api/v1/admin/auctions/pending")
                                .param("title", "Reloj antiguo")
                                .param("categoryId", String.valueOf(categoryId))
                                .session(Objects.requireNonNull(adminSession)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].title").value("Reloj antiguo de bolsillo"));

                // Una categoria inexistente debe devolver una lista vacia.
                mvc.perform(get("/api/v1/admin/auctions/pending")
                                .param("categoryId", String.valueOf(Long.MAX_VALUE))
                                .session(Objects.requireNonNull(adminSession)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

                // Un titulo correcto con una categoria incorrecta
                // tampoco debe devolver resultados.
                mvc.perform(get("/api/v1/admin/auctions/pending")
                                .param("title", "Reloj antiguo")
                                .param("categoryId", String.valueOf(Long.MAX_VALUE))
                                .session(Objects.requireNonNull(adminSession)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

        }

        @Test
        void adminCanApprovePendingAuction() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                Auction auction = auctions.findAll().get(0);
                var admin = createUser("admin@example.test", PASSWORD, Role.ADMIN);

                Auction reviewed = auctionService.reviewAuction(
                                auction.getId(),
                                admin.getId(),
                                ModerationDecision.APROBAR,
                                null,
                                1,
                                1);

                assertThat(reviewed.getStatus())
                                .isEqualTo(AuctionStatus.ACTIVA);

                // Verificar las fechas de activación.
                assertThat(reviewed.getStartsAt()).isNotNull();
                assertThat(reviewed.getEndsAt()).isEqualTo(
                                reviewed.getStartsAt().plus(
                                                48, java.time.temporal.ChronoUnit.HOURS));

                // Verificar el registro de la decisión.
                var reviews = moderationReviews
                                .findByAuctionIdOrderByReviewRoundAsc(auction.getId());

                assertThat(reviews).hasSize(1);

                var review = reviews.get(0);

                assertThat(review.getAdmin().getId()).isEqualTo(admin.getId());
                assertThat(review.getAuction().getId()).isEqualTo(auction.getId());
                assertThat(review.getDecision()).isEqualTo(ModerationDecision.APROBAR);
                assertThat(review.getReviewRound()).isEqualTo(1);
                assertThat(review.getReviewedVersion()).isEqualTo(1);
                assertThat(review.getReason()).isNull();
                assertThat(review.getReviewedAt()).isNotNull();

                // Verificar el evento de aprobación.
                var events = statusEvents
                                .findByAuctionIdOrderByOccurredAtAscIdAsc(auction.getId())
                                .stream()
                                .filter(event -> event
                                                .getEventType() == com.subastaweb.domain.AuctionEventType.APROBADA)
                                .toList();

                assertThat(events).hasSize(1);

                var event = events.get(0);

                assertThat(event.getActor().getId()).isEqualTo(admin.getId());
                assertThat(event.getFromStatus())
                                .isEqualTo(AuctionStatus.PENDIENTE_REVISION);
                assertThat(event.getToStatus())
                                .isEqualTo(AuctionStatus.ACTIVA);
                assertThat(event.getOccurredAt())
                                .isEqualTo(review.getReviewedAt());
                assertThat(event.getNotes()).isNull();
        }

        @Test
        void adminCanApprovePendingAuctionThroughHttp() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                Auction auction = auctions.findAll().get(0);
                createUser("admin@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession adminSession = login("admin@example.test", PASSWORD);

                mvc.perform(post("/api/v1/admin/auctions/" + auction.getId() + "/review").with(csrf())
                                .session(Objects.requireNonNull(adminSession))
                                .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                .content("""
                                                {
                                                    "decision": "APROBAR",
                                                    "reviewRound": 1,
                                                    "contentVersion": 1
                                                }
                                                """))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("ACTIVA"));
        }

        @Test
        void adminCanRejectPendingAuction() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                Auction auction = auctions.findAll().get(0);
                var admin = createUser("admin@example.test", PASSWORD, Role.ADMIN);

                String reason = "La descripción necesita más detalles";

                Auction reviewed = auctionService.reviewAuction(
                                auction.getId(),
                                admin.getId(),
                                ModerationDecision.RECHAZAR,
                                reason,
                                1,
                                1);

                // Verificar el estado y la versión rechazada.
                assertThat(reviewed.getStatus())
                                .isEqualTo(AuctionStatus.RECHAZADA);
                assertThat(reviewed.getRejectedContentVersion()).isEqualTo(1);
                assertThat(reviewed.getReviewRound()).isEqualTo(1);
                assertThat(reviewed.getContentVersion()).isEqualTo(1);

                // Una subasta rechazada no debe tener fechas de activación.
                assertThat(reviewed.getStartsAt()).isNull();
                assertThat(reviewed.getEndsAt()).isNull();

                // Verificar los datos persistidos de la subasta.
                Auction persisted = auctions.findById(Objects.requireNonNull(auction.getId())).orElseThrow();

                assertThat(persisted.getStatus())
                                .isEqualTo(AuctionStatus.RECHAZADA);
                assertThat(persisted.getRejectedContentVersion()).isEqualTo(1);

                // Verificar la decisión de moderación.
                var reviews = moderationReviews
                                .findByAuctionIdOrderByReviewRoundAsc(auction.getId());

                assertThat(reviews).hasSize(1);

                var review = reviews.get(0);

                assertThat(review.getAdmin().getId()).isEqualTo(admin.getId());
                assertThat(review.getAuction().getId()).isEqualTo(auction.getId());
                assertThat(review.getDecision()).isEqualTo(ModerationDecision.RECHAZAR);
                assertThat(review.getReviewRound()).isEqualTo(1);
                assertThat(review.getReviewedVersion()).isEqualTo(1);
                assertThat(review.getReason()).isEqualTo(reason);
                assertThat(review.getReviewedAt()).isNotNull();

                // Verificar el evento de rechazo.
                var events = statusEvents
                                .findByAuctionIdOrderByOccurredAtAscIdAsc(auction.getId())
                                .stream()
                                .filter(event -> event
                                                .getEventType() == com.subastaweb.domain.AuctionEventType.RECHAZADA)
                                .toList();

                assertThat(events).hasSize(1);

                var event = events.get(0);

                assertThat(event.getActor().getId()).isEqualTo(admin.getId());
                assertThat(event.getFromStatus())
                                .isEqualTo(AuctionStatus.PENDIENTE_REVISION);
                assertThat(event.getToStatus())
                                .isEqualTo(AuctionStatus.RECHAZADA);
                assertThat(event.getNotes()).isEqualTo(reason);
                assertThat(event.getOccurredAt())
                                .isEqualTo(review.getReviewedAt());
        }

        @Test
        void adminCanRejectPendingAuctionThroughHttp() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                Auction auction = auctions.findAll().get(0);
                createUser("admin@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession adminSession = login("admin@example.test", PASSWORD);

                mvc.perform(post("/api/v1/admin/auctions/" + auction.getId() + "/review").with(csrf())
                                .session(Objects.requireNonNull(adminSession))
                                .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                .content("""
                                                {
                                                    "decision": "RECHAZAR",
                                                    "reason": "La descripción necesita más detalles",
                                                    "reviewRound": 1,
                                                    "contentVersion": 1
                                                }
                                                """))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("RECHAZADA"));
        }

        @Test
        void secondModerationDecisionReturnsConflict() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                Auction auction = auctions.findAll().get(0);
                var admin = createUser("admin@example.test", PASSWORD, Role.ADMIN);

                auctionService.reviewAuction(
                                auction.getId(),
                                admin.getId(),
                                ModerationDecision.APROBAR,
                                null,
                                1,
                                1);

                org.assertj.core.api.Assertions.assertThatThrownBy(() -> auctionService.reviewAuction(
                                auction.getId(),
                                admin.getId(),
                                ModerationDecision.RECHAZAR,
                                "Motivo de rechazo",
                                1,
                                1))
                                .isInstanceOf(com.subastaweb.domain.DomainException.class)
                                .hasMessageContaining("ya no ");
        }

        @Test
        void secondModerationDecisionReturnsHttp409() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                Auction auction = auctions.findAll().get(0);
                createUser("admin@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession adminSession = login("admin@example.test", PASSWORD);

                String url = "/api/v1/admin/auctions/" + auction.getId() + "/review";

                // Primera decisión: debe aprobarse correctamente.
                mvc.perform(post(url).with(csrf())
                                .session(Objects.requireNonNull(adminSession))
                                .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                .content("""
                                                {
                                                    "decision": "APROBAR",
                                                    "reviewRound": 1,
                                                    "contentVersion": 1
                                                }
                                                """))
                                .andExpect(status().isOk());

                long reviewsBefore = moderationReviews.count();
                long eventsBefore = statusEvents.count();

                assertThat(reviewsBefore).isEqualTo(1);

                // Segunda decisión: debe devolver HTTP 409.
                mvc.perform(post(url).with(csrf())
                                .session(Objects.requireNonNull(adminSession))
                                .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                .content("""
                                                {
                                                    "decision": "RECHAZAR",
                                                    "reason": "Motivo de rechazo",
                                                    "reviewRound": 1,
                                                    "contentVersion": 1
                                                }
                                                """))
                                .andExpect(status().isConflict());

                // La segunda decisión no debe generar auditoría adicional.
                assertThat(moderationReviews.count()).isEqualTo(reviewsBefore);
                assertThat(statusEvents.count()).isEqualTo(eventsBefore);

                // La subasta debe conservar el resultado de la primera decisión.
                Auction persisted = auctions.findById(Objects.requireNonNull(auction.getId())).orElseThrow();

                assertThat(persisted.getStatus()).isEqualTo(AuctionStatus.ACTIVA);
                assertThat(persisted.getRejectedContentVersion()).isZero();

                var reviews = moderationReviews
                                .findByAuctionIdOrderByReviewRoundAsc(auction.getId());

                assertThat(reviews).hasSize(1);
                assertThat(reviews.get(0).getDecision())
                                .isEqualTo(ModerationDecision.APROBAR);
                assertThat(reviews.get(0).getReason()).isNull();
        }

        @Test
        void concurrentModerationAllowsOnlyOneDecision() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                Auction auction = auctions.findAll().get(0);

                var admin1 = createUser(
                                "admin1.concurrent@example.test", PASSWORD, Role.ADMIN);

                var admin2 = createUser(
                                "admin2.concurrent@example.test", PASSWORD, Role.ADMIN);

                CountDownLatch ready = new CountDownLatch(2);
                CountDownLatch start = new CountDownLatch(1);

                ExecutorService executor = Executors.newFixedThreadPool(2);

                try {
                        Future<Boolean> first = executor.submit(() -> {
                                ready.countDown();

                                if (!start.await(5, TimeUnit.SECONDS)) {
                                        throw new IllegalStateException("Timeout de sincronización");
                                }

                                try {
                                        auctionService.reviewAuction(
                                                        auction.getId(),
                                                        admin1.getId(),
                                                        ModerationDecision.APROBAR,
                                                        null,
                                                        1,
                                                        1);
                                        return true;
                                } catch (DomainException e) {
                                        if (e.code() != ErrorCode.MODERATION_CONFLICT) {
                                                throw e;
                                        }
                                        return false;
                                }
                        });

                        Future<Boolean> second = executor.submit(() -> {
                                ready.countDown();

                                if (!start.await(5, TimeUnit.SECONDS)) {
                                        throw new IllegalStateException("Timeout de sincronización");
                                }

                                try {
                                        auctionService.reviewAuction(
                                                        auction.getId(),
                                                        admin2.getId(),
                                                        ModerationDecision.APROBAR,
                                                        null,
                                                        1,
                                                        1);
                                        return true;
                                } catch (DomainException e) {
                                        if (e.code() != ErrorCode.MODERATION_CONFLICT) {
                                                throw e;
                                        }
                                        return false;
                                }
                        });

                        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();

                        start.countDown();

                        boolean firstResult = first.get(15, TimeUnit.SECONDS);
                        boolean secondResult = second.get(15, TimeUnit.SECONDS);

                        assertThat(firstResult).isNotEqualTo(secondResult);

                        Auction persisted = auctions.findById(Objects.requireNonNull(auction.getId())).orElseThrow();

                        assertThat(persisted.getStatus())
                                        .isEqualTo(AuctionStatus.ACTIVA);

                        assertThat(moderationReviews
                                        .findByAuctionIdOrderByReviewRoundAsc(auction.getId()))
                                        .hasSize(1);

                        assertThat(statusEvents
                                        .findByAuctionIdOrderByOccurredAtAscIdAsc(auction.getId()))
                                        .extracting(AuctionStatusEvent::getEventType)
                                        .containsExactly(AuctionEventType.ENVIADA, AuctionEventType.APROBADA);

                } finally {
                        executor.shutdownNow();
                }
        }

        @Test
        void moderationWithWrongContentVersionReturnsHttp409() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                Auction auction = auctions.findAll().get(0);
                createUser("admin@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession adminSession = login("admin@example.test", PASSWORD);

                long eventsBefore = statusEvents.count();

                mvc.perform(post("/api/v1/admin/auctions/" + auction.getId() + "/review").with(csrf())
                                .session(Objects.requireNonNull(adminSession))
                                .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                .content("""
                                                {
                                                    "decision": "APROBAR",
                                                    "reviewRound": 1,
                                                    "contentVersion": 2
                                                }
                                                """))
                                .andExpect(status().isConflict())
                                .andExpect(jsonPath("$.code").value("STALE_REVIEW"));

                // No debe registrarse ninguna decisión ni evento adicional.
                assertThat(moderationReviews.count()).isZero();
                assertThat(statusEvents.count()).isEqualTo(eventsBefore);

                // La subasta debe conservar su estado y versión originales.
                Auction persisted = auctions.findById(Objects.requireNonNull(auction.getId())).orElseThrow();

                assertThat(persisted.getStatus())
                                .isEqualTo(AuctionStatus.PENDIENTE_REVISION);
                assertThat(persisted.getReviewRound()).isEqualTo(1);
                assertThat(persisted.getContentVersion()).isEqualTo(1);
                assertThat(persisted.getRejectedContentVersion()).isZero();
                assertThat(persisted.getStartsAt()).isNull();
                assertThat(persisted.getEndsAt()).isNull();
        }

        @Test
        void moderationWithWrongReviewRoundReturnsHttp409() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                Auction auction = auctions.findAll().get(0);
                createUser("admin@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession adminSession = login("admin@example.test", PASSWORD);

                long eventsBefore = statusEvents.count();

                mvc.perform(post("/api/v1/admin/auctions/" + auction.getId() + "/review").with(csrf())
                                .session(Objects.requireNonNull(adminSession))
                                .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                .content("""
                                                {
                                                    "decision": "APROBAR",
                                                    "reviewRound": 2,
                                                    "contentVersion": 1
                                                }
                                                """))
                                .andExpect(status().isConflict())
                                .andExpect(jsonPath("$.code").value("STALE_REVIEW"));

                // No debe registrarse ninguna decisión ni evento adicional.
                assertThat(moderationReviews.count()).isZero();
                assertThat(statusEvents.count()).isEqualTo(eventsBefore);

                // La subasta debe permanecer pendiente.
                Auction persisted = auctions.findById(Objects.requireNonNull(auction.getId())).orElseThrow();

                assertThat(persisted.getStatus())
                                .isEqualTo(AuctionStatus.PENDIENTE_REVISION);
                assertThat(persisted.getReviewRound()).isEqualTo(1);
                assertThat(persisted.getContentVersion()).isEqualTo(1);
                assertThat(persisted.getRejectedContentVersion()).isZero();
                assertThat(persisted.getStartsAt()).isNull();
                assertThat(persisted.getEndsAt()).isNull();
        }

        @Test
        void moderationWithWrongContentVersionReturnsConflict() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                Auction auction = auctions.findAll().get(0);
                var admin = createUser("admin@example.test", PASSWORD, Role.ADMIN);

                org.assertj.core.api.Assertions.assertThatThrownBy(() -> auctionService.reviewAuction(
                                auction.getId(),
                                admin.getId(),
                                ModerationDecision.APROBAR,
                                null,
                                1,
                                2))
                                .isInstanceOf(com.subastaweb.domain.DomainException.class)
                                .hasMessageContaining("ronda o");
        }

        @Test
        void moderationWithWrongReviewRoundReturnsConflictDirectly() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                Auction auction = auctions.findAll().get(0);
                var admin = createUser("admin@example.test", PASSWORD, Role.ADMIN);

                org.assertj.core.api.Assertions.assertThatThrownBy(() -> auctionService.reviewAuction(
                                auction.getId(),
                                admin.getId(),
                                ModerationDecision.APROBAR,
                                null,
                                2,
                                1))
                                .isInstanceOf(com.subastaweb.domain.DomainException.class)
                                .hasMessageContaining("ronda o");
        }

        @Test
        void moderationWithInvalidRejectionReasonReturnsHttp422() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                Auction auction = auctions.findAll().get(0);
                createUser("admin@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession adminSession = login("admin@example.test", PASSWORD);

                String url = "/api/v1/admin/auctions/" + auction.getId() + "/review";

                long eventsBefore = statusEvents.count();

                String[] invalidReasons = {
                                null,
                                "",
                                "     ",
                                "Muy corto",
                                "a".repeat(501)
                };

                for (String reason : invalidReasons) {
                        var body = new java.util.LinkedHashMap<String, Object>();

                        body.put("decision", "RECHAZAR");
                        body.put("reason", reason);
                        body.put("reviewRound", 1);
                        body.put("contentVersion", 1);

                        mvc.perform(post(url).with(csrf())
                                        .session(Objects.requireNonNull(adminSession))
                                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                                        .content(Objects.requireNonNull(json.writeValueAsString(body))))
                                        .andExpect(status().isUnprocessableEntity());

                        // No debe generarse auditoría por una petición inválida.
                        assertThat(moderationReviews.count()).isZero();
                        assertThat(statusEvents.count()).isEqualTo(eventsBefore);

                        Auction persisted = auctions.findById(Objects.requireNonNull(auction.getId())).orElseThrow();

                        assertThat(persisted.getStatus())
                                        .isEqualTo(AuctionStatus.PENDIENTE_REVISION);
                        assertThat(persisted.getRejectedContentVersion()).isZero();
                        assertThat(persisted.getReviewRound()).isEqualTo(1);
                        assertThat(persisted.getContentVersion()).isEqualTo(1);
                }
        }

        @Test
        @SuppressWarnings("null")
        void moderationFailureRollsBackAuctionAndAudit() throws Exception {
                postAuction(userSession(), png(), "50000", firstCategoryId())
                                .andExpect(status().isCreated());

                Auction auction = auctions.findAll().get(0);

                var admin = createUser("admin.rollback@example.test", PASSWORD, Role.ADMIN);

                doThrow(new IllegalStateException("Fallo simulado de auditoría"))
                                .when(statusEvents)
                                .save(any(AuctionStatusEvent.class));

                assertThatThrownBy(() -> auctionService.reviewAuction(
                                auction.getId(),
                                admin.getId(),
                                ModerationDecision.APROBAR,
                                null,
                                1,
                                1)).isInstanceOf(IllegalStateException.class);

                Auction persisted = auctions.findById(Objects.requireNonNull(auction.getId())).orElseThrow();

                assertThat(persisted.getStatus())
                                .isEqualTo(AuctionStatus.PENDIENTE_REVISION);

                assertThat(moderationReviews.findByAuctionIdOrderByReviewRoundAsc(
                                auction.getId())).isEmpty();

                assertThat(statusEvents.findByAuctionIdOrderByOccurredAtAscIdAsc(
                                auction.getId())).extracting(AuctionStatusEvent::getEventType)
                                .containsExactly(AuctionEventType.ENVIADA);
        }

        @Test
        void restoredContentStillAllowsResubmissionAfterPersistedEdit() throws Exception {
                MockHttpSession seller = userSession();
                postAuction(seller, png(), "50000", firstCategoryId()).andExpect(status().isCreated());
                var original = auctions.findAll().get(0);
                Long id = original.getId();
                String url = "/api/v1/auctions/" + id;
                var admin = createUser("admin.restore@example.test", PASSWORD, Role.ADMIN);
                auctionService.reviewAuction(id, admin.getId(), ModerationDecision.RECHAZAR,
                        "Debe mejorar la descripcion.", 1, 1);
                String restore = json.writeValueAsString(java.util.Map.of("description", original.getDescription()));
                mvc.perform(patch(url).with(csrf()).session(seller).contentType(MediaType.APPLICATION_JSON)
                        .content(restore)).andExpect(status().isOk()).andExpect(jsonPath("$.contentVersion").value(1));
                mvc.perform(post(url + "/resubmit").with(csrf()).session(seller)).andExpect(status().isConflict());
                String revised = "Reloj revisado con correa nueva y funcionamiento comprobado.";
                mvc.perform(patch(url).with(csrf()).session(seller).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("description", revised, "contentVersion", 1))))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.contentVersion").value(2));
                mvc.perform(patch(url).with(csrf()).session(seller).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentVersion\":1,\"startingPrice\":60000}"))
                        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("AUCTION_CONFLICT"));
                assertThat(auctions.findById(id).orElseThrow().getDescription()).isEqualTo(revised);
                mvc.perform(patch(url).with(csrf()).session(seller).contentType(MediaType.APPLICATION_JSON)
                        .content(restore)).andExpect(status().isOk()).andExpect(jsonPath("$.contentVersion").value(3));
                mvc.perform(post(url + "/resubmit").with(csrf()).session(seller).param("contentVersion", "2"))
                        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("AUCTION_CONFLICT"));
                mvc.perform(post(url + "/resubmit").with(csrf()).session(seller))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.reviewRound").value(2))
                        .andExpect(jsonPath("$.status").value("PENDIENTE_REVISION"));
                assertThat(auctions.findById(id).orElseThrow().getDescription()).isEqualTo(original.getDescription());
        }

        @Test
        void fullLifecycleRecordsEventsAndRejectsInvalidResubmission() throws Exception {
                MockHttpSession seller = userSession();
                postAuction(seller, png(), "50000", firstCategoryId()).andExpect(status().isCreated());
                Long id = auctions.findAll().get(0).getId();
                var admin = createUser("admin.lifecycle@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession adminSession = login("admin.lifecycle@example.test", PASSWORD);
                createUser("other.lifecycle@example.test", PASSWORD, Role.USER);
                MockHttpSession other = login("other.lifecycle@example.test", PASSWORD);
                String url = "/api/v1/auctions/" + id;
                mvc.perform(get(url + "/image")).andExpect(status().isNotFound());
                mvc.perform(get(url + "/image").session(other)).andExpect(status().isNotFound());
                mvc.perform(get(url + "/image").session(seller)).andExpect(status().isOk());
                mvc.perform(get(url + "/image").session(adminSession)).andExpect(status().isOk());
                auctionService.reviewAuction(id, admin.getId(), ModerationDecision.RECHAZAR,
                        "Debe mejorar la descripcion.", 1, 1);
                mvc.perform(post(url + "/resubmit").with(csrf()).session(seller).param("contentVersion", "1"))
                        .andExpect(status().isConflict());
                assertThat(statusEvents.findByAuctionIdOrderByOccurredAtAscIdAsc(id))
                        .extracting(AuctionStatusEvent::getEventType)
                        .containsExactly(AuctionEventType.ENVIADA, AuctionEventType.RECHAZADA);
                mvc.perform(patch(url).with(csrf()).session(seller).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Reloj revisado con correa nueva y funcionamiento comprobado.\"}"))
                        .andExpect(status().isOk());
                mvc.perform(post(url + "/resubmit").with(csrf()).session(seller).param("contentVersion", "2"))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.reviewRound").value(2))
                        .andExpect(jsonPath("$.contentVersion").value(2));
                mvc.perform(post(url + "/resubmit").with(csrf()).session(seller).param("contentVersion", "2"))
                        .andExpect(status().isConflict());
                auctionService.reviewAuction(id, admin.getId(), ModerationDecision.APROBAR, null, 2, 2);
                mvc.perform(get(url + "/image")).andExpect(status().isOk());
                assertThat(statusEvents.findByAuctionIdOrderByOccurredAtAscIdAsc(id))
                        .extracting(AuctionStatusEvent::getEventType)
                        .containsExactly(AuctionEventType.ENVIADA, AuctionEventType.RECHAZADA,
                                AuctionEventType.REENVIADA, AuctionEventType.APROBADA);
        }

}
