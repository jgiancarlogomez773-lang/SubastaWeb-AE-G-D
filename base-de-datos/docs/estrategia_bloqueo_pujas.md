# Estrategia de bloqueo de pujas y cierre (T3-16)

Responsable: Tolo-33 (D08) · Migraciones: `V5__create_bids.sql` (T3-15) y `V6__bids_indexes_and_locking.sql` (T3-16).

Este documento explica cómo la base de datos evita importes contradictorios cuando varias personas pujan a la vez, y qué tiene que hacer el backend (T3-09, T3-10, T3-11, T3-12, T3-14 y T4-11).

## 1. Idea principal: una subasta, una fila, un turno

Todas las pujas de una misma subasta se ponen en fila usando el bloqueo de la fila de `auctions`:

```sql
SELECT ... FROM auctions WHERE id = :auctionId FOR UPDATE;
```

- La primera transacción que bloquea la fila valida y guarda su puja.
- Las demás esperan. Cuando les llega el turno, vuelven a leer el máximo **ya confirmado** y, si su monto dejó de alcanzar el mínimo, se rechazan.
- Las pujas de **subastas distintas** no se esperan entre sí, porque bloquean filas distintas.

No se guarda un `precio_actual` repetido en `auctions`. El precio líder siempre se calcula desde `bids` con el índice `ix_bids_rank`.

## 2. Lo que garantiza la base de datos (V6)

El trigger `trg_bids_enforce_rules` (BEFORE INSERT en `bids`) hace el bloqueo y las validaciones aunque el servicio olvide alguna. Es la última barrera:

| Regla | Error (SQLSTATE `23514`) | Respuesta HTTP sugerida |
|---|---|---|
| La subasta existe | `BID_AUCTION_NOT_FOUND` | 404 |
| Estado `ACTIVA` | `BID_AUCTION_NOT_ACTIVE` | 409 |
| Antes de `ends_at` (hora del servidor) | `BID_AUCTION_EXPIRED` | 409 |
| El vendedor no puja en su subasta (RN-09) | `BID_SELF` | 403 o 422 |
| Primera oferta >= precio inicial; siguientes >= líder + `min_increment` (RN-08) | `BID_TOO_LOW` | 409 si otro ganó la carrera, 422 si el monto ya era bajo |

Además:

- `placed_at` siempre lo pone el servidor con `clock_timestamp()`; se ignora lo que envíe el cliente.
- Las ofertas son **inmutables**: `UPDATE`, `DELETE` y `TRUNCATE` sobre `bids` fallan (V5).
- `auctions.winning_bid_id` solo acepta una oferta de **esa misma** subasta (FK compuesta) y solo si la subasta está `FINALIZADA`. Sin ofertas, queda en `NULL`.

## 3. Nivel de aislamiento

| Nivel | Qué pasa con dos pujas simultáneas | Probado en T3-17 |
|---|---|---|
| `READ COMMITTED` (por defecto en PostgreSQL y Spring) | La segunda espera y recibe `BID_TOO_LOW` si ya no alcanza. **Recomendado.** | 100 pujas: 11 aceptadas, 89 `BID_TOO_LOW`, 0 inconsistencias |
| `REPEATABLE READ` | La segunda recibe `40001 could not serialize access`; se puede reintentar o responder 409. | 100 pujas: 8 aceptadas, 92 `40001`, 0 inconsistencias |
| `SERIALIZABLE` | Igual que la anterior. | 100 pujas: 9 aceptadas, 91 `40001`, 0 inconsistencias |

Para que el trigger funcione bien en `REPEATABLE READ` y `SERIALIZABLE`, al bloquear también actualiza `auctions.updated_at`. Así una puja concurrente nunca lee un máximo viejo.

**Control negativo (T3-17):** con la misma regla de importe pero **sin** `FOR UPDATE`, 20 clientes en paralelo dejaron tres ofertas de 108000 en la misma subasta. Con el bloqueo, eso no pasa nunca.

## 4. Qué debe hacer el backend

### T3-10: registrar una puja (una sola transacción)

1. `@Transactional` con aislamiento por defecto (`READ COMMITTED`).
2. Bloquear la subasta: `AuctionRepository.findByIdForUpdate(id)`. Ya existe, con `@Lock(PESSIMISTIC_WRITE)`, y genera `SELECT ... FOR UPDATE`.
3. Validar estado, `ends_at` contra la hora del servidor, que no sea el vendedor y el mínimo (`max(amount)` o `starting_price`), para devolver el error correcto.
4. Insertar en `bids` y hacer commit.
5. Si llega una `DataIntegrityViolationException` con alguno de los códigos de la tabla, traducirla a 409/422. Si llega `40001`, reintentar una vez o responder 409.

