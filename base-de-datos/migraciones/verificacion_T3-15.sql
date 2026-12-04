-- =====================================================================
-- T3-15 - Verificacion de la migracion bids y referencia de ganador (V5)
-- Responsable: Tolo-33 (D08)
--
-- Requisito: base de datos con migraciones V1 a V6 aplicadas.
-- Todo corre en una transaccion que termina con ROLLBACK: no deja datos.
-- Uso:  psql -d subastaweb -f verificacion_T3-15.sql
-- =====================================================================

\set ON_ERROR_STOP on
\pset pager off
BEGIN;

CREATE TEMP TABLE t315_resultados (n INT PRIMARY KEY, prueba TEXT NOT NULL, ok BOOLEAN NOT NULL) ON COMMIT DROP;

CREATE FUNCTION pg_temp.check_ok(p_n INT, p_prueba TEXT, p_ok BOOLEAN) RETURNS VOID
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO t315_resultados VALUES (p_n, p_prueba, COALESCE(p_ok, false));
    RAISE NOTICE '% %: %', CASE WHEN COALESCE(p_ok, false) THEN 'OK   ' ELSE 'FALLO' END, p_n, p_prueba;
END $$;

-- Devuelve el mensaje de error de la sentencia, o NULL si se ejecuto bien
CREATE FUNCTION pg_temp.error_de(p_sql TEXT) RETURNS TEXT
LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE p_sql;
    RETURN NULL;
EXCEPTION WHEN OTHERS THEN
    RETURN SQLERRM;
END $$;

-- ---------------------------------------------------------------------
-- Estructura
-- ---------------------------------------------------------------------
SELECT pg_temp.check_ok(1, 'flyway_schema_history registra la version 5 (create bids)',
    EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '5' AND success));

SELECT pg_temp.check_ok(2, 'Tabla bids con id, auction_id, bidder_id, amount NUMERIC(14,0), placed_at TIMESTAMPTZ',
    (SELECT string_agg(column_name || ':' || data_type || ':' || is_nullable, ',' ORDER BY ordinal_position)
       FROM information_schema.columns WHERE table_name = 'bids')
    = 'id:bigint:NO,auction_id:bigint:NO,bidder_id:bigint:NO,amount:numeric:NO,placed_at:timestamp with time zone:NO'
    AND (SELECT numeric_precision = 14 AND numeric_scale = 0 FROM information_schema.columns
          WHERE table_name = 'bids' AND column_name = 'amount'));

SELECT pg_temp.check_ok(3, 'FK bids -> auctions y bids -> users con ON DELETE RESTRICT',
    (SELECT count(*) FROM pg_constraint
      WHERE conrelid = 'bids'::regclass AND contype = 'f' AND confdeltype = 'r'
        AND confrelid IN ('auctions'::regclass, 'users'::regclass)) = 2);

SELECT pg_temp.check_ok(4, 'FK compuesta auctions(id, winning_bid_id) -> bids(auction_id, id)',
    EXISTS (SELECT 1 FROM pg_constraint
             WHERE conname = 'fk_auction_winning_bid_same_auction'
               AND conrelid = 'auctions'::regclass AND confrelid = 'bids'::regclass
               AND confdeltype = 'r'));

SELECT pg_temp.check_ok(5, 'CHECK ck_bids_positive y UNIQUE uq_bids_auction_id_id creados',
    (SELECT count(*) FROM pg_constraint
      WHERE conrelid = 'bids'::regclass
        AND conname IN ('ck_bids_positive', 'uq_bids_auction_id_id')) = 2);

-- ---------------------------------------------------------------------
-- Datos de prueba (solo de prueba, se deshacen al final)
-- ---------------------------------------------------------------------
INSERT INTO users (full_name, email, password_hash, role) VALUES
    ('Vendedor T3-15',  'vendedor.t315@example.test',  'hash-prueba', 'USER'),
    ('Comprador T3-15', 'comprador.t315@example.test', 'hash-prueba', 'USER');

CREATE TEMP TABLE t315_ids ON COMMIT DROP AS
SELECT (SELECT id FROM users WHERE email = 'vendedor.t315@example.test')  AS vendedor,
       (SELECT id FROM users WHERE email = 'comprador.t315@example.test') AS comprador,
       (SELECT id FROM categories ORDER BY id LIMIT 1)                    AS cat;

-- Dos subastas ACTIVAS (A y B) con fechas de aprobacion validas
INSERT INTO auctions (seller_id, category_id, title, description, starting_price, duration_hours,
                      status, approved_at, starts_at, ends_at)
SELECT vendedor, cat, t, 'Subasta de prueba para la verificacion T3-15', 10000, 24,
       'ACTIVA', clock_timestamp(), clock_timestamp(), clock_timestamp() + interval '24 hours'
  FROM t315_ids, (VALUES ('Subasta A T3-15'), ('Subasta B T3-15')) v(t);

CREATE TEMP TABLE t315_sub ON COMMIT DROP AS
SELECT (SELECT id FROM auctions WHERE title = 'Subasta A T3-15') AS a,
       (SELECT id FROM auctions WHERE title = 'Subasta B T3-15') AS b;

-- ---------------------------------------------------------------------
-- Integridad
-- ---------------------------------------------------------------------
SELECT pg_temp.check_ok(6, 'Oferta valida aceptada (A, 10000 COP)',
    pg_temp.error_de(format('INSERT INTO bids (auction_id, bidder_id, amount) VALUES (%s, %s, 10000)',
        (SELECT a FROM t315_sub), (SELECT comprador FROM t315_ids))) IS NULL);

