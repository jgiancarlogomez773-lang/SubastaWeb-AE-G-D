# Consolidacion tecnica de los contratos S1-S4

Fecha: 15/12/2026.

Base funcional: PR #139 integrado en main.

## Resultados

| Sprint | Historias | Evidencia principal |
|---|---|---|
| S1 | HU-01 a HU-04 | AuthIntegrationTest, AuthorizationIntegrationTest, AuctionIntegrationTest, AuctionAccessPolicyTest, CatalogIntegrationTest y T1-18 |
| S2 | HU-05 a HU-09 | MyAuctionsIntegrationTest, AuctionIntegrationTest, AuthorizationIntegrationTest, CatalogIntegrationTest y T2-18 |
| S3 | HU-10 a HU-13 | BidIntegrationTest, BidSessionIntegrationTest, AuctionClockIntegrationTest, AuctionClosingIntegrationTest, CatalogIntegrationTest, T3-17 y T3-18 |
| S4 | HU-14 a HU-18 | AuctionResultIntegrationTest, AuctionResultClosureIntegrationTest, MyBidIntegrationTest, CatalogIntegrationTest, AdminQueryIntegrationTest y T4-16 a T4-18 |

Las suites automatizadas publicadas registran 170 pruebas de backend
y 83 de frontend aprobadas. Los resultados de navegador y PostgreSQL
complementan esa cobertura.

## Contratos

- [Sprint 1](../../contratos/sprint-1.md)
- [Sprint 2](../../contratos/sprint-2.md)
- [Sprint 3](../../contratos/sprint-3.md)
- [Sprint 4](../../contratos/sprint-4.md)

## Evidencias

- [Resultados backend](backend-resultados.csv)
- [Resultados navegador](resultados-navegador.csv)
- [Validacion movil](movil/README.md)
- [Informe tecnico](INFORME_TECNICO.md)

## Estado de formalizacion

Las tablas de firmas de los cuatro contratos siguen pendientes.
La evidencia tecnica y el cierre de tareas no sustituyen las firmas
ni la aceptacion definitiva de Producto.

La autorizacion interna de PO-02 consta en el acta de ampliacion
de responsabilidades de Producto y en el issue #133.

Se preservan las aprobaciones historicas. No se atribuyen nuevas
firmas a terceros ni se modifican retrospectivamente sus fechas.

La cobertura indicada por suite no constituye por si sola una
verificacion individual de cada criterio contractual.
## Actualización de formalización — 15/12/2026

- [Aceptación funcional definitiva de Producto](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7742004714).
- PR #139: integración funcional del MVP.
- PR #140: evidencias móviles y estabilización.
- 100 capturas consolidadas, sin duplicados exactos en el conjunto publicado.
- 24 capturas móviles distribuidas en T4-04 y 39 tarjetas adicionales.
- 44 casillas técnicas reconciliadas en 17 tareas.
- 72 tareas técnicas cerradas; 71 con todas sus casillas marcadas.
- T4-15 conserva pendiente la verificación del prerrequisito G4-03.

La aceptación funcional de Producto ya no está pendiente. Permanecen diferenciadas la formalización de firmas, la ratificación de SM-01, la revisión académica externa y el cierre administrativo.

Los contratos conservan sus criterios originales y sus tablas de firmas. Las notas de reconciliación no modifican fechas históricas ni sustituyen aprobaciones individuales.

## Antecedentes de gestión y diseño

### Sprint 1

- [G1-01: evidencia original de PO-01](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/1#issuecomment-7071005359).
- [T1-01: solicitud histórica de validación visual](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/13#issuecomment-7257153196).

### Sprint 2

- [G2-01: acta de moderación](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/4#issuecomment-7621835962).
- [T2-01: observaciones originales de PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/31#issuecomment-7657680336).
- [T2-02: observaciones originales de PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/32#issuecomment-7657707846).

La regresión posterior acredita funcionalidades de registro, navegación móvil, moderación, confirmaciones, edición, reenvío, catálogo y privacidad.

La decisión vigente sobre acceso público a solicitudes privadas es 404. Las observaciones históricas no sustituyen las decisiones posteriores de Producto.

La aceptación funcional definitiva registrada en #133 y las evidencias consolidadas se refieren al producto implementado. No se presentan como aprobación retrospectiva de cada prototipo original ni como acreditación individual de todas las observaciones de diseño.

Se conservan los antecedentes y estados históricos de las tarjetas. No se atribuyen comunicaciones, firmas ni revisiones independientes que no estén acreditadas.
