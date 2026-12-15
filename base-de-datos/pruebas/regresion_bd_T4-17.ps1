# =====================================================================
# T4-17 - Regresion de base de datos: moderacion, pujas, concurrencia y cierre
#
# Corre, en una base de PRUEBAS nueva con V1 a V8 (aplicadas por Flyway),
# todas las verificaciones de base de datos de los Sprints 2 y 3:
#   T2-15, T2-16, T2-17, T2-18, T3-15, T3-16, T3-18 (scripts con ROLLBACK)
#   T3-17 (100 pujas simultaneas con pgbench) y doble cierre simultaneo de T3-18
# y al final comprueba que la base quedo limpia.
#
# Uso:
#   powershell -ExecutionPolicy Bypass -File base-de-datos\pruebas\regresion_bd_T4-17.ps1 -BaseDatos subastaweb_prueba
# El detalle completo queda en base-de-datos\pruebas\regresion_detalle.txt (no se sube a Git).
# =====================================================================
param(
    [string]$BaseDatos = "subastaweb_prueba",
    [string]$Usuario   = "postgres",
    [string]$Servidor  = "localhost",
    [int]$Puerto       = 5432
)

$ErrorActionPreference = "Stop"
$raiz = Split-Path -Parent $PSScriptRoot
function Buscar-Programa($nombre) {
    $c = Get-Command $nombre -ErrorAction SilentlyContinue
    if ($c) { return $c.Source }
    $c = Get-ChildItem "C:\Program Files\PostgreSQL\*\bin\$nombre.exe" -ErrorAction SilentlyContinue |
         Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
    if (-not $c) { throw "No se encontro $nombre. Revisa que PostgreSQL este instalado." }
    return $c
}
$psql = Buscar-Programa "psql"; $pgbench = Buscar-Programa "pgbench"
$con  = @("-h", $Servidor, "-p", $Puerto, "-U", $Usuario)
$detalle = Join-Path $PSScriptRoot "regresion_detalle.txt"
Set-Content -Path $detalle -Value "Regresion T4-17 $(Get-Date -Format 'yyyy-MM-dd HH:mm') sobre $BaseDatos" -Encoding UTF8
$fallos = 0

if ($BaseDatos -notmatch '^subastaweb_(prueba|reg)[a-zA-Z0-9_]*$') {
    throw "Solo se permiten bases desechables de regresion."
}

if ($Servidor -notin @("localhost","127.0.0.1","::1")) {
    throw "La regresion requiere PostgreSQL local."
}

function Linea($nombre, $resultado, $ok) {
    $color = if ($ok) { "Green" } else { "Red" }
    Write-Host ("{0,-55} {1}" -f $nombre, $resultado) -ForegroundColor $color
    if (-not $ok) { $script:fallos++ }
}
function Correr($nombre, $archivo, [string[]]$extra = @()) {
    $preferencia = $ErrorActionPreference
    try {
        $ErrorActionPreference = "Continue"
        $salida = (& $psql @con -d $BaseDatos -X -q @extra -f $archivo 2>&1 | Out-String)
        $codigo = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $preferencia
    }
    if ($codigo -ne 0) {
        Add-Content -Path $detalle -Value $salida -Encoding UTF8
        throw "psql fallo en $nombre (exit $codigo)."
    }
    if ($nombre -notmatch "^T2-15" -and $salida -match "ERROR:") {
        Add-Content -Path $detalle -Value $salida -Encoding UTF8
        throw "Error SQL inesperado en $nombre."
    }
    Add-Content -Path $detalle -Value "`n===== $nombre =====`n$salida" -Encoding UTF8
    return $salida
}
function Resumen($nombre, $archivo) {
    $s = Correr $nombre $archivo
    $normal = [regex]::Replace($s, '\s+', ' ')
    $id = [regex]::Match($nombre, '^T\d-\d+').Value

    $errores = [regex]::Matches($normal, '\bERROR\s*:').Count

    if ($id -eq "T2-15") {
        $esperados = [regex]::Matches(
            $normal,
            'ERROR\s*:\s*La\s+auditoria\s+es\s+append-only'
        ).Count

        $ok = ($errores -eq 6 -and $esperados -eq 6)

        foreach ($tabla in @("moderation_reviews","auction_status_events")) {
            foreach ($operacion in @("UPDATE","DELETE","TRUNCATE")) {
                $patron = "ERROR\s*:\s*La auditoria es append-only:\s*operacion $operacion no permitida en $tabla\b"
                if ([regex]::Matches($normal,$patron).Count -ne 1) {
                    $ok = $false
                }
            }
        }

        Linea $nombre "Bloqueos append-only: $esperados/6; errores SQL: $errores" $ok
        return
    }

    $cantidades = @{
        "T2-16" = 9
        "T2-17" = 9
        "T2-18" = 20
        "T3-15" = 19
        "T3-16" = 20
        "T3-17" = 11
        "T3-18" = 24
    }

    if (-not $cantidades.ContainsKey($id)) {
        throw "Verificacion desconocida: $nombre"
    }

    $n = $cantidades[$id]
    $patron = [regex]::Escape($id) + ':\s*(\d+)\s+de\s+(\d+)\s+pruebas\s+exitosas'
    $m = [regex]::Match($normal,$patron)

    $ok = $m.Success -and
          ([int]$m.Groups[1].Value -eq $n) -and
          ([int]$m.Groups[2].Value -eq $n) -and
          ($errores -eq 0)

    if ($ok) {
        Linea $nombre "$id`: $n de $n pruebas exitosas" $true
    } else {
        Linea $nombre "FALLO: se requieren $n/$n y cero errores SQL" $false
    }
}

