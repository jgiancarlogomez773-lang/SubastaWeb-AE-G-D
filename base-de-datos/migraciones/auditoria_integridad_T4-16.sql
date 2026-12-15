-- =====================================================================
-- T4-16 - Auditoria de integridad: ganador, fechas y cierre (HU-14)
-- Responsable: Tolo-33 (D08)
--
-- Checklist SQL de SOLO LECTURA. Se puede correr en cualquier base
-- (demo, pruebas o la de la presentacion) sin cambiar datos.
--   psql -d subastaweb_demo -f auditoria_integridad_T4-16.sql
--
-- Cada control cuenta filas inconsistentes. Severidad:
--   P0 = bloquea el release (resultado incorrecto o datos corruptos)
--   P1 = revisar antes de la demo (no cambia el ganador)
-- Criterio de salida: P0 con 0 inconsistencias.
-- =====================================================================

\set ON_ERROR_STOP on
\pset pager off

CREATE TEMP TABLE t416 (
    n INT PRIMARY KEY,
    severidad TEXT NOT NULL,
    control TEXT NOT NULL,
    inconsistencias BIGINT NOT NULL
);

-- ---------------------------------------------------------------------
-- Ganador
-- ---------------------------------------------------------------------
INSERT INTO t416 SELECT 1, 'P0', 'El ganador pertenece a la misma subasta',
  count(*) FROM auctions a JOIN bids b ON b.id = a.winning_bid_id WHERE b.auction_id <> a.id;

INSERT INTO t416 SELECT 2, 'P0', 'El ganador es la mejor oferta (mayor importe; empate: la primera)',
  count(*) FROM auctions a
  WHERE a.status = 'FINALIZADA'
    AND a.winning_bid_id IS DISTINCT FROM (
        SELECT b.id FROM bids b
         WHERE b.auction_id = a.id AND b.placed_at < a.ends_at
         ORDER BY b.amount DESC, b.placed_at ASC, b.id ASC LIMIT 1);

INSERT INTO t416 SELECT 3, 'P0', 'FINALIZADA con ofertas pero sin ganador',
  count(*) FROM auctions a
  WHERE a.status = 'FINALIZADA' AND a.winning_bid_id IS NULL
    AND EXISTS (SELECT 1 FROM bids b WHERE b.auction_id = a.id);

INSERT INTO t416 SELECT 4, 'P0', 'Ganador en una subasta que no esta FINALIZADA (ganador anticipado)',
  count(*) FROM auctions WHERE winning_bid_id IS NOT NULL AND status <> 'FINALIZADA';

-- ---------------------------------------------------------------------
-- Fechas de las ofertas
-- ---------------------------------------------------------------------
INSERT INTO t416 SELECT 5, 'P0', 'Ofertas en o despues de ends_at (pujas tardias)',
  count(*) FROM bids b JOIN auctions a ON a.id = b.auction_id
  WHERE a.ends_at IS NOT NULL AND b.placed_at >= a.ends_at;

INSERT INTO t416 SELECT 6, 'P0', 'Ofertas antes de que la subasta empezara (starts_at)',
  count(*) FROM bids b JOIN auctions a ON a.id = b.auction_id
  WHERE a.starts_at IS NULL OR b.placed_at < a.starts_at;

INSERT INTO t416 SELECT 7, 'P0', 'Ofertas en subastas nunca aprobadas',
  count(*) FROM bids b JOIN auctions a ON a.id = b.auction_id WHERE a.approved_at IS NULL;

INSERT INTO t416 SELECT 8, 'P0', 'Ofertas del propio vendedor',
  count(*) FROM bids b JOIN auctions a ON a.id = b.auction_id WHERE a.seller_id = b.bidder_id;

INSERT INTO t416 SELECT 9, 'P0', 'Ofertas que no superan a la anterior por el incremento minimo',
  count(*) FROM (
      SELECT b.amount, a.min_increment, a.starting_price,
             lag(b.amount) OVER (PARTITION BY b.auction_id ORDER BY b.placed_at, b.id) AS anterior
        FROM bids b JOIN auctions a ON a.id = b.auction_id) x
  WHERE (x.anterior IS NULL AND x.amount < x.starting_price)
     OR (x.anterior IS NOT NULL AND x.amount < x.anterior::numeric + x.min_increment::numeric);

-- ---------------------------------------------------------------------
-- Fechas de la subasta y cierre
-- ---------------------------------------------------------------------
INSERT INTO t416 SELECT 10, 'P0', 'FINALIZADA sin closed_at o cerrada antes de ends_at',
  count(*) FROM auctions
  WHERE status = 'FINALIZADA' AND (closed_at IS NULL OR ends_at IS NULL OR closed_at < ends_at);

INSERT INTO t416 SELECT 11, 'P0', 'ACTIVA o FINALIZADA sin fechas de aprobacion completas',
  count(*) FROM auctions
  WHERE status IN ('ACTIVA', 'FINALIZADA')
    AND (approved_at IS NULL OR starts_at IS NULL OR ends_at IS NULL OR ends_at <= starts_at);

