package com.subastaweb.api.dto;

/**
 * T4-09: resultado público de una subasta finalizada. Los nombres de campo son los que ya usa la
 * pantalla de resultado (ResultadoSubasta.vue). ganador es null si no hubo ofertas. RN-16: solo el
 * alias del historial público, sin datos personales.
 */
public record AuctionResultResponse(
        Long id,
        String titulo,
        String estado,
        long totalPujas,
        Winner ganador) {

    public record Winner(String alias, long importe) {
    }
}
