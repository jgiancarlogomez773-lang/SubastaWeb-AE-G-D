# Contrato del Sprint 3 — Motor de ofertas y cierre automático

**Proyecto:** SubastaWeb · **Documentos base:** SRS-SW-004 v4.0 y PLAN-SW-004 v4.0 · **Hito de cierre:** HITO-S3
**Fechas:** inicio mar 01/12/2026 · entrega dom 06/12/2026

> Este contrato fija lo que el equipo se compromete a entregar y lo que Frontend, Backend y Base de datos deben respetar entre sí. Cualquier cambio de alcance lo decide PO-01 y se registra en este archivo mediante Pull Request.

## 1. Convenciones comunes de la API
- Prefijo de rutas: `/api/v1`. Fechas en ISO 8601 UTC. Montos en COP, enteros sin decimales.
- Errores con `code`, `message`, `requestId` y `details`, sin revelar secretos.
- Códigos HTTP: 401 sesión no válida · 403 rol/propiedad · 404 no disponible o privado · 409 conflicto/cerrada/versión antigua · 422 validación.
- Códigos estables: `AUTH_REQUIRED`, `FORBIDDEN`, `AUCTION_NOT_PUBLIC`, `STALE_REVIEW`, `AUCTION_CLOSED`, `BID_BELOW_MINIMUM`, `SELF_BID_NOT_ALLOWED`, `INVALID_IMAGE`, `INVALID_CREDENTIALS`, `EMAIL_ALREADY_REGISTERED`, `AUCTION_CONFLICT`, `MODERATION_CONFLICT`, `VALIDATION_ERROR`.

## 2. Historias comprometidas

### HU-10 — Registrar puja
**Historia:** Como comprador, quiero ofertar de forma válida y segura.  
**Prioridad:** Debe · **RF:** RF-PUJ-01, RF-PUJ-02, RF-PUJ-03  
**Tareas vinculadas:** T3-01, T3-03, T3-04, T3-09, T3-10, T3-15, T3-16, T3-17, T3-18.

**Criterios de aceptación**
- [x] Dado ACTIVA ajena, cuando oferto mínimo válido, entonces se registra 201.
- [x] Dado el vendedor, cuando intenta ofertar, entonces se rechaza.
- [x] Dado dos ofertas simultáneas por debajo del nuevo mínimo, cuando compiten, entonces solo persiste la válida.

