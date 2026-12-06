package com.subastaweb.api.dto;

import com.subastaweb.domain.Auction;
import java.time.Instant;

/**
 * Detalle público de una subasta. No incluye ningún dato del vendedor (sin PII).
 * T3-13: incluye startsAt, endsAt y serverTime (hora oficial del servidor) para que la cuenta regresiva
 * de la interfaz no dependa del reloj del cliente.
 */
public record PublicAuctionDetail(
        Long id,
        String title,
        String description,
        CategoryResponse category,
        long startingPrice,
        int durationHours,
        String status,
        Instant startsAt,
        Instant endsAt,
        Instant createdAt,
        Instant serverTime) {

    /** Usa la hora actual del servidor como hora oficial. */
    public static PublicAuctionDetail from(Auction auction) {
        return from(auction, Instant.now());
    }

    public static PublicAuctionDetail from(Auction auction, Instant serverTime) {
        return new PublicAuctionDetail(
                auction.getId(),
                auction.getTitle(),
                auction.getDescription(),
                CategoryResponse.from(auction.getCategory()),
                auction.getStartingPrice(),
                auction.getDurationHours(),
                auction.getStatus().name(),
                auction.getStartsAt(),
                auction.getEndsAt(),
                auction.getCreatedAt(),
                serverTime);
    }
}
