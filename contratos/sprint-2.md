# Contrato del Sprint 2 — Moderación administrativa y publicación

**Proyecto:** SubastaWeb · **Documentos base:** SRS-SW-004 v4.0 y PLAN-SW-004 v4.0 · **Hito de cierre:** HITO-S2
**Fechas:** inicio mar 24/11/2026 · entrega dom 29/11/2026

> Este contrato fija lo que el equipo se compromete a entregar y lo que Frontend, Backend y Base de datos deben respetar entre sí. Cualquier cambio de alcance lo decide PO-01 y se registra en este archivo mediante Pull Request.

## 1. Convenciones comunes de la API
- Prefijo de rutas: `/api/v1`. Fechas en ISO 8601 UTC. Montos en COP, enteros sin decimales.
- Errores con `code`, `message`, `requestId` y `details`, sin revelar secretos.
- Códigos HTTP: 401 sesión no válida · 403 rol/propiedad · 404 no disponible o privado · 409 conflicto/cerrada/versión antigua · 422 validación.
- Códigos estables: `AUTH_REQUIRED`, `FORBIDDEN`, `AUCTION_NOT_PUBLIC`, `STALE_REVIEW`, `AUCTION_CLOSED`, `BID_BELOW_MINIMUM`, `SELF_BID_NOT_ALLOWED`, `INVALID_IMAGE`, `INVALID_CREDENTIALS`, `EMAIL_ALREADY_REGISTERED`, `AUCTION_CONFLICT`, `MODERATION_CONFLICT`, `VALIDATION_ERROR`.

## 2. Historias comprometidas

### HU-05 — Consultar mis solicitudes
**Historia:** Como usuario, quiero consultar el estado de mis solicitudes.  
**Prioridad:** Debe · **RF:** RF-SUB-02  
**Tareas vinculadas:** T2-01, T2-03, T2-09, T2-18.

**Criterios de aceptación**
- [x] Dado un USER, cuando consulta Mis subastas, entonces solo ve publicaciones propias con estado.
- [x] Dado una publicación rechazada, cuando consulto la ficha propia, entonces veo causa.
- [x] Dado otro USER, cuando solicita el mismo ID privado, entonces la API deniega el acceso.

### HU-06 — Editar y reenviar rechazada
**Historia:** Como usuario, quiero corregir una solicitud rechazada y reenviarla.  
**Prioridad:** Debe · **RF:** RF-SUB-03, RF-SUB-04  
**Tareas vinculadas:** T2-01, T2-04, T2-10, T2-16.

**Criterios de aceptación**
- [x] Dado una rechazada, cuando edito contenido y reenvío, entonces queda PENDIENTE_REVISION en nueva ronda.
- [x] Dado una rechazada sin cambios, cuando reenvío, entonces obtengo 409.
- [x] Dado una subasta ACTIVA, cuando intento editar, entonces el backend rechaza el cambio.

### HU-07 — Cola de revisión ADMIN
**Historia:** Como administrador, quiero ver las solicitudes pendientes.  
**Prioridad:** Debe · **RF:** RF-MOD-01  
**Tareas vinculadas:** T2-01, T2-05, T2-11, T2-15.

**Criterios de aceptación**
- [x] Dado ADMIN, cuando consulta pendientes, entonces recibe solicitudes con versión vigente.
- [x] Dado USER, cuando solicita la bandeja, entonces obtiene 403.
- [x] Dado que no hay pendientes, cuando abre bandeja, entonces ve listado vacío sin error.

### HU-08 — Aprobar o rechazar
**Historia:** Como administrador, quiero decidir con motivo y control de versión.  
**Prioridad:** Debe · **RF:** RF-MOD-02, RF-MOD-03, RF-MOD-04  
**Tareas vinculadas:** T2-01, T2-06, T2-12, T2-15, T2-16, T2-17.

**Criterios de aceptación**
- [x] Dado ADMIN y solicitud pendiente, cuando aprueba, entonces queda ACTIVA con starts_at y ends_at.
- [x] Dado rechazo, cuando registra motivo válido, entonces el usuario ve RECHAZADA y la causa.
- [x] Dado una revisión ya decidida, cuando intenta decidir de nuevo, entonces obtiene 409 sin duplicar decisión.

### HU-09 — Catálogo y detalle público
**Historia:** Como visitante, quiero consultar subastas aprobadas.  
**Prioridad:** Debe · **RF:** RF-CAT-01, RF-CAT-02  
**Tareas vinculadas:** T2-02, T2-07, T2-08, T2-13, T2-14, T2-18.

