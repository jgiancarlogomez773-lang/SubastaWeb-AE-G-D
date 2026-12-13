package com.subastaweb.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.subastaweb.application.BidService;
import com.subastaweb.domain.Bid;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;
import com.subastaweb.security.SessionUser;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BidController {
    private final BidService service;

    public BidController(BidService service) {
        this.service = service;
    }

    public record BidRequest(JsonNode amount) {}
    public record AcceptedBid(long amount, Instant placedAt) {}

    @PostMapping("/api/v1/auctions/{id}/bids")
    @ResponseStatus(HttpStatus.CREATED)
    public AcceptedBid place(@PathVariable Long id, @AuthenticationPrincipal SessionUser user,
            @RequestBody BidRequest request) {
        // Evitar la coerción de cadenas y el truncamiento de decimales de Jackson.
        JsonNode amount = request.amount();
        if (amount == null || !amount.isIntegralNumber() || !amount.canConvertToLong()) {
            throw new DomainException(ErrorCode.VALIDATION_ERROR, "Se requiere un importe entero en COP.");
        }
        Bid bid = service.place(id, user.id(), amount.longValue());
        return new AcceptedBid(bid.getAmount(), bid.getPlacedAt());
    }
}
