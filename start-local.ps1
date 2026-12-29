# Demarre la base, compile et lance les services de ce depot.
# -SansCompilation : relance plus vite quand le code n'a pas change.
param([switch]$SansCompilation)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if (-not (Test-Path .env)) { throw 'Fichier .env absent. Voir README, partie "Premiere utilisation".' }
if (Test-Path logs\pids.txt) { throw 'Services deja lances ? Executer stop-local.ps1 avant.' }

Get-Content .env -Encoding UTF8 | Where-Object { $_ -match '^\s*[A-Z_]+=' } | ForEach-Object {
    $name, $value = $_ -split '=', 2
    [Environment]::SetEnvironmentVariable($name.Trim(), $value.Trim(), 'Process')
}

docker compose up -d --wait
if ($LASTEXITCODE -ne 0) { throw 'Docker : la base ne demarre pas.' }
if (-not $SansCompilation) {
    mvn -q -B package -DskipTests
    if ($LASTEXITCODE -ne 0) { throw 'La compilation a echoue.' }
}

function Wait-Service($Name, $Port) {
    for ($i = 0; $i -lt 90; $i++) {
        try {
            if ((Invoke-RestMethod "http://localhost:$Port/actuator/health" -TimeoutSec 3).status -eq 'UP') {
                Write-Host "$Name : pret (port $Port)"; return
            }
        } catch { }
        Start-Sleep -Seconds 1
    }
    throw "$Name ne demarre pas. Lire logs\$Name.log"
}

New-Item -ItemType Directory -Force logs | Out-Null
$services = @(
    @{ Name = 'discovery-service'; Port = 8761 },
    @{ Name = 'user-service'; Port = 8081 },
    @{ Name = 'issuer-service'; Port = 8082 },
    @{ Name = 'gateway-service'; Port = 8088 }
)
foreach ($s in $services) {
    $jar = "$($s.Name)\target\$($s.Name)-0.1.0-SNAPSHOT.jar"
    $p = Start-Process java -ArgumentList '-Xmx192m', '-XX:+UseSerialGC', '-XX:TieredStopAtLevel=1', `
        '-Dfile.encoding=UTF-8', '-Dstdout.encoding=UTF-8', '-jar', $jar, "--server.port=$($s.Port)" `
        -RedirectStandardOutput "logs\$($s.Name).log" -RedirectStandardError "logs\$($s.Name).err.log" `
        -WindowStyle Hidden -PassThru
    Add-Content logs\pids.txt $p.Id
    # Les autres services s'inscrivent dans l'annuaire : il doit etre pret avant eux.
    if ($s.Name -eq 'discovery-service') { Wait-Service $s.Name $s.Port }
}
foreach ($s in $services) { if ($s.Name -ne 'discovery-service') { Wait-Service $s.Name $s.Port } }
