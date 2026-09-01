$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $PSScriptRoot
$serverJar = Join-Path $projectRoot 'runtime\server\LunaGC-4.8.0-native-dev.jar'
$jarPattern = [regex]::Escape($serverJar)
$hostPattern = "(?i)-NoExit.*-jar\s+['`"]?" + $jarPattern

$servers = @(
    Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -match $jarPattern }
)
$hostIds = @($servers | ForEach-Object { $_.ParentProcessId } | Where-Object { $_ -gt 0 })

foreach ($serverProcess in $servers) {
    Stop-Process -Id $serverProcess.ProcessId -Force -ErrorAction SilentlyContinue
}

Start-Sleep -Milliseconds 500

$allHosts = @(
    Get-CimInstance Win32_Process -Filter "Name='powershell.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -match $hostPattern }
)
$hostIds += @($allHosts | ForEach-Object { $_.ProcessId })
$hostIds = @($hostIds | Sort-Object -Unique)
foreach ($hostId in $hostIds) {
    Stop-Process -Id $hostId -Force -ErrorAction SilentlyContinue
}

Write-Output "Stopped LunaGC Java processes: $($servers.ProcessId -join ', ')"
Write-Output "Closed LunaGC PowerShell host windows: $($hostIds -join ', ')"
