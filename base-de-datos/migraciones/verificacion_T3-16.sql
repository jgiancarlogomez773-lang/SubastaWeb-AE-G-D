-- =====================================================================
-- T3-16 - Verificacion de indices de ofertas y estrategia de bloqueo (V6)
-- Responsable: Tolo-33 (D08)
--
-- Requisito: base de datos con migraciones V1 a V6 aplicadas.
-- Todo corre en una transaccion que termina con ROLLBACK: no deja datos.
-- Uso:  psql -d subastaweb -f verificacion_T3-16.sql
-- Explicacion: base-de-datos/docs/estrategia_bloqueo_pujas.md
-- =====================================================================

\set ON_ERROR_STOP on
\pset pager off
BEGIN;

CREATE TEMP TABLE t316_resultados (n INT PRIMARY KEY, prueba TEXT NOT NULL, ok BOOLEAN NOT NULL) ON COMMIT DROP;

CREATE FUNCTION pg_temp.check_ok(p_n INT, p_prueba TEXT, p_ok BOOLEAN) RETURNS VOID
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO t316_resultados VALUES (p_n, p_prueba, COALESCE(p_ok, false));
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

-- Devuelve el plan de ejecucion (EXPLAIN) en una sola linea
CREATE FUNCTION pg_temp.plan_de(p_sql TEXT) RETURNS TEXT
LANGUAGE plpgsql AS $$
DECLARE r TEXT; v TEXT := '';
BEGIN
    FOR r IN EXECUTE 'EXPLAIN (COSTS OFF) ' || p_sql LOOP
        v := v || r || ' | ';
    END LOOP;
    RETURN v;
END $$;

-- ---------------------------------------------------------------------
-- Estructura
-- ---------------------------------------------------------------------
SELECT pg_temp.check_ok(1, 'flyway_schema_history registra la version 6 (indices y bloqueo)',
    EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '6' AND success));

SELECT pg_temp.check_ok(2, 'Indice ix_bids_rank (auction_id, amount DESC, placed_at, id)',
    (SELECT indexdef FROM pg_indexes WHERE indexname = 'ix_bids_rank')
    LIKE '%(auction_id, amount DESC, placed_at, id)%');

SELECT pg_temp.check_ok(3, 'Indice ix_bids_by_user (bidder_id, placed_at DESC)',
    (SELECT indexdef FROM pg_indexes WHERE indexname = 'ix_bids_by_user')
    LIKE '%(bidder_id, placed_at DESC)%');

SELECT pg_temp.check_ok(4, 'Trigger trg_bids_enforce_rules (BEFORE INSERT FOR EACH ROW) activo',
    EXISTS (SELECT 1 FROM pg_trigger WHERE tgname = 'trg_bids_enforce_rules'
             AND tgrelid = 'bids'::regclass AND tgenabled = 'O'));

-- ---------------------------------------------------------------------
-- Datos de prueba (solo de prueba)
-- ---------------------------------------------------------------------
INSERT INTO users (full_name, email, password_hash, role) VALUES
    ('Vendedor T3-16',    'vendedor.t316@example.test',    'hash-prueba', 'USER'),
    ('Comprador 1 T3-16', 'comprador1.t316@example.test',  'hash-prueba', 'USER'),
    ('Comprador 2 T3-16', 'comprador2.t316@example.test',  'hash-prueba', 'USER');

CREATE TEMP TABLE t316_ids ON COMMIT DROP AS
SELECT (SELECT id FROM users WHERE email = 'vendedor.t316@example.test')   AS vendedor,
       (SELECT id FROM users WHERE email = 'comprador1.t316@example.test') AS c1,
       (SELECT id FROM users WHERE email = 'comprador2.t316@example.test') AS c2,
       (SELECT id FROM categories ORDER BY id LIMIT 1)                     AS cat;

-- ACTIVA (precio inicial 50000, incremento 1000), PENDIENTE y ACTIVA vencida
INSERT INTO auctions (seller_id, category_id, title, description, starting_price, duration_hours,
                      status, approved_at, starts_at, ends_at)
SELECT vendedor, cat, 'Activa T3-16', 'Subasta activa para verificar reglas de puja', 50000, 24,
       'ACTIVA', clock_timestamp(), clock_timestamp(), clock_timestamp() + interval '24 hours' FROM t316_ids;
INSERT INTO auctions (seller_id, category_id, title, description, starting_price, duration_hours)
SELECT vendedor, cat, 'Pendiente T3-16', 'Subasta pendiente de revision para verificar', 50000, 24 FROM t316_ids;
INSERT INTO auctions (seller_id, category_id, title, description, starting_price, duration_hours,
                      status, approved_at, starts_at, ends_at)
