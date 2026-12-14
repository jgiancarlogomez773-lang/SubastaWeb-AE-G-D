-- =====================================================================
-- T4-16 - Control positivo de la auditoria
-- Demuestra que auditoria_integridad_T4-16.sql SI detecta errores:
-- dentro de una transaccion que termina en ROLLBACK, se desactivan las
-- protecciones y se dañan datos a proposito; la auditoria debe marcarlos.
--
-- Solo en una base de PRUEBAS con las semillas de T4-15 (necesita la
-- subasta 'Portatil Lenovo ThinkPad T480 [DEMO]'). Debe ejecutarlo el dueño
-- de las tablas (por ejemplo postgres). No deja ningun cambio.
--   psql -d subastaweb_demo -f control_positivo_T4-16.sql
-- =====================================================================

\set ON_ERROR_STOP on
BEGIN;

ALTER TABLE bids DISABLE TRIGGER trg_bids_enforce_rules;
ALTER TABLE auction_status_events DISABLE TRIGGER trg_auction_status_events_append_only;

-- Error 1: el ganador pasa a ser una oferta que NO es la mayor (control 2)
UPDATE auctions
   SET winning_bid_id = (SELECT b.id FROM bids b JOIN auctions a ON a.id = b.auction_id
                          WHERE a.title = 'Portatil Lenovo ThinkPad T480 [DEMO]' ORDER BY b.amount LIMIT 1)
 WHERE title = 'Portatil Lenovo ThinkPad T480 [DEMO]';

-- Error 2: una puja tardia despues del cierre (controles 5 y 9)
INSERT INTO bids (auction_id, bidder_id, amount, placed_at)
SELECT a.id, (SELECT id FROM users WHERE email = 'comprador2.demo@example.test'), 5000, clock_timestamp()
  FROM auctions a WHERE a.title = 'Portatil Lenovo ThinkPad T480 [DEMO]';

-- Error 3: el job "cierra dos veces" (control 14)
INSERT INTO auction_status_events (auction_id, actor_user_id, event_type, from_status, to_status, notes)
SELECT id, NULL, 'FINALIZADA', 'ACTIVA', 'FINALIZADA', 'Cierre duplicado (control positivo)'
  FROM auctions WHERE title = 'Lampara de escritorio vintage [DEMO]';

\echo 'Datos dañados a proposito. La auditoria debe marcar los controles 2, 5, 9, 14 y 18:'
\ir auditoria_integridad_T4-16.sql

ROLLBACK;
\echo 'ROLLBACK: la base quedo exactamente como estaba.'
