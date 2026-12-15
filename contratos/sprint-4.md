# Contrato del Sprint 4 — Resultados y estabilización

**Proyecto:** SubastaWeb · **Documentos base:** SRS-SW-004 v4.0 y PLAN-SW-004 v4.0 · **Hito de cierre:** HITO-S4
**Fechas:** inicio mar 08/12/2026 · entrega dom 13/12/2026

> Este contrato fija lo que el equipo se compromete a entregar y lo que Frontend, Backend y Base de datos deben respetar entre sí. Los cambios de alcance corresponden a Producto y se registran mediante Pull Request. PO-02 dispone de facultades autonomas y no exclusivas conforme a la [autorizacion de PO-01](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7686572124).

## 1. Convenciones comunes de la API
- Prefijo de rutas: `/api/v1`. Fechas en ISO 8601 UTC. Montos en COP, enteros sin decimales.
- Errores con `code`, `message`, `requestId` y `details`, sin revelar secretos.
- Códigos HTTP: 401 sesión no válida · 403 rol/propiedad · 404 no disponible o privado · 409 conflicto/cerrada/versión antigua · 422 validación.
- Códigos estables: `AUTH_REQUIRED`, `FORBIDDEN`, `AUCTION_NOT_PUBLIC`, `STALE_REVIEW`, `AUCTION_CLOSED`, `BID_BELOW_MINIMUM`, `SELF_BID_NOT_ALLOWED`, `INVALID_IMAGE`, `INVALID_CREDENTIALS`, `EMAIL_ALREADY_REGISTERED`, `AUCTION_CONFLICT`, `MODERATION_CONFLICT`, `VALIDATION_ERROR`.

## 2. Historias comprometidas

### HU-14 — Resultados finales
**Historia:** Como visitante, quiero consultar el resultado cuando termina una subasta.  
**Prioridad:** Debe · **RF:** RF-RES-01  
**Tareas vinculadas:** T4-01, T4-02, T4-03, T4-04, T4-09, T4-10, T4-15, T4-16, T4-17, T4-18.

**Criterios de aceptación**
- [x] Dado FINALIZADA con pujas, cuando veo el resultado, entonces obtengo alias y monto ganador.
- [x] Dado FINALIZADA sin pujas, cuando veo resultado, entonces indica Sin ofertas.
- [x] Dado ACTIVA, cuando consulto resultado final, entonces no se declara ganador anticipadamente.

### HU-15 — Mis ofertas
**Historia:** Como usuario, quiero consultar mis ofertas registradas.  
**Prioridad:** Debería · **RF:** RF-CLI-01 · **INCLUIDA** (alcance funcional aceptado por [PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7742004714) el 15/12/2026)
**Tareas vinculadas:** T4-05, T4-11.

**Criterios de aceptación**
- [x] Dado USER, cuando consulta Mis ofertas, entonces ve exclusivamente sus pujas.
- [x] Dado USER A, cuando suplanta ID de USER B, entonces no recibe ofertas de B.

### HU-16 — Filtros de catálogo
**Historia:** Como visitante, quiero filtrar subastas aprobadas.  
**Prioridad:** Debería · **RF:** RF-CAT-03 · **INCLUIDA** (alcance funcional aceptado por [PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7742004714) el 15/12/2026)
**Tareas vinculadas:** T4-06, T4-12.

**Criterios de aceptación**
- [x] Dado catálogo público, cuando filtro categoría o título, entonces lista resultados públicos.
- [x] Dado filtro sin coincidencias, cuando ejecuto, entonces veo estado vacío sin privados.

### HU-17 — Historial de moderación
**Historia:** Como administrador, quiero auditar decisiones anteriores.  
**Prioridad:** Debería · **RF:** RF-MOD-05 · **INCLUIDA** (alcance funcional aceptado por [PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7742004714) el 15/12/2026)
**Tareas vinculadas:** T4-07, T4-13.

**Criterios de aceptación**
- [x] Dado ADMIN, cuando consulta una subasta reenviada, entonces ve decisiones por ronda.
- [x] Dado USER, cuando consulta auditoría, entonces recibe 403.

### HU-18 — Administración de usuarios
**Historia:** Como administrador, quiero consultar las cuentas registradas.  
**Prioridad:** Debería · **RF:** RF-ADM-01 · **INCLUIDA** (alcance funcional aceptado por [PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7742004714) el 15/12/2026)
**Tareas vinculadas:** T4-08, T4-14.

**Criterios de aceptación**
- [x] Dado ADMIN, cuando lista usuarios, entonces ve correo, nombre y rol.
- [x] Dado USER, cuando lista usuarios, entonces recibe 403.
- [x] Dado cualquier respuesta, cuando la examino, entonces no incluye password_hash.

## 3. Endpoints del sprint

| Método | Ruta (prefijo /api/v1) | Actor | Operación | HU | HTTP |
| --- | --- | --- | --- | --- | --- |
| GET | /auctions/{id}/result | Público | Resultado final o aún activo | HU-14 | 200 / 404 / 409 |
| GET | /bids/mine | USER | Mis ofertas | HU-15 | 200 / 401 / 403 |
| GET | /auctions | Público | Catálogo aprobado | HU-09,HU-16 | 200 |
| GET | /admin/auctions/{id}/reviews | ADMIN | Historial administrativo | HU-17 | 200 / 401 / 403 / 404 |
| GET | /admin/users | ADMIN | Listado usuarios | HU-18 | 200 / 401 / 403 / 422 |

