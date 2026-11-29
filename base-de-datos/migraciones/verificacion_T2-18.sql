-- =====================================================================
-- T2-18 - Prueba de flujo de moderacion completo (HU-05 a HU-09)
-- Responsable: Tolo-33 (D08)
--
-- Flujo: crear -> rechazar -> editar -> reenviar -> aprobar -> catalogo
-- Cada paso reproduce en SQL lo que hace el backend:
--   crear     = AuctionService.create        (estado PENDIENTE_REVISION)
--   rechazar  = AuctionService.moderate      (Auction.reject + review + evento)
--   editar    = AuctionService.patchRejected (Auction.applyRejectedEdit)
--   reenviar  = AuctionService.resubmit      (Auction.markResubmitted)
--   aprobar   = AuctionService.moderate      (Auction.approve + review + evento)
--   catalogo  = AuctionRepository.findPage   (status IN ACTIVA, FINALIZADA)
--
-- Requisito: base de datos con migraciones V1 a V4 aplicadas.
-- Todo corre dentro de una transaccion que se deshace al final (ROLLBACK),
-- asi que no deja datos en la base.
--
-- Uso:  psql -d subastaweb -f verificacion_T2-18.sql
-- =====================================================================

\set ON_ERROR_STOP on
\pset pager off
BEGIN;

CREATE TEMP TABLE t218_resultados (
    n INT PRIMARY KEY,
    prueba TEXT NOT NULL,
    ok BOOLEAN NOT NULL
) ON COMMIT DROP;

CREATE FUNCTION pg_temp.check_ok(p_n INT, p_prueba TEXT, p_ok BOOLEAN) RETURNS VOID
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO t218_resultados VALUES (p_n, p_prueba, COALESCE(p_ok, false));
    RAISE NOTICE '% %: %', CASE WHEN COALESCE(p_ok, false) THEN 'OK   ' ELSE 'FALLO' END, p_n, p_prueba;
END $$;

-- Devuelve true si la sentencia es rechazada por la base de datos
CREATE FUNCTION pg_temp.is_rejected(p_sql TEXT) RETURNS BOOLEAN
LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE p_sql;
    RETURN false;
EXCEPTION WHEN OTHERS THEN
    RETURN true;
END $$;

-- ---------------------------------------------------------------------
-- Datos de prueba: vendedor, otro usuario y administrador (solo de prueba)
-- ---------------------------------------------------------------------
INSERT INTO users (full_name, email, password_hash, role) VALUES
    ('Vendedor T2-18', 'vendedor.t218@example.test', 'hash-prueba', 'USER'),
    ('Otro T2-18',     'otro.t218@example.test',     'hash-prueba', 'USER'),
    ('Admin T2-18',    'admin.t218@example.test',    'hash-prueba', 'ADMIN');

CREATE TEMP TABLE t218_ids ON COMMIT DROP AS
SELECT
    (SELECT id FROM users WHERE email = 'vendedor.t218@example.test') AS vendedor,
    (SELECT id FROM users WHERE email = 'otro.t218@example.test')     AS otro,
    (SELECT id FROM users WHERE email = 'admin.t218@example.test')    AS admin,
    (SELECT id FROM categories ORDER BY id LIMIT 1)                   AS cat1,
    (SELECT id FROM categories ORDER BY id DESC LIMIT 1)              AS cat2;

-- Subastas de control que NUNCA deben aparecer en el catalogo
INSERT INTO auctions (seller_id, category_id, title, description, starting_price, duration_hours)
SELECT otro, cat1, 'Control pendiente T2-18', 'Subasta que se queda pendiente de revision', 20000, 24 FROM t218_ids;

INSERT INTO auctions (seller_id, category_id, title, description, starting_price, duration_hours)
SELECT otro, cat1, 'Control rechazada T2-18', 'Subasta que se queda rechazada sin corregir', 30000, 24 FROM t218_ids;

DO $$
DECLARE v_id BIGINT; v_admin BIGINT;
BEGIN
    SELECT admin INTO v_admin FROM t218_ids;
    SELECT id INTO v_id FROM auctions WHERE title = 'Control rechazada T2-18';
    UPDATE auctions SET status = 'RECHAZADA', rejected_content_version = content_version WHERE id = v_id;
    INSERT INTO moderation_reviews (auction_id, admin_id, review_round, reviewed_version, decision, reason)
    VALUES (v_id, v_admin, 1, 1, 'RECHAZAR', 'Fotos borrosas, no se ve el producto.');
    INSERT INTO auction_status_events (auction_id, actor_user_id, event_type, from_status, to_status, notes)
    VALUES (v_id, v_admin, 'RECHAZADA', 'PENDIENTE_REVISION', 'RECHAZADA', 'Fotos borrosas, no se ve el producto.');
