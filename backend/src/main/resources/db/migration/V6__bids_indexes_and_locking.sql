-- SubastaWeb v4 - T3-16
-- Indices de ofertas y estrategia de bloqueo (serializacion por subasta).
-- Requiere V5. Explicacion completa en
-- base-de-datos/docs/estrategia_bloqueo_pujas.md
--
-- 1) Indices
--    ix_bids_rank    : precio lider, historial ordenado y eleccion de ganador
--                      (auction_id, amount DESC, placed_at, id).
--    ix_bids_by_user : "mis ofertas" (T4-11) sin recorrer toda la tabla.
--
-- 2) Bloqueo / serializacion
--    Toda oferta pasa por el trigger trg_bids_enforce_rules (BEFORE INSERT),
--    que hace SELECT ... FOR UPDATE sobre la fila de la subasta. Asi dos
--    pujas simultaneas sobre la MISMA subasta se ejecutan una detras de otra:
--    la segunda espera, vuelve a leer el maximo ya confirmado y se rechaza
--    si dejo de superar el minimo. Pujas de subastas distintas no se bloquean.
--    El backend (T3-10) debe hacer el mismo SELECT ... FOR UPDATE antes de
--    validar; el trigger es la ultima barrera para que nunca existan importes
--    contradictorios aunque el servicio olvide una validacion.
--
-- Codigos de error (SQLSTATE 23514 check_violation, mensaje con prefijo):
--    BID_AUCTION_NOT_FOUND  la subasta no existe
--    BID_AUCTION_NOT_ACTIVE la subasta no esta ACTIVA
--    BID_AUCTION_EXPIRED    la oferta llega en o despues de ends_at
--    BID_SELF               el vendedor no puede ofertar en su subasta (RN-09)
--    BID_TOO_LOW            importe menor al minimo (RN-08)
-- El backend los traduce a 409/422 segun RF-PUJ-02.

CREATE INDEX ix_bids_rank
    ON bids (auction_id, amount DESC, placed_at ASC, id ASC);

CREATE INDEX ix_bids_by_user
    ON bids (bidder_id, placed_at DESC);

CREATE FUNCTION enforce_bid_rules()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_status        VARCHAR(22);
    v_seller_id     BIGINT;
    v_start_price   NUMERIC(14,0);
    v_min_increment NUMERIC(14,0);
    v_ends_at       TIMESTAMPTZ;
    v_max_amount    NUMERIC(14,0);
    v_minimum       NUMERIC(14,0);
BEGIN
    -- Serializa las ofertas de la misma subasta (espera si otra transaccion
    -- tiene la fila bloqueada).
    SELECT status, seller_id, starting_price, min_increment, ends_at
      INTO v_status, v_seller_id, v_start_price, v_min_increment, v_ends_at
      FROM auctions
     WHERE id = NEW.auction_id
       FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'BID_AUCTION_NOT_FOUND: la subasta % no existe', NEW.auction_id
            USING ERRCODE = 'check_violation';
    END IF;

    -- Marca la subasta como modificada. En READ COMMITTED no cambia nada;
    -- en REPEATABLE READ o SERIALIZABLE hace que una puja concurrente sobre
    -- la misma subasta falle con 40001 (reintentar) en vez de leer un
    -- maximo desactualizado.
    UPDATE auctions SET updated_at = clock_timestamp() WHERE id = NEW.auction_id;

    -- La hora de la oferta siempre es la del servidor de base de datos.
    NEW.placed_at := clock_timestamp();

    IF v_status <> 'ACTIVA' THEN
        RAISE EXCEPTION 'BID_AUCTION_NOT_ACTIVE: la subasta % esta en estado %', NEW.auction_id, v_status
            USING ERRCODE = 'check_violation';
    END IF;

    IF v_ends_at IS NULL OR NEW.placed_at >= v_ends_at THEN
        RAISE EXCEPTION 'BID_AUCTION_EXPIRED: la subasta % ya vencio', NEW.auction_id
            USING ERRCODE = 'check_violation';
    END IF;

    IF NEW.bidder_id = v_seller_id THEN
        RAISE EXCEPTION 'BID_SELF: el vendedor no puede ofertar en su propia subasta'
            USING ERRCODE = 'check_violation';
    END IF;

    -- Se lee DESPUES del bloqueo: ve las ofertas ya confirmadas por otros.
    SELECT max(amount) INTO v_max_amount
      FROM bids
     WHERE auction_id = NEW.auction_id;

    IF v_max_amount IS NULL THEN
        v_minimum := v_start_price;                    -- primera oferta
    ELSE
        v_minimum := v_max_amount + v_min_increment;   -- siguientes
    END IF;

    IF NEW.amount < v_minimum THEN
        RAISE EXCEPTION 'BID_TOO_LOW: el minimo para la subasta % es %', NEW.auction_id, v_minimum
            USING ERRCODE = 'check_violation';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_bids_enforce_rules
    BEFORE INSERT
    ON bids
    FOR EACH ROW
    EXECUTE FUNCTION enforce_bid_rules();
