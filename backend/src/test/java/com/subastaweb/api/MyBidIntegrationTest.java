package com.subastaweb.api;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Bid;
import com.subastaweb.domain.Role;
import java.time.Instant;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MyBidIntegrationTest extends IntegrationTestBase {

    private static final String URL = "/api/v1/bids/mine";
    private static final String PASSWORD = "ClaveSegura123";

    @Test
    void anonymousAndAdminCannotReadPersonalBids() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());

        createUser("admin-mine@example.test", PASSWORD, Role.ADMIN);

        mvc.perform(get(URL).session(login("admin-mine@example.test", PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void userWithoutBidsReceivesEmptyList() throws Exception {
        createUser("empty-mine@example.test", PASSWORD, Role.USER);

        mvc.perform(get(URL).session(login("empty-mine@example.test", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void returnsOnlyOwnBidsInDescendingOrderAndCorrectLeader() throws Exception {
        var seller = createUser("seller-mine@example.test", PASSWORD, Role.USER);
        var buyer = createUser("buyer-mine@example.test", PASSWORD, Role.USER);
        var other = createUser("other-mine@example.test", PASSWORD, Role.USER);
        var category = categories.findByActiveTrueOrderByNameAsc().get(0);

        Instant now = Instant.now();
        Auction auction = new Auction(seller, category, "Reloj personal",
                "Descripcion de prueba", 50000, 48,
                AuctionStatus.PENDIENTE_REVISION);
        auction.approve(now.minusSeconds(600));
        auction = auctions.save(auction);

        Bid first = bids.save(new Bid(auction.getId(), buyer.getId(),
                50000, now.minusSeconds(90)));
        Bid foreign = bids.save(new Bid(auction.getId(), other.getId(),
                51000, now.minusSeconds(60)));
        Bid last = bids.save(new Bid(auction.getId(), buyer.getId(),
                52000, now.minusSeconds(30)));

        mvc.perform(get(URL)
                        .param("userId", other.getId().toString())
                        .session(login("buyer-mine@example.test", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(last.getId()))
                .andExpect(jsonPath("$[0].auctionId").value(auction.getId()))
                .andExpect(jsonPath("$[0].auctionTitle").value("Reloj personal"))
                .andExpect(jsonPath("$[0].categoryName").value(category.getName()))
                .andExpect(jsonPath("$[0].auctionStatus").value("ACTIVA"))
                .andExpect(jsonPath("$[0].amount").value(52000))
                .andExpect(jsonPath("$[0].currentPrice").value(52000))
                .andExpect(jsonPath("$[0].isLeading").value(true))
                .andExpect(jsonPath("$[0].placedAt").exists())
                .andExpect(jsonPath("$[0].bidderId").doesNotExist())
                .andExpect(jsonPath("$[0].email").doesNotExist())
                .andExpect(jsonPath("$[1].id").value(first.getId()))
                .andExpect(jsonPath("$[1].isLeading").value(false));

        mvc.perform(get(URL)
                        .session(login("other-mine@example.test", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(foreign.getId()))
                .andExpect(jsonPath("$[0].isLeading").value(false));
    }

    @Test
    void finalizedAuctionUsesPersistedWinner() throws Exception {
        var seller = createUser("seller-final@example.test", PASSWORD, Role.USER);
        var buyer = createUser("buyer-final@example.test", PASSWORD, Role.USER);
        var other = createUser("other-final@example.test", PASSWORD, Role.USER);
        var category = categories.findByActiveTrueOrderByNameAsc().get(0);

        Instant now = Instant.now();
        Auction auction = new Auction(seller, category, "Subasta finalizada",
                "Descripcion de prueba", 50000, 48,
                AuctionStatus.PENDIENTE_REVISION);

        auction.approve(now.minusSeconds(180000));
        auction = auctions.save(auction);

        bids.save(new Bid(auction.getId(), other.getId(),
                50000, auction.getStartsAt().plusSeconds(10)));

        Bid winner = bids.save(new Bid(auction.getId(), buyer.getId(),
                51000, auction.getStartsAt().plusSeconds(20)));

        auction.close(now, winner.getId());
        auctions.save(auction);

        mvc.perform(get(URL)
                        .session(login("buyer-final@example.test", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].auctionStatus").value("FINALIZADA"))
                .andExpect(jsonPath("$[0].isLeading").value(true))
                .andExpect(jsonPath("$[0].currentPrice").value(51000));

        mvc.perform(get(URL)
                        .session(login("other-final@example.test", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].auctionStatus").value("FINALIZADA"))
                .andExpect(jsonPath("$[0].isLeading").value(false));
    }

    @Test
    void staleSessionCannotReadPersonalBids() throws Exception {
        var principal = new com.subastaweb.security.SessionUser(
                Long.MAX_VALUE, "Usuario inexistente",
                "stale@example.test", Role.USER);

        var auth = org.springframework.security.authentication
                .UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.authorities());

        mvc.perform(get(URL).with(
                org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.authentication(auth)))
                .andExpect(status().isUnauthorized());
    }

}
