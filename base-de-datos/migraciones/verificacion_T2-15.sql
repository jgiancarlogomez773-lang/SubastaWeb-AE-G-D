-- SubastaWeb v4 - T2-15
-- Verificacion de la migracion V4 de auditoria.
-- Ejecutar en PostgreSQL despues de aplicar las migraciones.
-- Las operaciones bloqueadas deben producir errores esperados.

-- 1. Verificar migracion aplicada.
SELECT version, description, success
FROM flyway_schema_history
WHERE version = '4';

-- 2. Verificar existencia de las tablas.
SELECT table_name
FROM information_schema.tables
WHERE table_schema = 'public'
  AND table_name IN (
      'moderation_reviews',
      'auction_status_events'
  )
ORDER BY table_name;

-- 3. Verificar restricciones y llaves foraneas.
SELECT
    conrelid::regclass AS tabla,
    conname AS restriccion,
    pg_get_constraintdef(oid) AS definicion
FROM pg_constraint
WHERE conrelid IN (
    'moderation_reviews'::regclass,
    'auction_status_events'::regclass
)
ORDER BY tabla, restriccion;

-- 4. Verificar indices.
SELECT tablename, indexname, indexdef
FROM pg_indexes
WHERE schemaname = 'public'
  AND tablename IN (
      'moderation_reviews',
      'auction_status_events'
  )
ORDER BY tablename, indexname;

-- 5. Verificar triggers de auditoria.
SELECT
    tgrelid::regclass AS tabla,
    tgname AS trigger,
    tgenabled AS habilitado,
    pg_get_triggerdef(oid) AS definicion
FROM pg_trigger
WHERE NOT tgisinternal
  AND tgrelid IN (
      'moderation_reviews'::regclass,
      'auction_status_events'::regclass
  );

-- 6. Verificar proteccion append-only.
-- Cada operacion debe producir un error de auditoria.

UPDATE moderation_reviews
SET reason = reason
WHERE FALSE;

DELETE FROM moderation_reviews
WHERE FALSE;

UPDATE auction_status_events
SET notes = notes
WHERE FALSE;

DELETE FROM auction_status_events
WHERE FALSE;

BEGIN;
TRUNCATE moderation_reviews;
ROLLBACK;

BEGIN;
TRUNCATE auction_status_events;
ROLLBACK;

-- 7. Verificar que el historial sigue siendo consultable.
SELECT COUNT(*) AS total_reviews
FROM moderation_reviews;

SELECT COUNT(*) AS total_events
FROM auction_status_events;