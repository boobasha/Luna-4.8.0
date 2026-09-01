param([int]$DatabasePort = 27048)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$serverRoot = Join-Path $projectRoot 'runtime\server'
$serverJar = Join-Path $serverRoot 'LunaGC-4.8.0-native-dev.jar'
$javaExe = 'C:\Program Files\Zulu\zulu-21\bin\java.exe'

foreach ($required in @($javaExe, $serverJar, (Join-Path $serverRoot 'config.json'))) {
    if (-not (Test-Path -LiteralPath $required)) {
        throw "Required server file not found: $required"
    }
}

# The visible server runs under powershell -NoExit. Remove only stale LunaGC host windows whose
# Java child has already exited, and refuse to create a duplicate live server.
$jarPattern = [regex]::Escape($serverJar)
$hostPattern = "(?i)-NoExit.*-jar\s+['`"]?" + $jarPattern
$liveServers = @(
    Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -match $jarPattern }
)
if ($liveServers.Count -gt 0) {
    throw "LunaGC server is already running (PID: $($liveServers.ProcessId -join ', '))."
}

$staleHosts = @(
    Get-CimInstance Win32_Process -Filter "Name='powershell.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -match $hostPattern }
)
foreach ($hostProcess in $staleHosts) {
    Stop-Process -Id $hostProcess.ProcessId -Force -ErrorAction SilentlyContinue
}

$databaseReady = Test-NetConnection -ComputerName 127.0.0.1 -Port $DatabasePort -InformationLevel Quiet -WarningAction SilentlyContinue
if (-not $databaseReady) {
    throw "MongoDB is not listening on 127.0.0.1:$DatabasePort. Start the database first."
}

$command = "& '$javaExe' -jar '$serverJar'"
Start-Process `
    -FilePath 'powershell.exe' `
    -ArgumentList @('-NoExit', '-NoProfile', '-ExecutionPolicy', 'Bypass', '-Command', $command) `
    -WorkingDirectory $serverRoot `
    -WindowStyle Normal | Out-Null

Write-Output 'LunaGC server was started in a visible window.'
