# Auditoría comparativa de T3-09, T3-10 y T4-09

12 de diciembre de 2026 · SubastaWeb-AE-G-D · Backend

## Alcance y procedencia

Se examinó la integración local en `integracion/recuperacion-sprint-3` (HEAD `3de6e49` más cambios sin commit), la referencia `origin/feat/t3-09-validate-bid` en `d9b8b8e` y el frontend `origin/feat/t3-06-refrescar-ofertas` en `d94ffcc`. Las líneas remotas corresponden al árbol publicado, no a una copia de trabajo privada. La evidencia de ejecución local se recoge en [el informe de integración](evidencia_T3-09_T3-10_Integracion.txt).

La comparación usó `git show`, `git grep`, `git ls-tree`, `git log` y `git diff`. El ancestro común es `56cb797`. La diferencia de 36 archivos de backend/src (+585, −1426) entre HEAD y la fotografía remota incluye cambios de integración ausentes en la base antigua. No representa la contribución individual de Yeison ni predice el resultado de integrar las ramas.

## Autoría y alcance del aporte

Yeison gallardo publicó `d9b8b8e`, «feat(T4-09): add auction result endpoint with anonymized winner data». El cambio propio respecto al ancestro afecta cinco archivos. Modifica AuctionController y AuctionService, añade AuctionResultResponse, BidRepository y AuctionResultIntegrationTest. Incluye el POST, la identidad de sesión, la comprobación del comprador, la transacción, la reutilización del bloqueo pesimista, la consulta del máximo y la propuesta de resultado con DTO y pruebas.

La consolidación local incorpora la comprobación del comprador de Yeison y verifica también su rol vigente. El bloqueo ya existía para moderación y ambas propuestas lo reutilizan. Se conservan el modelo y las consultas integradas de catálogo y cierre. T4-09 sigue fuera de este bloque.

## Hallazgos de la entrega publicada

Las rutas Java se expresan desde backend/src/main/java/com/subastaweb o el paquete homólogo de pruebas.

| Gravedad | Ubicación en d9b8b8e | Evidencia y efecto |
|---|---|---|
| Bloqueante, heredado | domain/Auction.java 18, 96, 207 · domain/ErrorCode.java 10 · persistence/AuctionRepository.java 4, 21 | Seis bloques de conflicto ya presentes en 56cb797. Yeison resolvió otros en el controlador y servicio. Estos seis pendientes impiden compilar y no se originaron en su commit. |
| Bloqueante | api/AuctionController.java 14–15, 123–133 · application/AuctionService.java 397–411 | Faltan BidRequest, Bid y la definición de AuctionRules.validateBid. No se puede acreditar la validación de estado, plazo, autopuja o importe en la entrega publicada. |
| Bloqueante | persistence/BidRepository.java 9–15 | Las consultas esperan b.auction y b.bidder. El modelo integrado almacena auctionId y bidderId, importe BigDecimal y fecha explícita. El constructor remoto tampoco coincide. |
| Alta | security/SecurityConfig.java 67–75 · api/AuctionController.java 123–133 | La regla general exige sesión, pero no limita el POST a USER. Retornar la entidad directamente crea riesgo de serialización de datos internos. La ausencia de Bid impide comprobar la respuesta efectiva. |
| Alta | application/AuctionService.java 397–411 | Hay transacción y lectura del máximo después de findByIdForUpdate. No se observa traducción de excepciones V6 ni relectura de la fecha asignada por el trigger. Un ID inexistente usa VALIDATION_ERROR. |
| Bloqueante | application/AuctionService.java 164–170, 241–245 | Setters no disponibles y sobrecarga AuctionResponse.from(auction, reason) ausente. La ruta de aprobación omite approvedAt, requerido por V2, líneas 35–37. |

No se encontró BidPlacementTest, SimultaneousBidsTest ni una prueba equivalente del POST en la referencia publicada. AuctionIntegrationTest 609 prueba moderación concurrente. Las nueve pruebas reportadas no se pudieron reproducir ni vincular a este árbol. No se ejecutó Maven remoto ni se verificó CI externo. Este hallazgo no permite concluir qué archivos posee el autor fuera de la referencia examinada.

## Comparación de los siete archivos locales originales

