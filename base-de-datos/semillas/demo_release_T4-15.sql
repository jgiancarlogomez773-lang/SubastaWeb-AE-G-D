-- =====================================================================
-- T4-15 - Semillas de demo para el release (HU-14)
-- Responsable: Tolo-33 (D08)
--
-- SOLO para una base de DEMO o de PRUEBAS nueva (por ejemplo
-- subastaweb_demo). No ejecutar en una base con datos reales.
--
-- Requisitos:
--   - Migraciones V1 a V8 aplicadas por Flyway (arrancar el backend una vez
--     apuntando a la base nueva).
--   - Pasar las claves de las cuentas de prueba como variables de psql:
--       psql -d subastaweb_demo -v clave_user=... -v clave_admin=... -f demo_release_T4-15.sql
--     (las claves no se guardan en Git; el script inicializar_demo_T4-15.ps1 las pide)
--
-- Crea (todo con correos @example.test, separados de cuentas reales):
--   Cuentas: admin.demo (ADMIN), usuario.demo (vendedor), comprador1.demo y comprador2.demo (USER)
--   Subastas, una por cada estado que se muestra en la demo:
--     D1 FINALIZADA con ganador        (3 ofertas, cerrada por el procedimiento del job)
--     D2 FINALIZADA sin ofertas        (ganador NULL -> "Sin ofertas")
--     D3 ACTIVA con ofertas            (para pujar en vivo, vence en 72 h)
--     D4 ACTIVA sin ofertas            (para la primera puja, vence en 48 h)
--     D5 PENDIENTE_REVISION            (para moderar en la demo)
--     D6 RECHAZADA con motivo          (para editar y reenviar en la demo)
--   Cada subasta tiene sus revisiones y eventos de auditoria coherentes.
--
-- Las ofertas pasan por el trigger de reglas de V6 (no se desactiva nada).
-- Tarda unos 4 segundos: espera a que D1 y D2 venzan para cerrarlas.
-- =====================================================================

\set ON_ERROR_STOP on
\pset pager off

\if :{?clave_user}
\else
    \echo 'Falta -v clave_user=... (clave de las cuentas USER de prueba)'
    DO $ BEGIN RAISE EXCEPTION 'Faltan variables obligatorias de demo'; END $;
\endif
\if :{?clave_admin}
\else
    \echo 'Falta -v clave_admin=... (clave de la cuenta ADMIN de prueba)'
    DO $ BEGIN RAISE EXCEPTION 'Faltan variables obligatorias de demo'; END $;
\endif

SELECT set_config('demo.clave_user',  :'clave_user',  false) AS _u \gset
SELECT set_config('demo.clave_admin', :'clave_admin', false) AS _a \gset



BEGIN;

DO $$
BEGIN
    IF (SELECT count(DISTINCT version) FROM flyway_schema_history WHERE version IN ('1','2','3','4','5','6','7','8') AND success) <> 8 THEN
        RAISE EXCEPTION 'La base no tiene las ocho migraciones requeridas. Arranca el backend una vez para que Flyway aplique V1 a V8.';
    END IF;
    IF current_database() !~ '^subastaweb_demo[a-zA-Z0-9_]*$' THEN
        RAISE EXCEPTION 'Solo se permite una base de demo.';
    END IF;
    IF EXISTS (SELECT 1 FROM users WHERE email <> 'admin.demo@example.test')
       OR EXISTS (SELECT 1 FROM auctions)
       OR EXISTS (SELECT 1 FROM bids) THEN
        RAISE EXCEPTION 'La base contiene datos previos. Usa una demo nueva.';
    END IF;
    IF EXISTS (SELECT 1 FROM auctions WHERE title LIKE '%[DEMO]%') THEN
        RAISE EXCEPTION 'Esta base ya tiene las semillas de demo. Usa una base nueva.';
    END IF;
    IF length(current_setting('demo.clave_user')) < 8 OR length(current_setting('demo.clave_admin')) < 8 THEN
        RAISE EXCEPTION 'Las claves de prueba deben tener al menos 8 caracteres.';
    END IF;
