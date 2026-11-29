-- SubastaWeb v4 - T2-15
-- Migracion de auditoria de moderacion.
-- Basada en Docs/07_Base_de_Datos/V1__schema_postgresql.sql.
-- Requiere V1 y V2.

CREATE TABLE moderation_reviews (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    auction_id BIGINT NOT NULL REFERENCES auctions(id) ON DELETE RESTRICT,
    admin_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    review_round INTEGER NOT NULL,
    reviewed_version INTEGER NOT NULL,
    decision VARCHAR(10) NOT NULL,
    reason TEXT,
    reviewed_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),

    CONSTRAINT uq_reviews_one_decision_per_round
        UNIQUE (auction_id, review_round),

    CONSTRAINT ck_reviews_round
        CHECK (review_round >= 1 AND reviewed_version >= 1),

    CONSTRAINT ck_reviews_decision
        CHECK (decision IN ('APROBAR', 'RECHAZAR')),

    CONSTRAINT ck_reviews_reason CHECK (
        (decision = 'APROBAR' AND reason IS NULL)
        OR
        (decision = 'RECHAZAR'
            AND reason IS NOT NULL
            AND char_length(btrim(reason)) BETWEEN 10 AND 500)
    )
);

CREATE TABLE auction_status_events (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    auction_id BIGINT NOT NULL REFERENCES auctions(id) ON DELETE RESTRICT,
    actor_user_id BIGINT REFERENCES users(id) ON DELETE RESTRICT,
    event_type VARCHAR(20) NOT NULL,
    from_status VARCHAR(22),
    to_status VARCHAR(22) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    notes VARCHAR(500),

    CONSTRAINT ck_events_type CHECK (
        event_type IN (
            'ENVIADA',
            'RECHAZADA',
            'REENVIADA',
            'APROBADA',
            'FINALIZADA'
        )
    ),

    CONSTRAINT ck_events_to CHECK (
        to_status IN (
            'PENDIENTE_REVISION',
            'RECHAZADA',
            'ACTIVA',
            'FINALIZADA'
        )
    ),

    CONSTRAINT ck_events_from CHECK (
        from_status IS NULL OR from_status IN (
            'PENDIENTE_REVISION',
            'RECHAZADA',
            'ACTIVA',
            'FINALIZADA'
        )
    )
);

CREATE INDEX ix_reviews_auction
    ON moderation_reviews (auction_id, reviewed_at DESC);

CREATE INDEX ix_events_auction
    ON auction_status_events (auction_id, occurred_at DESC);
    -- T2-15: proteccion append-only de la auditoria.

CREATE FUNCTION prevent_audit_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION
        'La auditoria es append-only: operacion % no permitida en %',
        TG_OP, TG_TABLE_NAME;
END;
$$;

CREATE TRIGGER trg_moderation_reviews_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE
    ON moderation_reviews
    FOR EACH STATEMENT
    EXECUTE FUNCTION prevent_audit_mutation();

CREATE TRIGGER trg_auction_status_events_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE
    ON auction_status_events
    FOR EACH STATEMENT
    EXECUTE FUNCTION prevent_audit_mutation();