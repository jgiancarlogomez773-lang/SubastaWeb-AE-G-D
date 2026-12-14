package com.subastaweb.api.dto;

import com.subastaweb.domain.Auction;
import java.time.Instant;

public record AuctionResponse(
        Long id,
        String imageUrl,
        String title,
        String description,
        Long categoryId,
        long startingPrice,
        int durationHours,
        String status,
        Instant createdAt,
        String categoryName,
        int reviewRound,
        int contentVersion,
        Instant startsAt,
        Instant endsAt,
        String rejectionReason,
        boolean canResubmit) {

    public static AuctionResponse from(Auction auction) {
        return from(auction, null);
    }

    public static AuctionResponse from(Auction auction, String rejectionReason) {
        return new AuctionResponse(
                auction.getId(),
                "/api/v1/auctions/" + auction.getId() + "/image",
                auction.getTitle(),
                auction.getDescription(),
                auction.getCategory().getId(),
                auction.getStartingPrice(),
                auction.getDurationHours(),
                auction.getStatus().name(),
                auction.getCreatedAt(),
                auction.getCategory().getName(),
                auction.getReviewRound(),
                auction.getContentVersion(),
                auction.getStartsAt(),
                auction.getEndsAt(),
                rejectionReason,
                auction.getStatus() == com.subastaweb.domain.AuctionStatus.RECHAZADA
                        && auction.getContentVersion() > auction.getRejectedContentVersion());
    }
}
