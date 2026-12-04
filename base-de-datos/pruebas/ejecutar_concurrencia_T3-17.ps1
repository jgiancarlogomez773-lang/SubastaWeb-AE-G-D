# =====================================================================
# T3-17 - Prueba de pujas simultaneas sobre PostgreSQL (Windows / PowerShell)
#
# Uso (desde la carpeta del proyecto):
#   powershell -ExecutionPolicy Bypass -File base-de-datos\pruebas\ejecutar_concurrencia_T3-17.ps1
#   powershell -ExecutionPolicy Bypass -File base-de-datos\pruebas\ejecutar_concurrencia_T3-17.ps1 -Aislamiento "repeatable read"
#
# Pasos:
#   1) limpia una prueba anterior   (limpieza_T3-17.sql)
#   2) carga fixtures               (semillas\fixtures_pujas_T3-17.sql)
#   3) pgbench: 20 clientes en paralelo x 5 pujas = 100 solicitudes
#   4) verifica                     (verificacion_T3-17.sql)
# Requiere una base de PRUEBAS con las migraciones V1 a V6 (por defecto
# subastaweb_prueba). La clave se pide en pantalla y no se guarda.
# =====================================================================
param(
    [string]$BaseDatos   = "subastaweb_prueba",
    [string]$Usuario     = "postgres",
    [string]$Servidor    = "localhost",
    [int]$Puerto         = 5432,
    [int]$Clientes       = 20,
    [int]$PujasPorCliente = 5,
    [ValidateSet("read committed", "repeatable read", "serializable")]
    [string]$Aislamiento = "read committed"
)

$ErrorActionPreference = "Stop"
$raiz = Split-Path -Parent $PSScriptRoot          # carpeta base-de-datos

function Buscar-Programa($nombre) {
    $c = Get-Command $nombre -ErrorAction SilentlyContinue
    if ($c) { return $c.Source }
    $c = Get-ChildItem "C:\Program Files\PostgreSQL\*\bin\$nombre.exe" -ErrorAction SilentlyContinue |
         Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
    if (-not $c) { throw "No se encontro $nombre. Revisa que PostgreSQL este instalado." }
    return $c
}
$psql    = Buscar-Programa "psql"
$pgbench = Buscar-Programa "pgbench"

$clave = Read-Host "Clave del usuario $Usuario" -AsSecureString
$env:PGPASSWORD = [System.Net.NetworkCredential]::new("", $clave).Password

try {
    $conexion = @("-h", $Servidor, "-p", $Puerto, "-U", $Usuario)

    Write-Host "1) Limpiando una prueba anterior..." -ForegroundColor Cyan
    & $psql @conexion -d $BaseDatos -X -q -f "$raiz\pruebas\limpieza_T3-17.sql" 2>$null | Out-Null

    Write-Host "2) Cargando fixtures..." -ForegroundColor Cyan
    & $psql @conexion -d $BaseDatos -X -q -v ON_ERROR_STOP=1 -f "$raiz\semillas\fixtures_pujas_T3-17.sql"
    if ($LASTEXITCODE -ne 0) { throw "No se pudieron cargar los fixtures." }

    Write-Host "3) pgbench: $Clientes clientes en paralelo x $PujasPorCliente pujas ($Aislamiento)..." -ForegroundColor Cyan
    $env:PGOPTIONS = "-c default_transaction_isolation=" + ($Aislamiento -replace ' ', '\ ')
    & $pgbench @conexion -n -c $Clientes -j 4 -t $PujasPorCliente --max-tries=10 `
        -f "$raiz\pruebas\puja_concurrente_T3-17.pgbench" $BaseDatos
    Remove-Item Env:\PGOPTIONS -ErrorAction SilentlyContinue
    if ($LASTEXITCODE -ne 0) { throw "pgbench fallo (codigo $LASTEXITCODE)." }

    Write-Host "4) Verificando..." -ForegroundColor Cyan
    & $psql @conexion -d $BaseDatos -X -q -f "$raiz\pruebas\verificacion_T3-17.sql"

    Write-Host "Listo. Para borrar los datos de prueba: psql -d $BaseDatos -f base-de-datos\pruebas\limpieza_T3-17.sql" -ForegroundColor Green
}
finally {
    Remove-Item Env:\PGPASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:\PGOPTIONS  -ErrorAction SilentlyContinue
}
