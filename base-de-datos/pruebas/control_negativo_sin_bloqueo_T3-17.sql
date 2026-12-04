-- =====================================================================
-- T3-17 - CONTROL NEGATIVO (solo para demostrar por que hace falta el bloqueo)
-- NUNCA ejecutar en subastaweb ni en subastaweb_prueba: reemplaza la regla
-- de V6 por una version SIN SELECT ... FOR UPDATE. Usar una base desechable:
--   createdb subastaweb_sin_bloqueo  (aplicar V1-V6)  ->  psql -f este archivo
--   -> fixtures + pgbench + verificacion_T3-17.sql  ->  dropdb subastaweb_sin_bloqueo
-- Resultado esperado: verificacion_T3-17 detecta importes repetidos.
-- =====================================================================
CREATE OR REPLACE FUNCTION enforce_bid_rules() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE v_start NUMERIC; v_inc NUMERIC; v_max NUMERIC;
BEGIN
  SELECT starting_price, min_increment INTO v_start, v_inc FROM auctions WHERE id = NEW.auction_id;
  NEW.placed_at := clock_timestamp();
  PERFORM pg_sleep(0.005);
  SELECT max(amount) INTO v_max FROM bids WHERE auction_id = NEW.auction_id;
  IF NEW.amount < coalesce(v_max + v_inc, v_start) THEN
    RAISE EXCEPTION 'BID_TOO_LOW: minimo %', coalesce(v_max + v_inc, v_start) USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$;
