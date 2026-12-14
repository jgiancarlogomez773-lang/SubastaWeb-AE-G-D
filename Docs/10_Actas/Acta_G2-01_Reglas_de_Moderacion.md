# Acta de decisiones — G2-01 Validar reglas de moderación

**Proyecto:** SubastaWeb · **Sprint:** 2 · **Tarea:** G2-01 · **Responsable:** PO-01 · **Estimación:** 2 h
**Documentos base:** SRS-SW-004 v4.0, PLAN-SW-004 v4.0 y `contratos/sprint-2.md` (RN-03 a RN-06)
**Alcance:** HU-05 a HU-09 (mis solicitudes, edición y reenvío, cola ADMIN, aprobar/rechazar, catálogo público)

> Borrador para revisión de PO-01. Las decisiones quedan vigentes solo cuando PO-01 firme la sección 4.

## 1. Decisiones

| # | Tema | Decisión propuesta | Regla / fuente |
| --- | --- | --- | --- |
| 1 | Decisión de revisión | El ADMIN **aprueba o rechaza**; hay **una sola decisión por ronda**. Una segunda decisión sobre la misma ronda responde **409** y no duplica el registro. | RN-03, HU-08 |
| 2 | Control de versión | La decisión envía `reviewRound` y `contentVersion`. Si la versión no es la vigente, responde 409 (`STALE_REVIEW`). | Contrato S2 §1, §4 |
| 3 | Motivo de rechazo | **Obligatorio**, de **10 a 500 caracteres**. El usuario lo ve junto al estado RECHAZADA. | HU-08; validación del backend |
| 4 | Edición | **Solo una solicitud RECHAZADA** se puede editar, y solo su dueño. En PENDIENTE_REVISION o ACTIVA el backend rechaza el cambio. | RN-04, HU-06 |
| 5 | Reenvío | Debe haber **cambios desde el rechazo**; sin cambios responde **409**. Con cambios pasa a PENDIENTE_REVISION en una **nueva ronda**. | RN-04, HU-06 |
| 6 | Fecha de aprobación | Al aprobar, `starts_at` y `ends_at` se calculan con la **hora del servidor** a partir de la duración elegida. | RN-05 |
| 7 | Duración | **24, 48 o 72 horas**, sin cambios respecto al Sprint 1. | RN-06 |
| 8 | Privacidad | PENDIENTE_REVISION y RECHAZADA **no aparecen en el catálogo público**; las ve su dueño y el ADMIN. Otro USER recibe 404. El detalle público no muestra correos ni hashes. | HU-05, HU-09 |
| 9 | Bandeja ADMIN | Solo ADMIN (USER recibe 403). Con la bandeja vacía devuelve lista vacía, sin error. | HU-07 |

## 2. Qué desbloquea esta acta

T2-01 (prototipos), T2-15 (migración de decisiones de moderación), G2-02 (criterios HU-05 a HU-09 de PO-02) y G2-03 (revisión de capacidad del SM-01).

## 3. Salida verificable

- [x] Reglas de rechazo, edición, reenvío, fecha de aprobación y privacidad documentadas.
- [x] PO-01 confirma las decisiones 3 y 7 (marcadas como pendientes en el contrato).
- [ ] Enlace al acta agregado como evidencia en la tarjeta de G2-01 del tablero.
- [ ] PO-02 informado para afinar los criterios (G2-02).

## 4. Aprobación

| Rol | Responsable | Fecha | Aprobado |
| --- | --- | --- | --- |
| Product Owner | PO-01 | 11/12/2026 | [x] |


## Nota de actualización del 14/12/2026 · [#133, ratificación de PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7686711115)

D04 y D06. En FL04 la versión es opcional en edición y reenvío. Si se proporciona, se valida. La decisión ADMIN mantiene ambos controles obligatorios. Una edición efectiva persistida permite reenviar incluso si después se restauran los valores. Ver [contrato vigente](../../contratos/sprint-2.md).