SELECT vendedor, cat, 'Vencida T3-16', 'Subasta activa pero con la fecha final vencida', 50000, 24,
       'ACTIVA', clock_timestamp() - interval '25 hours', clock_timestamp() - interval '25 hours',
       clock_timestamp() - interval '1 hour' FROM t316_ids;

CREATE TEMP TABLE t316_sub ON COMMIT DROP AS
SELECT (SELECT id FROM auctions WHERE title = 'Activa T3-16')    AS activa,
       (SELECT id FROM auctions WHERE title = 'Pendiente T3-16') AS pendiente,
       (SELECT id FROM auctions WHERE title = 'Vencida T3-16')   AS vencida;

CREATE FUNCTION pg_temp.pujar(p_auction BIGINT, p_bidder BIGINT, p_amount NUMERIC) RETURNS TEXT
LANGUAGE sql AS $$
    SELECT pg_temp.error_de(format('INSERT INTO bids (auction_id, bidder_id, amount) VALUES (%s, %s, %s)',
                                   p_auction, p_bidder, p_amount));
$$;

-- ---------------------------------------------------------------------
-- Reglas de la puja aplicadas por la base de datos (RN-08, RN-09)
-- ---------------------------------------------------------------------
SELECT pg_temp.check_ok(5, 'Puja en subasta PENDIENTE_REVISION rechazada (BID_AUCTION_NOT_ACTIVE)',
    pg_temp.pujar((SELECT pendiente FROM t316_sub), (SELECT c1 FROM t316_ids), 60000) LIKE '23514 BID_AUCTION_NOT_ACTIVE%');

SELECT pg_temp.check_ok(6, 'Puja despues de ends_at rechazada (BID_AUCTION_EXPIRED)',
    pg_temp.pujar((SELECT vencida FROM t316_sub), (SELECT c1 FROM t316_ids), 60000) LIKE '23514 BID_AUCTION_EXPIRED%');

SELECT pg_temp.check_ok(7, 'El vendedor no puede pujar en su propia subasta (BID_SELF)',
    pg_temp.pujar((SELECT activa FROM t316_sub), (SELECT vendedor FROM t316_ids), 60000) LIKE '23514 BID_SELF%');

SELECT pg_temp.check_ok(8, 'Primera puja menor al precio inicial rechazada (49999 < 50000, BID_TOO_LOW)',
    pg_temp.pujar((SELECT activa FROM t316_sub), (SELECT c1 FROM t316_ids), 49999) LIKE '23514 BID_TOO_LOW%');

SELECT pg_temp.check_ok(9, 'Primera puja igual al precio inicial aceptada (50000)',
    pg_temp.pujar((SELECT activa FROM t316_sub), (SELECT c1 FROM t316_ids), 50000) IS NULL);

SELECT pg_temp.check_ok(10, 'Siguiente puja sin el incremento minimo rechazada (50999 < 51000)',
    pg_temp.pujar((SELECT activa FROM t316_sub), (SELECT c2 FROM t316_ids), 50999) LIKE '23514 BID_TOO_LOW%');

SELECT pg_temp.check_ok(11, 'Siguiente puja con lider + 1000 aceptada (51000)',
    pg_temp.pujar((SELECT activa FROM t316_sub), (SELECT c2 FROM t316_ids), 51000) IS NULL);

SELECT pg_temp.check_ok(12, 'Puja igual al lider actual rechazada (51000)',
    pg_temp.pujar((SELECT activa FROM t316_sub), (SELECT c1 FROM t316_ids), 51000) LIKE '23514 BID_TOO_LOW%');

-- El cliente intenta poner una hora falsa (2000-01-01)
INSERT INTO bids (auction_id, bidder_id, amount, placed_at)
SELECT activa, c1, 70000, '2000-01-01' FROM t316_sub, t316_ids;

SELECT pg_temp.check_ok(13, 'placed_at lo pone el servidor aunque el cliente envie otra hora',
    (SELECT placed_at > clock_timestamp() - interval '1 minute' FROM bids
      WHERE auction_id = (SELECT activa FROM t316_sub) AND amount = 70000));

SELECT pg_temp.check_ok(14, 'Cada puja aceptada actualiza auctions.updated_at (marca de la subasta)',
    (SELECT updated_at >= (SELECT max(placed_at) FROM bids WHERE auction_id = a.id) - interval '1 second'
       FROM auctions a WHERE id = (SELECT activa FROM t316_sub)));

SELECT pg_temp.check_ok(15, 'Ofertas aceptadas estrictamente crecientes (50000, 51000, 70000)',
    (SELECT string_agg(amount::text, ',' ORDER BY id) FROM bids WHERE auction_id = (SELECT activa FROM t316_sub))
    = '50000,51000,70000');

