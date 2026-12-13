
package com.subastaweb.api.dto;

import com.subastaweb.domain.Auction;
import java.time.Instant;

public record PendingAuctionResponse(
        Long id,
        String imageUrl,
        String title,
        String description,
        Long categoryId,
        String categoryName,
        String sellerName,
        long startingPrice,
        int durationHours,
        String status,
        int reviewRound,
        int contentVersion,
        Instant createdAt) {

    public static PendingAuctionResponse from(Auction auction) {
        return new PendingAuctionResponse(
                auction.getId(),
                "/api/v1/auctions/" + auction.getId() + "/image",
                auction.getTitle(),
                auction.getDescription(),
                auction.getCategory().getId(),
                auction.getCategory().getName(),
                auction.getSeller().getFullName(),
                auction.getStartingPrice(),
                auction.getDurationHours(),
                auction.getStatus().name(),
                auction.getReviewRound(),
                auction.getContentVersion(),
                auction.getCreatedAt());
    }
}