## 4. Contratos JSON esenciales

**Error estable (formato común a toda la API)**

```json
{"code":"BID_BELOW_MINIMUM","message":"La oferta no supera el mínimo vigente","requestId":"req-123"}
```

**Resultado `GET /api/v1/auctions/{id}/result`:** solo hay resultado cuando la subasta está FINALIZADA. Mientras siga ACTIVA, aunque ya haya vencido y el cierre no haya corrido, responde 409 (`AUCTION_CONFLICT`). Una subasta privada o inexistente responde 404 (`AUCTION_NOT_PUBLIC`). El `alias` es el mismo del historial público (RN-16) y `ganador` es `null` si no hubo ofertas.

```json
{"id":42,"titulo":"Reloj antiguo de bolsillo","estado":"FINALIZADA","totalPujas":3,
 "ganador":{"alias":"Postor 1","importe":25000}}
```

## 5. Reglas de negocio aplicables

- **RN-13:** Al cerrar, gana la mayor oferta aceptada; si no hubo pujas, NULL.
- **RN-16:** El público consulta alias del ganador, sin correo ni teléfono.

## 6. Compromisos por equipo

| Equipo | Integrantes | Entrega mínima del sprint |
| --- | --- | --- |
| Diseño | D01 | T4-01 Diseño pantalla resultado y estado sin ofertas; T4-02 Revisión accesibilidad y consistencia del MVP |
| Frontend (Vue 3) | D02, D03, D04 | T4-03 Vista Vue ganador / sin ganador; T4-04 Integración y revisión visual del recorrido P0; T4-05 Vista Mis ofertas (incluida); T4-06 Filtros de catálogo Vue (incluida); T4-07 Historial de moderación UI (incluida); T4-08 Listado de usuarios ADMIN (incluida) |
| Backend (Spring Boot) | D05, D06, D07 | T4-09 API resultado final y anonimización; T4-10 Endurecimiento de API y errores P0; T4-11 GET /bids/mine (incluida); T4-12 GET catálogo con filtros (incluida); T4-13 GET historial ADMIN (incluida); T4-14 GET usuarios ADMIN (incluida) |
| Base de datos / QA | D08, D09 | T4-15 Semillas de demo y respaldo de release; T4-16 Auditar integridad winner y fechas; T4-17 E2E y regresión de cierre, pujas y seguridad; T4-18 Entorno demostración, README y smoke test |
| Producto | PO-01, PO-02 | G4-01 Priorizar entrega final y decidir extras; G4-02 Planificar demo y validación final |
| Scrum | SM-01 | G4-03 Gestionar estabilización y despliegue |

## 7. Cadena de dependencias y hito
- **HITO-S4** debe cumplirse antes de iniciar el siguiente sprint.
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
| 15/12/2026 | Inclusion de HU-15, HU-16, HU-17 y HU-18, condicionada a validacion tecnica, seguridad, integridad y trazabilidad. [Decision oficial](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7722473881). No implica aceptacion final ni merge automatico. | PO-02 |
| 15/12/2026 | Aceptación funcional definitiva de HU-14 a HU-18. Se confirma la inclusión de los extras. | [PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7742004714) |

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

### Evidencia específica de S4

HU-14 a HU-18 forman parte del alcance funcional aceptado.

HU-14: resultado con ganador, sin ofertas y ausencia de ganador anticipado.
HU-15: aislamiento de ofertas por identidad autenticada.
HU-16: filtros públicos, paginación y resultados vacíos.
HU-17: historial de decisiones por ronda y restricciones ADMIN.
HU-18: listado administrativo, control de rol y ausencia de hashes de contraseña.

La evidencia combina pruebas automáticas, API real, navegador, PostgreSQL y validación móvil.

El recorrido integral y el cierre con vencimiento controlado son escenarios complementarios, no una única ejecución continua desde el registro hasta el vencimiento natural.

El respaldo SQL no incluye por sí solo los archivos físicos de imágenes. La aceptación funcional no acredita una nueva demostración formal ante todos los responsables.

### Correspondencia HTTP verificada

AdminQueryIntegrationTest y MyBidIntegrationTest acreditan:

- GET /bids/mine: 200 para USER, 401 sin sesión y 403 para ADMIN.
- GET /admin/auctions/{id}/reviews: 200 para ADMIN, 401 sin sesión, 403 para USER y 404 para identificadores inexistentes o rutas no válidas.
- GET /admin/users: 200 para ADMIN, 401 sin sesión, 403 para USER y 422 ante paginación inválida.

Se documenta el comportamiento implementado y verificado, sin introducir cambios funcionales.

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

- Criterios acreditados mediante la reconciliación técnica: 12/12.
- Ratificaciones contractuales registradas: 5/5.
- Se mantienen las fechas y los antecedentes históricos.
- La acreditación se sustenta en las pruebas automatizadas, las comprobaciones API, PostgreSQL y navegador documentadas en la sección 11 y en la trazabilidad consolidada.
- Las ratificaciones no sustituyen una demostración académica presencial ni acreditan reuniones históricas.
