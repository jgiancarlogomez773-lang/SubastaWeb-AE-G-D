package com.subastaweb.api.dto;

import com.subastaweb.domain.Bid;
import java.time.Instant;

/** Respuesta 201 de una oferta aceptada. No incluye datos del postor. */
public record BidResponse(
        Long id,
        Long auctionId,
        long amount,
        Instant placedAt) {

    public static BidResponse from(Bid bid) {
        return new BidResponse(bid.getId(), bid.getAuctionId(), bid.getAmount(), bid.getPlacedAt());
    }
}