SQL equivalente:

```sql
BEGIN;
SELECT status, seller_id, starting_price, min_increment, ends_at
  FROM auctions WHERE id = :auctionId FOR UPDATE;
SELECT max(amount) FROM bids WHERE auction_id = :auctionId;   -- usa ix_bids_rank
INSERT INTO bids (auction_id, bidder_id, amount) VALUES (:auctionId, :userId, :amount);
COMMIT;
```

### T3-11 y T3-12: precio líder e historial (usan `ix_bids_rank`)

```sql
SELECT amount FROM bids WHERE auction_id = :id ORDER BY amount DESC, placed_at, id LIMIT 1;
SELECT amount, placed_at FROM bids WHERE auction_id = :id
 ORDER BY amount DESC, placed_at, id LIMIT :size OFFSET :offset;
```

No exponer `bidder_id` ni el correo en el historial público (HU-11).

### T4-11: mis ofertas (usa `ix_bids_by_user`)

```sql
SELECT auction_id, amount, placed_at FROM bids WHERE bidder_id = :sessionUserId
 ORDER BY placed_at DESC LIMIT :size;
```

### T3-14: job de cierre idempotente

```sql
-- por cada subasta vencida (varios workers no chocan gracias a SKIP LOCKED)
SELECT id FROM auctions
 WHERE status = 'ACTIVA' AND ends_at <= clock_timestamp()
 ORDER BY ends_at
   FOR UPDATE SKIP LOCKED;                                   -- usa ix_auctions_close_due

-- ganador: mayor importe; empate: la que llegó primero
SELECT id FROM bids WHERE auction_id = :id
 ORDER BY amount DESC, placed_at ASC, id ASC LIMIT 1;        -- NULL si no hubo ofertas

UPDATE auctions SET status = 'FINALIZADA', closed_at = clock_timestamp(),
       winning_bid_id = :winner, updated_at = clock_timestamp()
 WHERE id = :id AND status = 'ACTIVA';                       -- 0 filas = ya estaba cerrada

-- solo si el UPDATE cambió 1 fila:
INSERT INTO auction_status_events (auction_id, actor_user_id, event_type, from_status, to_status, notes)
VALUES (:id, NULL, 'FINALIZADA', 'ACTIVA', 'FINALIZADA', :nota);
```

La puja y el cierre bloquean la misma fila. Si la puja llega primero (antes de `ends_at`), el cierre la ve y la considera. Si el cierre llega primero, la puja encuentra `FINALIZADA` y se rechaza.

Esto está probado en T3-18: 30 ejecuciones simultáneas del job cerraron la subasta **una sola vez** y dejaron un solo evento `FINALIZADA`.

## 5. Índices y evidencia

| Índice | Columnas | Lo usan |
|---|---|---|
| `ix_bids_rank` | `(auction_id, amount DESC, placed_at, id)` | precio líder, máximo del trigger, historial, ganador |
| `ix_bids_by_user` | `(bidder_id, placed_at DESC)` | mis ofertas |
| `ix_auctions_close_due` (V2) | `(ends_at) WHERE status = 'ACTIVA'` | job de cierre |

Los planes `EXPLAIN`, medidos con 20.000 ofertas de laboratorio, están en `base-de-datos/migraciones/evidencia_T3-16.txt`.

## 6. Cómo correr las pruebas

| Tarea | Comando |
|---|---|
| T3-15 | `psql -d subastaweb -f base-de-datos/migraciones/verificacion_T3-15.sql` |
| T3-16 | `psql -d subastaweb -f base-de-datos/migraciones/verificacion_T3-16.sql` |
| T3-17 | `powershell -ExecutionPolicy Bypass -File base-de-datos\pruebas\ejecutar_concurrencia_T3-17.ps1` (en `subastaweb_prueba`) |
| T3-18 | `psql -d subastaweb -f base-de-datos/pruebas/verificacion_T3-18.sql` y el doble cierre simultáneo en `base-de-datos/pruebas/cierre_concurrente_T3-18.sql` |

Los scripts de verificación terminan con `ROLLBACK` y no dejan datos. Las pruebas con `pgbench` traen su propio script de limpieza.
