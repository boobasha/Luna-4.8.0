param(
    [string]$GameRoot = '',
    [int]$DispatchPort = 8088,
    [int]$GamePort = 22101,
    [string]$PatchName = '',
    [switch]$ProductionPatch
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot

if ([string]::IsNullOrWhiteSpace($GameRoot)) {
    $projectDirectory = ([string][char]0x9879) + [char]0x76EE
    $clientDirectory = ([string][char]0x5BA2) + [char]0x6237 + [char]0x7AEF + '_4.8.0'
    $GameRoot = "\\192.168.5.103\ssd_2\$projectDirectory\LunaGC_4.8\4.8\$clientDirectory"
}

if (-not (Test-Path -LiteralPath $GameRoot -PathType Container)) {
    throw "4.8 client directory is unavailable. Check the NAS connection: $GameRoot"
}

$gameExe = Join-Path $GameRoot 'GenshinImpact.exe'
$injector = Join-Path $projectRoot 'tools\injector\injector.exe'
$diagnosticsName = if (Test-Path -LiteralPath (Join-Path $projectRoot 'client_patch\dist\ext-diagnostics-owner-route-20260901.dll')) {
    'ext-diagnostics-owner-route-20260901.dll'
} elseif (Test-Path -LiteralPath (Join-Path $projectRoot 'client_patch\dist\ext-diagnostics-4.8-fixed.dll')) {
    'ext-diagnostics-4.8-fixed.dll'
} elseif (Test-Path -LiteralPath (Join-Path $projectRoot 'client_patch\dist\ext-diagnostics-readable-log.dll')) {
    'ext-diagnostics-readable-log.dll'
} elseif (Test-Path -LiteralPath (Join-Path $projectRoot 'client_patch\dist\ext-diagnostics-no-web.dll')) {
    'ext-diagnostics-no-web.dll'
} elseif (Test-Path -LiteralPath (Join-Path $projectRoot 'client_patch\dist\ext-diagnostics-new.dll')) {
    'ext-diagnostics-new.dll'
} else {
    'ext-diagnostics.dll'
}
$patchName = if (-not [string]::IsNullOrWhiteSpace($PatchName)) {
    $PatchName
} elseif ($ProductionPatch) {
    'ext-production.dll'
} else {
    $diagnosticsName
}
$patchDll = Join-Path $projectRoot "client_patch\dist\$patchName"
$sourceConfig = Join-Path $projectRoot 'runtime\client\lunagc-patch.toml'
$deployedConfig = Join-Path $GameRoot 'lunagc-patch.toml'

foreach ($required in @($gameExe, $injector, $patchDll, $sourceConfig)) {
    if (-not (Test-Path -LiteralPath $required)) {
        throw "Required client file not found: $required"
    }
}

if (-not (Test-NetConnection -ComputerName 127.0.0.1 -Port $DispatchPort -InformationLevel Quiet -WarningAction SilentlyContinue)) {
    throw "Dispatch is not listening on 127.0.0.1:$DispatchPort. Start database and server first."
}

$udpReady = Get-NetUDPEndpoint -LocalPort $GamePort -ErrorAction SilentlyContinue
if (-not $udpReady) {
    throw "Game server UDP port $GamePort is not listening. Start the server first."
}

Copy-Item -LiteralPath $sourceConfig -Destination $deployedConfig -Force

$existing = Get-Process -Name 'GenshinImpact' -ErrorAction SilentlyContinue
if ($existing) {
    throw "GenshinImpact is already running (PID: $($existing.Id -join ', ')). Close it before starting a clean test."
}

$logPath = Join-Path $GameRoot 'lunagc-patch.log'
$logStart = if (Test-Path -LiteralPath $logPath) { (Get-Item -LiteralPath $logPath).Length } else { 0 }

$game = Start-Process -FilePath $gameExe -WorkingDirectory $GameRoot -PassThru
Write-Output "Client started visibly (PID $($game.Id))."
Write-Output "Patch config deployed to $deployedConfig"

& $injector 'GenshinImpact.exe' $patchDll 120 8
if ($LASTEXITCODE -ne 0) {
    throw "Injector failed with exit code $LASTEXITCODE"
}

$deadline = (Get-Date).AddSeconds(20)
do {
    if (Test-Path -LiteralPath $logPath) {
        $currentLength = (Get-Item -LiteralPath $logPath).Length
        if ($currentLength -gt $logStart) { break }
    }
    Start-Sleep -Milliseconds 500
} while ((Get-Date) -lt $deadline)

Write-Output "Injected $patchName"
Write-Output "Patch log: $logPath"
if (-not $ProductionPatch) {
    Write-Output 'Diagnostics: local console and lunagc-patch.log'
}
