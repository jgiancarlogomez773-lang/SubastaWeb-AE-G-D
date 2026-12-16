# Manual técnico de instalación y operación — SubastaWeb

Versión del 16/12/2026

## Visión general

SubastaWeb se compone de una aplicación web en Vue, una API REST en Spring Boot y una base de datos PostgreSQL. Este manual explica cómo instalarla desde cero en un equipo de demostración, cómo operarla y cómo comprobar que funciona. Está escrito para quien despliega o mantiene el sistema, no para quien lo usa.

| Componente | Tecnología | Puerto | Función |
| --- | --- | --- | --- |
| Frontend (`frontend/`) | Vue 3 + Vite | 5173 | Interfaz web. En desarrollo reenvía `/api` al backend, así la cookie de sesión queda en el mismo origen |
| Backend (`backend/`) | Java 17, Spring Boot 3, Maven | 8080 | API en `/api/v1`: sesión, solicitudes, moderación, pujas y cierre |
| Base de datos | PostgreSQL 16 | 5432 | Datos del sistema. Flyway crea las tablas al arrancar el backend (migraciones V1 a V8) |
| Almacenamiento de imágenes | Carpeta del servidor (`STORAGE_DIR`) | — | Una imagen por subasta |

Otras carpetas del repositorio: `contratos/` (contratos HTTP de cada sprint), `base-de-datos/` (semillas, respaldo, pruebas y auditoría) y `Docs/` (SRS, PRD, TRD, actas y evidencias).

La sesión usa una cookie `HttpOnly` con `SameSite=Lax` y dura 30 minutos sin actividad. Antes de cada escritura, el cliente pide un token CSRF a `GET /api/v1/auth/csrf` y lo envía en la cabecera `X-CSRF-TOKEN`.

## Requisitos

La instalación documentada se probó en Windows con PowerShell. En Linux o Mac los comandos son equivalentes, salvo los scripts `.ps1`.

| Programa | Versión | Cómo comprobarlo |
| --- | --- | --- |
| PostgreSQL (con `psql`, `pg_dump`, `pg_restore` y `pgbench`) | 16 | `psql --version` |
| Java | 17 o superior | `java -version` |
| Maven | 3.9 o superior | `mvn -v` |
| Node.js | 22.12 o superior, compatible con Vite | `node -v` |
| Git | Cualquiera | `git --version` |

Si PowerShell bloquea `npm`, usa `npm.cmd` en su lugar.

## Instalación paso a paso

Ejecuta los comandos desde la raíz del repositorio, salvo donde se indique otra carpeta. El orden importa: la base de datos se crea primero, pero sus tablas las crea Flyway cuando arranca el backend.

**1. Obtener el código y crear la base de datos**

```powershell
git clone https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D.git
cd SubastaWeb-AE-G-D
powershell -ExecutionPolicy Bypass -File base-de-datos\scripts\inicializar_demo_T4-15.ps1
```

La primera vez, el script crea la base `subastaweb_demo` y se detiene. Es lo esperado: continúa con el paso 2 y vuelve a ejecutarlo después.

**2. Arrancar el backend**

```powershell
cd backend
$env:DB_URL = "jdbc:postgresql://localhost:5432/subastaweb_demo"
$env:DB_USER = "postgres"
$env:DB_PASSWORD = Read-Host "Clave de postgres"
mvn spring-boot:run
```

El backend queda en `http://localhost:8080`. Al primer arranque, Flyway aplica las migraciones V1 a V8.

**3. Cargar las semillas de demostración**

Con las tablas ya creadas, vuelve a ejecutar, desde la raíz del repositorio, el mismo script del paso 1. Esta vez carga las semillas y te pide las claves de las cuentas de prueba. Después hace un respaldo con `pg_dump` y lo restaura en una base nueva para comprobar los conteos.

**4. Arrancar el frontend**

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

Abre `http://localhost:5173`. Si existe `frontend\.env.local`, debe contener `VITE_USAR_MOCK=false`; con `true` la aplicación usa datos simulados y no se conecta al backend.

**5. Verificar la instalación**

Con backend y frontend corriendo, ejecuta la prueba de humo (2 minutos):

