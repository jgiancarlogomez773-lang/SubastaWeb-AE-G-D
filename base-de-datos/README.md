# Base de datos — PostgreSQL

Responsables: D08, D09.

- `migraciones/`: borradores y revisión de scripts SQL (las migraciones ejecutables viven en `backend/src/main/resources/db/migration/`).
- `semillas/`: datos de prueba (categorías, usuarios demo, fixtures de pujas). Sin secretos.
- `scripts/`: respaldo y restauración de la demo.
- `pruebas/`: pruebas de concurrencia de pujas (T3-17) y de pujas y cierre (T3-18), con `pgbench`.
- `docs/`: decisiones técnicas. Ver `docs/estrategia_bloqueo_pujas.md` (bloqueo de pujas, niveles de aislamiento, SQL de referencia para T3-10 y T3-14).

Siete tablas: `users`, `categories`, `auctions`, `auction_images`, `bids`, `moderation_reviews`, `auction_status_events`.
Modelo en `../Docs/08_Diagramas/01_Modelo_Entidad_Relacion.png`.

## Sprint 4 (release)

| Tarea | Archivos |
|---|---|
| T4-15 | `semillas/demo_release_T4-15.sql` (cuentas y subastas de demo) y `scripts/inicializar_demo_T4-15.ps1` (base nueva, semillas, respaldo y prueba de restauración) |
| T4-16 | `migraciones/auditoria_integridad_T4-16.sql` (checklist de ganador, fechas y cierre; P0 debe dar 0) y `migraciones/control_positivo_T4-16.sql` |
| T4-17 | `pruebas/regresion_bd_T4-17.ps1` (todas las verificaciones de BD) y `pruebas/api_roles_T4-17.ps1` (pruebas HTTP por rol) |
| T4-18 | `pruebas/smoke_test_T4-18.ps1` y la guía de instalación del `README.md` principal |

