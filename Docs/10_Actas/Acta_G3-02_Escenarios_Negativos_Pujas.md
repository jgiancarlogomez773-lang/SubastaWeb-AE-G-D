# Acta de escenarios — G3-02 Diseñar escenarios negativos de pujas

**Proyecto:** SubastaWeb · **Sprint:** 3 · **Tarea:** G3-02 · **Responsable:** PO-02 (@Joseber32) · **Estimación:** 2 h
**Documentos base:** Acta G3-01, SRS-SW-004 v4.0, PLAN-SW-004 v4.0 y `contratos/sprint-3.md`
**Alcance:** HU-10, HU-11, HU-12 y HU-13

## 1. Escenarios negativos aprobados

| ID | Situación | Resultado esperado | Respuesta / mensaje |
| --- | --- | --- | --- |
| EN-01 | Visitante intenta pujar | La oferta no se registra | 401 `AUTH_REQUIRED` |
| EN-02 | El vendedor intenta pujar en su publicación | La oferta no se registra | 403 `SELF_BID_NOT_ALLOWED` |
| EN-03 | Usuario usa un monto menor al precio inicial | La oferta no se registra | 409 `BID_BELOW_MINIMUM` |
| EN-04 | Usuario usa un monto menor al líder más COP 1.000 | La oferta no se registra | 409 `BID_BELOW_MINIMUM` |
| EN-05 | Dos usuarios pujan simultáneamente por debajo del nuevo mínimo | Solo persiste la puja válida que ganó la carrera | 201 para la válida; 409 para las rechazadas |
| EN-06 | Otra persona supera el mínimo mientras la oferta está pendiente | El cliente recibe conflicto y debe refrescar el precio | 409 `BID_BELOW_MINIMUM` |
| EN-07 | Se intenta pujar después de `ends_at`, aunque el cierre aún no haya corrido | La oferta no se registra | 409 `AUCTION_CLOSED` |
| EN-08 | El reloj del navegador está desfasado | La hora local no modifica la decisión | Se usa `serverTime` y `endsAt` del servidor |
| EN-09 | Se intenta pujar sobre una subasta PENDIENTE, RECHAZADA o FINALIZADA | La oferta no se registra | PENDIENTE o RECHAZADA: 404 `AUCTION_NOT_PUBLIC` (no se revela que existe). FINALIZADA: 409 `AUCTION_CLOSED` |
| EN-10 | Se intenta pujar una cantidad no entera, negativa o vacía | La oferta no se registra | 422 `VALIDATION_ERROR` |
| EN-11 | La carga del detalle falla por red | No se muestra un temporizador inexacto como válido | Estado de carga/error y botón Reintentar |
| EN-12 | El comprador envía una oferta y se pierde la conexión antes de recibir respuesta | La oferta no se marca como registrada en la interfaz si no se recibió respuesta satisfactoria; el servidor pudo haberla registrado | Error visual; actualizar la subasta y verificar el precio e historial antes de reintentar |
| EN-13 | El cierre se ejecuta antes del vencimiento | No cambia ninguna subasta | Cero subastas cerradas |
| EN-14 | Una subasta vencida tiene pujas | Pasa a FINALIZADA una sola vez | El mayor bid válido queda como ganador |
| EN-15 | Una subasta vencida no tiene pujas | Pasa a FINALIZADA con ganador nulo | `winner_bid_id = NULL` |
| EN-16 | El trabajo de cierre se ejecuta dos veces | El resultado no cambia ni duplica eventos | Ejecución posterior sin cierres ni cambios |
| EN-17 | Se intenta modificar o eliminar una puja ya aceptada | La operación no procede | Immutabilidad, 409 o restricción de base de datos |
| EN-18 | El historial público pertenece a una subasta privada o inexistente | No se revelan pujas ni datos privados | 404 `AUCTION_NOT_PUBLIC` |

## 2. Textos aprobados para estados negativos

| Estado | Texto |
| --- | --- |
| Invitado | `Para ofertar necesitas iniciar sesión.` |
| Puja propia | `No puedes ofertar en tu propia subasta.` |
| Monto bajo | `Tu oferta debe ser de al menos [mínimo vigente] COP.` |
| Carrera perdida | `Alguien ofertó antes que tú. El mínimo ahora es [mínimo vigente] COP.` |
| Subasta vencida | `Esta subasta ya terminó; no se aceptan más ofertas.` |
| Sin ofertas | `Esta subasta terminó sin ofertas.` |
| Error al cargar | `No pudimos cargar la subasta. Revisa tu conexión e inténtalo de nuevo.` |
| Error al ofertar (resultado incierto) | `No pudimos confirmar si tu oferta se registró. Actualiza la subasta antes de volver a intentarlo.` |
| Error de sincronización | `No pudimos sincronizar la hora con el servidor. El tiempo que ves puede no ser exacto.` |
| Finalizada | `Finalizada` / `Esta subasta ya terminó y no recibe más ofertas.` |

## 3. Evidencia mínima de aceptación

