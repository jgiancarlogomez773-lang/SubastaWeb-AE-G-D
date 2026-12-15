package com.subastaweb.application;

import java.time.Instant;
import java.util.List;

/**
 * T4-13: historial de moderación de una subasta (solo ADMIN).
 * No incluye correos ni credenciales: del administrador solo se muestra id y nombre.
 */
public record AuctionHistoryView(
        Long auctionId,
        String title,
        String status,
        List<Decision> decisions,
        List<Event> events) {

    public record Reviewer(Long id, String fullName) {
    }

    /** Decisión de moderación (una por ronda), de la más antigua a la más reciente. */
    public record Decision(
            int reviewRound,
            int reviewedVersion,
            String decision,
            String reason,
            Instant reviewedAt,
            Reviewer admin) {
    }

    /** Evento de estado (ENVIADA, RECHAZADA, REENVIADA, APROBADA, FINALIZADA) en orden cronológico. */
    public record Event(
            String eventType,
            String fromStatus,
            String toStatus,
            Instant occurredAt,
            Long actorId,
            String notes) {
    }
}
