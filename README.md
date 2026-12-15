# SubastaWeb-AE-G-D

Plataforma web de subastas: los usuarios publican artículos, un administrador los modera, los compradores pujan y consultan actualizaciones periodicas del precio y del historial y, al vencer el plazo, el sistema cierra la subasta y muestra el ganador.

**Stack:** Vue 3 + Vite · Java 17 + Spring Boot 3 · PostgreSQL 16 (migraciones Flyway V1 a V8).

| Carpeta | Contenido |
|---|---|
| `frontend/` | Aplicación Vue (ver `frontend/README.md`) |
| `backend/` | API REST `/api/v1` (ver `backend/README.md`) |
| `base-de-datos/` | Verificaciones SQL, semillas, pruebas de concurrencia, respaldo y auditoría |
| `contratos/` | Contratos HTTP de cada sprint |
| `Docs/` | SRS, PRD, TRD, plan Scrum, modelo de datos y actas |

---

## Instalación desde cero (entorno de demostración) — T4-18

Probado en Windows con PowerShell. En Linux o Mac los comandos son equivalentes.

### 1. Requisitos

| Programa | Versión | Comprobar |
|---|---|---|
| PostgreSQL (incluye `psql`, `pg_dump`, `pg_restore`, `pgbench`) | 16 | `psql --version` |
| Java | 17 o superior | `java -version` |
| Maven | 3.9 o superior | `mvn -v` |
| Node.js | 22.12 o superior compatible con Vite | `node -v` (en PowerShell usa `npm.cmd` si `npm` está bloqueado) |
| Git | cualquiera | `git --version` |

### 2. Base de datos de demo

```powershell
git clone https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D.git
cd SubastaWeb-AE-G-D
powershell -ExecutionPolicy Bypass -File base-de-datos\scripts\inicializar_demo_T4-15.ps1
```

Ejecuta los comandos desde la raiz del repositorio, salvo cuando se indique otra carpeta. La primera vez, el script crea la base `subastaweb_demo` y se detiene, porque las tablas las crea **Flyway** al arrancar el backend. Haz el paso 3 una vez y vuelve a ejecutar el script. La segunda vez:

1. Carga las semillas de demo y te pide las claves de las cuentas de prueba.
2. Hace un respaldo con `pg_dump` en `Documentos\SubastaWeb_respaldos`.
3. Restaura ese respaldo en una base nueva con sufijo de restauracion y fecha y compara los conteos de las entidades principales.

### 3. Backend

```powershell
cd backend
$env:DB_URL = "jdbc:postgresql://localhost:5432/subastaweb_demo"
$env:DB_USER = "postgres"
$env:DB_PASSWORD = Read-Host "Clave de postgres"
mvn spring-boot:run
```

Queda en `http://localhost:8080`. Flyway aplica V1 a V8 la primera vez. El job de cierre corre cada 30 segundos (`app.closing.interval-ms`).

### 4. Frontend

```powershell
cd frontend
npm.cmd ci
# si existe frontend\.env.local, debe tener VITE_USAR_MOCK=false
npm.cmd run dev
```

Abre `http://localhost:5173`. Vite envía `/api` al backend, así que la cookie de sesión funciona en el mismo origen.

### 5. Smoke test (2 minutos)

Con el backend y el frontend corriendo:

```powershell
powershell -ExecutionPolicy Bypass -File base-de-datos\pruebas\smoke_test_T4-18.ps1
```

Comprueba la base de datos (migraciones y auditoría T4-16 sin errores P0), la API (catálogo, categorías y resultado) y que el frontend responde. Termina con `SMOKE TEST: N de N OK`.

---


### Alcance del respaldo

El respaldo PostgreSQL incluye los datos y el esquema de la base.
Los archivos de imagen almacenados en STORAGE_DIR deben respaldarse
por separado, conservando su correspondencia con auction_images.
La comparacion de conteos del inicializador no constituye por si sola
una verificacion completa de todos los datos restaurados.

Las cuentas y claves de demostracion son exclusivamente de prueba.
No deben reutilizarse en un entorno de produccion.

## Datos de demo (T4-15)

Todas las cuentas usan el dominio `@example.test`. Son solo de prueba y quedan separadas de cualquier cuenta real. Las claves se eligen al cargar las semillas y no se guardan en el repositorio.

| Cuenta | Rol | Uso en la demo |
|---|---|---|
| `admin.demo@example.test` | ADMIN | Moderar la subasta pendiente |
| `usuario.demo@example.test` | USER | Vendedor de las 6 subastas |
| `comprador1.demo@example.test` | USER | Pujar |
| `comprador2.demo@example.test` | USER | Pujar |

