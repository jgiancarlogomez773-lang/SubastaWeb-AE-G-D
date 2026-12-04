-- =====================================================================
-- T3-18 - Pruebas integradas de pujas y cierre (HU-10 a HU-13)
-- Responsable: Tolo-33 (D08 / D09)
--
-- Matriz de escenarios a nivel de base de datos:
--   pujas validas e invalidas, auto-puja, vencimiento (puja tardia),
--   cierre con ofertas (ganador = mayor oferta), cierre sin ofertas
--   (ganador NULL), doble cierre idempotente, subasta no vencida que no se
--   cierra antes de tiempo, y consultas de control oficiales.
-- La concurrencia de pujas se prueba con pgbench en T3-17 y el doble
-- cierre simultaneo con cierre_concurrente_T3-18.sql.
--
-- pg_temp.cerrar_vencidas() reproduce el procedimiento de cierre del
-- modelo (Docs/07_Base_de_Datos/Modelo_Mejorado_y_Diccionario_v4.md,
-- seccion 4) como referencia para el job de T3-14 (backend).
--
-- Requisito: V1 a V6 aplicadas. Tarda ~3 segundos (espera el vencimiento).
-- Todo termina con ROLLBACK: no deja datos.
-- Uso:  psql -d subastaweb -f verificacion_T3-18.sql
-- =====================================================================

\set ON_ERROR_STOP on
\pset pager off
BEGIN;

CREATE TEMP TABLE t318_resultados (n INT PRIMARY KEY, prueba TEXT NOT NULL, ok BOOLEAN NOT NULL) ON COMMIT DROP;

CREATE FUNCTION pg_temp.check_ok(p_n INT, p_prueba TEXT, p_ok BOOLEAN) RETURNS VOID
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO t318_resultados VALUES (p_n, p_prueba, COALESCE(p_ok, false));
    RAISE NOTICE '% %: %', CASE WHEN COALESCE(p_ok, false) THEN 'OK   ' ELSE 'FALLO' END, p_n, p_prueba;
END $$;

CREATE FUNCTION pg_temp.error_de(p_sql TEXT) RETURNS TEXT
LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE p_sql;
    RETURN NULL;
EXCEPTION WHEN OTHERS THEN
    RETURN SQLSTATE || ' ' || SQLERRM;
END $$;

-- Procedimiento de cierre de referencia (idempotente)
CREATE FUNCTION pg_temp.cerrar_vencidas() RETURNS INT
LANGUAGE plpgsql AS $$
DECLARE
    v_id     BIGINT;
    v_winner BIGINT;
    v_n      INT := 0;
BEGIN
    FOR v_id IN
        SELECT id FROM auctions
         WHERE status = 'ACTIVA' AND ends_at <= clock_timestamp()
         ORDER BY ends_at
           FOR UPDATE SKIP LOCKED                -- otro worker ya la esta cerrando
    LOOP
        -- La mayor oferta; empate de importe: la que llego primero
        SELECT id INTO v_winner FROM bids
         WHERE auction_id = v_id
         ORDER BY amount DESC, placed_at ASC, id ASC
         LIMIT 1;

        UPDATE auctions
           SET status = 'FINALIZADA', closed_at = clock_timestamp(),
               winning_bid_id = v_winner, updated_at = clock_timestamp()
         WHERE id = v_id AND status = 'ACTIVA';

        IF FOUND THEN
            INSERT INTO auction_status_events (auction_id, actor_user_id, event_type, from_status, to_status, notes)
            VALUES (v_id, NULL, 'FINALIZADA', 'ACTIVA', 'FINALIZADA',
                    CASE WHEN v_winner IS NULL THEN 'Sin ofertas' ELSE 'Oferta ganadora ' || v_winner END);
            v_n := v_n + 1;
        END IF;
    END LOOP;
    RETURN v_n;
END $$;

-- ---------------------------------------------------------------------
-- Datos de prueba
-- ---------------------------------------------------------------------
INSERT INTO users (full_name, email, password_hash, role) VALUES
    ('Vendedor T3-18',    'vendedor.t318@example.test',   'hash-prueba', 'USER'),
    ('Comprador 1 T3-18', 'comprador1.t318@example.test', 'hash-prueba', 'USER'),
    ('Comprador 2 T3-18', 'comprador2.t318@example.test', 'hash-prueba', 'USER');