**Criterios de aceptación**
- [x] Dado una ACTIVA, cuando entro sin sesión, entonces veo catálogo y detalle.
- [x] Dado una RECHAZADA o PENDIENTE_REVISION, cuando consulto público, entonces no aparece.
- [x] Dado detalle público, cuando examino respuesta, entonces no hay emails ni hashes.

## 3. Endpoints del sprint

| Método | Ruta (prefijo /api/v1) | Actor | Operación | HU | HTTP |
| --- | --- | --- | --- | --- | --- |
| GET | /auctions/mine | USER | Mis solicitudes | HU-05 | 200 / 401 |
| PATCH | /auctions/{id} | Propietario | Modificar RECHAZADA | HU-06 | 200 / 403 / 409 |
| POST | /auctions/{id}/resubmit | Propietario | Reenviar nueva ronda (query opcional `contentVersion`) | HU-06 | 200 / 403 / 404 / 409 |
| GET | /admin/auctions/pending | ADMIN | Cola pendiente | HU-07 | 200 / 403 |
| POST | /admin/auctions/{id}/review | ADMIN | Aprobar o rechazar con versión | HU-08 | 200 / 403 / 409 / 422 |
| GET | /auctions?page=0&size=12 | Público | Catálogo aprobado | HU-09,HU-16 | 200 / 422 |
| GET | /auctions/{id} | Público o dueño | Detalle según visibilidad | HU-09 | 200 / 404 |
| GET | /auctions/{id}/image | Público; dueño o ADMIN si es privada | Imagen de la subasta | HU-09 | 200 / 404 |

## 4. Contratos JSON esenciales

**Decisión de moderación `POST /api/v1/admin/auctions/{id}/review`**

```json
{"decision":"RECHAZAR","reason":"La descripción necesita más detalles","reviewRound":1,"contentVersion":1}
```

**Errores de moderación:** 409 `STALE_REVIEW` si `reviewRound` o `contentVersion` ya no son los vigentes; 409 `MODERATION_CONFLICT` si la solicitud ya no está pendiente de revisión.

