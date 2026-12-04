-- =====================================================================
-- T3-17 - Verificacion despues de la prueba de pujas simultaneas
-- Solo lee datos. Ejecutar despues de fixtures_pujas_T3-17.sql y pgbench.
-- Uso:  psql -d subastaweb_prueba -f verificacion_T3-17.sql
-- =====================================================================

\set ON_ERROR_STOP on
\pset pager off
BEGIN;

CREATE TEMP TABLE t317_resultados (n INT PRIMARY KEY, prueba TEXT NOT NULL, ok BOOLEAN NOT NULL) ON COMMIT DROP;

CREATE FUNCTION pg_temp.check_ok(p_n INT, p_prueba TEXT, p_ok BOOLEAN) RETURNS VOID
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO t317_resultados VALUES (p_n, p_prueba, COALESCE(p_ok, false));
    RAISE NOTICE '% %: %', CASE WHEN COALESCE(p_ok, false) THEN 'OK   ' ELSE 'FALLO' END, p_n, p_prueba;
END $$;

CREATE TEMP VIEW t317_subasta AS
SELECT id FROM auctions WHERE title = 'Concurrencia T3-17';

CREATE TEMP VIEW t317_ofertas AS
SELECT b.*, lag(b.amount) OVER (ORDER BY b.id) AS anterior
  FROM bids b WHERE b.auction_id = (SELECT id FROM t317_subasta);

SELECT pg_temp.check_ok(1, 'Se registraron al menos 20 solicitudes de puja simultaneas',
    (SELECT count(*) FROM pruebas_t317.intentos) >= 20);

SELECT pg_temp.check_ok(2, 'Hubo pujas aceptadas y pujas rechazadas por la carrera',
    EXISTS (SELECT 1 FROM pruebas_t317.intentos WHERE resultado = 'ACEPTADA')
    AND EXISTS (SELECT 1 FROM pruebas_t317.intentos WHERE resultado = 'RECHAZADA'));

SELECT pg_temp.check_ok(3, 'Cada rechazo tiene un motivo esperado (BID_TOO_LOW o 40001 reintentable)',
    NOT EXISTS (SELECT 1 FROM pruebas_t317.intentos
                 WHERE resultado = 'RECHAZADA'
                   AND codigo NOT LIKE '23514 BID_TOO_LOW%'
                   AND codigo NOT LIKE '40001 %'));

SELECT pg_temp.check_ok(4, 'Toda puja aceptada en el registro existe en bids con el mismo monto',
    NOT EXISTS (SELECT 1 FROM pruebas_t317.intentos i
                 WHERE i.resultado = 'ACEPTADA'
                   AND NOT EXISTS (SELECT 1 FROM bids b WHERE b.id = i.bid_id AND b.amount = i.monto)));

SELECT pg_temp.check_ok(5, 'Ninguna puja rechazada quedo guardada en bids',
    (SELECT count(*) FROM bids WHERE auction_id = (SELECT id FROM t317_subasta))
    = 3 + (SELECT count(*) FROM pruebas_t317.intentos WHERE resultado = 'ACEPTADA'));

SELECT pg_temp.check_ok(6, 'Sin importes repetidos: no hay dos ofertas con el mismo monto',
    (SELECT count(*) = count(DISTINCT amount) FROM t317_ofertas));

SELECT pg_temp.check_ok(7, 'Sin importes contradictorios: cada oferta supera a la anterior en >= 1000',
    NOT EXISTS (SELECT 1 FROM t317_ofertas WHERE anterior IS NOT NULL AND amount < anterior + 1000));

SELECT pg_temp.check_ok(8, 'El orden de llegada (placed_at) coincide con el orden de importes',
    NOT EXISTS (SELECT 1 FROM t317_ofertas o1 JOIN t317_ofertas o2
                    ON o2.placed_at > o1.placed_at AND o2.amount <= o1.amount));

SELECT pg_temp.check_ok(9, 'El precio lider es la ultima oferta aceptada',
    (SELECT max(amount) FROM t317_ofertas)
    = (SELECT amount FROM t317_ofertas ORDER BY id DESC LIMIT 1));

SELECT pg_temp.check_ok(10, 'Consulta de control: ninguna puja del vendedor',
    NOT EXISTS (SELECT 1 FROM bids b JOIN auctions a ON a.id = b.auction_id WHERE a.seller_id = b.bidder_id));

SELECT pg_temp.check_ok(11, 'Consulta de control: ninguna puja en o despues de ends_at',
    NOT EXISTS (SELECT 1 FROM bids b JOIN auctions a ON a.id = b.auction_id
                 WHERE a.ends_at IS NOT NULL AND b.placed_at >= a.ends_at));

\echo
\echo '--- Resumen de intentos ---'
SELECT aislamiento, resultado, split_part(coalesce(codigo, '-'), ':', 1) AS motivo, count(*) AS intentos
  FROM pruebas_t317.intentos
 GROUP BY 1, 2, 3 ORDER BY 1, 2, 3;

\echo '--- Ultimas 10 ofertas aceptadas ---'
SELECT id, bidder_id, amount, amount - anterior AS diferencia, placed_at
  FROM t317_ofertas ORDER BY id DESC LIMIT 10;

\echo '--- Ejemplo de carrera: mismo precio visto, solo uno gana ---'
SELECT lider_visto, monto, resultado, split_part(coalesce(codigo, '-'), ':', 1) AS motivo, count(*) AS clientes
  FROM pruebas_t317.intentos
 WHERE lider_visto = (SELECT lider_visto FROM pruebas_t317.intentos
                       GROUP BY lider_visto HAVING count(*) > 1 ORDER BY count(*) DESC, lider_visto LIMIT 1)
 GROUP BY 1, 2, 3, 4;

\echo '--- Resumen ---'
SELECT 'T3-17: ' || count(*) FILTER (WHERE ok) || ' de ' || count(*) || ' pruebas exitosas' AS resultado
  FROM t317_resultados;

ROLLBACK;
