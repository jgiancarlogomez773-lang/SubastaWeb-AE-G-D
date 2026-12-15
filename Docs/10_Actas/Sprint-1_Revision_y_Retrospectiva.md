# Acta de revisión y retrospectiva — Sprint 1

| Campo | Valor |
|---|---|
| **Sprint** | 1 (18 al 23 de noviembre de 2026) |
| **Fecha de la reunión** | _por completar_ |
| **Facilita** | SM-01 |
| **Asistentes** | _por completar_ |

## 1. Objetivo del sprint y resultado
**Objetivo:** un usuario puede registrarse, iniciar sesión y enviar una solicitud de publicación que queda privada hasta que un administrador la revise (HU-01 a HU-04).

**Resultado:** 21 de 21 tareas cerradas; hito "Sprint 1" cerrado en GitHub. Verificación integrada con API y base de datos reales en el issue #30 (T1-18).

| Equipo | Tareas cerradas | Horas estimadas |
|---|---|---|
| Producto y Scrum | 3 de 3 | 6 |
| Diseño | 2 de 2 | 8 |
| Frontend | 6 de 6 | 24 |
| Backend | 6 de 6 | 24 |
| Base de datos | 4 de 4 | 16 |
| **Total** | **21 de 21** | **78** |

## 2. Revisión con Product Owners y cliente
- Incremento mostrado: _por completar_
- Observaciones del cliente: _por completar_
- Decisiones: _por completar_ (por ejemplo, el tope máximo del precio inicial, aún sin definir)

## 3. Retrospectiva

> **Borrador propuesto a partir del historial del repositorio, no de lo dicho en la reunión.** El equipo debe validarlo, editarlo y completarlo.

**Qué salió bien**
- Las 21 tareas se cerraron en el sprint y las cinco áreas cumplieron el 100% de lo planeado.
- Una prueba integrada con API y base de datos reales (T1-18) comprobó el recorrido completo de registro, login y solicitud.
- Cada tarea quedó enlazada a un PR y las reglas de negocio se acordaron por escrito (acta G1-01), así que diseño, backend, base de datos y frontend aplicaron las mismas.

**Qué mejorar**
- Parte de la evidencia llegó después del cierre de las tarjetas (G1-02, T1-13, T1-14): se cerró antes de dejar la evidencia que pide cada tarea.
- Las migraciones de base de datos (V2 y V3) quedaron en ramas encadenadas y llegaron a `main` tarde (PR #102), lo que dejó un periodo con `main` sin poder arrancar el backend.
- El frontend se construyó sobre un contrato de una rama sin fusionar y hubo que corregirlo (PR #100); además su estilo no sigue la guía de diseño entregada.
- La validación de PO-02 y las firmas de aceptación no se dieron dentro del sprint.
- Ramas antiguas sin borrar tras la fusión.

**Acciones propuestas para el Sprint 2** (responsables por asignar)
- Dejar la evidencia en la tarjeta antes de cerrarla.
- Fusionar a `main` solo en PR cortos y trabajar siempre sobre `main` actualizado, incluidas las migraciones.
- Alinear el estilo del frontend con la guía de diseño desde la primera pantalla del sprint.
- Pedir la validación visual de PO-02 durante el sprint, no al final.
- Borrar la rama al fusionar.

## 4. Pendientes de cierre registrados
- Firma de aceptación en `contratos/sprint-1.md`, sección 9.
- Validación visual de PO-02 sobre registro, login y nueva subasta.
- Evidencia de T1-13 y T1-14 en sus tarjetas (#25 y #26).
- Alinear el estilo del frontend con la guía de diseño.

## 5. Aprobación
| Rol | Responsable | Fecha | Aprobado |
|---|---|---|---|
| Scrum Master | SM-01 | | [x] |
| Product Owner | PO-01 | | [x] |
| Product Owner | PO-02 | | [x] |

<!-- MVP-28847 -->

## 6. Reconciliación documental posterior — 15/12/2026

Esta actualización registra resultados comprobados posteriormente. No constituye el acta de una nueva reunión ni modifica la fecha o los asistentes de la retrospectiva original.

- [x] Cinco ratificaciones contractuales incorporadas al contrato del Sprint 1.
- [x] Validación visual actual de Producto registrada en [T1-01](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/13).
- [x] Evidencias de T1-13 y T1-14 reconciliadas en [#25](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/25) y [#26](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/26).
- [x] Recorrido integrado histórico de [T1-18](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/30#issuecomment-7122594263) revisado.
- [x] Tope máximo del precio inicial ratificado por [Producto](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/2#issuecomment-7743338911): 1.000.000.000 COP.

La validación visual del producto implementado no equivale a una certificación retrospectiva de coincidencia exacta con todos los prototipos originales.

Las observaciones y acciones propuestas de la retrospectiva se conservan. No se atribuye al equipo una discusión o aprobación de esas acciones que no esté documentada.

Ratificaciones contractuales:

- [Producto — PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744096757).
- [Scrum Master — SM-01](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744272921).
- [Backend — D06](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744224188).
- [Frontend — D04](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7746088086).
- [Base de datos / QA — D08/D09](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7744861014).