END $$;

-- ---------------------------------------------------------------------
-- Cuentas de prueba (BCrypt, mismo formato que Spring Security)
CREATE EXTENSION IF NOT EXISTS pgcrypto;
-- ---------------------------------------------------------------------
INSERT INTO users (full_name, email, password_hash, role)
SELECT v.nombre, v.correo,
       crypt(CASE WHEN v.rol = 'ADMIN' THEN current_setting('demo.clave_admin')
                  ELSE current_setting('demo.clave_user') END, gen_salt('bf', 10)),
       v.rol
  FROM (VALUES ('Administrador Demo', 'admin.demo@example.test',      'ADMIN'),
               ('Usuario Demo',       'usuario.demo@example.test',    'USER'),
               ('Comprador Uno Demo', 'comprador1.demo@example.test', 'USER'),
               ('Comprador Dos Demo', 'comprador2.demo@example.test', 'USER')) v(nombre, correo, rol)
ON CONFLICT ((lower(btrim(email))))
DO UPDATE SET password_hash = EXCLUDED.password_hash, role = EXCLUDED.role, updated_at = clock_timestamp();

CREATE TEMP TABLE demo_ids ON COMMIT DROP AS
SELECT (SELECT id FROM users WHERE email = 'admin.demo@example.test')      AS admin,
       (SELECT id FROM users WHERE email = 'usuario.demo@example.test')    AS vendedor,
       (SELECT id FROM users WHERE email = 'comprador1.demo@example.test') AS c1,
       (SELECT id FROM users WHERE email = 'comprador2.demo@example.test') AS c2;

-- Categoria por slug (V3); si no existe, la primera
CREATE FUNCTION pg_temp.cat(p_nombre TEXT) RETURNS BIGINT LANGUAGE sql AS $$
    SELECT coalesce((SELECT id FROM categories WHERE slug = p_nombre LIMIT 1),
                    (SELECT id FROM categories ORDER BY id LIMIT 1));
$$;

-- ---------------------------------------------------------------------
-- Subastas (todas creadas por usuario.demo, evento ENVIADA como en la API)
-- ---------------------------------------------------------------------
INSERT INTO auctions (seller_id, category_id, title, description, starting_price, duration_hours, created_at, updated_at)
SELECT d.vendedor, pg_temp.cat(v.cat), v.titulo, v.descripcion, v.precio, v.horas,
       -- D1 y D2 se crearon antes, porque su aprobacion se simula en el pasado
       CASE WHEN v.cod IN ('D1', 'D2') THEN now() - make_interval(hours => v.horas + 1) ELSE now() - interval '10 minutes' END,
       now()
  FROM demo_ids d, (VALUES
    ('D1', 'electronica', 'Portatil Lenovo ThinkPad T480 [DEMO]',
     'Portatil i5 de octava generacion, 16 GB de RAM y SSD de 512 GB. Bateria en buen estado.', 900000, 24),
    ('D2', 'hogar',      'Lampara de escritorio vintage [DEMO]',
     'Lampara de escritorio de metal, estilo vintage, funciona perfectamente con bombillo LED.', 60000, 24),
    ('D3', 'deportes',   'Bicicleta de ruta talla M [DEMO]',
     'Bicicleta de ruta talla M (54 cm), 18 cambios, frenos revisados este mes, poco uso.', 450000, 72),
    ('D4', 'otros',      'Guitarra acustica Yamaha C40 [DEMO]',
     'Guitarra acustica Yamaha C40 con funda y cuerdas nuevas. Ideal para principiantes.', 250000, 48),
    ('D5', 'libros',     'Coleccion de libros de programacion [DEMO]',
     'Cinco libros de programacion en buen estado: Java, Python, SQL, algoritmos y redes.', 120000, 48),
    ('D6', 'electronica', 'Audifonos inalambricos Sony [DEMO]',
     'Audifonos inalambricos con cancelacion de ruido y estuche de carga incluido.', 180000, 24)
  ) v(cod, cat, titulo, descripcion, precio, horas)
 ORDER BY v.cod;

