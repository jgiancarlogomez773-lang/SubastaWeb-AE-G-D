package com.subastaweb.api.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;

/**
 * T3-09: cuerpo de POST /auctions/{id}/bids.
 * Valida el tipo JSON sin coercion de cadenas ni truncamiento de decimales.
 */
public record BidRequest(JsonNode amount) {

    private static final long MAX_AMOUNT = 99_999_999_999_999L;

    public long validatedAmount() {
        if (amount == null || !amount.isIntegralNumber()
                || !amount.canConvertToLong()) {
            throw new DomainException(
                    ErrorCode.VALIDATION_ERROR,
                    "Se requiere un importe entero en COP.");
        }

        long value = amount.longValue();

        if (value <= 0 || value > MAX_AMOUNT) {
            throw new DomainException(
                    ErrorCode.VALIDATION_ERROR,
                    "El monto debe ser positivo y tener como maximo 14 digitos.");
        }

        return value;
    }
}