CREATE TEMP TABLE t318_ids ON COMMIT DROP AS
SELECT (SELECT id FROM users WHERE email = 'vendedor.t318@example.test')   AS vendedor,
       (SELECT id FROM users WHERE email = 'comprador1.t318@example.test') AS c1,
       (SELECT id FROM users WHERE email = 'comprador2.t318@example.test') AS c2,
       (SELECT id FROM categories ORDER BY id LIMIT 1)                     AS cat;

-- A: vence en 3 s y recibira ofertas    B: vence en 3 s sin ofertas
-- C: vence en 24 h                       D: PENDIENTE_REVISION
INSERT INTO auctions (seller_id, category_id, title, description, starting_price, duration_hours,
                      status, approved_at, starts_at, ends_at)
SELECT vendedor, cat, v.t, 'Subasta de prueba integrada de pujas y cierre', 10000, 24,
       'ACTIVA', clock_timestamp(), clock_timestamp(), clock_timestamp() + v.dur
  FROM t318_ids, (VALUES ('A con ofertas T3-18', interval '3 seconds'),
                         ('B sin ofertas T3-18', interval '3 seconds'),
                         ('C no vencida T3-18',  interval '24 hours')) v(t, dur);
INSERT INTO auctions (seller_id, category_id, title, description, starting_price, duration_hours)
SELECT vendedor, cat, 'D pendiente T3-18', 'Subasta de prueba integrada de pujas y cierre', 10000, 24 FROM t318_ids;

CREATE TEMP TABLE t318_sub ON COMMIT DROP AS
SELECT (SELECT id FROM auctions WHERE title = 'A con ofertas T3-18') AS a,
       (SELECT id FROM auctions WHERE title = 'B sin ofertas T3-18') AS b,
       (SELECT id FROM auctions WHERE title = 'C no vencida T3-18')  AS c,
       (SELECT id FROM auctions WHERE title = 'D pendiente T3-18')   AS d;

CREATE FUNCTION pg_temp.pujar(p_auction BIGINT, p_bidder BIGINT, p_amount NUMERIC) RETURNS TEXT
LANGUAGE sql AS $$
    SELECT pg_temp.error_de(format('INSERT INTO bids (auction_id, bidder_id, amount) VALUES (%s, %s, %s)',
                                   p_auction, p_bidder, p_amount));
$$;

-- ---------------------------------------------------------------------
-- HU-10 / HU-11: pujas mientras la subasta esta ACTIVA
-- ---------------------------------------------------------------------
SELECT pg_temp.check_ok(1, 'HU-10 primera puja = precio inicial aceptada (A, 10000)',
    pg_temp.pujar((SELECT a FROM t318_sub), (SELECT c1 FROM t318_ids), 10000) IS NULL);

SELECT pg_temp.check_ok(2, 'HU-10 puja sin incremento minimo rechazada (A, 10500)',
    pg_temp.pujar((SELECT a FROM t318_sub), (SELECT c2 FROM t318_ids), 10500) LIKE '23514 BID_TOO_LOW%');

SELECT pg_temp.check_ok(3, 'HU-10 puja con lider + 1000 aceptada (A, 11000)',
    pg_temp.pujar((SELECT a FROM t318_sub), (SELECT c2 FROM t318_ids), 11000) IS NULL);

SELECT pg_temp.check_ok(4, 'HU-10 auto-puja del vendedor rechazada (BID_SELF)',
    pg_temp.pujar((SELECT a FROM t318_sub), (SELECT vendedor FROM t318_ids), 50000) LIKE '23514 BID_SELF%');

SELECT pg_temp.check_ok(5, 'HU-10 puja mas alta aceptada (A, 15000 de comprador 1)',
    pg_temp.pujar((SELECT a FROM t318_sub), (SELECT c1 FROM t318_ids), 15000) IS NULL);

SELECT pg_temp.check_ok(6, 'HU-10 puja en subasta PENDIENTE rechazada (BID_AUCTION_NOT_ACTIVE)',
    pg_temp.pujar((SELECT d FROM t318_sub), (SELECT c1 FROM t318_ids), 20000) LIKE '23514 BID_AUCTION_NOT_ACTIVE%');

