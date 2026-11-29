
package com.subastaweb.api;

import com.subastaweb.api.dto.PendingAuctionResponse;
import com.subastaweb.api.dto.ModerationRequest;
import com.subastaweb.application.AuctionService;
import com.subastaweb.domain.Auction;
import com.subastaweb.security.SessionUser;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints de administración. El acceso ADMIN se controla en SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AuctionService auctionService;

    public AdminController(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    @GetMapping("/ping")
    public Map<String, String> ping() {
        return Map.of("status", "ok");
    }

    @GetMapping("/auctions/pending")
    public ResponseEntity<List<PendingAuctionResponse>> getPendingAuctions(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Long categoryId) {

        List<PendingAuctionResponse> response = auctionService
                .getPendingAuctions(title, categoryId)
                .stream()
                .map(PendingAuctionResponse::from)
                .toList();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/auctions/{id}/review")
    public ResponseEntity<PendingAuctionResponse> reviewAuction(
        @PathVariable Long id,
        @RequestBody ModerationRequest request,
        @AuthenticationPrincipal SessionUser user) {

    Auction reviewed = auctionService.reviewAuction(
            id,
            user.id(),
            request.decision(),
            request.reason(),
            request.reviewRound(),
            request.contentVersion()
    );

    return ResponseEntity.ok(PendingAuctionResponse.from(reviewed));
    }
}