CREATE TEMP TABLE demo_sub ON COMMIT DROP AS
SELECT (SELECT id FROM auctions WHERE title = 'Portatil Lenovo ThinkPad T480 [DEMO]')      AS d1,
       (SELECT id FROM auctions WHERE title = 'Lampara de escritorio vintage [DEMO]')      AS d2,
       (SELECT id FROM auctions WHERE title = 'Bicicleta de ruta talla M [DEMO]')          AS d3,
       (SELECT id FROM auctions WHERE title = 'Guitarra acustica Yamaha C40 [DEMO]')       AS d4,
       (SELECT id FROM auctions WHERE title = 'Coleccion de libros de programacion [DEMO]') AS d5,
       (SELECT id FROM auctions WHERE title = 'Audifonos inalambricos Sony [DEMO]')        AS d6;

INSERT INTO auction_status_events (auction_id, actor_user_id, event_type, from_status, to_status, occurred_at)
SELECT a.id, a.seller_id, 'ENVIADA', NULL, 'PENDIENTE_REVISION', a.created_at
  FROM auctions a WHERE a.title LIKE '%[DEMO]%' ORDER BY a.id;

-- ---------------------------------------------------------------------
-- Moderacion: D6 rechazada; D1, D2, D3 y D4 aprobadas; D5 sigue pendiente
-- ---------------------------------------------------------------------
UPDATE auctions SET status = 'RECHAZADA', rejected_content_version = content_version, updated_at = clock_timestamp()
 WHERE id = (SELECT d6 FROM demo_sub);
INSERT INTO moderation_reviews (auction_id, admin_id, review_round, reviewed_version, decision, reason)
SELECT d6, admin, 1, 1, 'RECHAZAR', 'Falta indicar el estado de la bateria y una foto del estuche.' FROM demo_sub, demo_ids;
INSERT INTO auction_status_events (auction_id, actor_user_id, event_type, from_status, to_status, notes)
SELECT d6, admin, 'RECHAZADA', 'PENDIENTE_REVISION', 'RECHAZADA',
       'Falta indicar el estado de la bateria y una foto del estuche.' FROM demo_sub, demo_ids;

-- Aprobacion (como Auction.approve): ends_at = starts_at + duration_hours exacto.
-- D1 y D2 simulan que se aprobaron hace (duracion - 3 s): vencen en 3 s para cerrarlas ahora.
UPDATE auctions a
   SET status = 'ACTIVA',
       approved_at = x.inicio, starts_at = x.inicio,
       ends_at = x.inicio + make_interval(hours => a.duration_hours),
       updated_at = now()
  FROM (SELECT au.id,
               CASE WHEN au.id IN ((SELECT d1 FROM demo_sub), (SELECT d2 FROM demo_sub))
                    THEN now() + interval '3 seconds' - make_interval(hours => au.duration_hours)
                    ELSE now() END AS inicio
          FROM auctions au) x
 WHERE x.id = a.id
   AND a.id IN ((SELECT d1 FROM demo_sub), (SELECT d2 FROM demo_sub), (SELECT d3 FROM demo_sub), (SELECT d4 FROM demo_sub));

INSERT INTO moderation_reviews (auction_id, admin_id, review_round, reviewed_version, decision, reviewed_at)
SELECT a.id, d.admin, 1, 1, 'APROBAR', a.approved_at FROM auctions a, demo_ids d
 WHERE a.title LIKE '%[DEMO]%' AND a.status = 'ACTIVA' ORDER BY a.id;
INSERT INTO auction_status_events (auction_id, actor_user_id, event_type, from_status, to_status, occurred_at)
SELECT a.id, d.admin, 'APROBADA', 'PENDIENTE_REVISION', 'ACTIVA', a.approved_at FROM auctions a, demo_ids d
 WHERE a.title LIKE '%[DEMO]%' AND a.status = 'ACTIVA' ORDER BY a.id;