-- ---------------------------------------------------------------------
-- Las consultas usan los indices acordados (datos de laboratorio)
-- 100 subastas x 200 ofertas = 20000 filas, cargadas sin el trigger
-- para que la carga sea rapida; despues se vuelve a activar.
-- ---------------------------------------------------------------------
INSERT INTO auctions (seller_id, category_id, title, description, starting_price, duration_hours,
                      status, approved_at, starts_at, ends_at)
SELECT vendedor, cat, 'Laboratorio T3-16 #' || g, 'Subasta de laboratorio para pruebas EXPLAIN', 1000, 72,
       'ACTIVA', clock_timestamp(), clock_timestamp(), clock_timestamp() + interval '72 hours'
  FROM t316_ids, generate_series(1, 100) g;

ALTER TABLE bids DISABLE TRIGGER trg_bids_enforce_rules;
INSERT INTO bids (auction_id, bidder_id, amount, placed_at)
SELECT a.id, CASE WHEN n % 2 = 0 THEN i.c1 ELSE i.c2 END, 1000 * n,
       clock_timestamp() - make_interval(secs => 10000 - n)
  FROM auctions a, t316_ids i, generate_series(1, 200) n
 WHERE a.title LIKE 'Laboratorio T3-16 #%';
ALTER TABLE bids ENABLE TRIGGER trg_bids_enforce_rules;
ANALYZE bids;

CREATE TEMP TABLE t316_planes ON COMMIT DROP AS
SELECT 'precio lider (T3-11)' AS consulta, pg_temp.plan_de(format(
         'SELECT amount FROM bids WHERE auction_id = %s ORDER BY amount DESC, placed_at, id LIMIT 1',
         (SELECT activa FROM t316_sub))) AS plan
UNION ALL
SELECT 'maximo dentro del trigger', pg_temp.plan_de(format(
         'SELECT max(amount) FROM bids WHERE auction_id = %s', (SELECT activa FROM t316_sub)))
UNION ALL
SELECT 'historial paginado (T3-12)', pg_temp.plan_de(format(
         'SELECT amount, placed_at FROM bids WHERE auction_id = %s ORDER BY amount DESC, placed_at, id LIMIT 20 OFFSET 20',
         (SELECT activa FROM t316_sub)))
UNION ALL
SELECT 'mis ofertas (T4-11)', pg_temp.plan_de(format(
         'SELECT auction_id, amount, placed_at FROM bids WHERE bidder_id = %s ORDER BY placed_at DESC LIMIT 20',
         (SELECT c1 FROM t316_ids)));

SELECT pg_temp.check_ok(16, 'Precio lider usa ix_bids_rank (sin recorrer toda la tabla)',
    (SELECT plan LIKE '%ix_bids_rank%' AND plan NOT LIKE '%Seq Scan%' FROM t316_planes WHERE consulta = 'precio lider (T3-11)'));

SELECT pg_temp.check_ok(17, 'Maximo usado por el trigger usa ix_bids_rank',
    (SELECT plan LIKE '%ix_bids_rank%' AND plan NOT LIKE '%Seq Scan%' FROM t316_planes WHERE consulta = 'maximo dentro del trigger'));

SELECT pg_temp.check_ok(18, 'Historial paginado usa ix_bids_rank',
    (SELECT plan LIKE '%ix_bids_rank%' AND plan NOT LIKE '%Seq Scan%' FROM t316_planes WHERE consulta = 'historial paginado (T3-12)'));

SELECT pg_temp.check_ok(19, 'Mis ofertas usa ix_bids_by_user',
    (SELECT plan LIKE '%ix_bids_by_user%' AND plan NOT LIKE '%Seq Scan%' FROM t316_planes WHERE consulta = 'mis ofertas (T4-11)'));

-- Con 20000 ofertas cargadas, la regla sigue usando el maximo real
SELECT pg_temp.check_ok(20, 'Con datos de laboratorio, una puja menor al lider + 1000 sigue rechazada',
    pg_temp.pujar((SELECT id FROM auctions WHERE title = 'Laboratorio T3-16 #1'), (SELECT c1 FROM t316_ids), 200500)
    LIKE '23514 BID_TOO_LOW%');

\echo
\echo '--- Planes de ejecucion (EXPLAIN) ---'
SELECT consulta, plan FROM t316_planes;

\echo '--- Resumen ---'
SELECT 'T3-16: ' || count(*) FILTER (WHERE ok) || ' de ' || count(*) || ' pruebas exitosas' AS resultado
  FROM t316_resultados;

ROLLBACK;