INSERT INTO bids (auction_id, bidder_id, amount)
SELECT b, comprador, 20000 FROM t315_sub, t315_ids;

-- Se desactiva un momento el trigger de reglas (V6) para probar el CHECK solo
ALTER TABLE bids DISABLE TRIGGER trg_bids_enforce_rules;
SELECT pg_temp.check_ok(7, 'Importe menor a 1000 COP rechazado (CHECK ck_bids_positive)',
    pg_temp.error_de(format('INSERT INTO bids (auction_id, bidder_id, amount) VALUES (%s, %s, 999)',
        (SELECT a FROM t315_sub), (SELECT comprador FROM t315_ids))) LIKE '%ck_bids_positive%');
ALTER TABLE bids ENABLE TRIGGER trg_bids_enforce_rules;

SELECT pg_temp.check_ok(8, 'Oferta de un usuario inexistente rechazada (FK users)',
    pg_temp.error_de(format('INSERT INTO bids (auction_id, bidder_id, amount) VALUES (%s, -1, 50000)',
        (SELECT a FROM t315_sub))) IS NOT NULL);

SELECT pg_temp.check_ok(9, 'Oferta sobre una subasta inexistente rechazada',
    pg_temp.error_de(format('INSERT INTO bids (auction_id, bidder_id, amount) VALUES (-1, %s, 50000)',
        (SELECT comprador FROM t315_ids))) IS NOT NULL);

SELECT pg_temp.check_ok(10, 'Ganador en subasta ACTIVA rechazado (ck_auctions_winner_closed)',
    pg_temp.error_de(format('UPDATE auctions SET winning_bid_id = (SELECT id FROM bids WHERE auction_id = %1$s) WHERE id = %1$s',
        (SELECT a FROM t315_sub))) LIKE '%ck_auctions_winner_closed%');

-- Cerrar A y B como FINALIZADA (sin ganador todavia)
UPDATE auctions SET status = 'FINALIZADA', closed_at = clock_timestamp()
 WHERE id IN ((SELECT a FROM t315_sub), (SELECT b FROM t315_sub));

SELECT pg_temp.check_ok(11, 'FINALIZADA sin ganador (winning_bid_id NULL) permitido: caso sin ofertas',
    (SELECT winning_bid_id IS NULL AND status = 'FINALIZADA' FROM auctions WHERE id = (SELECT a FROM t315_sub)));

SELECT pg_temp.check_ok(12, 'Ganador que es una oferta de OTRA subasta rechazado (FK compuesta)',
    pg_temp.error_de(format('UPDATE auctions SET winning_bid_id = (SELECT id FROM bids WHERE auction_id = %s) WHERE id = %s',
        (SELECT b FROM t315_sub), (SELECT a FROM t315_sub))) LIKE '%fk_auction_winning_bid_same_auction%');

SELECT pg_temp.check_ok(13, 'Ganador que es una oferta de la MISMA subasta aceptado',
    pg_temp.error_de(format('UPDATE auctions SET winning_bid_id = (SELECT id FROM bids WHERE auction_id = %1$s) WHERE id = %1$s',
        (SELECT a FROM t315_sub))) IS NULL);

SELECT pg_temp.check_ok(14, 'Modificar una oferta (UPDATE) bloqueado: ofertas inmutables',
    pg_temp.error_de('UPDATE bids SET amount = amount + 1000') LIKE 'Las ofertas son inmutables%');

SELECT pg_temp.check_ok(15, 'Borrar ofertas (DELETE) bloqueado',
    pg_temp.error_de('DELETE FROM bids') LIKE 'Las ofertas son inmutables%');

SELECT pg_temp.check_ok(16, 'Vaciar la tabla (TRUNCATE ... CASCADE) bloqueado',
    pg_temp.error_de('TRUNCATE bids CASCADE') LIKE 'Las ofertas son inmutables%');

SELECT pg_temp.check_ok(17, 'Borrar una subasta con ofertas bloqueado (ON DELETE RESTRICT)',
    pg_temp.error_de(format('DELETE FROM auctions WHERE id = %s', (SELECT b FROM t315_sub))) IS NOT NULL);

SELECT pg_temp.check_ok(18, 'Borrar un usuario con ofertas bloqueado (ON DELETE RESTRICT)',
    pg_temp.error_de(format('DELETE FROM users WHERE id = %s', (SELECT comprador FROM t315_ids))) IS NOT NULL);

-- Consulta de control oficial 2: ganador de otra subasta (debe dar 0 filas)
SELECT pg_temp.check_ok(19, 'Consulta de control: cero ganadores que pertenecen a otra subasta',
    NOT EXISTS (SELECT 1 FROM auctions a JOIN bids b ON b.id = a.winning_bid_id WHERE b.auction_id <> a.id));

\echo
\echo '--- Estado final de las subastas de prueba ---'
SELECT a.title, a.status, a.winning_bid_id IS NOT NULL AS tiene_ganador, b.amount AS monto_ganador
  FROM auctions a LEFT JOIN bids b ON b.id = a.winning_bid_id
 WHERE a.id IN ((SELECT a FROM t315_sub), (SELECT b FROM t315_sub))
 ORDER BY a.title;

\echo '--- Resumen ---'
SELECT 'T3-15: ' || count(*) FILTER (WHERE ok) || ' de ' || count(*) || ' pruebas exitosas' AS resultado
  FROM t315_resultados;

ROLLBACK;