-- ---------------------------------------------------------------------
-- Ofertas (pasan por el trigger de reglas de V6)
-- ---------------------------------------------------------------------
INSERT INTO bids (auction_id, bidder_id, amount) SELECT d1, c1, 900000 FROM demo_sub, demo_ids;
INSERT INTO bids (auction_id, bidder_id, amount) SELECT d1, c2, 950000 FROM demo_sub, demo_ids;
INSERT INTO bids (auction_id, bidder_id, amount) SELECT d1, c1, 1020000 FROM demo_sub, demo_ids;   -- ganadora

INSERT INTO bids (auction_id, bidder_id, amount) SELECT d3, c2, 450000 FROM demo_sub, demo_ids;
INSERT INTO bids (auction_id, bidder_id, amount) SELECT d3, c1, 470000 FROM demo_sub, demo_ids;   -- lider actual

COMMIT;

-- ---------------------------------------------------------------------
-- Cierre de D1 y D2 con el mismo procedimiento del job (T3-14)
-- ---------------------------------------------------------------------
SELECT pg_sleep(GREATEST(0, EXTRACT(EPOCH FROM (
         SELECT max(ends_at) FROM auctions WHERE title IN ('Portatil Lenovo ThinkPad T480 [DEMO]', 'Lampara de escritorio vintage [DEMO]'))
         - clock_timestamp())) + 0.3) AS espera_vencimiento \gset

BEGIN;
DO $$
DECLARE v_id BIGINT; v_winner BIGINT;
BEGIN
    FOR v_id IN
        SELECT id FROM auctions
         WHERE status = 'ACTIVA' AND ends_at <= clock_timestamp() AND title LIKE '%[DEMO]%'
         ORDER BY ends_at FOR UPDATE SKIP LOCKED
    LOOP
        SELECT b.id INTO v_winner FROM bids b JOIN auctions a ON a.id = b.auction_id
         WHERE b.auction_id = v_id AND b.placed_at < a.ends_at
         ORDER BY b.amount DESC, b.placed_at ASC, b.id ASC LIMIT 1;

        UPDATE auctions SET status = 'FINALIZADA', closed_at = clock_timestamp(),
               winning_bid_id = v_winner, updated_at = clock_timestamp()
         WHERE id = v_id AND status = 'ACTIVA';

        INSERT INTO auction_status_events (auction_id, actor_user_id, event_type, from_status, to_status, notes)
        VALUES (v_id, NULL, 'FINALIZADA', 'ACTIVA', 'FINALIZADA',
                CASE WHEN v_winner IS NULL THEN 'Cierre automático: sin ofertas.'
                     ELSE 'Cierre automático: oferta ganadora ' || v_winner || '.' END);
    END LOOP;
END $$;
COMMIT;

-- ---------------------------------------------------------------------
-- Resumen
-- ---------------------------------------------------------------------
\echo
\echo '--- Cuentas de prueba creadas ---'
SELECT email, role FROM users
 WHERE email LIKE '%.demo@example.test' ORDER BY role, email;

\echo '--- Subastas de demo ---'
SELECT a.id, a.title, a.status,
       (SELECT count(*) FROM bids b WHERE b.auction_id = a.id) AS ofertas,
       (SELECT max(amount) FROM bids b WHERE b.auction_id = a.id) AS lider,
       CASE WHEN a.status <> 'FINALIZADA' THEN '-'
            WHEN a.winning_bid_id IS NULL THEN 'Sin ofertas'
            ELSE 'Ganador: oferta ' || a.winning_bid_id || ' (' || (SELECT amount FROM bids WHERE id = a.winning_bid_id) || ')' END AS resultado
  FROM auctions a WHERE a.title LIKE '%[DEMO]%' ORDER BY a.id;
