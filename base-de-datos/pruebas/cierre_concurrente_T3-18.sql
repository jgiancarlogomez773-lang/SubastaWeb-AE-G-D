-- =====================================================================
-- T3-18 - Doble cierre simultaneo (varios workers a la vez)
-- Solo en una base de PRUEBAS con V1 a V6. Tres modos:
--
--   1) preparar:   psql -d subastaweb_prueba -f cierre_concurrente_T3-18.sql
--   2) esperar 3 s y lanzar 10 workers x 3 ejecuciones:
--        pgbench -n -c 10 -j 4 -t 3 -f cierre_T3-18.pgbench subastaweb_prueba
--   3) verificar:  psql -d subastaweb_prueba -v verificar=1 -f cierre_concurrente_T3-18.sql
--   4) limpiar:    psql -d subastaweb_prueba -v limpiar=1  -f cierre_concurrente_T3-18.sql
--      (como dueno de las tablas, p. ej. postgres)
-- =====================================================================

\set ON_ERROR_STOP on
\pset pager off

\if :{?limpiar}
BEGIN;
ALTER TABLE bids DISABLE TRIGGER trg_bids_immutable;
ALTER TABLE auction_status_events DISABLE TRIGGER trg_auction_status_events_append_only;
UPDATE auctions SET winning_bid_id = NULL WHERE title = 'Cierre concurrente T3-18';
DELETE FROM auction_status_events WHERE auction_id IN (SELECT id FROM auctions WHERE title = 'Cierre concurrente T3-18');
DELETE FROM bids WHERE auction_id IN (SELECT id FROM auctions WHERE title = 'Cierre concurrente T3-18');
DELETE FROM auctions WHERE title = 'Cierre concurrente T3-18';
DELETE FROM users WHERE email IN ('vendedor.t318c@example.test', 'comprador.t318c@example.test');
ALTER TABLE bids ENABLE TRIGGER trg_bids_immutable;
ALTER TABLE auction_status_events ENABLE TRIGGER trg_auction_status_events_append_only;
DROP SCHEMA IF EXISTS pruebas_t318 CASCADE;
COMMIT;
\echo 'Datos del cierre concurrente T3-18 borrados.'

\elif :{?verificar}
\echo '--- Verificacion del doble cierre simultaneo ---'
SELECT count(*)                                  AS ejecuciones_del_job,
       count(*) FILTER (WHERE cerradas = 1)      AS ejecuciones_que_cerraron,
       count(*) FILTER (WHERE cerradas = 0)      AS ejecuciones_sin_efecto
  FROM pruebas_t318.ejecuciones;

SELECT CASE WHEN
         (SELECT count(*) FROM pruebas_t318.ejecuciones) >= 20
     AND (SELECT count(*) FROM pruebas_t318.ejecuciones WHERE cerradas = 1) = 1
     AND (SELECT count(*) FROM auction_status_events e JOIN auctions a ON a.id = e.auction_id
           WHERE a.title = 'Cierre concurrente T3-18' AND e.event_type = 'FINALIZADA') = 1
     AND (SELECT status = 'FINALIZADA' AND b.amount = 30000
            FROM auctions a JOIN bids b ON b.id = a.winning_bid_id
           WHERE a.title = 'Cierre concurrente T3-18')
       THEN 'T3-18 doble cierre simultaneo: OK (una sola transicion, un solo evento, ganador 30000)'
       ELSE 'T3-18 doble cierre simultaneo: FALLO' END AS resultado;

SELECT a.title, a.status, b.amount AS oferta_ganadora,
       (SELECT count(*) FROM auction_status_events e WHERE e.auction_id = a.id AND e.event_type = 'FINALIZADA') AS eventos_finalizada
  FROM auctions a LEFT JOIN bids b ON b.id = a.winning_bid_id
 WHERE a.title = 'Cierre concurrente T3-18';

\else
BEGIN;
CREATE SCHEMA pruebas_t318;
CREATE TABLE pruebas_t318.ejecuciones (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cerradas INT NOT NULL,
    registrado_en TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

INSERT INTO users (full_name, email, password_hash, role) VALUES
    ('Vendedor T3-18c',  'vendedor.t318c@example.test',  'hash-prueba', 'USER'),
    ('Comprador T3-18c', 'comprador.t318c@example.test', 'hash-prueba', 'USER');

INSERT INTO auctions (seller_id, category_id, title, description, starting_price, duration_hours,
                      status, approved_at, starts_at, ends_at)
SELECT (SELECT id FROM users WHERE email = 'vendedor.t318c@example.test'),
       (SELECT id FROM categories ORDER BY id LIMIT 1),
       'Cierre concurrente T3-18', 'Subasta que vence en 2 segundos para el doble cierre', 10000, 24,
       'ACTIVA', clock_timestamp(), clock_timestamp(), clock_timestamp() + interval '2 seconds';

INSERT INTO bids (auction_id, bidder_id, amount)
SELECT a.id, u.id, m FROM auctions a, users u, (VALUES (10000), (20000), (30000)) v(m)
 WHERE a.title = 'Cierre concurrente T3-18' AND u.email = 'comprador.t318c@example.test'
 ORDER BY m;

-- Mismo procedimiento de referencia que verificacion_T3-18.sql (job T3-14)
CREATE FUNCTION pruebas_t318.cerrar_vencidas() RETURNS INT
LANGUAGE plpgsql AS $$
DECLARE v_id BIGINT; v_winner BIGINT; v_n INT := 0;
BEGIN
    FOR v_id IN
        SELECT id FROM auctions
         WHERE status = 'ACTIVA' AND ends_at <= clock_timestamp()
           AND title = 'Cierre concurrente T3-18'        -- solo la subasta de esta prueba
         ORDER BY ends_at
           FOR UPDATE SKIP LOCKED
    LOOP
        SELECT id INTO v_winner FROM bids WHERE auction_id = v_id
         ORDER BY amount DESC, placed_at ASC, id ASC LIMIT 1;
        UPDATE auctions SET status = 'FINALIZADA', closed_at = clock_timestamp(),
               winning_bid_id = v_winner, updated_at = clock_timestamp()
         WHERE id = v_id AND status = 'ACTIVA';
        IF FOUND THEN
            INSERT INTO auction_status_events (auction_id, actor_user_id, event_type, from_status, to_status, notes)
            VALUES (v_id, NULL, 'FINALIZADA', 'ACTIVA', 'FINALIZADA', 'Oferta ganadora ' || v_winner);
            v_n := v_n + 1;
        END IF;
    END LOOP;
    INSERT INTO pruebas_t318.ejecuciones (cerradas) VALUES (v_n);
    RETURN v_n;
END $$;
COMMIT;
\echo 'Preparado: la subasta vence en 2 segundos. Espera 3 segundos y ejecuta pgbench.'
\endif
