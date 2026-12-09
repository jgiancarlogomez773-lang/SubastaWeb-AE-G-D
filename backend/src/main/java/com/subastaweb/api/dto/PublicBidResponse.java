package com.subastaweb.api.dto;

import java.time.Instant;

/**
 * T3-12: representación pública de una oferta.
 * No expone identificadores internos ni datos personales.
 */
public record PublicBidResponse(
        String alias,
        long amount,
        Instant placedAt) {
}