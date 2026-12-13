package com.subastaweb.api.dto;

import com.subastaweb.domain.Auction;
import java.time.Instant;

/**
 * Detalle público de una subasta, sin datos personales.
 * T3-11: precio líder y próxima oferta mínima.
 * T3-13: fechas y hora oficial del servidor.
 */
public record PublicAuctionDetail(
        Long id,
        String imageUrl,
        String title,
        String description,
        CategoryResponse category,
        long startingPrice,
        long currentPrice,
        long minNextBid,
        int durationHours,
        String status,
        Instant startsAt,
        Instant endsAt,
        Instant createdAt,
        Instant serverTime) {

    public static PublicAuctionDetail from(Auction auction) {
        return from(auction, Instant.now());
    }

    public static PublicAuctionDetail from(Auction auction, Instant serverTime) {
        return from(
                auction,
                auction.getStartingPrice(),
                auction.getStartingPrice(),
                serverTime);
    }

    public static PublicAuctionDetail from(
            Auction auction,
            long currentPrice,
            long minNextBid,
            Instant serverTime) {

        return new PublicAuctionDetail(
                auction.getId(),
                "/api/v1/auctions/" + auction.getId() + "/image",
                auction.getTitle(),
                auction.getDescription(),
                CategoryResponse.from(auction.getCategory()),
                auction.getStartingPrice(),
                currentPrice,
                minNextBid,
                auction.getDurationHours(),
                auction.getStatus().name(),
                auction.getStartsAt(),
                auction.getEndsAt(),
                auction.getCreatedAt(),
                serverTime);
    }
}