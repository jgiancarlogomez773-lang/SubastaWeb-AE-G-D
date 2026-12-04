-- =====================================================================
-- T3-17 - Borra los datos de la prueba de concurrencia
-- Solo en la base de pruebas. Debe ejecutarlo el dueno de las tablas
-- (por ejemplo postgres), porque las ofertas son inmutables y aqui se
-- desactiva ese trigger un momento, solo dentro de esta transaccion.
-- =====================================================================

\set ON_ERROR_STOP on
BEGIN;

ALTER TABLE bids DISABLE TRIGGER trg_bids_immutable;

-- Si una prueba cerro la subasta con ganador, se quita antes de borrar ofertas
UPDATE auctions SET winning_bid_id = NULL WHERE title = 'Concurrencia T3-17';

DELETE FROM bids
 WHERE auction_id IN (SELECT id FROM auctions WHERE title = 'Concurrencia T3-17');

DELETE FROM auctions WHERE title = 'Concurrencia T3-17';

DELETE FROM users
 WHERE email IN ('vendedor.t317@example.test', 'comprador1.t317@example.test', 'comprador2.t317@example.test');

ALTER TABLE bids ENABLE TRIGGER trg_bids_immutable;

DROP SCHEMA IF EXISTS pruebas_t317 CASCADE;

COMMIT;

\echo 'Datos de la prueba T3-17 borrados.'
