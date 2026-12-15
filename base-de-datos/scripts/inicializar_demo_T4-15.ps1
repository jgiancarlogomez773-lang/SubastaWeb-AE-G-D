# =====================================================================
# T4-15 - Inicializa la base de DEMO del release, la respalda y prueba
#         que la restauracion conserva los conteos comprobados.
#
# Uso (desde la carpeta del proyecto, PowerShell):
#   powershell -ExecutionPolicy Bypass -File base-de-datos\scripts\inicializar_demo_T4-15.ps1
#
# Pasos:
#   1) Crea la base (por defecto subastaweb_demo) si no existe.
#   2) Si Flyway todavia no aplico V1 a V8, te dice como arrancar el backend
#      una vez contra esa base y se detiene (vuelve a ejecutar el script despues).
#   3) Carga semillas\demo_release_T4-15.sql (pide las claves de prueba).
#   4) Respaldo con pg_dump (formato custom) en tu carpeta de respaldos.
#   5) Restaura el respaldo en <base>_r_<fecha> y compara los conteos.
#
# Las claves se piden en pantalla y no se guardan en ningun archivo.
# =====================================================================
param(
    [string]$BaseDatos = "subastaweb_demo",
    [string]$Usuario   = "postgres",
    [string]$Servidor  = "localhost",
    [int]$Puerto       = 5432,
    [string]$Carpeta   = "$HOME\Documents\SubastaWeb_respaldos"
)

# PostgreSQL puede emitir avisos por stderr sin que exista un fallo.
# Los comandos nativos se verifican mediante LASTEXITCODE.
$ErrorActionPreference = "Continue"
if ($BaseDatos -notmatch '^subastaweb_demo[a-zA-Z0-9_]*$' -or $BaseDatos.Length -gt 35) {
    throw "Nombre de base de demo no permitido."
}
if ($Servidor -notin @("localhost","127.0.0.1","::1")) {
    throw "Solo se permite inicializar una demo local."
}

$raiz = Split-Path -Parent $PSScriptRoot          # carpeta base-de-datos

function Buscar-Programa($nombre) {
    $c = Get-Command $nombre -ErrorAction SilentlyContinue
    if ($c) { return $c.Source }
    $c = Get-ChildItem "C:\Program Files\PostgreSQL\*\bin\$nombre.exe" -ErrorAction SilentlyContinue |
         Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
    if (-not $c) { throw "No se encontro $nombre. Revisa que PostgreSQL este instalado." }
    return $c
}
function Texto-Plano($seguro) { return [System.Net.NetworkCredential]::new("", $seguro).Password }

$psql      = Buscar-Programa "psql"
$pgDump    = Buscar-Programa "pg_dump"
$pgRestore = Buscar-Programa "pg_restore"
$conexion  = @("-h", $Servidor, "-p", $Puerto, "-U", $Usuario)