END $$;

-- =====================================================================
-- PASO 1 - HU-05: el usuario crea la subasta (queda pendiente)
-- =====================================================================
INSERT INTO auctions (seller_id, category_id, title, description, starting_price, duration_hours)
SELECT vendedor, cat1, 'Bicicleta de ruta T2-18', 'Bicicleta talla M en buen estado, poco uso', 450000, 24 FROM t218_ids;

CREATE TEMP TABLE t218_sub ON COMMIT DROP AS
SELECT id FROM auctions WHERE title = 'Bicicleta de ruta T2-18';

SELECT pg_temp.check_ok(1, 'HU-05 subasta creada en PENDIENTE_REVISION, ronda 1, version 1',
    (SELECT status = 'PENDIENTE_REVISION' AND review_round = 1 AND content_version = 1
            AND rejected_content_version = 0 AND approved_at IS NULL
       FROM auctions WHERE id = (SELECT id FROM t218_sub)));

SELECT pg_temp.check_ok(2, 'HU-07 la subasta aparece en la bandeja de pendientes del ADMIN',
    EXISTS (SELECT 1 FROM auctions WHERE status = 'PENDIENTE_REVISION' AND id = (SELECT id FROM t218_sub)));

SELECT pg_temp.check_ok(3, 'HU-09 la subasta pendiente NO aparece en el catalogo',
    NOT EXISTS (SELECT 1 FROM auctions WHERE status IN ('ACTIVA','FINALIZADA') AND id = (SELECT id FROM t218_sub)));

-- =====================================================================
-- PASO 2 - HU-07: el ADMIN rechaza (ronda 1, version 1)
-- =====================================================================
SELECT pg_temp.check_ok(4, 'Rechazo sin motivo valido (menos de 10 caracteres) es bloqueado',
    pg_temp.is_rejected(format(
        'INSERT INTO moderation_reviews (auction_id, admin_id, review_round, reviewed_version, decision, reason)
         VALUES (%s, %s, 1, 1, ''RECHAZAR'', ''corto'')',
        (SELECT id FROM t218_sub), (SELECT admin FROM t218_ids))));

DO $$
DECLARE v_id BIGINT := (SELECT id FROM t218_sub); v_admin BIGINT := (SELECT admin FROM t218_ids);
BEGIN
    PERFORM 1 FROM auctions WHERE id = v_id FOR UPDATE;            -- findByIdForUpdate
    UPDATE auctions SET status = 'RECHAZADA', rejected_content_version = content_version,
                        updated_at = clock_timestamp()
     WHERE id = v_id AND status = 'PENDIENTE_REVISION';            -- Auction.reject()
    INSERT INTO moderation_reviews (auction_id, admin_id, review_round, reviewed_version, decision, reason)
    VALUES (v_id, v_admin, 1, 1, 'RECHAZAR', 'Falta indicar la talla exacta y el estado de los frenos.');
    INSERT INTO auction_status_events (auction_id, actor_user_id, event_type, from_status, to_status, notes)
    VALUES (v_id, v_admin, 'RECHAZADA', 'PENDIENTE_REVISION', 'RECHAZADA',
            'Falta indicar la talla exacta y el estado de los frenos.');
END $$;

SELECT pg_temp.check_ok(5, 'HU-07 rechazo guardado: estado RECHAZADA y version rechazada = 1',
    (SELECT status = 'RECHAZADA' AND rejected_content_version = 1
       FROM auctions WHERE id = (SELECT id FROM t218_sub)));

SELECT pg_temp.check_ok(6, 'Segunda decision en la misma ronda 1 es bloqueada (UNIQUE)',
    pg_temp.is_rejected(format(
        'INSERT INTO moderation_reviews (auction_id, admin_id, review_round, reviewed_version, decision)
         VALUES (%s, %s, 1, 1, ''APROBAR'')',
        (SELECT id FROM t218_sub), (SELECT admin FROM t218_ids))));

SELECT pg_temp.check_ok(7, 'HU-09 la subasta rechazada NO aparece en el catalogo',
    NOT EXISTS (SELECT 1 FROM auctions WHERE status IN ('ACTIVA','FINALIZADA') AND id = (SELECT id FROM t218_sub)));

