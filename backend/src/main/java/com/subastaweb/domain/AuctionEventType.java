package com.subastaweb.domain;

/**
 * Tipos de eventos de auditoría del ciclo de vida de una subasta.
 * Coinciden con los valores permitidos por la migración V4.
 */
public enum AuctionEventType {
    ENVIADA,
    RECHAZADA,
    REENVIADA,
    APROBADA,
    FINALIZADA
}