$claveAnterior = [Environment]::GetEnvironmentVariable("PGPASSWORD","Process")
$env:PGPASSWORD =Texto-Plano (Read-Host "Clave del usuario $Usuario de PostgreSQL" -AsSecureString)
try {
    # 1) Base nueva
    $existe = & $psql @conexion -d postgres -X -tAc "SELECT 1 FROM pg_database WHERE datname = '$BaseDatos'"
    if ($LASTEXITCODE -ne 0) {
        throw "No se pudo consultar la existencia de la base."
    }
    if ($existe -ne "1") {
        Write-Host "1) Creando la base $BaseDatos..." -ForegroundColor Cyan
        & $psql @conexion -d postgres -X -q -v ON_ERROR_STOP=1 -c "CREATE DATABASE $BaseDatos"
        if ($LASTEXITCODE -ne 0) {
            throw "No se pudo crear la base de demo."
        }
    } else {
        Write-Host "1) La base $BaseDatos ya existe." -ForegroundColor Cyan
    }

    # 2) Migraciones de Flyway
    $versionesFlyway = & $psql @conexion -d $BaseDatos -X -tAc "SELECT count(*) FROM information_schema.tables WHERE table_name = 'flyway_schema_history'"
    if ($versionesFlyway -eq "1") { $versionesFlyway = & $psql @conexion -d $BaseDatos -X -tAc "SELECT count(*) FROM flyway_schema_history WHERE version IN ('1','2','3','4','5','6','7','8') AND success" }
    if ($LASTEXITCODE -ne 0) {
        throw "No se pudieron verificar las migraciones."
    }
    if ($versionesFlyway -ne "8") {
        Write-Host ""
        Write-Host "2) Falta que Flyway cree las tablas (V1 a V8). Haz esto una vez:" -ForegroundColor Yellow
        Write-Host "   cd backend"
        Write-Host "   `$env:DB_URL = 'jdbc:postgresql://${Servidor}:${Puerto}/$BaseDatos'"
        Write-Host "   `$env:DB_USER = '$Usuario'"
        Write-Host "   `$env:DB_PASSWORD = '<clave de postgres>'"
        Write-Host "   mvn spring-boot:run     (cuando diga 'Started', detenlo con Ctrl+C)"
        Write-Host "   Luego vuelve a ejecutar este script."
        exit 2
    }
    Write-Host "2) Migraciones V1 a V8 aplicadas por Flyway." -ForegroundColor Cyan

    # 3) Semillas de demo
    $demo = & $psql @conexion -d $BaseDatos -X -tAc "SELECT count(*) FROM auctions WHERE title LIKE '%[DEMO]%'"
    if ($LASTEXITCODE -ne 0) { throw "No se pudo consultar la base de demo." }
    if ($demo -eq "0") {
        $ocupada = & $psql @conexion -d $BaseDatos -X -tAc "SELECT (SELECT count(*) FROM users WHERE email <> 'admin.demo@example.test')+(SELECT count(*) FROM auctions)+(SELECT count(*) FROM bids)"
        if ($LASTEXITCODE -ne 0 -or "$ocupada".Trim() -ne "0") {
            throw "La base contiene datos ajenos a la demo."
        }
        Write-Host "3) Cargando semillas de demo..." -ForegroundColor Cyan
        $claveUser  = Texto-Plano (Read-Host "Clave para las cuentas USER de prueba (min. 8)" -AsSecureString)
        $claveAdmin = Texto-Plano (Read-Host "Clave para la cuenta ADMIN de prueba (min. 8)" -AsSecureString)
        & $psql @conexion -d $BaseDatos -X -q -v ON_ERROR_STOP=1 -v "clave_user=$claveUser" -v "clave_admin=$claveAdmin" `
            -f "$raiz\semillas\demo_release_T4-15.sql"
        $claveUser = $null; $claveAdmin = $null
        if ($LASTEXITCODE -ne 0) { throw "No se pudieron cargar las semillas de demo." }
    } else {
        if ("$demo".Trim() -ne "6") {
            throw "Semillas incompletas o duplicadas."
        }
        Write-Host "3) La base ya tiene las semillas de demo; no se vuelven a cargar." -ForegroundColor Cyan
    }

    $verificar = & $psql @conexion -d $BaseDatos -X -tAc "SELECT count(*) FROM auctions WHERE title LIKE '%[DEMO]%'"
    if ($LASTEXITCODE -ne 0 -or "$verificar".Trim() -ne "6") {
        throw "No se confirmaron las seis subastas de demo."
    }

    # 4) Respaldo
    New-Item -ItemType Directory -Force -Path $Carpeta | Out-Null
    $archivo = Join-Path $Carpeta ("{0}_release_{1}.backup" -f $BaseDatos, (Get-Date -Format "yyyyMMdd_HHmmssfff"))
    Write-Host "4) Respaldo en $archivo ..." -ForegroundColor Cyan
    if (Test-Path $archivo) {
        throw "El archivo de respaldo ya existe."
    }
    & $pgDump @conexion -d $BaseDatos -Fc -f $archivo
    if ($LASTEXITCODE -ne 0) { throw "pg_dump fallo." }

    # 5) Prueba de restauracion
    $copia = "${BaseDatos}_r_$(Get-Date -Format yyyyMMddHHmmssfff)"
    Write-Host "5) Restaurando en $copia para comprobar el respaldo..." -ForegroundColor Cyan
    & $psql @conexion -d postgres -X -q -v ON_ERROR_STOP=1 -c "CREATE DATABASE $copia"
    if ($LASTEXITCODE -ne 0) { throw "No se pudo crear una restauracion nueva." }
    & $pgRestore @conexion -d $copia --no-owner --exit-on-error $archivo
    if ($LASTEXITCODE -ne 0) { throw "pg_restore fallo." }

    $consulta = "SELECT concat_ws(' | ', (SELECT count(*) FROM users), (SELECT count(*) FROM auctions), (SELECT count(*) FROM bids), (SELECT count(*) FROM moderation_reviews), (SELECT count(*) FROM auction_status_events), (SELECT count(*) FROM flyway_schema_history), (SELECT count(*) FROM auctions WHERE status = 'FINALIZADA' AND winning_bid_id IS NOT NULL), (SELECT count(*) FROM auctions WHERE status = 'FINALIZADA' AND winning_bid_id IS NULL))"
    $original  = & $psql @conexion -d $BaseDatos -X -tAc $consulta
    if ($LASTEXITCODE -ne 0 -or -not $original) {
        throw "No se pudieron consultar los conteos originales."
    }
    $restaurada = & $psql @conexion -d $copia -X -tAc $consulta
    if ($LASTEXITCODE -ne 0 -or -not $restaurada) {
        throw "No se pudieron consultar los conteos restaurados."
    }
    Write-Host "   users | auctions | bids | reviews | eventos | flyway | con ganador | sin ofertas"
    Write-Host "   original:   $original"
    Write-Host "   restaurada: $restaurada"
    if ($original -ne $restaurada) { throw "El respaldo restaurado NO coincide con la base original." }

    Write-Host ""
    Write-Host "Listo: base de demo inicializada, respaldada y restaurada con conteos coincidentes." -ForegroundColor Green
    Write-Host "Respaldo: $archivo"
}
finally {
    [Environment]::SetEnvironmentVariable("PGPASSWORD",$claveAnterior,"Process")
}