SELECT pg_temp.check_ok(7, 'HU-11 precio lider de A = 15000 (historial 10000, 11000, 15000)',
    (SELECT string_agg(amount::text, ',' ORDER BY amount DESC, placed_at, id)
       FROM bids WHERE auction_id = (SELECT a FROM t318_sub)) = '15000,11000,10000');

-- ---------------------------------------------------------------------
-- HU-13: el cierre no se adelanta
-- ---------------------------------------------------------------------
SELECT pg_temp.check_ok(8, 'HU-13 antes del vencimiento el cierre no toca ninguna subasta',
    pg_temp.cerrar_vencidas() = 0
    AND (SELECT count(*) FROM auctions WHERE id IN (SELECT a FROM t318_sub UNION SELECT b FROM t318_sub)
          AND status = 'ACTIVA' AND winning_bid_id IS NULL) = 2);

-- Espera a que A y B venzan
SELECT pg_sleep(GREATEST(0, EXTRACT(EPOCH FROM
       (SELECT max(ends_at) FROM auctions WHERE id IN ((SELECT a FROM t318_sub), (SELECT b FROM t318_sub)))
       - clock_timestamp())) + 0.3);

-- ---------------------------------------------------------------------
-- HU-12 / HU-13: vencimiento y cierre
-- ---------------------------------------------------------------------
SELECT pg_temp.check_ok(9, 'HU-12 puja tardia (despues de ends_at, aun ACTIVA) rechazada (BID_AUCTION_EXPIRED)',
    pg_temp.pujar((SELECT a FROM t318_sub), (SELECT c2 FROM t318_ids), 99000) LIKE '23514 BID_AUCTION_EXPIRED%');

CREATE TEMP TABLE t318_cierre1 ON COMMIT DROP AS SELECT pg_temp.cerrar_vencidas() AS cerradas;

SELECT pg_temp.check_ok(10, 'HU-13 el cierre finaliza exactamente las 2 subastas vencidas (A y B)',
    (SELECT cerradas FROM t318_cierre1) = 2);

SELECT pg_temp.check_ok(11, 'HU-13 A queda FINALIZADA con closed_at y ganador = oferta de 15000 (comprador 1)',
    (SELECT a.status = 'FINALIZADA' AND a.closed_at IS NOT NULL AND b.amount = 15000
            AND b.bidder_id = (SELECT c1 FROM t318_ids)
       FROM auctions a JOIN bids b ON b.id = a.winning_bid_id
      WHERE a.id = (SELECT a FROM t318_sub)));

SELECT pg_temp.check_ok(12, 'HU-13 B sin ofertas queda FINALIZADA con winning_bid_id NULL',
    (SELECT status = 'FINALIZADA' AND closed_at IS NOT NULL AND winning_bid_id IS NULL
       FROM auctions WHERE id = (SELECT b FROM t318_sub)));

SELECT pg_temp.check_ok(13, 'HU-13 C (no vencida) sigue ACTIVA y sin ganador anticipado',
    (SELECT status = 'ACTIVA' AND winning_bid_id IS NULL AND closed_at IS NULL
       FROM auctions WHERE id = (SELECT c FROM t318_sub)));

SELECT pg_temp.check_ok(14, 'Evento FINALIZADA de sistema (actor NULL) registrado una vez por subasta cerrada',
    (SELECT count(*) FROM auction_status_events
      WHERE auction_id IN ((SELECT a FROM t318_sub), (SELECT b FROM t318_sub))
        AND event_type = 'FINALIZADA' AND from_status = 'ACTIVA' AND actor_user_id IS NULL) = 2);

CREATE TEMP TABLE t318_antes ON COMMIT DROP AS
SELECT id, status, closed_at, winning_bid_id FROM auctions
 WHERE id IN ((SELECT a FROM t318_sub), (SELECT b FROM t318_sub));

SELECT pg_temp.check_ok(15, 'HU-13 doble ejecucion del cierre: no cierra nada mas',
    pg_temp.cerrar_vencidas() = 0);

SELECT pg_temp.check_ok(16, 'HU-13 doble ejecucion del cierre: resultado inalterado (estado, fecha, ganador)',
    NOT EXISTS (SELECT 1 FROM t318_antes x JOIN auctions a ON a.id = x.id
                 WHERE (a.status, a.closed_at, a.winning_bid_id) IS DISTINCT FROM (x.status, x.closed_at, x.winning_bid_id))
    AND (SELECT count(*) FROM auction_status_events
          WHERE auction_id IN ((SELECT a FROM t318_sub), (SELECT b FROM t318_sub)) AND event_type = 'FINALIZADA') = 2);

