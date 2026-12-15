# Acta de criterios — G2-02 Afinar criterios HU-05 a HU-09

**Proyecto:** SubastaWeb · **Sprint:** 2 · **Tarea:** G2-02 · **Responsable:** PO-02 · **Estimación:** 2 h
**Documentos base:** Acta G2-01, SRS-SW-004 v4.0, PLAN-SW-004 v4.0 y `contratos/sprint-2.md`
**Alcance:** HU-05 a HU-09

## 1. Criterios Gherkin

### HU-05 — Consultar mis solicitudes

- Dado un USER autenticado, cuando consulta Mis subastas, entonces recibe solo sus solicitudes y el estado vigente.
- Dado una solicitud RECHAZADA propia, cuando abre su ficha, entonces recibe el motivo del rechazo y la ronda actual.
- Dado un USER autenticado, cuando consulta el identificador privado de una solicitud ajena, entonces recibe 404 `AUCTION_NOT_PUBLIC`.
- Dado un visitante sin sesión, cuando consulta Mis subastas, entonces recibe 401 `AUTH_REQUIRED`.

### HU-06 — Editar y reenviar rechazada

- Dado el dueño de una solicitud RECHAZADA, cuando modifica el contenido y lo reenvía, entonces la solicitud pasa a PENDIENTE_REVISION, conserva los datos editados y aumenta `reviewRound`.
- Dado una solicitud RECHAZADA sin cambios desde el rechazo, cuando el dueño la reenvía, entonces recibe 409.
- Dado una solicitud PENDIENTE_REVISION o ACTIVA, cuando alguien intenta editarla, entonces recibe 403 o 409 según la operación y no cambia su estado.
- Dado otro USER, cuando intenta editar una solicitud ajena, entonces recibe 403 y no se revelan datos privados.

### HU-07 — Cola de revisión ADMIN

- Dado un ADMIN, cuando consulta la bandeja, entonces recibe solo solicitudes PENDIENTE_REVISION con `reviewRound` y `contentVersion` vigentes.
- Dado un USER, cuando consulta la bandeja, entonces recibe 403 `FORBIDDEN`.
- Dado un visitante sin sesión, cuando consulta la bandeja, entonces recibe 401 `AUTH_REQUIRED`.
- Dado un ADMIN y una bandeja vacía, cuando la consulta, entonces recibe `200 []`.

### HU-08 — Aprobar o rechazar

- Dado un ADMIN y una solicitud pendiente vigente, cuando aprueba, entonces la solicitud pasa a ACTIVA y el servidor establece `starts_at` y `ends_at`.
- Dado un ADMIN y una solicitud pendiente, cuando rechaza con un motivo de 10 a 500 caracteres, entonces la solicitud pasa a RECHAZADA y el motivo queda visible solo para su dueño.
- Dado un rechazo con menos de 10 caracteres o más de 500, cuando el ADMIN confirma, entonces recibe 422 `VALIDATION_ERROR`.
- Dado una revisión ya decidida o una versión obsoleta, cuando el ADMIN intenta decidir otra vez, entonces recibe 409 `STALE_REVIEW` o `MODERATION_CONFLICT` y no duplica la decisión.

### HU-09 — Catálogo y detalle público

- Dado una subasta ACTIVA o FINALIZADA aprobada, cuando un visitante consulta el catálogo, entonces la recibe.
- Dado una solicitud PENDIENTE_REVISION o RECHAZADA, cuando se consulta el catálogo público, entonces no aparece.
- Dado el identificador público de una solicitud privada, cuando se consulta el detalle sin ser su dueño, entonces recibe 404 `AUCTION_NOT_PUBLIC`.
- Dado detalle público, cuando se revisa la respuesta, entonces no contiene correos, hashes, teléfonos, nombres completos ni datos de moderación.

## 2. Textos definitivos para diseño y desarrollo