| Archivo | Decisión |
|---|---|
| api/BidController.java | Un solo POST, entero JSON estricto, identidad de sesión y respuesta limitada a amount y placedAt. |
| application/BidService.java | Comprobación del comprador inspirada en Yeison, rol actual, política de visibilidad, READ_COMMITTED, bloqueo, reloj y líder posteriores al bloqueo, flush y relectura de fecha. |
| application/AuctionCatalogService.java | Comparte el cálculo del mínimo con el detalle y distingue la primera oferta. |
| domain/Auction.java | Mapea min_increment de V2, incluido un incremento superior a COP 1.000. |
| domain/ErrorCode.java | Conserva SELF_BID_NOT_ALLOWED, AUCTION_CLOSED y BID_BELOW_MINIMUM. |
| security/SecurityConfig.java | Limita el POST a USER y mantiene el historial público. |
| api/BidIntegrationTest.java | Conserva siete escenarios iniciales y añade sesión obsoleta y cuatro carreras. Las pruebas privadas reflejan la decisión acordada en esta consolidación. |

La regla general del contrato S3, línea 11, prevalece para terceros sobre EN-09 en estados privados según decisión expresa de integración. Se responde 404 como para una subasta inexistente. El dueño recibe 403 por autopuja. FINALIZADA ajena conserva 409. EN-03 y EN-04 distinguen 422 inicial y 409 posterior. No se cambió ningún contrato ni migración.

## T4-09 pendiente

El contrato S4, líneas 16–24, 67 y 83–84, exige resultado público sin ganador anticipado. Se recomienda conservar la ruta GET /api/v1/auctions/{id}/result y valorar el DTO de Yeison (api/dto/AuctionResultResponse.java 5–11).

| Gravedad | Ubicación remota | Corrección propuesta |
|---|---|---|
| Crítica | application/AuctionService.java 414–440 | Sin comprobar FINALIZADA, una ACTIVA con pujas puede declarar ganador. Devolver 409 sin ganador para ACTIVA. |
| Alta | security/SecurityConfig.java 70–75 · AuctionService.java 418–430 | Habilitar GET público solo con control de visibilidad. Ocultar privadas e inexistentes con 404. Actualmente la ruta exige sesión y el servicio usa findById sin filtro. |
| Alta | AuctionService.java 421–439 · BidRepository.java 14–15 | Usar winningBidId de T3-14 en vez de recalcular sin corte temporal y con desempate distinto. FINALIZADA sin ofertas debe indicar «Sin ofertas». |
| Alta | AuctionService.java 443–457 | La inicial y el ID estable permiten correlación entre subastas. Reutilizar el alias por subasta de AuctionCatalogService.java 135. |
| Media | api/AuctionResultIntegrationTest.java 53–67, 89, 107, 131 | Hay tres casos con repositorios simulados y MockMvc independiente. Cubren resultado vacío, con oferta y excepción por inexistencia. Faltan filtros reales, privacidad, estados activos y privados, HTTP 404 y ganador persistido. |

## Compatibilidad y estrategia

- Sprint 2. Preservar approve y reject, eventos de creación, moderación y reenvío (AuctionService local 154–172, 216, 387), control de versión, motivo de rechazo, imágenes y pruebas de autenticación. La ausencia de estos cambios posteriores en la base remota no implica una eliminación atribuible al compañero.
- T3-11 a T3-14. Mantener el repositorio integrado, paginación, alias, currentPrice, minNextBid, serverTime, endsAt y la elección idempotente de ganador en AuctionClosingService 42–65. Las migraciones V1–V6 coinciden entre árboles.
- Frontend d94ffcc. services/pujas.js 306–310 envía amount y relee el detalle tras el POST. En 155 ignora placedAt. En 281–300 recalcula el mínimo sin minNextBid, puede usar el tamaño de página como total y tratar fallos como historial vacío. FormularioPuja.vue 162–194 procesa 422, 409 y 403. Son hallazgos estáticos, sin modificaciones ni ejecución del frontend.
- Recuperar la referencia exacta de las pruebas reportadas y revisar los aportes adicionales con Yeison conservando su autoría. Evitar importar archivos completos, duplicar el POST o sustituir las consultas de catálogo y cierre. Revisar T4-09 por separado con pruebas de seguridad y persistencia. No se efectuó ninguna operación de integración Git.