INSERT INTO t416 SELECT 12, 'P1', 'ends_at distinto de starts_at + duration_hours',
  count(*) FROM auctions
  WHERE ends_at IS NOT NULL AND starts_at IS NOT NULL
    AND ends_at <> starts_at + make_interval(hours => duration_hours);

INSERT INTO t416 SELECT 13, 'P1', 'ACTIVA vencida hace mas de 5 minutos sin cerrar (job atrasado)',
  count(*) FROM auctions WHERE status = 'ACTIVA' AND ends_at < clock_timestamp() - interval '5 minutes';

-- ---------------------------------------------------------------------
-- Idempotencia del job y auditoria
-- ---------------------------------------------------------------------
INSERT INTO t416 SELECT 14, 'P0', 'FINALIZADA sin exactamente un evento FINALIZADA (job no idempotente)',
  count(*) FROM auctions a
  WHERE a.status = 'FINALIZADA'
    AND (SELECT count(*) FROM auction_status_events e
          WHERE e.auction_id = a.id AND e.event_type = 'FINALIZADA') <> 1;

INSERT INTO t416 SELECT 15, 'P0', 'Evento FINALIZADA en una subasta que no esta FINALIZADA',
  count(*) FROM auction_status_events e JOIN auctions a ON a.id = e.auction_id
  WHERE e.event_type = 'FINALIZADA' AND a.status <> 'FINALIZADA';

INSERT INTO t416 SELECT 16, 'P1', 'Subasta aprobada sin decision APROBAR en moderation_reviews',
  count(*) FROM auctions a
  WHERE a.approved_at IS NOT NULL
    AND NOT EXISTS (SELECT 1 FROM moderation_reviews r WHERE r.auction_id = a.id AND r.decision = 'APROBAR');

INSERT INTO t416 SELECT 17, 'P1', 'Rondas de revision mayores a la ronda actual de la subasta',
  count(*) FROM moderation_reviews r JOIN auctions a ON a.id = r.auction_id WHERE r.review_round > a.review_round;

-- ---------------------------------------------------------------------
-- Protecciones de la base de datos activas
-- ---------------------------------------------------------------------
INSERT INTO t416 SELECT 18, 'P0', 'Triggers de proteccion faltantes o desactivados (4 esperados)',
  4 - count(*) FROM pg_trigger
  WHERE NOT tgisinternal AND tgenabled = 'O'
    AND tgname IN ('trg_bids_enforce_rules', 'trg_bids_immutable',
                   'trg_moderation_reviews_append_only', 'trg_auction_status_events_append_only');

INSERT INTO t416 SELECT 19, 'P0', 'Restricciones de ganador y fechas faltantes (5 esperadas)',
  5 - count(*) FROM pg_constraint
  WHERE conname IN ('fk_auction_winning_bid_same_auction', 'ck_auctions_winner_closed',
                    'ck_auctions_closed', 'ck_auctions_dates_order', 'ck_auctions_approval_dates');

INSERT INTO t416 SELECT 20, 'P0', 'Migraciones V1 a V8 aplicadas con exito en flyway_schema_history',
  8 - count(DISTINCT version) FROM flyway_schema_history
  WHERE success AND version IN ('1', '2', '3', '4', '5', '6', '7', '8');

-- ---------------------------------------------------------------------
-- Resultado
-- ---------------------------------------------------------------------
\echo
\echo '=== Checklist T4-16 ==='
SELECT n, severidad, control, inconsistencias,
       CASE WHEN inconsistencias = 0 THEN 'OK' ELSE 'REVISAR' END AS estado
  FROM t416 ORDER BY n;

\echo '=== Datos auditados ==='
SELECT (SELECT count(*) FROM auctions) AS subastas,
       (SELECT count(*) FROM auctions WHERE status = 'FINALIZADA') AS finalizadas,
       (SELECT count(*) FROM auctions WHERE status = 'FINALIZADA' AND winning_bid_id IS NOT NULL) AS con_ganador,
       (SELECT count(*) FROM auctions WHERE status = 'FINALIZADA' AND winning_bid_id IS NULL) AS sin_ofertas,
       (SELECT count(*) FROM bids) AS ofertas;

\echo '=== Resultado ==='
SELECT 'T4-16: P0 con ' || coalesce(sum(inconsistencias) FILTER (WHERE severidad = 'P0'), 0)
       || ' inconsistencias (' || count(*) FILTER (WHERE severidad = 'P0') || ' controles); P1 con '
       || coalesce(sum(inconsistencias) FILTER (WHERE severidad = 'P1'), 0) || ' (' || count(*) FILTER (WHERE severidad = 'P1') || ' controles) -> '
       || CASE WHEN coalesce(sum(inconsistencias) FILTER (WHERE severidad = 'P0'), 0) = 0 THEN 'APROBADO' ELSE 'NO APROBADO' END AS resultado
  FROM t416;

DROP TABLE t416;
