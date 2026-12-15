# Acta de decisiones — G4-01 Priorizar entrega final y decidir extras

**Proyecto:** SubastaWeb · **Sprint:** 4 · **Tarea:** G4-01 · **Responsable:** PO-01 · **Estimación:** 2 h
**Documentos base:** SRS-SW-004 v4.0, PLAN-SW-004 v4.0 y `contratos/sprint-4.md` (HU-14 a HU-18, RN-13, RN-16)
**Fecha de entrega final:** 14/12/2026

> Borrador para revisión de PO-01. Las decisiones quedan vigentes solo cuando PO-01 firme la sección 5. Las historias condicionales se marcan "Incluida" o "Fuera" en la sección 2 al momento de decidir.

## 1. Prioridad de la entrega

| Prioridad | Historia | Decisión propuesta |
| --- | --- | --- |
| **P0 bloqueante** | HU-14 Resultados finales (T4-01…T4-04, T4-09, T4-10, T4-15…T4-18) | Sin esta historia **no se libera** el MVP. Incluye alias y monto del ganador, "Sin ofertas" y que una subasta ACTIVA no declare ganador. |
| Condicionada | HU-15 Mis ofertas (T4-05, T4-11) | Solo si se cumple el criterio de la sección 3. |
| Condicionada | HU-16 Filtros de catálogo (T4-06, T4-12) | Solo si se cumple el criterio de la sección 3. |
| Condicionada | HU-17 Historial de moderación (T4-07, T4-13) | Solo si se cumple el criterio de la sección 3. |
| Condicionada | HU-18 Administración de usuarios (T4-08, T4-14) | Solo si se cumple el criterio de la sección 3. |

## 2. Decisión sobre los extras

| Historia | Incluida | Fuera de esta entrega | Motivo (PO-01) |
| --- | --- | --- | --- |
| HU-15 Mis ofertas | [ ] | [ ] |El MVP no está libre de bloqueantes: falta HU-14. Se pasa a trabajo posterior al MVP.|
| HU-16 Filtros de catálogo | [ ] | [ ] |Mismo criterio. El catálogo público ya funciona sin filtros y no afecta el recorrido P0.|
| HU-17 Historial de moderación | [ ] | [ ] |Es de uso interno del ADMIN y no es necesaria para la demo. La decisión por ronda ya queda registrada.|
| HU-18 Administración de usuarios | [ ] | [ ] |Es una historia solo administrativa y sin dependencia del recorrido P0. Queda como mejora posterior.|

Las historias que queden fuera se registran como trabajo posterior al MVP; sus tareas no cuentan para el cierre del sprint.

## 3. Criterio de liberación

Los extras solo se incluyen si **no hay defectos bloqueantes del MVP**. El MVP se libera cuando se cumplen todas estas condiciones:

- [ ] HU-14 cumple sus tres criterios de aceptación, con evidencia en las tarjetas.
- [ ] El recorrido P0 funciona de punta a punta: registro, inicio de sesión, solicitud, moderación, puja, cierre y resultado (T4-04, T4-17).
- [ ] Sin errores P0 abiertos en pujas, cierre ni seguridad (RN-13, RN-14, RN-16).
- [ ] El resultado público muestra el **alias** del ganador, sin correo ni teléfono (RN-16).
- [ ] Entorno de demostración, README y prueba de humo listos (T4-18).
- [ ] Contratos y migraciones revisados, y las firmas del contrato del sprint completas.

## 4. Qué desbloquea esta acta

T4-01, T4-11, T4-12, T4-13, T4-14 y G4-02 (plan de demo y validación final de PO-02).

## 5. Aprobación

- [ ] Enlace al acta agregado como evidencia en la tarjeta de G4-01 del tablero.
- [ ] PO-02 informado para planificar la demo (G4-02).

| Rol | Responsable | Fecha | Aprobado |
| --- | --- | --- | --- |
| Product Owner | PO-01 | 11/12/2026 | [x] |


## Actualizacion de alcance - 15/12/2026

[Decision oficial de PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7722473881).

En ejercicio de las facultades autorizadas por PO-01, se aprueba la inclusion condicionada de:

| Historia | Incluida | Fuera | Tareas |
| --- | --- | --- | --- |
| HU-15 Mis ofertas | [x] | [ ] | T4-05, T4-11 |
| HU-16 Filtros de catalogo | [x] | [ ] | T4-06, T4-12 |
| HU-17 Historial de moderacion | [x] | [ ] | T4-07, T4-13 |
| HU-18 Administracion de usuarios | [x] | [ ] | T4-08, T4-14 |

Esta decision posterior sustituye la propuesta inicial de exclusiones en materia de alcance, sin modificar retrospectivamente la firma historica de PO-01.

HU-14 mantiene prioridad P0. La inclusion de extras exige preservar las funcionalidades anteriores, seguridad, privacidad, integridad, contratos, pruebas y trazabilidad.

La decision de alcance no constituye aceptacion definitiva del producto ni autorizacion automatica de merge.

## Decisión definitiva de alcance — 15/12/2026

Esta decisión posterior sustituye la propuesta histórica de aplazamiento de la sección 2.

| Historia | Incluida | Fuera | Decisión vigente |
| --- | --- | --- | --- |
| HU-14 | [x] | [ ] | P0 funcional aceptado |
| HU-15 | [x] | [ ] | Mis ofertas |
| HU-16 | [x] | [ ] | Filtros de catálogo |
| HU-17 | [x] | [ ] | Historial de moderación |
| HU-18 | [x] | [ ] | Administración de usuarios |

Fuentes: [autorización de PO-01](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7686572124), [decisión de inclusión](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7722473881) y [aceptación funcional definitiva](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7742004714).

### Verificación técnica de liberación

- [x] HU-14 acreditada con ganador, sin ofertas y ausencia de resultado anticipado.
- [x] Recorrido P0 acreditado mediante escenarios complementarios.
- [x] Sin bloqueantes P0 identificados en las regresiones ejecutadas.
- [x] Alias público sin correo ni teléfono.
- [x] Entorno de demostración, README y smoke test acreditados.
- [x] Firmas contractuales completas (ratificaciones del 15/12/2026).

Se conserva la aprobación histórica de PO-01. La aceptación funcional posterior de PO-02 no sustituye las firmas restantes ni acredita por sí sola la ratificación de SM-01.


<!-- MVP-28839 -->

## Estado posterior de liberación — 15/12/2026

Se mantienen HU-14 a HU-18 dentro del alcance funcional aceptado.

La [aceptación definitiva de Producto](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7742004714)
y la [ratificación de SM-01](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/12#issuecomment-7743678607)
están registradas.

Los cuatro milestones están cerrados y no quedan issues abiertos
en el inventario oficial de 86 tareas y controles.

La revisión académica externa, las firmas contractuales individuales
y la demostración formal se mantienen diferenciadas de este cierre.

<!-- MVP-28847 -->

## Formalización contractual — 15/12/2026

Se registran las cinco ratificaciones individuales de los responsables en cada uno de los cuatro contratos: 20/20 registros de aceptación.

- [Producto — PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744096757).
- [Scrum Master — SM-01](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744272921).
- [Backend — D06](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744224188).
- [Frontend — D04](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7746088086).
- [Base de datos / QA — D08/D09](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744861014).

La aceptación de Producto corresponde a PO-02 en ejercicio de la delegación vigente. El comentario fue registrado por Dan con autorización expresa de PO-02.

Los estados anteriores de firmas pendientes se conservan como antecedentes y quedan superados por esta actualización.

La revisión técnica acredita los 51 criterios contractuales. La prueba HTTP directa de HU-06 del 15/12/2026 confirmó el rechazo de edición de una subasta ACTIVA mediante HTTP 409 AUCTION_CONFLICT y la conservación de 12/12 campos.

La demostración académica formal y la compatibilidad académica de la delegación permanecen diferenciadas del cierre técnico y administrativo.

<!-- MVP-28849 -->

### Cierre de criterios contractuales — 15/12/2026

- Sprint 1: 12/12.
- Sprint 2: 15/15.
- Sprint 3: 12/12.
- Sprint 4: 12/12.
- Total: 51/51 criterios acreditados.
- Ratificaciones contractuales: 20/20.

[Última evidencia dirigida de HU-06](../Evidencias_Entrega_MVP/hu06/README.md).

La demostración académica formal y la compatibilidad académica de la delegación de Producto no se presentan como verificaciones ya realizadas.
