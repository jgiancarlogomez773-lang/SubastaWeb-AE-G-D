# Acta de demostración — G4-02 Planificar demo y validación final

**Proyecto:** SubastaWeb · **Sprint:** 4 · **Tarea:** G4-02 · **Responsable:** PO-02 · **Estimación:** 2 h
**Documentos base:** Acta G4-01, SRS-SW-004 v4.0, PLAN-SW-004 v4.0 y `contratos/sprint-4.md`
**Alcance:** recorrido P0 completo y validación final de HU-14

## 1. Guion de demostración

La duración objetivo es de 12 a 15 minutos. El entorno debe cargar datos preparados, sin modificaciones manuales durante la presentación.

| Paso | Escenario | Rol / cuenta | Acción | Evidencia esperada |
| --- | --- | --- | --- | --- |
| 1 | Registro | Visitante | Registrar una cuenta nueva USER | Cuenta creada; la sesión inicia como USER |
| 2 | Inicio de sesión | USER vendedor | Publicar una subasta válida | Solicitud creada en `PENDIENTE_REVISION` |
| 3 | Moderación negativa | ADMIN | Abrir la bandeja y rechazar la solicitud con un motivo válido | Estado `RECHAZADA`; el vendedor recibe el motivo |
| 4 | Corrección | USER vendedor | Editar el contenido y reenviar sin cambios no permitido primero | Sin cambios responde 409; con cambios pasa a una nueva ronda |
| 5 | Moderación positiva | ADMIN | Aprobar la solicitud vigente | Estado `ACTIVA`; `starts_at` y `ends_at` definidos por el servidor |
| 6 | Oferta válida | USER comprador | Ofertar al mínimo vigente | Oferta registrada con 201 |
| 7 | Oferta simultánea | Dos USER | Intentar superar al líder | Solo persiste la oferta válida; las demás reciben 409 |
| 8 | Cierre | Sistema | Esperar el vencimiento o ejecutar el cierre controlado | Subasta pasa a `FINALIZADA` una sola vez |
| 9 | Resultado con ganador | Visitante | Consultar el resultado público | Alias del ganador y monto ganador; sin correo ni teléfono |
| 10 | Resultado sin ofertas | Visitante | Consultar una subasta finalizada sin pujas | Mensaje `Sin ofertas` y resultado nulo |
| 11 | Subasta activa | Visitante | Consultar resultado antes del cierre | No declara ganador anticipadamente |

## 2. Datos preparados para la demo

- Una cuenta USER para el vendedor.
- Una cuenta USER para el comprador principal.
- Una segunda cuenta USER para probar concurrencia.
- Una cuenta ADMIN.
- Una subasta corta o vencida controlada por las fechas de semilla.
- Una subasta con ofertas para demostrar ganador.
- Una subasta finalizada sin ofertas.
- Una subasta activa que no permita declarar ganador anticipadamente.
- Cuentas y artículos sin datos reales ni información privada.

## 3. Validaciones negativas obligatorias

| Caso | Comportamiento requerido |
| --- | --- |
| USER intenta abrir la bandeja ADMIN | 403 `FORBIDDEN` |
| Reenvío sin cambios | 409 |
| Segunda decisión sobre una ronda ya decidida | 409, sin duplicar auditoría |
| Subasta privada por URL | 404 `AUCTION_NOT_PUBLIC` |
| Pujador intenta ofertar en su propia subasta | 403 `SELF_BID_NOT_ALLOWED` |
| Oferta menor al mínimo vigente | 422 o 409 según la causa definida |
| Puja después de `ends_at` | 409 `AUCTION_CLOSED` |
| Consulta pública con datos privados | Sin correo, teléfono, hash, nombres ni datos internos |

## 4. Criterios de aceptación de la demo

- [ ] El recorrido completo funciona en el navegador sin reiniciar manualmente el backend.
- [ ] La fecha y hora final provienen del servidor, no del reloj local.
- [ ] El rechazo muestra el motivo completo al dueño.
- [ ] El reenvío crea una nueva ronda solo después de cambios reales.
- [ ] La aprobación activa el reloj de 24, 48 o 72 horas.
- [ ] Una carrera simultánea deja una sola puja válida por el precio vigente.
- [ ] El cierre es idempotente y no duplica ganador ni eventos.
- [ ] El resultado público muestra el alias y el monto ganador sin datos personales.
- [ ] `Sin ofertas` funciona para una subasta finalizada sin pujas.
- [ ] Una subasta activa devuelve que no existe resultado final todavía.
- [ ] Las rutas privadas y públicas mantienen 401, 403, 404, 409 y 422 sin filtrar datos.
- [ ] El entorno puede restaurarse con las semillas de T4-15.

## 5. Evidencia de validación

Registrar para HITO-S4:

- Capturas o video del recorrido completo.
- Resultado de T4-17: E2E y regresión P0.
- Resultado de T4-16: integridad de ganador y fechas.
- Resultado de T4-18: prueba de humo y entorno reproducible.
- Archivos o enlaces de semillas y respaldo de release.
- Lista de defectos bloqueantes y su estado.
- Las firmas de aceptación del contrato Sprint 4.

## 6. Checklist previo a la demostración

- [ ] Backend y frontend iniciados desde el mismo entorno.
- [ ] Base de datos restaurada con las semillas.
- [ ] Sesiones cerradas y cuentas conocidas disponibles.
- [ ] Subasta activa, finalizada con ganador y finalizada sin ofertas preparadas.
- [ ] Contrato API y migraciones revisados.
- [ ] README actualizado con comandos de inicio y usuarios de demo.
- [ ] No hay errores P0 abiertos.

## 7. Aprobación

| Rol | Responsable | Fecha | Aprobado |
| --- | --- | --- | --- |
| PO-02 | PO-02 | | [ ] |
## Resultado de la validación técnica y funcional — 15/12/2026

Producto registró la [aceptación definitiva del alcance funcional](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7742004714).

Se acreditan 170/170 pruebas backend, 83/83 frontend y 21/21 comprobaciones móviles complementarias. La revisión incluye permisos, moderación, sustitución de imagen, pujas, concurrencia, cierre y resultados.

Se conservan los escenarios de demostración originales como guion. La evidencia técnica no se presenta como una nueva sesión formal de demostración ante todos los responsables.

El vencimiento controlado utiliza una preparación artificial independiente del recorrido de registro y moderación. No se atribuye a esa preparación una aprobación real.

La verificación de semillas, respaldo, restauración y auditoría se documenta en las tarjetas T4-15 a T4-18.

Se mantienen pendientes las firmas individuales y la ratificación de estabilización de SM-01.


<!-- MVP-28839 -->

## Actualización de estabilización — 15/12/2026

La ratificación de SM-01 mencionada como pendiente en la nota anterior
ya fue registrada:

- [Ratificación de Camilo, SM-01](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/12#issuecomment-7743678607).
- [Cierre de G4-03](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/12#issuecomment-7743742563).
- [Verificación final de dependencias T4-15](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/81#issuecomment-7743745512).

Los resultados técnicos y la aceptación de Producto permanecen vigentes.
El guion original sigue disponible para la demostración académica.

No se certifica una sesión formal de demostración no acreditada.
Se conservan las firmas individuales sin modificaciones.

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
