# =====================================================================
# T4-17 - Pruebas de extremo a extremo por API: resultado, pujas y acceso por rol
#
# Requisitos:
#   - Base de demo creada con base-de-datos\scripts\inicializar_demo_T4-15.ps1
#   - Backend corriendo contra esa base (por defecto http://localhost:8080)
#
# Uso:
#   powershell -ExecutionPolicy Bypass -File base-de-datos\pruebas\api_roles_T4-17.ps1
#
# Pide las claves de las cuentas de prueba (las mismas de T4-15). Hace una puja
# real en la subasta 'Bicicleta de ruta talla M [DEMO]'; si se repite,
# las pujas siguientes suben solas (siempre se lee el minimo actual).
# =====================================================================
param([string]$Api = "http://localhost:8080/api/v1")

$ErrorActionPreference = "Stop"
$fallos = 0; $total = 0

function Llamar($metodo, $ruta, $sesion = $null, $cuerpo = $null, [bool]$csrf = $true) {
    $p = @{ Uri = "$Api$ruta"; Method = $metodo; UseBasicParsing = $true; ContentType = "application/json" }
    if (-not $sesion) {
        $sesion = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    }
    # Evitar reutilizar una cabecera CSRF de una solicitud anterior.
    [void]$sesion.Headers.Remove("X-CSRF-TOKEN")
    $p.WebSession = $sesion
    $p.TimeoutSec = 10
    $p.ContentType = "application/json; charset=utf-8"
    if ($metodo -in @("POST","PATCH","PUT","DELETE") -and $csrf) {
        $token = Invoke-RestMethod -Uri "$Api/auth/csrf" -WebSession $sesion -TimeoutSec 10
        if (-not $token.token) { throw "Token CSRF ausente." }
        $p.Headers = @{ "X-CSRF-TOKEN" = $token.token }
    }
    if ($null -ne $cuerpo) {
        $p.Body = [Text.Encoding]::UTF8.GetBytes(($cuerpo | ConvertTo-Json -Compress))
    }
    try {
        $r = Invoke-WebRequest @p
        return @{ Codigo = [int]$r.StatusCode; Texto = [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray()) }
    } catch {
        $resp = $_.Exception.Response
        if (-not $resp) { throw "No hay respuesta de $Api. ¿Esta corriendo el backend?" }
        $texto = ""
        try { $texto = (New-Object System.IO.StreamReader($resp.GetResponseStream())).ReadToEnd() } catch {}
        return @{ Codigo = [int]$resp.StatusCode; Texto = $texto }
    }
}
function Prueba($nombre, $obtenido, [int[]]$esperado, $extraOk = $true) {
    $script:total++
    $ok = ($esperado -contains $obtenido.Codigo) -and $extraOk
    if (-not $ok) { $script:fallos++ }
    $marca = if ($ok) { "OK   " } else { "FALLO" }
    $color = if ($ok) { "Green" } else { "Red" }
    Write-Host ("{0} {1,2}: {2} -> HTTP {3} (esperado {4})" -f $marca, $script:total, $nombre, $obtenido.Codigo, ($esperado -join "/")) -ForegroundColor $color
}
function Entrar($correo, $clave) {
    $s = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $r = Llamar "POST" "/auth/login" $s @{ email = $correo; password = $clave }
    return @{ Sesion = $s; Respuesta = $r }
}
function Texto-Plano($seguro) { return [System.Net.NetworkCredential]::new("", $seguro).Password }

$claveUser  = Texto-Plano (Read-Host "Clave de las cuentas USER de prueba" -AsSecureString)
$claveAdmin = Texto-Plano (Read-Host "Clave de la cuenta ADMIN de prueba" -AsSecureString)

# --- Ubicar las subastas de demo ---
$cat = Llamar "GET" "/auctions?page=0&size=50"
$items = ($cat.Texto | ConvertFrom-Json).items
function IdDe($titulo) { ($items | Where-Object { $_.title -eq $titulo } | Select-Object -First 1).id }
$d1 = IdDe "Portatil Lenovo ThinkPad T480 [DEMO]"
$d2 = IdDe "Lampara de escritorio vintage [DEMO]"
$d3 = IdDe "Bicicleta de ruta talla M [DEMO]"
$d4 = IdDe "Guitarra acustica Yamaha C40 [DEMO]"
if (-not ($d1 -and $d2 -and $d3 -and $d4)) { throw "No se encontraron las subastas de demo. Carga primero T4-15." }

