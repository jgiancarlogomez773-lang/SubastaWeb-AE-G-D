package com.subastaweb.api;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Category;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import com.subastaweb.domain.Bid;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** T2-13 (catálogo público) y T2-14 (detalle protegido por estado). */
class CatalogIntegrationTest extends IntegrationTestBase {

        private static final String PASSWORD = "ClaveSegura123";
        private static final String SELLER_EMAIL = "vendedor@example.test";

        private User seller() {
                return users.findByEmail(SELLER_EMAIL).orElseGet(() -> createUser(SELLER_EMAIL, PASSWORD, Role.USER));
        }

        private Auction saveAuction(String title, AuctionStatus status) {
                Category category = categories.findByActiveTrueOrderByNameAsc().get(0);
                Auction auction = new Auction(seller(), category, title,
                                "Descripción de prueba de la subasta " + title, 50000, 48, status);
                if (status.isPublicVisible()) {
                        Instant start = Instant.now().minus(1, ChronoUnit.HOURS);
                        ReflectionTestUtils.setField(auction, "startsAt", start);
                        ReflectionTestUtils.setField(auction, "endsAt", start.plus(48, ChronoUnit.HOURS));
                }
                return auctions.save(auction);
        }

        // ---------- T2-13: catálogo ----------

        @Test
        void catalogShowsOnlyActiveAndFinalizedAuctionsWithoutSession() throws Exception {
                saveAuction("Pendiente uno", AuctionStatus.PENDIENTE_REVISION);
                saveAuction("Rechazada uno", AuctionStatus.RECHAZADA);
                saveAuction("Activa uno", AuctionStatus.ACTIVA);
                saveAuction("Finalizada uno", AuctionStatus.FINALIZADA);

                mvc.perform(get("/api/v1/auctions"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.totalItems").value(2))
                                .andExpect(jsonPath("$.items.length()").value(2))
                                .andExpect(jsonPath("$.items[?(@.status == 'PENDIENTE_REVISION')]").isEmpty())
                                .andExpect(jsonPath("$.items[?(@.status == 'RECHAZADA')]").isEmpty())
                                .andExpect(jsonPath("$.items[0].category.name").isNotEmpty())
                                .andExpect(jsonPath("$.items[0].seller").doesNotExist())
                                .andExpect(content().string(Objects
                                                .requireNonNull(Matchers.not(Matchers.containsString(SELLER_EMAIL)))));
        }

        @Test
        void catalogIsPaginatedNewestFirst() throws Exception {
                saveAuction("Subasta 1", AuctionStatus.ACTIVA);
                saveAuction("Subasta 2", AuctionStatus.ACTIVA);
                saveAuction("Subasta 3", AuctionStatus.ACTIVA);

                mvc.perform(get("/api/v1/auctions").param("page", "0").param("size", "2"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.items.length()").value(2))
                                .andExpect(jsonPath("$.items[0].title").value("Subasta 3"))
                                .andExpect(jsonPath("$.items[1].title").value("Subasta 2"))
                                .andExpect(jsonPath("$.page").value(0))
                                .andExpect(jsonPath("$.size").value(2))
                                .andExpect(jsonPath("$.totalItems").value(3))
                                .andExpect(jsonPath("$.totalPages").value(2));

                mvc.perform(get("/api/v1/auctions").param("page", "1").param("size", "2"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.items.length()").value(1))
                                .andExpect(jsonPath("$.items[0].title").value("Subasta 1"));
        }

        @Test
        void emptyCatalogReturnsEmptyPage() throws Exception {
                saveAuction("Solo pendiente", AuctionStatus.PENDIENTE_REVISION);

                mvc.perform(get("/api/v1/auctions"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.items").isEmpty())
                                .andExpect(jsonPath("$.totalItems").value(0))
                                .andExpect(jsonPath("$.totalPages").value(0));
        }

        @Test
        void invalidPagingParametersReturn422() throws Exception {
                mvc.perform(get("/api/v1/auctions").param("size", "0"))
                                .andExpect(status().isUnprocessableEntity())
                                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                                .andExpect(jsonPath("$.details[0].field").value("size"));
                mvc.perform(get("/api/v1/auctions").param("size", "51"))
                                .andExpect(status().isUnprocessableEntity());
                mvc.perform(get("/api/v1/auctions").param("page", "-1"))
                                .andExpect(status().isUnprocessableEntity())
                                .andExpect(jsonPath("$.details[0].field").value("page"));
                mvc.perform(get("/api/v1/auctions").param("size", "abc"))
                                .andExpect(status().isUnprocessableEntity())
                                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                                .andExpect(jsonPath("$.details[0].field").value("size"));
        }

        // ---------- T4-12: filtros del catalogo ----------

        @Test
        void filtersBeforePaginationAndNeverExposesPrivateAuctions() throws Exception {
                Auction first = saveAuction("Reloj antiguo", AuctionStatus.ACTIVA);
                saveAuction("Reloj moderno", AuctionStatus.ACTIVA);
                saveAuction("Reloj privado", AuctionStatus.PENDIENTE_REVISION);
                saveAuction("Reloj rechazado", AuctionStatus.RECHAZADA);
                saveAuction("Reloj finalizado", AuctionStatus.FINALIZADA);
                saveAuction("Bicicleta", AuctionStatus.ACTIVA);

                mvc.perform(get("/api/v1/auctions")
                                .param("q", "RELOJ")
                                .param("status", "ACTIVA")
                                .param("size", "1"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.totalItems").value(2))
                                .andExpect(jsonPath("$.totalPages").value(2))
                                .andExpect(jsonPath("$.items[0].title").value("Reloj moderno"));

                mvc.perform(get("/api/v1/auctions")
                                .param("q", "reloj")
                                .param("status", "ACTIVA")
                                .param("size", "1")
                                .param("page", "1"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.items[0].id").value(first.getId()));

                mvc.perform(get("/api/v1/auctions")
                                .param("q", "reloj")
                                .param("status", "FINALIZADA"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.totalItems").value(1))
                                .andExpect(jsonPath("$.items[0].title").value("Reloj finalizado"));
        }

        @Test
        void categoryFilterCombinesWithTitleAndStatus() throws Exception {
                saveAuction("Reloj clasico", AuctionStatus.ACTIVA);

                Category first = categories.findByActiveTrueOrderByNameAsc().get(0);
                Category other = categories.save(
                        new Category("ZZZ T4-12", "zzz-t4-12", true));

                Auction item = new Auction(seller(), other,
                        "Reloj deportivo", "Descripcion de prueba",
                        50000, 48, AuctionStatus.PENDIENTE_REVISION);
                item.approve(Instant.now().minusSeconds(60));
                auctions.save(item);

                mvc.perform(get("/api/v1/auctions")
                                .param("q", "reloj")
                                .param("categoryId", first.getId().toString())
                                .param("status", "ACTIVA"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.totalItems").value(1))
                                .andExpect(jsonPath("$.items[0].title").value("Reloj clasico"));

                mvc.perform(get("/api/v1/auctions")
                                .param("categoryId", other.getId().toString()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.totalItems").value(1))
                                .andExpect(jsonPath("$.items[0].title").value("Reloj deportivo"));
        }

        @Test
        void invalidFiltersReturn422() throws Exception {
                for (String state : new String[] {
                        "RECHAZADA", "PENDIENTE_REVISION", "INVALIDO" }) {
                        mvc.perform(get("/api/v1/auctions").param("status", state))
                                        .andExpect(status().isUnprocessableEntity())
                                        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
                }

                mvc.perform(get("/api/v1/auctions").param("categoryId", "0"))
                                .andExpect(status().isUnprocessableEntity());

                mvc.perform(get("/api/v1/auctions").param("q", "x".repeat(121)))
                                .andExpect(status().isUnprocessableEntity());
        }

        @Test
        void titleSearchTreatsWildcardsLiterally() throws Exception {
                saveAuction("Descuento 50% especial", AuctionStatus.ACTIVA);
                saveAuction("Descuento 500 especial", AuctionStatus.ACTIVA);
                saveAuction("Modelo_A", AuctionStatus.ACTIVA);
                saveAuction("ModeloXA", AuctionStatus.ACTIVA);

                mvc.perform(get("/api/v1/auctions").param("q", "50%"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.totalItems").value(1))
                                .andExpect(jsonPath("$.items[0].title").value("Descuento 50% especial"));

                mvc.perform(get("/api/v1/auctions").param("q", "Modelo_"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.totalItems").value(1))
                                .andExpect(jsonPath("$.items[0].title").value("Modelo_A"));
        }

        // ---------- T2-14: detalle ----------

        @Test
        void publicAuctionDetailIsVisibleToAnyoneWithoutSellerData() throws Exception {
                Auction auction = saveAuction("Activa detalle", AuctionStatus.ACTIVA);

                mvc.perform(get("/api/v1/auctions/" + auction.getId()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.id").value(auction.getId()))
                                .andExpect(jsonPath("$.title").value("Activa detalle"))
                                .andExpect(jsonPath("$.description").isNotEmpty())
                                .andExpect(jsonPath("$.status").value("ACTIVA"))
                                .andExpect(jsonPath("$.startingPrice").value(50000))
                                .andExpect(jsonPath("$.seller").doesNotExist())
                                .andExpect(jsonPath("$.sellerId").doesNotExist())
                                .andExpect(content().string(Objects
                                                .requireNonNull(Matchers.not(Matchers.containsString(SELLER_EMAIL)))));
        }

        @Test
        void privateAuctionDetailReturns404ToAnonymousAndToOtherUsers() throws Exception {
                Auction pending = saveAuction("Pendiente detalle", AuctionStatus.PENDIENTE_REVISION);
                Auction rejected = saveAuction("Rechazada detalle", AuctionStatus.RECHAZADA);
                createUser("otro@example.test", PASSWORD, Role.USER);
                MockHttpSession other = login("otro@example.test", PASSWORD);

                for (Auction auction : new Auction[] { pending, rejected }) {
                        mvc.perform(get("/api/v1/auctions/" + auction.getId()))
                                        .andExpect(status().isNotFound())
                                        .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"))
                                        .andExpect(content().string(Objects.requireNonNull(
                                                        Matchers.not(Matchers.containsString(auction.getTitle())))));
                        mvc.perform(get("/api/v1/auctions/" + auction.getId()).session(Objects.requireNonNull(other)))
                                        .andExpect(status().isNotFound())
                                        .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"));
                }
        }

        @Test
        void privateAuctionDetailIsVisibleOnlyToItsOwner() throws Exception {
                Auction pending = saveAuction("Pendiente propia", AuctionStatus.PENDIENTE_REVISION);
                MockHttpSession sellerSession = login(SELLER_EMAIL, PASSWORD);
                createUser("admin@example.test", PASSWORD, Role.ADMIN);
                MockHttpSession adminSession = login("admin@example.test", PASSWORD);

                mvc.perform(get("/api/v1/auctions/" + pending.getId()).session(Objects.requireNonNull(sellerSession)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("PENDIENTE_REVISION"));
                // El ADMIN revisa por /admin/auctions/pending; este detalle es "Público o
                // dueño".
                mvc.perform(get("/api/v1/auctions/" + pending.getId()).session(Objects.requireNonNull(adminSession)))
                                .andExpect(status().isNotFound())
                                .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"));
        }

        @Test
        void unknownOrMalformedIdReturns404() throws Exception {
                mvc.perform(get("/api/v1/auctions/999999"))
                                .andExpect(status().isNotFound())
                                .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"));

                // Un id que no es número no entra a la ruta pública: sin sesión exige iniciar
                // sesión.
                mvc.perform(get("/api/v1/auctions/abc"))
                                .andExpect(status().isUnauthorized());
        }
        // ---------- T3-11: precio líder ----------

        @Test
        void currentPriceWithoutBidsEqualsStartingPrice() throws Exception {
                Auction auction = saveAuction("Subasta sin ofertas", AuctionStatus.ACTIVA);

                mvc.perform(get("/api/v1/auctions/" + auction.getId()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.startingPrice").value(50000))
                                .andExpect(jsonPath("$.currentPrice").value(50000))
                                .andExpect(jsonPath("$.minNextBid").value(50000));
        }

        @Test
        void currentPriceWithOneBid() throws Exception {
                Auction auction = saveAuction("Subasta con oferta", AuctionStatus.ACTIVA);
                User bidder = createUser("postor@example.test", PASSWORD, Role.USER);

                bids.save(new Bid(auction.getId(), bidder.getId(), 55000, Instant.now()));

                mvc.perform(get("/api/v1/auctions/" + auction.getId()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.startingPrice").value(50000))
                                .andExpect(jsonPath("$.currentPrice").value(55000))
                                .andExpect(jsonPath("$.minNextBid").value(56000));
        }

        @Test
        void currentPriceUsesHighestBidWithoutPrivateData() throws Exception {
                Auction auction = saveAuction("Subasta varias ofertas", AuctionStatus.ACTIVA);
                User first = createUser("postor1@example.test", PASSWORD, Role.USER);
                User second = createUser("postor2@example.test", PASSWORD, Role.USER);

                Instant now = Instant.now();

                bids.save(new Bid(auction.getId(), first.getId(), 55000, now.minusSeconds(30)));
                bids.save(new Bid(auction.getId(), second.getId(), 60000, now.minusSeconds(20)));
                bids.save(new Bid(auction.getId(), first.getId(), 65000, now.minusSeconds(10)));

                mvc.perform(get("/api/v1/auctions/" + auction.getId()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.currentPrice").value(65000))
                                .andExpect(jsonPath("$.minNextBid").value(66000))
                                .andExpect(jsonPath("$.bidderId").doesNotExist())
                                .andExpect(jsonPath("$.bidder").doesNotExist())
                                .andExpect(jsonPath("$.email").doesNotExist())
                                .andExpect(content().string(Matchers.not(
                                                Matchers.containsString("postor1@example.test"))))
                                .andExpect(content().string(Matchers.not(
                                                Matchers.containsString("postor2@example.test"))));
        }

        @Test
        void currentPriceIgnoresBidsFromOtherAuctions() throws Exception {
                Auction first = saveAuction("Primera subasta", AuctionStatus.ACTIVA);
                Auction second = saveAuction("Segunda subasta", AuctionStatus.ACTIVA);
                User bidder = createUser("postor@example.test", PASSWORD, Role.USER);

                bids.save(new Bid(first.getId(), bidder.getId(), 55000, Instant.now()));
                bids.save(new Bid(second.getId(), bidder.getId(), 90000, Instant.now()));

                mvc.perform(get("/api/v1/auctions/" + first.getId()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.currentPrice").value(55000))
                                .andExpect(jsonPath("$.minNextBid").value(56000));
        }

        @Test
        void currentPriceIgnoresLateBids() throws Exception {
                Auction auction = saveAuction("Subasta oferta tardía", AuctionStatus.ACTIVA);
                User bidder = createUser("postor@example.test", PASSWORD, Role.USER);

                bids.save(new Bid(auction.getId(), bidder.getId(), 55000, Instant.now()));
                bids.save(new Bid(auction.getId(), bidder.getId(), 90000,
                                auction.getEndsAt().plusSeconds(1)));

                mvc.perform(get("/api/v1/auctions/" + auction.getId()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.currentPrice").value(55000))
                                .andExpect(jsonPath("$.minNextBid").value(56000));
        }
        // ---------- T3-12: historial público ----------

        @Test
        void bidHistoryWithoutBidsReturnsEmptyPage() throws Exception {
                Auction auction = saveAuction("Subasta sin historial", AuctionStatus.ACTIVA);

                mvc.perform(get("/api/v1/auctions/" + auction.getId() + "/bids"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.items").isEmpty())
                                .andExpect(jsonPath("$.page").value(0))
                                .andExpect(jsonPath("$.size").value(12))
                                .andExpect(jsonPath("$.totalItems").value(0))
                                .andExpect(jsonPath("$.totalPages").value(0));
        }

        @Test
        void bidHistoryIsPaginatedAndPreservesAnonymousAliases() throws Exception {
                Auction auction = saveAuction("Subasta con historial", AuctionStatus.ACTIVA);
                User first = createUser("postor1@example.test", PASSWORD, Role.USER);
                User second = createUser("postor2@example.test", PASSWORD, Role.USER);

                Instant now = Instant.now();

                bids.save(new Bid(auction.getId(), first.getId(), 55000, now.minusSeconds(30)));
                bids.save(new Bid(auction.getId(), second.getId(), 60000, now.minusSeconds(20)));
                bids.save(new Bid(auction.getId(), first.getId(), 65000, now.minusSeconds(10)));

                String url = "/api/v1/auctions/" + auction.getId() + "/bids";

                mvc.perform(get(url).param("page", "0").param("size", "2"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.items.length()").value(2))
                                .andExpect(jsonPath("$.totalItems").value(3))
                                .andExpect(jsonPath("$.totalPages").value(2))
                                .andExpect(jsonPath("$.page").value(0))
                                .andExpect(jsonPath("$.size").value(2))
                                .andExpect(jsonPath("$.items[0].amount").value(65000))
                                .andExpect(jsonPath("$.items[0].alias").value("Postor 1"))
                                .andExpect(jsonPath("$.items[1].amount").value(60000))
                                .andExpect(jsonPath("$.items[1].alias").value("Postor 2"))
                                .andExpect(jsonPath("$.items[0].placedAt").isNotEmpty())
                                .andExpect(jsonPath("$.items[0].bidderId").doesNotExist())
                                .andExpect(jsonPath("$.items[0].bidder").doesNotExist())
                                .andExpect(jsonPath("$.items[0].email").doesNotExist())
                                .andExpect(jsonPath("$.items[0].name").doesNotExist())
                                .andExpect(content().string(Matchers.not(
                                                Matchers.containsString("postor1@example.test"))))
                                .andExpect(content().string(Matchers.not(
                                                Matchers.containsString("postor2@example.test"))));

                mvc.perform(get(url).param("page", "1").param("size", "2"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.page").value(1))
                                .andExpect(jsonPath("$.items.length()").value(1))
                                .andExpect(jsonPath("$.items[0].amount").value(55000))
                                .andExpect(jsonPath("$.items[0].alias").value("Postor 1"));
        }

        @Test
        void bidHistoryExcludesOtherAuctionsAndLateBids() throws Exception {
                Auction first = saveAuction("Primera subasta historial", AuctionStatus.ACTIVA);
                Auction second = saveAuction("Segunda subasta historial", AuctionStatus.ACTIVA);
                User bidder = createUser("postor@example.test", PASSWORD, Role.USER);

                bids.save(new Bid(first.getId(), bidder.getId(), 55000, Instant.now()));
                bids.save(new Bid(second.getId(), bidder.getId(), 90000, Instant.now()));
                bids.save(new Bid(first.getId(), bidder.getId(), 95000,
                                first.getEndsAt().plusSeconds(1)));

                mvc.perform(get("/api/v1/auctions/" + first.getId() + "/bids"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.totalItems").value(1))
                                .andExpect(jsonPath("$.items[0].amount").value(55000));
        }

        @Test
        void privateAndUnknownBidHistoryReturns404() throws Exception {
                Auction pending = saveAuction("Pendiente historial", AuctionStatus.PENDIENTE_REVISION);
                Auction rejected = saveAuction("Rechazada historial", AuctionStatus.RECHAZADA);

                mvc.perform(get("/api/v1/auctions/" + pending.getId() + "/bids"))
                                .andExpect(status().isNotFound())
                                .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"));

                mvc.perform(get("/api/v1/auctions/" + rejected.getId() + "/bids"))
                                .andExpect(status().isNotFound())
                                .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"));

                mvc.perform(get("/api/v1/auctions/999999/bids"))
                                .andExpect(status().isNotFound())
                                .andExpect(jsonPath("$.code").value("AUCTION_NOT_PUBLIC"));
        }

        @Test
        void invalidBidHistoryPaginationReturns422() throws Exception {
                Auction auction = saveAuction("Subasta paginacion", AuctionStatus.ACTIVA);
                String url = "/api/v1/auctions/" + auction.getId() + "/bids";

                mvc.perform(get(url).param("page", "-1"))
                                .andExpect(status().isUnprocessableEntity());

                mvc.perform(get(url).param("size", "0"))
                                .andExpect(status().isUnprocessableEntity());

                mvc.perform(get(url).param("size", "51"))
                                .andExpect(status().isUnprocessableEntity());

                mvc.perform(get(url).param("page", "100001"))
                                .andExpect(status().isUnprocessableEntity());
        }

        @Test
        void finalizedAuctionBidHistoryRemainsPublic() throws Exception {
                Auction auction = saveAuction("Finalizada historial", AuctionStatus.FINALIZADA);
                User bidder = createUser("postor@example.test", PASSWORD, Role.USER);

                bids.save(new Bid(auction.getId(), bidder.getId(), 55000, Instant.now()));

                mvc.perform(get("/api/v1/auctions/" + auction.getId() + "/bids"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.totalItems").value(1))
                                .andExpect(jsonPath("$.items[0].amount").value(55000))
                                .andExpect(jsonPath("$.items[0].alias").value("Postor 1"));
        }
}
