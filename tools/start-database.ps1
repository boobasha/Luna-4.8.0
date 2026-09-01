param(
    [int]$Port = 27048
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$databaseRoot = Join-Path $projectRoot 'runtime\database'
$mongoExe = Join-Path $databaseRoot 'bin\mongod.exe'
$dataPath = Join-Path $databaseRoot 'data'

if (-not (Test-Path -LiteralPath $mongoExe)) {
    throw "MongoDB executable not found: $mongoExe"
}

if (-not (Test-Path -LiteralPath $dataPath)) {
    New-Item -ItemType Directory -Path $dataPath -Force | Out-Null
}

function Test-MongoPort {
    param([int]$TargetPort)
    $client = [System.Net.Sockets.TcpClient]::new()
    try {
        $result = $client.BeginConnect('127.0.0.1', $TargetPort, $null, $null)
        if (-not $result.AsyncWaitHandle.WaitOne(250)) {
            return $false
        }
        $client.EndConnect($result)
        return $true
    } catch {
        return $false
    } finally {
        $client.Dispose()
    }
}

if (Test-MongoPort -TargetPort $Port) {
    Write-Output "MongoDB is already listening on 127.0.0.1:$Port"
    exit 0
}

$command = "& '$mongoExe' --dbpath '$dataPath' --port $Port --bind_ip 127.0.0.1"
Start-Process `
    -FilePath 'powershell.exe' `
    -ArgumentList @('-NoExit', '-NoProfile', '-ExecutionPolicy', 'Bypass', '-Command', $command) `
    -WorkingDirectory $databaseRoot `
    -WindowStyle Normal | Out-Null

$deadline = [DateTime]::UtcNow.AddSeconds(30)
while ([DateTime]::UtcNow -lt $deadline) {
    if (Test-MongoPort -TargetPort $Port) {
        Write-Output "MongoDB started in a visible window on 127.0.0.1:$Port"
        exit 0
    }
    Start-Sleep -Milliseconds 250
}

throw "MongoDB did not start within 30 seconds. Check the visible MongoDB window."
