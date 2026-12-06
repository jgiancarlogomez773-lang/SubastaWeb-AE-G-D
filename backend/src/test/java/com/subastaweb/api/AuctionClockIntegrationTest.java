package com.subastaweb.api;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Category;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import java.time.Instant;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** T3-13: el detalle público trae fecha final y hora oficial del servidor. */
class AuctionClockIntegrationTest extends IntegrationTestBase {

    @Test
    void publicDetailIncludesStartsEndsAndServerTime() throws Exception {
        User seller = createUser("vendedor@example.test", "ClaveSegura123", Role.USER);
        Category category = categories.findAll().get(0);
        Auction auction = new Auction(seller, category, "Reloj antiguo de bolsillo",
                "Reloj en buen estado, funciona perfectamente.", 50000L, 24,
                AuctionStatus.PENDIENTE_REVISION);
        auction.approve(Instant.now());
        Auction saved = auctions.save(auction);

        mvc.perform(get("/api/v1/auctions/" + saved.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVA"))
                .andExpect(jsonPath("$.startsAt").exists())
                .andExpect(jsonPath("$.endsAt").exists())
                .andExpect(jsonPath("$.serverTime").exists());
    }
}
