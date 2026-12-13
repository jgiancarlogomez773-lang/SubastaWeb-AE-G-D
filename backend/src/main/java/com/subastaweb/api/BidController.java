package com.subastaweb.api;

import com.subastaweb.api.dto.BidRequest;
import com.subastaweb.api.dto.BidResponse;
import com.subastaweb.application.BidService;
import com.subastaweb.security.SessionUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auctions")
public class BidController {

    private final BidService bidService;

    public BidController(BidService bidService) {
        this.bidService = bidService;
    }

    /** HU-10: crear una puja (solo USER; las reglas están en BidService). */
    @PostMapping("/{id}/bids")
    public ResponseEntity<BidResponse> place(@PathVariable Long id,
            @Valid @RequestBody BidRequest request,
            @AuthenticationPrincipal SessionUser user) {
        var bid = bidService.place(id, user.id(), request.amount().longValueExact());
        return ResponseEntity.status(HttpStatus.CREATED).body(BidResponse.from(bid));
    }
}