| Pantalla / situación | Texto |
| --- | --- |
| Mis subastas — cargando | `Cargando tus subastas…` |
| Mis subastas — vacío | `Aún no tienes subastas` / `Cuando publiques un artículo aparecerá aquí con su estado.` |
| Mis subastas — error | `No pudimos cargar tus subastas. Revisa tu conexión e inténtalo de nuevo.` |
| Solicitud rechazada | `Motivo del rechazo` |
| Reenvío sin cambios | `Haz al menos un cambio antes de reenviar tu solicitud.` |
| Solicitud activa | `Una subasta activa ya no se puede editar.` |
| Bandeja — cargando | `Cargando solicitudes…` |
| Bandeja — vacío | `No hay solicitudes pendientes` |
| Bandeja — error | `No pudimos cargar la bandeja. Revisa tu conexión e inténtalo de nuevo.` |
| Acceso USER a ADMIN | `No tienes permiso para ver esta página` / `Esta sección es solo para administradores.` |
| Rechazo — confirmación | `Rechazar solicitud` / `El vendedor verá este motivo y podrá corregir y reenviar.` |
| Rechazo — motivo inválido | `El motivo debe tener entre 10 y 500 caracteres.` |
| Antes de aprobar | `Al aprobar, la subasta pasa a Activa y el reloj empieza en ese momento.` |
| Solicitud privada no disponible | `Esta subasta no existe o ya no está disponible` |

## 3. Definición de mensajes y estados

- Los estados visibles son `PENDIENTE_REVISION`, `RECHAZADA`, `ACTIVA` y `FINALIZADA`.
- Los errores de API deben usar `code`, `message`, `requestId` y `details` sin revelar datos internos.
- Los controles de edición y reenvío se habilitan únicamente para una solicitud RECHAZADA propia.
- Los controles de revisión se habilitan únicamente para solicitudes PENDIENTE_REVISION.
- El catálogo público excluye PENDIENTE_REVISION y RECHAZADA.
- Las fechas se muestran en hora local solo como presentación; la decisión y la vigencia se calculan con la hora del servidor.

## 4. Evidencia de salida

- [x] Criterios Gherkin definidos para HU-05 a HU-09.
- [x] Textos USER y ADMIN entregados para diseño y desarrollo.
- [x] Estados positivos y negativos documentados.
- [ ] Evidencia visual aprobada por PO-02 agregada a las tarjetas T2-01 y T2-02.
- [ ] Enlace al acta agregado como evidencia en la tarjeta de G2-02 del tablero.
- [ ] Responsable firma la salida verificable.

## 5. Aprobación

| Rol | Responsable | Fecha | Aprobado |
| --- | --- | --- | --- |
| PO-02 | PO-02 | | [ ] |

## Nota de actualización del 14/12/2026 · [#133, ratificación de PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7686711115)

D04, D06 y D08 · S2-F08 (#5, #33, #35). El aviso general es «No tienes permiso para ver esta página.». Solo al intentar entrar en ADMIN se añade «Esta sección es solo para administradores.». Se mantienen los textos de carga y error de la sección 2. En FL04 cuenta la edición efectiva guardada desde el rechazo, incluso tras restaurar los valores. La versión opcional se valida cuando se recibe. Ver [contrato vigente](../../contratos/sprint-2.md).


<!-- MVP-28839 -->

## Ratificación de salida — 15/12/2026

- [x] Validación visual del producto implementado en [T2-01](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/31#issuecomment-7743353292).
- [x] Validación visual del producto implementado en [T2-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/32#issuecomment-7743365852).
- [x] Ratificación de criterios HU-05 a HU-09 en [G2-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/5#issuecomment-7743379759).
- [x] [Reconciliación documental de la tarjeta](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/5#issuecomment-7743449880).

Los registros fueron realizados por Dan con autorización expresa de PO-02.

Esta salida acredita la aceptación actual de la implementación.
No constituye aprobación retrospectiva de cada versión de los prototipos
ni sustituye la firma individual de la tabla histórica.