| Subasta | Estado | Para mostrar |
|---|---|---|
| Portatil Lenovo ThinkPad T480 [DEMO] | FINALIZADA | Resultado con ganador: Postor 1 con 1.020.000 |
| Lampara de escritorio vintage [DEMO] | FINALIZADA | Resultado "Sin ofertas" |
| Bicicleta de ruta talla M [DEMO] | ACTIVA (72 h) | Actualizacion periodica de pujas; lider inicial 470.000 |
| Guitarra acustica Yamaha C40 [DEMO] | ACTIVA (48 h) | Primera puja (mínimo = precio inicial) |
| Coleccion de libros de programacion [DEMO] | PENDIENTE_REVISION | Moderación por el ADMIN |
| Audifonos inalambricos Sony [DEMO] | RECHAZADA | Editar y reenviar |

## Recorrido de la demo (extremo a extremo)

1. Sin sesión: abre el catálogo. Solo aparecen subastas ACTIVA y FINALIZADA.
2. Abre la del portátil: el resultado muestra al ganador con su alias, sin correo.
3. Entra como `comprador2.demo`, abre la bicicleta y puja el mínimo que indica la pantalla. Intenta pujar menos y mira el rechazo.
4. Entra como `usuario.demo` (el vendedor): no puede pujar en su propia subasta. Edita la de audífonos rechazada y reenvíala.
5. Entra como `admin.demo`: aprueba la colección de libros. Pasa a ACTIVA con su hora de fin.
6. Al vencer una subasta ACTIVA, el job procesa su cierre en un ciclo posterior y el resultado aparece.

## Pruebas

| Qué | Cómo |
|---|---|
| Backend (H2) | `cd backend` → `mvn test` |
| Frontend | `cd frontend` → `npm.cmd test` |
| Regresión de base de datos T4-17 (moderación, pujas, 100 pujas simultáneas, doble cierre) | `base-de-datos\pruebas\regresion_bd_T4-17.ps1 -BaseDatos subastaweb_prueba` (base nueva con V1 a V8) |
| API por rol T4-17 (visitante, USER, vendedor, ADMIN) | `base-de-datos\pruebas\api_roles_T4-17.ps1` (backend corriendo con la base de demo) |
| Auditoría de integridad T4-16 (ganador, fechas, cierre) | `psql -d subastaweb_demo -f base-de-datos/migraciones/auditoria_integridad_T4-16.sql` |

La estrategia de bloqueo de pujas y el cierre están en `base-de-datos/docs/estrategia_bloqueo_pujas.md`.

## Problemas comunes

| Síntoma | Solución |
|---|---|
| `npm.ps1 no se puede cargar` | Usa `npm.cmd` en lugar de `npm` |
| `psql` no se reconoce | Abre una terminal nueva o agrega `C:\Program Files\PostgreSQL\16\bin` al PATH |
| El backend no arranca: `Schema-validation` | La base no tiene V1 a V8: arranca contra una base vacía para que Flyway las aplique |
| El frontend muestra datos simulados | Pon `VITE_USAR_MOCK=false` en `frontend\.env.local` y reinicia `npm.cmd run dev` |
| Una subasta vencida sigue ACTIVA | El job corre cada 30 s; espera o revisa el log del backend (`Subastas cerradas: N`) |


<!-- MVP-28839 -->

## Estado de entrega del MVP — 15/12/2026

El alcance funcional aceptado comprende HU-01 a HU-18.

| Indicador | Resultado |
| --- | --- |
| Pruebas backend | 170/170 |
| Pruebas frontend | 83/83 |
| Comprobaciones móviles complementarias | 21/21 |
| Capturas consolidadas | 100 |
| Issues oficiales cerrados | 86/86 |
| Tarjetas Scrum en Hecho | 86/86 |
| Milestones cerrados | 4/4 |

### Evidencias y documentación

- [Informe técnico](Docs/Evidencias_Entrega_MVP/INFORME_TECNICO.md)
- [Índice visual](Docs/Evidencias_Entrega_MVP/INDICE_VISUAL.md)
- [Evidencias móviles](Docs/Evidencias_Entrega_MVP/movil/README.md)
- [Trazabilidad contractual](Docs/Evidencias_Entrega_MVP/TRAZABILIDAD_CONTRATOS.md)
- [Guion de demostración](Docs/10_Actas/Acta_G4-02_Demo_Validacion_Final.md)
- [Estabilización y entrega](Docs/10_Actas/Acta_G4-03_Estabilizacion_Entrega.md)
- [Aceptación de Producto](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7742004714)
- [Ratificación de SM-01](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/12#issuecomment-7743678607)
- [Tablero Scrum](https://github.com/users/jgiancarlogomez773-lang/projects/2)

El cierre administrativo y la aceptación funcional no sustituyen
las firmas individuales pendientes ni la evaluación académica.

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

[Última evidencia dirigida de HU-06](Docs/Evidencias_Entrega_MVP/hu06/README.md).

La demostración académica formal y la compatibilidad académica de la delegación de Producto no se presentan como verificaciones ya realizadas.
