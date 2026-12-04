# Base de datos — PostgreSQL

Responsables: D08, D09.

- `migraciones/`: borradores y revisión de scripts SQL (las migraciones ejecutables viven en `backend/src/main/resources/db/migration/`).
- `semillas/`: datos de prueba (categorías, usuarios demo, fixtures de pujas). Sin secretos.
- `scripts/`: respaldo y restauración de la demo.
- `pruebas/`: pruebas de concurrencia de pujas (T3-17) y de pujas y cierre (T3-18), con `pgbench`.
- `docs/`: decisiones técnicas. Ver `docs/estrategia_bloqueo_pujas.md` (bloqueo de pujas, niveles de aislamiento, SQL de referencia para T3-10 y T3-14).

Siete tablas: `users`, `categories`, `auctions`, `auction_images`, `bids`, `moderation_reviews`, `auction_status_events`.
Modelo en `../Docs/08_Diagramas/01_Modelo_Entidad_Relacion.png`.