- Primera puja igual al precio inicial aceptada.
- Oferta siguiente rechazada por debajo de líder + COP 1.000.
- Oferta siguiente igual a líder + COP 1.000 aceptada.
- Auto-puja rechazada.
- Puja tardía rechazada después de `ends_at`.
- Puja simultánea probada con al menos 20 solicitudes.
- Solo persiste la puja válida en la carrera simultánea.
- Subasta vencida con ganador seleccionada una sola vez.
- Subasta vencida sin pujas con `winner_bid_id = NULL`.
- Segunda ejecución del cierre sin cambios ni eventos duplicados.
- Historial público sin nombres, correos, teléfonos ni identificadores de postor.
- Estado móvil verificable sin recorte del formulario ni del temporizador.

Las verificaciones SQL de concurrencia y cierre ya tienen cobertura en `base-de-datos/pruebas/verificacion_T3-17.sql` y `base-de-datos/pruebas/verificacion_T3-18.sql`.

## 4. Consistencia con G3-01

- La primera puja y el incremento mínimo respetan las decisiones 1 y 2 de G3-01.
- Los montos inválidos o inferiores al mínimo usan los resultados HTTP y códigos ya definidos en G3-01 y el contrato del Sprint 3.
- La no auto-oferta, la hora oficial, la concurrencia, la inmutabilidad, el ganador, el sin ganador y la privacidad coinciden con las decisiones 4, 6 a 12 de G3-01.
- Las subastas PENDIENTE o RECHAZADA no revelan su existencia; una subasta FINALIZADA se informa como cerrada.

## 5. Evidencia y aprobación

- [x] PO-02 valida los escenarios negativos y textos de interfaz.
- [x] Evidencia enlazada a la [tarjeta G3-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/8).
- [x] T3-01 puede comenzar una vez aprobados los mensajes y estados.
- [x] Resultados vinculados al hito Sprint 3 por las tarjetas [T3-17](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/65) y [T3-18](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/66).

| Rol | Responsable | Fecha | Aprobado |
| --- | --- | --- | --- |
| PO-02 | PO-02 (@Joseber32) | 13/12/2026 | [x] |
| Product Owner | PO-01 | 13/12/2026 | [x] |

## 6. Cambios aprobados

| Fecha | Cambio | Decide |
| --- | --- | --- |
| 13/12/2026 | EN-03 responde 409 `BID_BELOW_MINIMUM`, igual que G3-01 (decisión 3). | PO-01 |
| 13/12/2026 | EN-09 responde 404 `AUCTION_NOT_PUBLIC` en subastas PENDIENTE o RECHAZADA y 409 `AUCTION_CLOSED` en FINALIZADA. | PO-01 |
| 13/12/2026 | PO-02 reemplaza y aprueba el acta G3-02, quedando alineada con G3-01 y los escenarios de aceptación del Sprint 3. | PO-02 |
| 13/12/2026 | EN-12 conserva que la interfaz no confirma la oferta sin respuesta satisfactoria, sin afirmar que el servidor no la registró; se debe actualizar la subasta antes de reintentar. | PO-02 |


## Nota de actualización del 14/12/2026 · [#133, ratificación de PO-02](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7686711115)

D03 y D08 · S3-F09 (#8, #49, #52). La atribución histórica de la carrera a otra persona queda sustituida para 409 `BID_BELOW_MINIMUM` por «El importe ya no alcanza el mínimo vigente. Revisa el precio y el historial antes de volver a ofertar.». El mínimo actualizado se muestra en el formulario. Se mantienen la validación local, el mensaje de cierre y EN-12 sin reenvío automático. Ver [contrato vigente](../../contratos/sprint-3.md).

## Cierre documental local · 14/12/2026

[D09 · PO-02, 14/12/2026](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7695306970). Se acepta E16 y se cierran localmente EN-12 y G3-02. La prohibición de reintentos se aplica al código de SubastaWeb. Se acepta el riesgo de repetición por el transporte incluso si la primera puja quedó registrada. D03 sigue vigente ante un 409 por mínimo insuficiente. Se mantienen las reglas de comunicación incierta y la implementación actual. La verificación de los enlaces del hito es documental y no implica el cierre remoto de T3-18. Véase la [certificación y evidencia de aceptación](Certificacion_Tecnica_273_MVP.md).

## Reconciliación integrada — 15/12/2026

El mensaje histórico de carrera perdida de la sección 2 queda sustituido por D03:

> El importe ya no alcanza el mínimo vigente. Revisa el precio y el historial antes de volver a ofertar.

EN-12 conserva el mensaje de incertidumbre y la ausencia de reintento automático por la aplicación. D09 acepta el riesgo residual de repetición por el transporte.

La integración mediante PR #137 y la regresión posterior de PR #139 acreditan las decisiones. Las tarjetas T3-17 (#65), T3-18 (#66) y el seguimiento EN-03 (#118) están cerrados.

[Certificación técnica](Certificacion_Tecnica_273_MVP.md) · [Aceptación funcional de Producto](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7742004714).