Write-Host "=== A. Visitante sin sesion ===" -ForegroundColor Cyan
Prueba "Catalogo publico" $cat @(200) (-not ($cat.Texto -match "Coleccion de libros de programacion|Audifonos inalambricos Sony"))
$r = Llamar "GET" "/auctions/$d1/result"
$j = $r.Texto | ConvertFrom-Json
Prueba "Resultado con ganador (alias, 1.020.000, sin correo)" $r @(200) ($j.ganador.importe -eq 1020000 -and $j.ganador.alias -like "Postor*" -and $r.Texto -notmatch "@")
$r = Llamar "GET" "/auctions/$d2/result"
Prueba "Resultado sin ofertas (ganador null)" $r @(200) ((($r.Texto | ConvertFrom-Json).ganador) -eq $null)
Prueba "Resultado de subasta ACTIVA (sin ganador anticipado)" (Llamar "GET" "/auctions/$d3/result") @(409)
Prueba "Pujar sin sesion" (Llamar "POST" "/auctions/$d3/bids" $null @{ amount = 999000 }) @(401)
Prueba "Bandeja ADMIN sin sesion" (Llamar "GET" "/admin/auctions/pending") @(401)

Write-Host "=== B. Vendedor (usuario.demo, USER) ===" -ForegroundColor Cyan
$v = Entrar "usuario.demo@example.test" $claveUser
Prueba "Login vendedor" $v.Respuesta @(200)
Prueba "Pujar en su propia subasta (autopuja)" (Llamar "POST" "/auctions/$d3/bids" $v.Sesion @{ amount = 999000 }) @(403)
Prueba "Bandeja ADMIN con rol USER" (Llamar "GET" "/admin/auctions/pending" $v.Sesion) @(403)

Write-Host "=== C. Compradores (USER) ===" -ForegroundColor Cyan
$c2 = Entrar "comprador2.demo@example.test" $claveUser
$c1 = Entrar "comprador1.demo@example.test" $claveUser
Prueba "Login comprador 2" $c2.Respuesta @(200)
Prueba "Login comprador 1" $c1.Respuesta @(200)
if ($c1.Respuesta.Codigo -ne 200 -or $c2.Respuesta.Codigo -ne 200) {
    throw "No se pudieron autenticar ambos compradores."
}
$det = (Llamar "GET" "/auctions/$d3" $c2.Sesion).Texto | ConvertFrom-Json
$minimo = [long]$det.minNextBid
if (-not $minimo) { throw "El detalle de la subasta no trae minNextBid." }
Prueba "Puja por debajo del minimo ($($minimo - 500))" (Llamar "POST" "/auctions/$d3/bids" $c2.Sesion @{ amount = $minimo - 500 }) @(409)
Prueba "Puja valida del comprador 2 ($minimo)" (Llamar "POST" "/auctions/$d3/bids" $c2.Sesion @{ amount = $minimo }) @(201)
Prueba "Comprador 1 repite el mismo monto ($minimo)" (Llamar "POST" "/auctions/$d3/bids" $c1.Sesion @{ amount = $minimo }) @(409)
Prueba "Puja en subasta FINALIZADA" (Llamar "POST" "/auctions/$d1/bids" $c1.Sesion @{ amount = 5000000 }) @(409)
Prueba "Puja sin CSRF" (Llamar "POST" "/auctions/$d1/bids" $c1.Sesion @{ amount = 5000000 } $false) @(403)
Prueba "Puja con importe no entero" (Llamar "POST" "/auctions/$d4/bids" $c1.Sesion @{ amount = "abc" }) @(422)

Write-Host "=== D. Administrador ===" -ForegroundColor Cyan
$a = Entrar "admin.demo@example.test" $claveAdmin
Prueba "Login ADMIN" $a.Respuesta @(200)
$pend = Llamar "GET" "/admin/auctions/pending" $a.Sesion
Prueba "Bandeja ADMIN muestra la subasta pendiente de demo" $pend @(200) ($pend.Texto -match "Coleccion de libros de programacion")
Prueba "El ADMIN no puede pujar (solo USER)" (Llamar "POST" "/auctions/$d4/bids" $a.Sesion @{ amount = 250000 }) @(403)

Write-Host ""
if ($fallos -eq 0) { Write-Host "API T4-17: $total de $total pruebas OK" -ForegroundColor Green }
else { Write-Host "API T4-17: $fallos de $total pruebas fallaron" -ForegroundColor Red; exit 1 }