**FL04 · D04, D06 y D08** ([#133, ratificación de PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7686711115)). En PATCH, `contentVersion` es opcional en el JSON o en la parte JSON `data` del multipart. En POST de reenvío es opcional en la consulta. Si se proporciona, debe coincidir con la versión vigente o se devuelve 409 `AUCTION_CONFLICT`. Moderación mantiene obligatorios ambos campos de control.

Solo una edición efectiva guardada incrementa la versión. Reenviar exige `contentVersion > rejectedContentVersion`. Guardar valores idénticos tras el rechazo no habilita el reenvío. Restaurar los valores originales en una edición posterior conserva el derecho a reenviar. El reenvío pasa a PENDIENTE_REVISION y aumenta la ronda. Véanse los [mensajes de carga, permisos y errores de G2-02](../Docs/10_Actas/Acta_G2-02_Criterios_Moderacion.md).

**Imagen `GET /api/v1/auctions/{id}/image`:** devuelve el archivo con su tipo (JPG, PNG o WebP) y sin caché. De una subasta privada solo la ven su dueño y el ADMIN; los demás reciben 404 (`AUCTION_NOT_PUBLIC`).

**Catálogo `GET /api/v1/auctions`:** `page` desde 0 (por defecto 0) y `size` de 1 a 50 (por defecto 12). Solo subastas ACTIVA y FINALIZADA, las más recientes primero.

```json
{"items":[{"id":42,"imageUrl":"/api/v1/auctions/42/image","title":"Reloj antiguo de bolsillo",
  "category":{"id":1,"name":"Arte","slug":"arte"},"startingPrice":10000,"durationHours":24,
  "status":"ACTIVA","startsAt":"2026-11-01T17:00:00Z","endsAt":"2026-11-02T17:00:00Z"}],
 "page":0,"size":12,"totalItems":1,"totalPages":1}
```

## 5. Reglas de negocio aplicables

- **RN-03:** La revisión ADMIN es atómica: una decisión por ronda.
- **RN-04:** Solo RECHAZADA se puede editar; para reenviar debe haber cambios desde el rechazo.
- **RN-05:** Al aprobar, starts_at y ends_at se calculan desde hora de servidor.
- **RN-06:** La duración permitida es 24, 48 o 72 h. Pendiente de aprobación final de PO.

## 6. Compromisos por equipo

| Equipo | Integrantes | Entrega mínima del sprint |
| --- | --- | --- |
| Diseño | D01 | T2-01 Prototipo mis subastas y bandeja ADMIN; T2-02 Prototipo de catálogo y detalle público |
| Frontend (Vue 3) | D02, D03, D04 | T2-03 Vista Mis solicitudes con estados; T2-04 Edición y reenvío desde Vue; T2-05 Bandeja de pendientes ADMIN; T2-06 Acciones aprobar/rechazar con confirmación; T2-07 Catálogo público Vue; T2-08 Detalle público de artículo |
| Backend (Spring Boot) | D05, D06, D07 | T2-09 GET /auctions/mine por sesión; T2-10 PATCH + reenvío de rechazadas; T2-11 GET cola de revisión ADMIN; T2-12 Aprobar/rechazar con transacción y auditoría; T2-13 GET catálogo exclusivamente público; T2-14 GET detalle protegido por estado |
| Base de datos / QA | D08, D09 | T2-15 Migración moderation_decisions y versión; T2-16 Integridad rondas y estados en BD; T2-17 Semillas y pruebas de edición concurrente; T2-18 Prueba de flujo de moderación completo |
| Producto | PO-01, PO-02 | G2-01 Validar reglas de moderación; G2-02 Afinar criterios HU-05 a HU-09 |
| Scrum | SM-01 | G2-03 Revisar capacidad, defectos y objetivo S2 |

## 7. Cadena de dependencias y hito
- **HITO-S2** debe cumplirse antes de iniciar el siguiente sprint.
- Una tarea pasa a *En progreso* solo si todas sus predecesoras tienen evidencia demostrada.
- Una historia pasa a *Done* cuando frontend, backend, base de datos, pruebas y validación del PO están integrados en la rama de desarrollo.

## 8. Definition of Done del sprint
- Implementación integrada en la rama de desarrollo y revisada por Pull Request.
- Pruebas positivas y negativas ejecutadas; sin errores P0.
- Contrato API y migración revisados; documentación afectada actualizada.

## 9. Firma de aceptación

| Rol | Responsable | Fecha | Aceptado |
| --- | --- | --- | --- |
| Product Owner | PO-02 (delegación de PO-01) — [@Joseber32](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744096757) | 15/12/2026 | [x] |
| Scrum Master | SM-01 — [@eljefewichi23-sketch](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744272921) | 15/12/2026 | [x] |
| Backend | D06 — [@DanBan1919](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744224188) | 15/12/2026 | [x] |
| Frontend | D04 — [@MariA-00001](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7746088086) | 15/12/2026 | [x] |
| Base de datos | D08/D09 — [@Tolo-33](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744861014) | 15/12/2026 | [x] |

## 10. Cambios aprobados

| Fecha | Cambio | Decide |
| --- | --- | --- |
| 13/12/2026 | Códigos estables completados con los que ya usa la API (`INVALID_CREDENTIALS`, `EMAIL_ALREADY_REGISTERED`, `AUCTION_CONFLICT`, `MODERATION_CONFLICT`, `VALIDATION_ERROR`). | PO-01 |
| 13/12/2026 | Al moderar, `STALE_REVIEW` indica ronda o versión antigua; `MODERATION_CONFLICT`, solicitud que ya no está pendiente. | PO-01 |
| 13/12/2026 | Se documentan `GET /auctions/{id}/image`, `contentVersion` en el reenvío y la respuesta paginada del catálogo. | PO-01 |

## 11. Reconciliación técnica y aceptación funcional del MVP — 15/12/2026

La integración reconciliada de los Sprints 1 a 3 se incorporó mediante el PR #137. El alcance funcional completo se integró mediante los PR #138 y #139. El PR #140 consolidó las evidencias móviles y el plan de estabilización.

Producto registró la [aceptación definitiva del alcance funcional](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7742004714), conforme a las [facultades autorizadas a PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7686572124). El registro fue realizado por Dan con autorización expresa de PO-02.

Evidencia consolidada:

- [Informe técnico](../Docs/Evidencias_Entrega_MVP/INFORME_TECNICO.md).
- [Resultados de backend](../Docs/Evidencias_Entrega_MVP/backend-resultados.csv).
- [Índice visual](../Docs/Evidencias_Entrega_MVP/INDICE_VISUAL.md).
- [Validación móvil](../Docs/Evidencias_Entrega_MVP/movil/README.md).
- [Trazabilidad contractual](../Docs/Evidencias_Entrega_MVP/TRAZABILIDAD_CONTRATOS.md).

La regresión consolidada registra 170/170 pruebas backend y 83/83 frontend. El recorrido móvil acredita 21/21 comprobaciones complementarias. No se presenta la suma de ejecuciones repetidas como cobertura única.

La aceptación funcional de Producto se complementa con las cinco ratificaciones contractuales registradas en la sección 9, correspondientes al 15/12/2026. Las fechas históricas del sprint permanecen sin alteración.

### Evidencia específica de S2

HU-05 a HU-09 se contrastan con MyAuctionsIntegrationTest, AuctionIntegrationTest, AuthorizationIntegrationTest, AdminQueryIntegrationTest y CatalogIntegrationTest, además de T2-18 (#48).

FL04 incluye la sustitución de imagen durante la edición de una solicitud rechazada mediante multipart. El recorrido real acredita el cambio de imagen, el incremento de versión, el reenvío y la segunda revisión.

La ausencia de cambios efectivos no habilita el reenvío. Se preservan D04 y D06, incluido el riesgo residual cuando un consumidor omite contentVersion.

S2-F08 se recupera y evalúa en la certificación técnica del paso 273 y en la regresión posterior. No se elimina su antecedente de auditoría.

D05 conserva JPEG, PNG y WebP, una imagen por subasta, máximo 3.145.728 bytes, 16.384 píxeles por dimensión y 24.000.000 de píxeles de área.

### Ratificación contractual de los responsables — 15/12/2026

Las cinco aceptaciones de la sección 9 se registran mediante los comentarios individuales del issue #133. Cada responsable autorizó expresamente su incorporación a los cuatro contratos.

Producto ratifica mediante PO-02, conforme a la [delegación vigente de PO-01](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7686572124). El registro del comentario de PO-02 fue realizado por Dan con autorización expresa. No se atribuye una firma personal a PO-01.

| Responsable | Hora Colombia (UTC-5) | Evidencia |
| --- | --- | --- |
| PO-02 (delegación de PO-01) | 12:39:02 | [@Joseber32](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744096757) |
| SM-01 | 12:45:15 | [@eljefewichi23-sketch](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744272921) |
| D06 | 12:43:32 | [@DanBan1919](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744224188) |
| D04 | 13:49:59 | [@MariA-00001](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7746088086) |
| D08/D09 | 13:05:53 | [@Tolo-33](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744861014) |

La ratificación es actual y no acredita firmas, reuniones ni demostraciones en fechas anteriores. La compatibilidad académica de la delegación queda sujeta a las reglas de evaluación aplicables.

<!-- MVP-28847 -->

### Estado de criterios contractuales — 15/12/2026

- Criterios acreditados mediante la reconciliación técnica: 15/15.
- Ratificaciones contractuales registradas: 5/5.
- Se mantienen las fechas y los antecedentes históricos.
- La acreditación se sustenta en las pruebas automatizadas, las comprobaciones API, PostgreSQL y navegador documentadas en la sección 11 y en la trazabilidad consolidada.
- Las ratificaciones no sustituyen una demostración académica presencial ni acreditan reuniones históricas.
HU-06 queda acreditada mediante la prueba HTTP directa del 15/12/2026: PATCH de una subasta ACTIVA por su propietario autenticado, HTTP 409 AUCTION_CONFLICT, rechazo específico por estado y 12/12 campos conservados.

La duración de 24, 48 o 72 horas indicada como pendiente en RN-06 queda ratificada mediante la [decisión actual de Producto](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/2#issuecomment-7743338911).

<!-- MVP-28849 -->

### Evidencia complementaria HU-06 — 15/12/2026

La prueba directa del paso 288.48.3 acredita el criterio de edición prohibida de una subasta ACTIVA.

- Subasta de demostración: ID 4.
- Propietario autenticado: ID 3, rol USER.
- Solicitud PATCH con protección CSRF.
- HTTP 409, código AUCTION_CONFLICT.
- Mensaje: Solo se pueden editar subastas en estado RECHAZADA.
- Estado anterior y posterior: ACTIVA.
- Campos comparados sin cambios: 12/12.

[Evidencia técnica](../Docs/Evidencias_Entrega_MVP/hu06/README.md).

Criterios del Sprint 2 acreditados: 15/15.
