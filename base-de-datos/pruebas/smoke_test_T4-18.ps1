# =====================================================================
# T4-18 - Smoke test del entorno de demostracion (2 minutos)
#
# Con PostgreSQL, el backend (8080) y el frontend (5173) corriendo:
#   powershell -ExecutionPolicy Bypass -File base-de-datos\pruebas\smoke_test_T4-18.ps1
#
# Comprueba: base de datos (migraciones, semillas de demo y auditoria T4-16
# sin P0), API publica (catalogo, categorias, resultado con y sin ganador,
# resultado de subasta activa) y que el frontend responde.
# No cambia ningun dato.
# =====================================================================
param(
    [string]$BaseDatos = "subastaweb_demo",
    [string]$Usuario   = "postgres",
    [string]$Servidor  = "localhost",
    [int]$Puerto       = 5432,
    [string]$Api       = "http://localhost:8080/api/v1",
    [string]$Web       = "http://localhost:5173"
)

$ErrorActionPreference = "Stop"
$raiz = Split-Path -Parent $PSScriptRoot
$ok = 0; $total = 0
function Marca($nombre, $bien, $detalle = "") {
    $script:total++
    if ($bien) { $script:ok++; Write-Host ("OK    {0} {1}" -f $nombre, $detalle) -ForegroundColor Green }
    else { Write-Host ("FALLO {0} {1}" -f $nombre, $detalle) -ForegroundColor Red }
}
function Http($url) {
    try { $r = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 10; return @{ Codigo = [int]$r.StatusCode; Texto = [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray()) } }
    catch { $resp = $_.Exception.Response; if ($resp) { return @{ Codigo = [int]$resp.StatusCode; Texto = "" } } else { return @{ Codigo = 0; Texto = "" } } }
}
$psql = Get-Command psql -ErrorAction SilentlyContinue
$psql = if ($psql) { $psql.Source } else {
    Get-ChildItem "C:\Program Files\PostgreSQL\*\bin\psql.exe" -ErrorAction SilentlyContinue | Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName }
if (-not $psql) { throw "No se encontro psql." }
$con = @("-h", $Servidor, "-p", $Puerto, "-U", $Usuario, "-d", $BaseDatos, "-X")

$claveAnterior = [Environment]::GetEnvironmentVariable("PGPASSWORD","Process")
$env:PGPASSWORD =[System.Net.NetworkCredential]::new("", (Read-Host "Clave del usuario $Usuario" -AsSecureString)).Password
try {
    Write-Host "=== Base de datos ($BaseDatos) ===" -ForegroundColor Cyan
    $v = & $psql @con -tAc "SELECT count(*) FROM flyway_schema_history WHERE success AND version IN ('1','2','3','4','5','6','7','8')"
    Marca "Migraciones V1 a V8 aplicadas" ($v -eq "8") "($v de 8)"
    $d = & $psql @con -tAc "SELECT count(*) FROM auctions WHERE title LIKE '%[DEMO]%'"
    Marca "Semillas de demo cargadas" ($d -eq "6") "($d de 6 subastas)"
    $aud = (& $psql @con -q -f "$raiz\migraciones\auditoria_integridad_T4-16.sql" | Out-String)
    if ($LASTEXITCODE -ne 0) { throw "Fallo la auditoria SQL." }
    $linea = [regex]::Match($aud, "T4-16: P0 con \d+ inconsistencias[^\r\n]*").Value
    Marca "Auditoria T4-16" ($linea -match "APROBADO" -and $linea -notmatch "NO APROBADO") "($linea)"

    Write-Host "=== API ($Api) ===" -ForegroundColor Cyan
    $cat = Http "$Api/auctions?page=0&size=50"
    Marca "Catalogo publico" ($cat.Codigo -eq 200) "(HTTP $($cat.Codigo))"
    Marca "Categorias" ((Http "$Api/categories").Codigo -eq 200)
    if ($cat.Codigo -eq 200) {
        $items = ($cat.Texto | ConvertFrom-Json).items
        $d1 = ($items | Where-Object { $_.title -eq "Portatil Lenovo ThinkPad T480 [DEMO]" }).id
        $d2 = ($items | Where-Object { $_.title -eq "Lampara de escritorio vintage [DEMO]" }).id
        $d3 = ($items | Where-Object { $_.title -eq "Bicicleta de ruta talla M [DEMO]" }).id
        $r1 = Http "$Api/auctions/$d1/result"
        Marca "Resultado con ganador sin datos personales" ($r1.Codigo -eq 200 -and $r1.Texto -match "Postor" -and $r1.Texto -notmatch "@") "(HTTP $($r1.Codigo))"
        $r2 = Http "$Api/auctions/$d2/result"
        Marca "Resultado sin ofertas" ($r2.Codigo -eq 200 -and (($r2.Texto | ConvertFrom-Json).ganador -eq $null)) "(HTTP $($r2.Codigo))"
        $r3 = Http "$Api/auctions/$d3/result"
        Marca "Subasta activa sin ganador anticipado" ($r3.Codigo -eq 409) "(HTTP $($r3.Codigo))"
    }
    Marca "Bandeja ADMIN protegida sin sesion" ((Http "$Api/admin/auctions/pending").Codigo -eq 401)

    Write-Host "=== Frontend ($Web) ===" -ForegroundColor Cyan
    $w = Http $Web
    Marca "Frontend responde" ($w.Codigo -eq 200) "(HTTP $($w.Codigo))"
    $p = Http "$Web/api/v1/categories"
    Marca "Proxy de Vite hacia el backend" ($p.Codigo -eq 200) "(HTTP $($p.Codigo))"

    Write-Host ""
    $color = if ($ok -eq $total) { "Green" } else { "Red" }
    Write-Host "SMOKE TEST: $ok de $total OK" -ForegroundColor $color
    if ($ok -ne $total -or $total -ne 11) { exit 1 }
}
finally {
    [Environment]::SetEnvironmentVariable("PGPASSWORD",$claveAnterior,"Process")
}
