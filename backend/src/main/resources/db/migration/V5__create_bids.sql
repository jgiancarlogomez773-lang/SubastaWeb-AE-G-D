-- SubastaWeb v4 - T3-15
-- Migracion de ofertas (bids) y referencia de la oferta ganadora.
-- Basada en Docs/07_Base_de_Datos/V1__schema_postgresql.sql y en el
-- diccionario Docs/07_Base_de_Datos/Modelo_Mejorado_y_Diccionario_v4.md.
-- Requiere V1, V2, V3 y V4.
--
-- Reglas cubiertas aqui (integridad de datos):
--   - Una oferta pertenece a una subasta y a un usuario existentes (FK).
--   - Importe entero en COP, minimo 1000 (RN-07).
--   - auctions.winning_bid_id solo puede apuntar a una oferta de ESA misma
--     subasta (FK compuesta) y sigue siendo NULL si no hubo ofertas (RF-CIE-02).
--   - El CHECK ck_auctions_winner_closed (V2) ya exige que solo una subasta
--     FINALIZADA tenga ganador.
--   - Las ofertas aceptadas son inmutables: no se actualizan ni se borran.
--
-- Las reglas de negocio de la puja (subasta ACTIVA, antes de ends_at, no
-- pujar en la propia subasta, incremento minimo) y el bloqueo se agregan
-- en V6 (T3-16).

CREATE TABLE bids (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    auction_id BIGINT NOT NULL REFERENCES auctions(id) ON DELETE RESTRICT,
    bidder_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    amount NUMERIC(14,0) NOT NULL,
    placed_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),

    CONSTRAINT ck_bids_positive
        CHECK (amount >= 1000),

    -- Necesaria para la FK compuesta de auctions.winning_bid_id
    CONSTRAINT uq_bids_auction_id_id
        UNIQUE (auction_id, id)
);

-- La pareja (id, winning_bid_id) garantiza que la oferta ganadora pertenece
-- a esa subasta. Con winning_bid_id NULL la FK no se evalua (sin ofertas).
ALTER TABLE auctions
    ADD CONSTRAINT fk_auction_winning_bid_same_auction
    FOREIGN KEY (id, winning_bid_id)
    REFERENCES bids (auction_id, id)
    ON DELETE RESTRICT;

-- Ofertas aceptadas inmutables (registro auditable de pujas)
CREATE FUNCTION prevent_bid_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION
        'Las ofertas son inmutables: operacion % no permitida en %',
        TG_OP, TG_TABLE_NAME;
END;
$$;

CREATE TRIGGER trg_bids_immutable
    BEFORE UPDATE OR DELETE OR TRUNCATE
    ON bids
    FOR EACH STATEMENT
    EXECUTE FUNCTION prevent_bid_mutation();
