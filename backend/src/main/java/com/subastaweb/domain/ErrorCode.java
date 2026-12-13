package com.subastaweb.domain;

/** Codigos de error estables de la API (ver contratos/sprint-N.md, seccion 1). */
public enum ErrorCode {
    AUTH_REQUIRED(401),
    INVALID_CREDENTIALS(401),
    FORBIDDEN(403),
    SELF_BID_NOT_ALLOWED(403),
    AUCTION_CLOSED(409),
    BID_BELOW_MINIMUM(409),
    AUCTION_NOT_PUBLIC(404),
    EMAIL_ALREADY_REGISTERED(409),
    AUCTION_CONFLICT(409),
    MODERATION_CONFLICT(409),
    STALE_REVIEW(409),
    VALIDATION_ERROR(422),
    INVALID_IMAGE(422),
    INTERNAL_ERROR(500);

    private final int status;

    ErrorCode(int status) {
        this.status = status;
    }

    public int status() {
        return status;
    }
}