-- =====================================================================
-- PASO 3 - HU-06 / HU-08: el usuario corrige y reenvia
-- =====================================================================
SELECT pg_temp.check_ok(8, 'Reenvio sin cambios no es posible (version actual = version rechazada)',
    (SELECT content_version <= rejected_content_version FROM auctions WHERE id = (SELECT id FROM t218_sub)));

-- Editar (Auction.applyRejectedEdit): cambia contenido y sube content_version
UPDATE auctions
   SET title = 'Bicicleta de ruta talla M T2-18',
       description = 'Bicicleta talla M (54 cm), frenos revisados en noviembre, poco uso',
       category_id = (SELECT cat2 FROM t218_ids),
       starting_price = 420000,
       duration_hours = 48,
       content_version = content_version + 1,
       updated_at = clock_timestamp()
 WHERE id = (SELECT id FROM t218_sub) AND status = 'RECHAZADA';

SELECT pg_temp.check_ok(9, 'HU-06 edicion guardada: version de contenido sube a 2, sigue RECHAZADA',
    (SELECT content_version = 2 AND rejected_content_version = 1 AND status = 'RECHAZADA'
            AND duration_hours = 48 AND starting_price = 420000
       FROM auctions WHERE id = (SELECT id FROM t218_sub)));

-- Reenviar (Auction.markResubmitted): vuelve a pendiente y sube la ronda
UPDATE auctions
   SET status = 'PENDIENTE_REVISION', review_round = review_round + 1, updated_at = clock_timestamp()
 WHERE id = (SELECT id FROM t218_sub) AND status = 'RECHAZADA'
   AND content_version > rejected_content_version;

SELECT pg_temp.check_ok(10, 'HU-08 reenvio: vuelve a PENDIENTE_REVISION en ronda 2',
    (SELECT status = 'PENDIENTE_REVISION' AND review_round = 2 AND content_version = 2
       FROM auctions WHERE id = (SELECT id FROM t218_sub)));

SELECT pg_temp.check_ok(11, 'HU-09 la subasta reenviada (pendiente) NO aparece en el catalogo',
    NOT EXISTS (SELECT 1 FROM auctions WHERE status IN ('ACTIVA','FINALIZADA') AND id = (SELECT id FROM t218_sub)));

-- =====================================================================
-- PASO 4 - HU-07: el ADMIN aprueba la ronda 2
-- =====================================================================
SELECT pg_temp.check_ok(12, 'Activar sin fechas de aprobacion es bloqueado (CHECK de fechas)',
    pg_temp.is_rejected(format(
        'UPDATE auctions SET status = ''ACTIVA'' WHERE id = %s', (SELECT id FROM t218_sub))));

DO $$
DECLARE v_id BIGINT := (SELECT id FROM t218_sub); v_admin BIGINT := (SELECT admin FROM t218_ids);
        v_now TIMESTAMPTZ := clock_timestamp();
BEGIN
    PERFORM 1 FROM auctions WHERE id = v_id FOR UPDATE;            -- findByIdForUpdate
    UPDATE auctions SET status = 'ACTIVA', approved_at = v_now, starts_at = v_now,
                        ends_at = v_now + make_interval(hours => duration_hours),
                        updated_at = v_now
     WHERE id = v_id AND status = 'PENDIENTE_REVISION';            -- Auction.approve()
    INSERT INTO moderation_reviews (auction_id, admin_id, review_round, reviewed_version, decision)
    VALUES (v_id, v_admin, 2, 2, 'APROBAR');
    INSERT INTO auction_status_events (auction_id, actor_user_id, event_type, from_status, to_status)
    VALUES (v_id, v_admin, 'APROBADA', 'PENDIENTE_REVISION', 'ACTIVA');
END $$;

SELECT pg_temp.check_ok(13, 'HU-07 aprobacion: ACTIVA con approved_at, starts_at y ends_at = inicio + 48 h',
    (SELECT status = 'ACTIVA' AND approved_at IS NOT NULL
            AND ends_at = starts_at + interval '48 hours'
       FROM auctions WHERE id = (SELECT id FROM t218_sub)));

SELECT pg_temp.check_ok(14, 'Segunda decision en la ronda 2 es bloqueada (UNIQUE)',
    pg_temp.is_rejected(format(
        'INSERT INTO moderation_reviews (auction_id, admin_id, review_round, reviewed_version, decision, reason)
         VALUES (%s, %s, 2, 2, ''RECHAZAR'', ''Decision duplicada de prueba'')',
        (SELECT id FROM t218_sub), (SELECT admin FROM t218_ids))));

