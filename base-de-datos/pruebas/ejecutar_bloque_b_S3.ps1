# Ejecutar en un proceso powershell.exe -NoProfile desde la raiz del repositorio.
$ErrorActionPreference='Stop'
$uid=[guid]::NewGuid().ToString('N')
$root=Join-Path $env:TEMP "s3pg-$uid"
if(Test-Path -LiteralPath $root){throw 'Directorio preexistente'}
New-Item -ItemType Directory -Path $root | Out-Null
Write-Output "Laboratorio $root"
$bin='C:\Program Files\PostgreSQL\16\bin'
$data=Join-Path $root 'data'
$it='backend/src/test/java/com/subastaweb/api/BloqueBPostgresIT.java'
$tree = git write-tree
if($LASTEXITCODE){throw 'git write-tree'}
Write-Output "Arbol de integracion probado: $tree"
git archive --format=zip --output="$root\s3.zip" $tree backend
if($LASTEXITCODE){throw 'git archive'}
tar -xf "$root\s3.zip" -C $root
if($LASTEXITCODE){throw 'tar'}
# BloqueBPostgresIT ya esta incluido en el arbol preparado.
Set-Location "$root\backend"
$env:PGHOST='127.0.0.1'
$env:PGUSER='s3_owner'
$env:PGPASSWORD=[guid]::NewGuid().ToString('N')+[guid]::NewGuid().ToString('N')
$env:SPRING_PROFILES_ACTIVE='test'
$env:SPRING_DATASOURCE_USERNAME=$env:PGUSER
$env:SPRING_DATASOURCE_PASSWORD=$env:PGPASSWORD
$env:SPRING_DATASOURCE_DRIVER_CLASS_NAME='org.postgresql.Driver'
$env:SPRING_JPA_HIBERNATE_DDL_AUTO='validate'
$env:SPRING_FLYWAY_ENABLED='true'
$env:SPRING_SQL_INIT_MODE='never'
$env:APP_STORAGE_DIR="$root\storage"
$env:SERVER_ADDRESS='127.0.0.1'
$env:SERVER_PORT='0'
$env:SPRING_CONFIG_LOCATION='classpath:/'
foreach($var in 'PGOPTIONS','PGSERVICE','SPRING_APPLICATION_JSON','APP_BOOTSTRAP_ADMIN_EMAIL','APP_BOOTSTRAP_ADMIN_PASSWORD','SPRING_FLYWAY_URL','SPRING_FLYWAY_USER','SPRING_FLYWAY_PASSWORD','SPRING_DATASOURCE_HIKARI_JDBC_URL','SPRING_CONFIG_ADDITIONAL_LOCATION','SPRING_CONFIG_IMPORT','DB_URL','DB_PASSWORD','ADMIN_EMAIL','ADMIN_PASSWORD'){
    [Environment]::SetEnvironmentVariable($var,$null,'Process')
}
$pw=Join-Path $root 'init.pw'
try {
    [IO.File]::WriteAllText($pw,$env:PGPASSWORD,[Text.Encoding]::ASCII)
    & "$bin\initdb.exe" -D $data -U $env:PGUSER --auth=scram-sha-256 "--pwfile=$pw" --encoding=UTF8 --locale=C | Out-Null
    if($LASTEXITCODE){throw 'initdb'}
} finally {
    if(Test-Path -LiteralPath $pw){Remove-Item -LiteralPath $pw}
}
function Invoke-LabQuery([string]$database,[string]$query) {
    $result=& "$bin\psql.exe" -X -w -h 127.0.0.1 -p $port -U $env:PGUSER -d $database -A -t -v ON_ERROR_STOP=1 -c $query
    if($LASTEXITCODE){throw 'Consulta del laboratorio'}
    return $result
}
function Assert-LabDatabase([string]$database) {
    $actual=Invoke-LabQuery $database "select current_database(),current_user,inet_server_addr(),inet_server_port(),current_setting('data_directory')"
    $expected="$database|s3_owner|127.0.0.1|$port|$data"
    if($actual.Replace('/','\') -ne $expected){throw 'Identidad de PostgreSQL inesperada'}
}
# Liberar la reserva antes del primer proceso hijo. Java usa puerto dinamico.
$listener=[Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,0)
$listener.ExclusiveAddressUse=$true
try {
    $listener.Start()
    $port=$listener.LocalEndpoint.Port
    $env:PGPORT="$port"
} finally { $listener.Stop() }
try {
    & "$bin\pg_ctl.exe" -D $data -l "$root\server.log" -o "-h 127.0.0.1 -p $port" -w start
    if($LASTEXITCODE){throw 'pg_ctl start'}
    $ownPg=[int](Get-Content "$data\postmaster.pid" -First 1)
    Assert-LabDatabase 'postgres'
    Write-Output "PostgreSQL loopback $port PID $ownPg"
    foreach($phase in 'reg','http'){
        $db='s3_'+$phase+'_'+$uid
        Assert-LabDatabase 'postgres'
        Invoke-LabQuery 'postgres' "create database $db" | Out-Null
        Assert-LabDatabase $db
        $url="jdbc:postgresql://127.0.0.1:$port/$db"
        $env:SPRING_DATASOURCE_URL=$url
        $env:S3_LAB=$db
        $tests=if($phase -eq 'reg'){'BidIntegrationTest,BidSessionIntegrationTest,BidTriggerPostgresIT'}else{'BloqueBPostgresIT'}
        $log="$root\$phase.log"
        & mvn.cmd -o "-Dtest=$tests" "-Dbids.test.url=$url" "-Dspring.datasource.url=$url" "-Dspring.datasource.driver-class-name=org.postgresql.Driver" "-Dspring.jpa.hibernate.ddl-auto=validate" "-Dspring.flyway.enabled=true" test > $log
        $rc=$LASTEXITCODE
        Write-Output "Maven $phase exit=$rc"
        Select-String -LiteralPath $log -Pattern 'BUILD (SUCCESS|FAILURE)|Tests run: .*Skipped: [0-9]+$|Total time:' | ForEach-Object {$_.Line}
        if($rc){throw "Maven $phase"}
        Assert-LabDatabase $db
        $versions=Invoke-LabQuery $db "select string_agg(version,',' order by installed_rank) from flyway_schema_history where success"
        if($versions -ne '1,2,3,4,5,6'){throw 'Flyway'}
        Write-Output "Flyway $versions"
    }
} finally {
    if(Test-Path -LiteralPath "$data\postmaster.pid"){
        & "$bin\pg_ctl.exe" -D $data -m fast -w stop
        if($LASTEXITCODE){throw 'Error al detener el cluster propio'}
    }
    if($ownPg -and (Get-Process -Id $ownPg -ErrorAction SilentlyContinue)){throw 'PostgreSQL sigue activo'}
    if([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners().Port -contains $port){throw 'Puerto ocupado'}
    Write-Output 'PostgreSQL temporal detenido y puerto sin escucha.'
}