**Mensajes de HU-10 · D03 y D08** ([#133, ratificación de PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7686711115)).

- Validación local por debajo del mínimo → «Tu oferta debe ser de al menos [mínimo vigente] COP.»
- HTTP 409 `BID_BELOW_MINIMUM` → «El importe ya no alcanza el mínimo vigente. Revisa el precio y el historial antes de volver a ofertar.» Se refresca el detalle y se muestra `minNextBid`. El código por sí solo no identifica quién ofertó.
- HTTP 409 `AUCTION_CLOSED` → «Esta subasta ya terminó; no se aceptan más ofertas.» Se bloquea el envío.
- EN-12 → «No pudimos confirmar si tu oferta se registró. Actualiza la subasta antes de volver a intentarlo.» Consultar precio e historial antes de decidir si se reintenta. La aplicación no repite automáticamente el POST. Según [D09 · PO-02, 14/12/2026](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7695306970), se acepta que el transporte del navegador pueda repetirlo. Si el primer envío se registró y el segundo devuelve 409 por mínimo insuficiente, se mantiene D03. Se conserva la implementación sin añadir idempotencia.

**D07.** Las pujas se almacenan en `NUMERIC(14,0)`. V8 permite 15 dígitos únicamente en la suma interna del líder y el incremento. Si el mínimo supera el rango almacenable, ninguna oferta representable lo alcanza. Se mantiene el vencimiento previsto.

### HU-11 — Precio actual e historial
**Historia:** Como visitante, quiero observar precio líder e historial público.  
**Prioridad:** Debe · **RF:** RF-PUJ-04  
**Tareas vinculadas:** T3-01, T3-05, T3-06, T3-11, T3-12.

**Criterios de aceptación**
- [x] Dado subasta sin ofertas, cuando consulto precio actual, entonces se muestra precio inicial.
- [x] Dado ofertas aceptadas, cuando consulto historial, entonces veo precio líder y orden.
- [x] Dado visitante, cuando consulta pujas, entonces no recibe datos personales.

### HU-12 — Temporizador
**Historia:** Como participante, quiero saber cuánto tiempo queda.  
**Prioridad:** Debe · **RF:** RF-TMP-01  
**Tareas vinculadas:** T3-01, T3-02, T3-07, T3-08, T3-13.

**Criterios de aceptación**
- [x] Dado ACTIVA, cuando carga detalle, entonces se muestra contador basado en ends_at y server_time.
- [x] Dado vencimiento, cuando transcurre el tiempo, entonces el contador llega a cero.
- [x] Dado reloj local adulterado, cuando intento pujar después de ends_at, entonces el servidor rechaza.

### HU-13 — Cierre y ganador interno
**Historia:** Como sistema, quiero finalizar vencidas y guardar ganador o nulo.  
**Prioridad:** Debe · **RF:** RF-CIE-01, RF-CIE-02  
**Tareas vinculadas:** T3-02, T3-08, T3-14, T3-15, T3-18.

**Criterios de aceptación**
- [x] Dado una ACTIVA vencida, cuando corre el trabajo de cierre, entonces pasa a FINALIZADA.
- [x] Dado 0 pujas, cuando cierra, entonces winner_bid_id queda NULL.
- [x] Dado doble ejecución del trabajo, cuando vuelve a cerrar, entonces resultado permanece inalterado.

## 3. Endpoints del sprint

| Método | Ruta (prefijo /api/v1) | Actor | Operación | HU | HTTP |
| --- | --- | --- | --- | --- | --- |
| POST | /auctions/{id}/bids | USER no vendedor | Crear puja válida | HU-10 | 201 / 401 / 403 / 409 / 422 |
| GET | /auctions/{id}/bids?page=0&size=12 | Público | Historial público resumido | HU-11 | 200 / 404 / 422 |

## 4. Contratos JSON esenciales

**Puja `POST /api/v1/auctions/{id}/bids`**

```json
{"amount":21000}
```

**Detalle público (salida parcial) `GET /api/v1/auctions/{id}`**

```json
{"id":42,"status":"ACTIVA","startingPrice":10000,"currentPrice":20000,
 "minNextBid":21000,"endsAt":"2026-11-02T17:00:00Z","serverTime":"2026-11-01T16:00:00Z"}
```

**Historial `GET /api/v1/auctions/{id}/bids`:** `page` desde 0 (por defecto 0) y `size` de 1 a 50 (por defecto 12). Las ofertas más recientes primero. El `alias` numera a los postores según su primera oferta; no se envían datos personales.

```json
{"items":[{"alias":"Postor 1","amount":21000,"placedAt":"2026-11-01T16:05:00Z"}],
 "page":0,"size":12,"totalItems":1,"totalPages":1}
```

## 5. Reglas de negocio aplicables

- **RN-08:** Primer bid >= precio inicial; siguientes >= mayor bid + COP 1.000.
- **RN-09:** El propietario no puede ofertar por su propia publicación.
- **RN-10:** No se admiten bids después de ends_at, incluso si el worker no ha cerrado.
- **RN-11:** El control de monto y el insert deben ejecutarse bajo bloqueo de la fila auction.
- **RN-12:** Cada puja válida es inmutable; no se eliminan bids en el MVP.
- **RN-13:** Al cerrar, gana la mayor oferta aceptada; si no hubo pujas, NULL.
- **RN-14:** El cierre es idempotente, aunque el job se ejecute varias veces.

## 6. Compromisos por equipo

| Equipo | Integrantes | Entrega mínima del sprint |
| --- | --- | --- |
| Diseño | D01 | T3-01 Prototipos puja, precio e historial; T3-02 Estados visuales del temporizador y cierre |
| Frontend (Vue 3) | D02, D03, D04 | T3-03 Formulario de pujas con estados; T3-04 Conectar POST pujas + conflictos 409; T3-05 Precio actual e historial público; T3-06 Refrescar ofertas tras puja; T3-07 Cuenta regresiva basada en hora servidor; T3-08 Estado finalizada y bloqueo visual |
| Backend (Spring Boot) | D05, D06, D07 | T3-09 Validar oferta ascendente y reglas; T3-10 Transacción de pujas simultáneas; T3-11 GET precio líder para un artículo; T3-12 GET historial paginado sin datos privados; T3-13 Fecha final y hora oficial en API; T3-14 Job cierre idempotente + ganador |
| Base de datos / QA | D08, D09 | T3-15 Migración bids y referencia de ganador; T3-16 Índices de ofertas y estrategia de bloqueo; T3-17 Fixtures y prueba de concurrencia sobre PostgreSQL; T3-18 Pruebas integradas de pujas y cierre |
| Producto | PO-01, PO-02 | G3-01 Confirmar reglas de puja y cierre; G3-02 Diseñar escenarios negativos de pujas |
| Scrum | SM-01 | G3-03 Activar Sprint 3 y revisar riesgos |

## 7. Cadena de dependencias y hito
- **HITO-S3** debe cumplirse antes de iniciar el siguiente sprint.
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
| 13/12/2026 | Se documenta la respuesta paginada del historial de pujas, con `placedAt`. | PO-01 |
| 14/12/2026 | EN-12 y E16 aceptados bajo D09. [Certificación local](../Docs/10_Actas/Certificacion_Tecnica_273_MVP.md). | [D09 · PO-02, 14/12/2026](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7695306970) |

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

### Evidencia específica de S3

HU-10 a HU-13 se contrastan con BidIntegrationTest, BidSessionIntegrationTest, AuctionClockIntegrationTest, AuctionClosingIntegrationTest y las pruebas PostgreSQL T3-17 y T3-18.

La prueba de concurrencia HTTP con dos compradores acredita una respuesta 201, una respuesta 409 y una única nueva puja persistida.

Las pruebas PostgreSQL de carga y cierre registran 100 y 30 transacciones ejecutadas, respectivamente, con verificaciones de integridad posteriores.

El cierre real se acredita mediante un escenario complementario con vencimiento controlado. No se atribuye a esa preparación artificial una aprobación ADMIN real.

S3-F09, EN-12 y el mensaje D03 se mantienen reconciliados conforme a D09. No se afirma idempotencia general de solicitudes de puja.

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