-- =====================================================================
-- PASO 5 - HU-09: catalogo publico (misma consulta que findPage)
-- =====================================================================
SELECT pg_temp.check_ok(15, 'HU-09 la subasta aprobada SI aparece en el catalogo con el contenido corregido',
    EXISTS (SELECT 1 FROM auctions
             WHERE status IN ('ACTIVA','FINALIZADA') AND id = (SELECT id FROM t218_sub)
               AND title = 'Bicicleta de ruta talla M T2-18'));

SELECT pg_temp.check_ok(16, 'Cero filtraciones: ninguna subasta PENDIENTE o RECHAZADA en el catalogo',
    NOT EXISTS (SELECT 1 FROM auctions
                 WHERE status IN ('ACTIVA','FINALIZADA')
                   AND status IN ('PENDIENTE_REVISION','RECHAZADA'))
    AND (SELECT count(*) FROM auctions WHERE status IN ('ACTIVA','FINALIZADA')
           AND title IN ('Control pendiente T2-18','Control rechazada T2-18')) = 0);

SELECT pg_temp.check_ok(17, 'La bandeja ADMIN ya no muestra la subasta aprobada; si muestra la de control',
    NOT EXISTS (SELECT 1 FROM auctions WHERE status = 'PENDIENTE_REVISION' AND id = (SELECT id FROM t218_sub))
    AND EXISTS (SELECT 1 FROM auctions WHERE status = 'PENDIENTE_REVISION' AND title = 'Control pendiente T2-18'));

-- =====================================================================
-- PASO 6 - Inspeccion de registros (auditoria)
-- =====================================================================
SELECT pg_temp.check_ok(18, 'Historial de decisiones: ronda 1 RECHAZAR (v1) y ronda 2 APROBAR (v2)',
    (SELECT string_agg(review_round || ':' || reviewed_version || ':' || decision, ',' ORDER BY review_round)
       FROM moderation_reviews WHERE auction_id = (SELECT id FROM t218_sub)) = '1:1:RECHAZAR,2:2:APROBAR');

SELECT pg_temp.check_ok(19, 'Eventos de estado: RECHAZADA y luego APROBADA',
    (SELECT string_agg(event_type, ',' ORDER BY id)
       FROM auction_status_events WHERE auction_id = (SELECT id FROM t218_sub)) = 'RECHAZADA,APROBADA');

SELECT pg_temp.check_ok(20, 'La auditoria no se puede borrar ni modificar (append-only)',
    pg_temp.is_rejected(format('DELETE FROM moderation_reviews WHERE auction_id = %s', (SELECT id FROM t218_sub)))
    AND pg_temp.is_rejected(format('UPDATE auction_status_events SET notes = ''x'' WHERE auction_id = %s', (SELECT id FROM t218_sub))));

-- Registros para la evidencia
\echo
\echo '--- Subasta del flujo (estado final) ---'
SELECT id, status, review_round, content_version, rejected_content_version,
       duration_hours, starting_price, approved_at IS NOT NULL AS aprobada,
       ends_at - starts_at AS duracion
  FROM auctions WHERE id = (SELECT id FROM t218_sub);

\echo '--- moderation_reviews ---'
SELECT review_round, reviewed_version, decision, reason
  FROM moderation_reviews WHERE auction_id = (SELECT id FROM t218_sub) ORDER BY review_round;

\echo '--- auction_status_events ---'
SELECT event_type, from_status, to_status, notes
  FROM auction_status_events WHERE auction_id = (SELECT id FROM t218_sub) ORDER BY id;

\echo '--- Catalogo publico (consulta de AuctionRepository.findPage) ---'
SELECT a.id, a.title, a.status, c.name AS categoria
  FROM auctions a JOIN categories c ON c.id = a.category_id
 WHERE a.status IN ('ACTIVA','FINALIZADA')
 ORDER BY a.created_at DESC, a.id DESC;

\echo '--- Bandeja de pendientes ADMIN ---'
SELECT id, title, status, review_round FROM auctions
 WHERE status = 'PENDIENTE_REVISION' ORDER BY created_at;

\echo '--- Resumen ---'
SELECT 'T2-18: ' || count(*) FILTER (WHERE ok) || ' de ' || count(*) || ' pruebas exitosas' AS resultado
  FROM t218_resultados;

ROLLBACK;
