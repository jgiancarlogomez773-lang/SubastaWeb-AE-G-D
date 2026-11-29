
package com.subastaweb.api.dto;

import com.subastaweb.domain.Auction;
import java.time.Instant;

public record PendingAuctionResponse(
        Long id,
        String title,
        String description,
        Long categoryId,
        long startingPrice,
        int durationHours,
        String status,
        int reviewRound,
        int contentVersion,
        Instant createdAt) {

    public static PendingAuctionResponse from(Auction auction) {
        return new PendingAuctionResponse(
                auction.getId(),
                auction.getTitle(),
                auction.getDescription(),
                auction.getCategory().getId(),
                auction.getStartingPrice(),
                auction.getDurationHours(),
                auction.getStatus().name(),
                auction.getReviewRound(),
                auction.getContentVersion(),
                auction.getCreatedAt());
    }
}
