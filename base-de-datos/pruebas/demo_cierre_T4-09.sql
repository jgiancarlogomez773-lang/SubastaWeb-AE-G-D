-- Solo para psql en una base desechable de demostración con V1-V6.
-- Requiere tres cuentas USER de prueba creadas desde la aplicación.
-- Insertar exclusivamente lotes nuevos. No cambia plazos ni datos anteriores.
\set ON_ERROR_STOP on
BEGIN;
SET LOCAL search_path TO public;
DO $guard$
BEGIN
    IF current_database() <> 'subastaweb_demo_cierre'
       OR inet_server_addr() IS DISTINCT FROM '127.0.0.1'::inet THEN
        RAISE EXCEPTION 'Se requiere subastaweb_demo_cierre en loopback IPv4';
    END IF;
    IF (SELECT count(*) FROM users WHERE role = 'USER') < 3
       OR NOT EXISTS (SELECT FROM categories WHERE is_active) THEN
        RAISE EXCEPTION 'Se requieren tres usuarios USER y una categoría activa';
    END IF;
END
$guard$;

CREATE TEMP TABLE lotes_demo ON COMMIT DROP AS
WITH plazos(escenario, plazo) AS (
    VALUES ('A', interval '90 seconds'), ('B', interval '120 seconds'), ('C', interval '30 minutes')
), reloj AS MATERIALIZED (SELECT clock_timestamp() AS inicio),
nuevos AS (
    INSERT INTO auctions (seller_id, category_id, title, description, starting_price,
                          duration_hours, status, approved_at, starts_at, ends_at)
    SELECT (SELECT min(id) FROM users WHERE role = 'USER'),
           (SELECT min(id) FROM categories WHERE is_active),
           'Demo cierre ' || escenario, 'Artículo nuevo de prueba de cierre', 60000, 24, 'ACTIVA',
           inicio + plazo - interval '24 hours', inicio + plazo - interval '24 hours', inicio + plazo
    FROM plazos CROSS JOIN reloj
    RETURNING id, title, ends_at
)
SELECT right(title, 1) AS escenario, id, ends_at FROM nuevos;

-- El trigger V6 fija placed_at y valida las dos pujas de A y la oferta de control de C.
INSERT INTO bids (auction_id, bidder_id, amount)
SELECT id, (SELECT id FROM users WHERE role = 'USER' ORDER BY id OFFSET 1 LIMIT 1), 60000
FROM lotes_demo WHERE escenario IN ('A', 'C');

INSERT INTO bids (auction_id, bidder_id, amount)
SELECT id, (SELECT id FROM users WHERE role = 'USER' ORDER BY id OFFSET 2 LIMIT 1), 65000
FROM lotes_demo WHERE escenario = 'A';

SELECT escenario, id, ends_at,
       '/subastas/' || id || '/resultado' AS vista,
       '/api/v1/auctions/' || id || '/result' AS api
FROM lotes_demo ORDER BY escenario;
COMMIT;