$claveAnterior = [Environment]::GetEnvironmentVariable("PGPASSWORD","Process")
$env:PGPASSWORD =[System.Net.NetworkCredential]::new("", (Read-Host "Clave del usuario $Usuario" -AsSecureString)).Password
try {
    $versiones = & $psql @con -d $BaseDatos -X -tAc "SELECT count(*) FROM flyway_schema_history WHERE version IN ('1','2','3','4','5','6','7','8') AND success"
    if ($versiones -ne "8") { throw "La base $BaseDatos no tiene V1 a V8. Arranca el backend una vez contra ella (Flyway)." }

    $antes = & $psql @con -d $BaseDatos -X -tAc "SELECT (SELECT count(*) FROM bids)+(SELECT count(*) FROM auctions)+(SELECT count(*) FROM users)"
    if ($LASTEXITCODE -ne 0 -or "$antes".Trim() -ne "0") {
        throw "La base de regresion debe estar vacia de usuarios, subastas y ofertas."
    }

    Write-Host "=== Regresion BD T4-17 sobre $BaseDatos ===" -ForegroundColor Cyan
    Resumen "T2-15 auditoria de moderacion (V4)"         "$raiz\migraciones\verificacion_T2-15.sql"
    Resumen "T2-16 rondas y versiones"                   "$raiz\migraciones\verificacion_T2-16.sql"
    Resumen "T2-17 edicion concurrente / doble decision" "$raiz\migraciones\verificacion_T2-17.sql"
    Resumen "T2-18 flujo de moderacion completo"         "$raiz\migraciones\verificacion_T2-18.sql"
    Resumen "T3-15 bids y ganador (V5)"                  "$raiz\migraciones\verificacion_T3-15.sql"
    Resumen "T3-16 indices y bloqueo (V6)"               "$raiz\migraciones\verificacion_T3-16.sql"
    Resumen "T3-18 matriz de pujas y cierre"             "$raiz\pruebas\verificacion_T3-18.sql"

    # T3-17: 100 pujas simultaneas
    Correr "limpieza previa T3-17" "$raiz\pruebas\limpieza_T3-17.sql" | Out-Null
    Correr "fixtures T3-17" "$raiz\semillas\fixtures_pujas_T3-17.sql" | Out-Null
    $preferencia = $ErrorActionPreference
    try {
        $ErrorActionPreference = "Continue"
        $bench = (& $pgbench @con -n -c 20 -j 4 -t 5 --max-tries=10 -f "$raiz\pruebas\puja_concurrente_T3-17.pgbench" $BaseDatos 2>&1 | Out-String)
        $codigo = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $preferencia
    }
    Add-Content $detalle $bench -Encoding UTF8
    Linea "pgbench T3-17: 100 transacciones" "exit $codigo" ($codigo -eq 0 -and $bench -match "100/100")
    $s = Correr "verificacion T3-17" "$raiz\pruebas\verificacion_T3-17.sql"
    $m = [regex]::Match($s, "T3-17: (\d+) de (\d+) pruebas exitosas")
    Linea "T3-17 100 pujas simultaneas (pgbench 20 x 5)" $m.Value ($m.Success -and $m.Groups[1].Value -eq $m.Groups[2].Value)
    Correr "limpieza T3-17" "$raiz\pruebas\limpieza_T3-17.sql" | Out-Null

    # T3-18: doble cierre simultaneo
    Correr "limpieza previa cierre" "$raiz\pruebas\cierre_concurrente_T3-18.sql" @("-v", "limpiar=1") | Out-Null
    Correr "preparar cierre" "$raiz\pruebas\cierre_concurrente_T3-18.sql" | Out-Null
    Start-Sleep -Seconds 3
    $preferencia = $ErrorActionPreference
    try {
        $ErrorActionPreference = "Continue"
        $bench = (& $pgbench @con -n -c 10 -j 4 -t 3 -f "$raiz\pruebas\cierre_T3-18.pgbench" $BaseDatos 2>&1 | Out-String)
        $codigo = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $preferencia
    }
    Add-Content $detalle $bench -Encoding UTF8
    Linea "pgbench T3-18: 30 transacciones" "exit $codigo" ($codigo -eq 0 -and $bench -match "30/30")
    $s = Correr "verificar cierre" "$raiz\pruebas\cierre_concurrente_T3-18.sql" @("-v", "verificar=1")
    Linea "T3-18 doble cierre simultaneo (10 workers x 3)" ([regex]::Match($s, "doble cierre simultaneo: \w+").Value) ($s -match "doble cierre simultaneo: OK")
    Correr "limpiar cierre" "$raiz\pruebas\cierre_concurrente_T3-18.sql" @("-v", "limpiar=1") | Out-Null

    $filas = & $psql @con -d $BaseDatos -X -tAc "SELECT (SELECT count(*) FROM bids)+(SELECT count(*) FROM auctions)+(SELECT count(*) FROM users)"
    Linea "La base quedo igual que antes (sin datos de prueba)" "antes $antes / despues $filas filas" ($filas -eq $antes)

    Write-Host ""
    if ($fallos -eq 0) { Write-Host "REGRESION BD: 0 fallos" -ForegroundColor Green }
    else { Write-Host "REGRESION BD: $fallos fallo(s). Revisa $detalle" -ForegroundColor Red; exit 1 }
}
finally {
    [Environment]::SetEnvironmentVariable("PGPASSWORD",$claveAnterior,"Process")
}
