param(
    [string]$GameRoot = '',
    [switch]$NoClient,
    [switch]$ProductionPatch
)

$ErrorActionPreference = 'Stop'

if ([string]::IsNullOrWhiteSpace($GameRoot)) {
    $projectDirectory = ([string][char]0x9879) + [char]0x76EE
    $clientDirectory = ([string][char]0x5BA2) + [char]0x6237 + [char]0x7AEF + '_4.8.0'
    $GameRoot = "\\192.168.5.103\ssd_2\$projectDirectory\LunaGC_4.8\4.8\$clientDirectory"
}

& (Join-Path $PSScriptRoot 'start-database.ps1')
& (Join-Path $PSScriptRoot 'start-server.ps1')

$deadline = (Get-Date).AddSeconds(90)
do {
    $dispatchReady = Test-NetConnection -ComputerName 127.0.0.1 -Port 8088 -InformationLevel Quiet -WarningAction SilentlyContinue
    $gameReady = Get-NetUDPEndpoint -LocalPort 22101 -ErrorAction SilentlyContinue
    if ($dispatchReady -and $gameReady) { break }
    Start-Sleep -Milliseconds 500
} while ((Get-Date) -lt $deadline)

if (-not ($dispatchReady -and $gameReady)) {
    throw 'Server did not expose dispatch TCP 8088 and game UDP 22101 within 90 seconds.'
}

Write-Output 'Database and server startup completed.'
if (-not $NoClient) {
    & (Join-Path $PSScriptRoot 'start-client.ps1') -GameRoot $GameRoot -ProductionPatch:$ProductionPatch
}
