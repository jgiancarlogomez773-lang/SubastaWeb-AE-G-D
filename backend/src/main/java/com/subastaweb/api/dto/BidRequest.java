package com.subastaweb.api.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * T3-09: cuerpo de POST /auctions/{id}/bids. BigDecimal para rechazar decimales en lugar de
 * truncarlos; el límite de 14 dígitos es el de la columna NUMERIC(14,0).
 */
public record BidRequest(
        @NotNull(message = "El monto es obligatorio.")
        @Positive(message = "El monto debe ser mayor que cero.")
        @Digits(integer = 14, fraction = 0, message = "El monto debe ser un número entero en COP.")
        BigDecimal amount) {
}
