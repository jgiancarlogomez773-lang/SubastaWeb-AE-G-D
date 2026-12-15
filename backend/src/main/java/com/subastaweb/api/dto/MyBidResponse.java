package com.subastaweb.api.dto;

import com.subastaweb.domain.AuctionStatus;
import java.time.Instant;

/** HU-15: oferta propia, sin datos personales de terceros. */
public record MyBidResponse(
        Long id,
        Long auctionId,
        String auctionTitle,
        String categoryName,
        AuctionStatus auctionStatus,
        long amount,
        long currentPrice,
        Instant placedAt,
        boolean isLeading) {
}
