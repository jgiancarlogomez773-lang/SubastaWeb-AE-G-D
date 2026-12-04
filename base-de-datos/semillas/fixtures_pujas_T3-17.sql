-- =====================================================================
-- T3-17 - Fixtures para la prueba de concurrencia de pujas
-- Responsable: Tolo-33 (D08 / D09)
--
-- Crea (solo datos de prueba, sin secretos):
--   - 1 vendedor y 2 compradores USER (@example.test)
--   - 1 subasta ACTIVA con 3 ofertas iniciales validas
--   - Esquema pruebas_t317 con:
--       * intentos: registro auditable de cada intento (aceptado/rechazado)
--       * intentar_puja(comprador): lo que hace un cliente real: lee el
--         precio lider SIN bloqueo, "piensa" unos milisegundos y envia
--         lider + 1000. Si otro cliente gano la carrera, la base de datos
--         rechaza la puja y queda registrado el motivo.
--
-- Ejecutar SOLO en una base de pruebas (por ejemplo subastaweb_prueba)
-- con V1 a V6 aplicadas. Despues: pgbench (ver ejecutar_concurrencia_T3-17.ps1)
-- y verificacion_T3-17.sql. Para borrar todo: limpieza_T3-17.sql
-- =====================================================================

\set ON_ERROR_STOP on
BEGIN;

CREATE SCHEMA pruebas_t317;

CREATE TABLE pruebas_t317.intentos (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    auction_id BIGINT NOT NULL,
    bidder_id BIGINT NOT NULL,
    lider_visto NUMERIC(14,0),          -- precio que el cliente vio antes de pujar
    monto NUMERIC(14,0) NOT NULL,       -- monto que intento
    resultado VARCHAR(10) NOT NULL CHECK (resultado IN ('ACEPTADA', 'RECHAZADA')),
    codigo TEXT,                        -- SQLSTATE + mensaje si fue rechazada
    bid_id BIGINT,                      -- id de la oferta si fue aceptada
    aislamiento TEXT NOT NULL DEFAULT current_setting('transaction_isolation'),
    registrado_en TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

INSERT INTO users (full_name, email, password_hash, role) VALUES
    ('Vendedor T3-17',    'vendedor.t317@example.test',   'hash-prueba', 'USER'),
    ('Comprador 1 T3-17', 'comprador1.t317@example.test', 'hash-prueba', 'USER'),
    ('Comprador 2 T3-17', 'comprador2.t317@example.test', 'hash-prueba', 'USER');

INSERT INTO auctions (seller_id, category_id, title, description, starting_price, min_increment,
                      duration_hours, status, approved_at, starts_at, ends_at)
SELECT (SELECT id FROM users WHERE email = 'vendedor.t317@example.test'),
       (SELECT id FROM categories ORDER BY id LIMIT 1),
       'Concurrencia T3-17', 'Subasta de prueba para pujas simultaneas (T3-17)',
       100000, 1000, 24, 'ACTIVA',
       clock_timestamp(), clock_timestamp(), clock_timestamp() + interval '24 hours';

-- Varias ofertas iniciales validas (pasan por el trigger de reglas)
INSERT INTO bids (auction_id, bidder_id, amount)
SELECT (SELECT id FROM auctions WHERE title = 'Concurrencia T3-17'),
       (SELECT id FROM users WHERE email = 'comprador1.t317@example.test'), 100000;
INSERT INTO bids (auction_id, bidder_id, amount)
SELECT (SELECT id FROM auctions WHERE title = 'Concurrencia T3-17'),
       (SELECT id FROM users WHERE email = 'comprador2.t317@example.test'), 101000;
INSERT INTO bids (auction_id, bidder_id, amount)
SELECT (SELECT id FROM auctions WHERE title = 'Concurrencia T3-17'),
       (SELECT id FROM users WHERE email = 'comprador1.t317@example.test'), 105000;

CREATE FUNCTION pruebas_t317.intentar_puja(p_comprador INT)
RETURNS TEXT
LANGUAGE plpgsql
AS $$
DECLARE
    v_auction BIGINT;
    v_bidder  BIGINT;
    v_lider   NUMERIC(14,0);
    v_monto   NUMERIC(14,0);
    v_bid     BIGINT;
BEGIN
    SELECT id INTO v_auction FROM auctions WHERE title = 'Concurrencia T3-17';
    SELECT id INTO v_bidder FROM users WHERE email = 'comprador' || p_comprador || '.t317@example.test';

    -- 1) El cliente ve el precio lider (lectura normal, sin bloqueo)
    SELECT max(amount) INTO v_lider FROM bids WHERE auction_id = v_auction;
    v_monto := v_lider + 1000;

    -- 2) Tiempo de "reaccion" del usuario: abre la ventana de la carrera
    PERFORM pg_sleep(random() * 0.02);

    -- 3) Envia la puja. La base de datos decide bajo bloqueo.
    BEGIN
        INSERT INTO bids (auction_id, bidder_id, amount)
        VALUES (v_auction, v_bidder, v_monto)
        RETURNING id INTO v_bid;

        INSERT INTO pruebas_t317.intentos (auction_id, bidder_id, lider_visto, monto, resultado, bid_id)
        VALUES (v_auction, v_bidder, v_lider, v_monto, 'ACEPTADA', v_bid);
        RETURN 'ACEPTADA ' || v_monto;
    EXCEPTION WHEN OTHERS THEN
        INSERT INTO pruebas_t317.intentos (auction_id, bidder_id, lider_visto, monto, resultado, codigo)
        VALUES (v_auction, v_bidder, v_lider, v_monto, 'RECHAZADA', SQLSTATE || ' ' || SQLERRM);
        RETURN 'RECHAZADA ' || v_monto;
    END;
END;
$$;

COMMIT;

\echo 'Fixtures T3-17 creados:'
SELECT a.id AS subasta, a.title, a.status, a.starting_price,
       (SELECT count(*) FROM bids b WHERE b.auction_id = a.id) AS ofertas_iniciales,
       (SELECT max(amount) FROM bids b WHERE b.auction_id = a.id) AS lider
  FROM auctions a WHERE a.title = 'Concurrencia T3-17';