SELECT pg_temp.check_ok(17, 'Puja sobre subasta FINALIZADA rechazada (BID_AUCTION_NOT_ACTIVE)',
    pg_temp.pujar((SELECT a FROM t318_sub), (SELECT c2 FROM t318_ids), 99000) LIKE '23514 BID_AUCTION_NOT_ACTIVE%');

SELECT pg_temp.check_ok(18, 'Ganador de otra subasta rechazado por la FK compuesta',
    pg_temp.error_de(format('UPDATE auctions SET winning_bid_id = (SELECT winning_bid_id FROM auctions WHERE id = %s) WHERE id = %s',
        (SELECT a FROM t318_sub), (SELECT b FROM t318_sub))) LIKE '%fk_auction_winning_bid_same_auction%');

SELECT pg_temp.check_ok(19, 'Las ofertas de una subasta cerrada no se pueden borrar ni cambiar',
    pg_temp.error_de(format('DELETE FROM bids WHERE auction_id = %s', (SELECT a FROM t318_sub))) LIKE '%inmutables%'
    AND pg_temp.error_de(format('UPDATE bids SET amount = 1 WHERE auction_id = %s', (SELECT a FROM t318_sub))) LIKE '%inmutables%');

-- ---------------------------------------------------------------------
-- Consultas de control oficiales (Docs/07_Base_de_Datos/Consultas_De_Control_PostgreSQL.sql)
-- ---------------------------------------------------------------------
SELECT pg_temp.check_ok(20, 'Control 2: cero ganadores de otra subasta',
    NOT EXISTS (SELECT 1 FROM auctions a JOIN bids b ON b.id = a.winning_bid_id WHERE b.auction_id <> a.id));

SELECT pg_temp.check_ok(21, 'Control 3: cero pujas del vendedor',
    NOT EXISTS (SELECT 1 FROM bids b JOIN auctions a ON a.id = b.auction_id WHERE a.seller_id = b.bidder_id));

SELECT pg_temp.check_ok(22, 'Control 4: cero pujas en o despues de ends_at',
    NOT EXISTS (SELECT 1 FROM bids b JOIN auctions a ON a.id = b.auction_id
                 WHERE a.ends_at IS NOT NULL AND b.placed_at >= a.ends_at));

SELECT pg_temp.check_ok(23, 'Control 5: cero ganadores que no son la maxima oferta',
    NOT EXISTS (SELECT 1 FROM auctions a JOIN bids b ON b.id = a.winning_bid_id JOIN bids x ON x.auction_id = a.id
                 WHERE a.status = 'FINALIZADA'
                 GROUP BY a.id, a.winning_bid_id, b.amount HAVING b.amount <> max(x.amount)));

SELECT pg_temp.check_ok(24, 'Control 6: cero FINALIZADA sin closed_at',
    NOT EXISTS (SELECT 1 FROM auctions WHERE status = 'FINALIZADA' AND closed_at IS NULL));

\echo
\echo '--- Resultado final de las subastas de prueba ---'
SELECT a.title, a.status, a.closed_at IS NOT NULL AS cerrada,
       coalesce(b.amount::text, 'Sin ofertas') AS oferta_ganadora,
       (SELECT count(*) FROM bids x WHERE x.auction_id = a.id) AS ofertas
  FROM auctions a LEFT JOIN bids b ON b.id = a.winning_bid_id
 WHERE a.id IN (SELECT a FROM t318_sub UNION SELECT b FROM t318_sub UNION SELECT c FROM t318_sub UNION SELECT d FROM t318_sub)
 ORDER BY a.title;

\echo '--- Eventos de cierre ---'
SELECT a.title, e.event_type, e.from_status, e.to_status, e.actor_user_id IS NULL AS de_sistema, e.notes
  FROM auction_status_events e JOIN auctions a ON a.id = e.auction_id
 WHERE e.auction_id IN ((SELECT a FROM t318_sub), (SELECT b FROM t318_sub))
 ORDER BY a.title;

\echo '--- Resumen ---'
SELECT 'T3-18: ' || count(*) FILTER (WHERE ok) || ' de ' || count(*) || ' pruebas exitosas' AS resultado
  FROM t318_resultados;

ROLLBACK;
