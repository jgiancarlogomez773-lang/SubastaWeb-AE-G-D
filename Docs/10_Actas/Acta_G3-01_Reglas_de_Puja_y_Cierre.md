# Acta de decisiones — G3-01 Confirmar reglas de puja y cierre

**Proyecto:** SubastaWeb · **Sprint:** 3 · **Tarea:** G3-01 · **Responsable:** PO-01 · **Estimación:** 2 h
**Documentos base:** SRS-SW-004 v4.0, PLAN-SW-004 v4.0 y `contratos/sprint-3.md` (RN-08 a RN-14)
**Alcance:** HU-10 Registrar puja, HU-11 Precio actual e historial, HU-12 Temporizador, HU-13 Cierre y ganador interno

> Borrador para revisión de PO-01. Las decisiones quedan vigentes solo cuando PO-01 firme la sección 4.

## 1. Decisiones

| # | Tema | Decisión propuesta | Regla / fuente |
| --- | --- | --- | --- |
| 1 | Primera oferta | Debe ser **igual o mayor al precio inicial** de la subasta. | RN-08 |
| 2 | Incremento mínimo | Cada oferta siguiente debe superar la mayor oferta aceptada en **al menos COP 1.000**. La API publica `minNextBid`. | RN-08, contrato S3 §4 |
| 3 | Moneda y formato | Montos en **COP, enteros sin decimales**. Una oferta menor al mínimo responde 409 (`BID_BELOW_MINIMUM`). | Contrato S3 §1 |
| 4 | No auto-oferta | El **propietario no puede ofertar** en su propia subasta (`SELF_BID_NOT_ALLOWED`). | RN-09 |
| 5 | Quién puede ofertar | Solo un **USER con sesión** y sobre una subasta **ACTIVA**. Sin sesión responde 401. | HU-10 |
| 6 | Hora oficial | Todas las fechas en **UTC (ISO 8601)**. Pasado `ends_at` no se aceptan ofertas aunque el cierre aún no haya corrido; responde `AUCTION_CLOSED`. El reloj del navegador no cuenta. | RN-10, HU-12 |
| 7 | Concurrencia | La validación del monto y el registro de la oferta ocurren **bajo bloqueo de la fila de la subasta**: de dos ofertas simultáneas persiste solo la válida. | RN-11 |
| 8 | Inmutabilidad | Toda oferta aceptada es **inmutable**; en el MVP no se eliminan ofertas. | RN-12 |
| 9 | Ganador | Al cerrar, gana la **mayor oferta aceptada**. | RN-13 |
| 10 | Sin ganador | Si no hubo ofertas, la subasta pasa a FINALIZADA con `winner_bid_id` **NULL**. | RN-13, HU-13 |
| 11 | Idempotencia del cierre | Ejecutar el cierre varias veces **no cambia el resultado** de una subasta ya finalizada. | RN-14 |
| 12 | Privacidad del historial | El historial público muestra precio líder y orden de las ofertas, **sin datos personales** del postor. | HU-11 |

## 2. Qué desbloquea esta acta

T3-01 (prototipos de puja), T3-09 (validación de ofertas en backend), T3-15 (migración de ofertas y ganador), G3-02 (escenarios negativos de PO-02).

## 3. Salida verificable

- [x] Documento de reglas: primera oferta, incremento COP, no auto-oferta, cierre UTC y sin ganador.
- [x] PO-01 confirma las decisiones 2 y 12 (incremento de COP 1.000 y qué datos del postor se muestran).
- [ ] Enlace al acta agregado como evidencia en la tarjeta de G3-01 del tablero.
- [ ] PO-02 informado para diseñar los escenarios negativos (G3-02).

## 4. Aprobación

| Rol | Responsable | Fecha | Aprobado |
| --- | --- | --- | --- |
| Product Owner | PO-01 | 11/12/2026 | [x] |