```powershell
powershell -ExecutionPolicy Bypass -File base-de-datos\pruebas\smoke_test_T4-18.ps1
```

Revisa la base de datos (migraciones y auditoría), la API (catálogo, categorías y resultado) y que el frontend responda. Termina con `SMOKE TEST: N de N OK`.

**Variables de entorno del backend**

El archivo `backend/.env.example` lista los nombres y valores de ejemplo. Define estas variables en el entorno de la terminal, como en el paso 2, o en la configuración de tu IDE. No guardes claves reales en el repositorio.

| Variable | Valor por defecto | Para qué sirve |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/subastaweb` | Dirección de la base de datos |
| `DB_USER` | `postgres` | Usuario de la base de datos |
| `DB_PASSWORD` | — (obligatoria) | Clave de la base de datos |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `ADMIN_FULL_NAME` | vacías; el nombre es “Administrador” | Si se definen, crean una cuenta de administrador al arrancar |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Orígenes del frontend permitidos |
| `STORAGE_DIR` | `./uploads` | Carpeta donde se guardan las imágenes |
| `SESSION_COOKIE_SECURE` | `false` | Ponlo en `true` cuando se sirva por HTTPS |
| `PORT` | `8080` | Puerto del backend |

La cuenta de administrador solo se crea con este procedimiento controlado; ningún endpoint público puede crearla.

## Datos y cuentas de demostración

Las semillas crean cuentas y subastas de prueba. Todas las cuentas usan el dominio `@example.test`. Las claves se eligen al cargar las semillas y no se guardan en el repositorio. No las reutilices en un entorno real.

| Cuenta | Rol | Uso en la demo |
| --- | --- | --- |
| `admin.demo@example.test` | Administrador | Moderar la subasta pendiente |
| `usuario.demo@example.test` | Usuario | Vendedor de las 6 subastas |
| `comprador1.demo@example.test` | Usuario | Pujar |
| `comprador2.demo@example.test` | Usuario | Pujar |

| Subasta de demo | Estado | Para mostrar |
| --- | --- | --- |
| Portátil Lenovo ThinkPad T480 | Finalizada | Resultado con ganador: Postor 1 con 1.020.000 COP |
| Lámpara de escritorio vintage | Finalizada | Resultado “Sin ofertas” |
| Bicicleta de ruta talla M | Activa (72 h) | Actualización de pujas; líder inicial 470.000 COP |
| Guitarra acústica Yamaha C40 | Activa (48 h) | Primera puja, con mínimo igual al precio inicial |
| Colección de libros de programación | Pendiente de revisión | Moderación por el administrador |
| Audífonos inalámbricos Sony | Rechazada | Editar y reenviar |

Recorrido sugerido de 12 a 15 minutos:

1. Sin sesión, abre el catálogo: solo aparecen subastas activas y finalizadas.
2. Abre la del portátil: el resultado muestra al ganador con alias, sin correo.
3. Entra como `comprador2.demo`, abre la bicicleta y puja el mínimo que indica la pantalla. Luego prueba una cifra menor y mira el rechazo.
4. Entra como `usuario.demo` (el vendedor): no puede pujar en su propia subasta. Edita los audífonos rechazados y reenvíalos.
5. Entra como `admin.demo` y aprueba la colección de libros. Pasa a Activa con su hora de fin.
6. Cuando una subasta activa venza, el cierre automático la finaliza en el ciclo siguiente.

## Operación: cierre automático, respaldo y restauración

**Cierre automático de subastas**

Un trabajo programado del backend revisa las subastas activas vencidas y las pasa a Finalizada. Corre cada 30 segundos. El intervalo se cambia con `app.closing.interval-ms` y el trabajo se apaga con `app.closing.scheduling-enabled=false`. Gana la mayor oferta aceptada; sin ofertas, la subasta queda sin ganador. El cierre es idempotente: ejecutarlo varias veces no cambia el resultado. El log del backend registra “Subastas cerradas: N” en cada ciclo en que cierra alguna.

Una subasta vencida puede seguir como Activa unos segundos, hasta el siguiente ciclo. En ese lapso el servidor ya rechaza ofertas nuevas.

**Respaldo**

```powershell
powershell -ExecutionPolicy Bypass -File base-de-datos\scripts\respaldo.ps1 -BaseDatos subastaweb_demo
```

Genera un archivo `.backup` (formato custom de `pg_dump`) en `Documentos\SubastaWeb_respaldos`. Pide la clave de PostgreSQL en pantalla y no la guarda. Los respaldos no se suben a Git.

**Restauración**

```powershell
powershell -ExecutionPolicy Bypass -File base-de-datos\scripts\restaurar.ps1 -Archivo <ruta-del-respaldo> -BaseDestino subastaweb_restaurada
```

Restaura el respaldo en una base nueva. Compara los conteos de las entidades principales antes de usarla.

**Importante:** el respaldo de PostgreSQL incluye datos y esquema, pero **no las imágenes**. Copia aparte la carpeta `STORAGE_DIR` y conserva su correspondencia con la tabla `auction_images`. La comparación de conteos del script no basta por sí sola para dar por buena una restauración.

**Nota sobre la migración V7**

La migración V7 limita cada subasta a una imagen. Antes de aplicarla en una base compartida con datos reales, comprueba que no haya subastas con más de una imagen. Si las hay, detén la migración y no borres imágenes de forma automática.

## Pruebas y verificación

| Qué se prueba | Cómo |
| --- | --- |
| Backend (usa H2 en memoria, no necesita PostgreSQL) | `cd backend` y `mvn test` |
| Frontend | `cd frontend` y `npm.cmd test` |
| Prueba de humo del entorno | `base-de-datos\pruebas\smoke_test_T4-18.ps1`, con backend y frontend corriendo |
| Regresión de base de datos: moderación, pujas, 100 pujas simultáneas y doble cierre | `base-de-datos\pruebas\regresion_bd_T4-17.ps1 -BaseDatos subastaweb_prueba` (base nueva con V1 a V8) |
| API por rol: visitante, usuario, vendedor y administrador | `base-de-datos\pruebas\api_roles_T4-17.ps1`, con el backend corriendo sobre la base de demo |
| Auditoría de integridad: ganador, fechas y cierre | `psql -d subastaweb_demo -f base-de-datos/migraciones/auditoria_integridad_T4-16.sql` |

El estado de entrega del 15/12/2026 registra 170 de 170 pruebas de backend y 83 de 83 de frontend. Las evidencias están en `Docs/Evidencias_Entrega_MVP/` (informe técnico, índice visual, trazabilidad de contratos y capturas). La estrategia de bloqueo de pujas se explica en `base-de-datos/docs/estrategia_bloqueo_pujas.md`.

## Solución de problemas

| Síntoma | Causa y solución |
| --- | --- |
| `npm.ps1 no se puede cargar` | PowerShell bloquea el script. Usa `npm.cmd` en lugar de `npm` |
| `psql` no se reconoce | Abre una terminal nueva o agrega `C:\Program Files\PostgreSQL\16\bin` al PATH |
| El backend no arranca con error `Schema-validation` | La base no tiene V1 a V8. Arranca contra una base vacía para que Flyway las aplique |
| El frontend muestra datos simulados | Pon `VITE_USAR_MOCK=false` en `frontend\.env.local` y reinicia `npm.cmd run dev` |
| Una subasta vencida sigue Activa | El cierre corre cada 30 segundos. Espera un ciclo o busca “Subastas cerradas: N” en el log del backend |
| El inicio de sesión funciona pero la sesión se pierde | Abre la aplicación por `http://localhost:5173`, que reenvía `/api` al backend. Si usas otro origen, agrega ese origen a `CORS_ALLOWED_ORIGINS` |
| El catálogo no muestra categorías | La tabla de categorías está vacía. Comprueba que la migración de categorías y las semillas se aplicaron |
| Falla la subida de una imagen | Solo se admite JPG, PNG o WebP de hasta 3 MB. Comprueba también que `STORAGE_DIR` exista y sea escribible |

Si un problema no aparece aquí, revisa el log del backend: cada error de la API incluye un `requestId` que permite encontrar su traza.
