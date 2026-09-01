param(
    [ValidatePattern('^[A-Za-z0-9._-]+$')]
    [string]$TargetName = 'merged-4.8-with-gs-lua'
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$resourcesRoot = Join-Path $projectRoot 'resources'
$baseRoot = Join-Path $resourcesRoot 'merged-4.8-server-first'
$luaRoot = Join-Path $resourcesRoot 'source-4.8-client-lua\GS_Lua-4.8.0\lua'
$targetRoot = Join-Path $resourcesRoot $TargetName
$manifestPath = Join-Path $projectRoot 'docs\gs-lua-4.8-overlay.tsv'

foreach ($required in @($baseRoot, (Join-Path $luaRoot 'Scene'), (Join-Path $luaRoot 'Quest\Share'))) {
    if (-not (Test-Path -LiteralPath $required)) {
        throw "Required input does not exist: $required"
    }
}

if (-not (Test-Path -LiteralPath $targetRoot)) {
    New-Item -ItemType Directory -Path $targetRoot | Out-Null
}
if (Get-ChildItem -LiteralPath $targetRoot -Force | Select-Object -First 1) {
    throw "Overlay target is not empty: $targetRoot"
}

Write-Output 'Copying the validated server-first resource base...'
& robocopy $baseRoot $targetRoot /E /COPY:DAT /DCOPY:DAT /R:1 /W:1 /NFL /NDL /NJH /NJS /NP
if ($LASTEXITCODE -gt 7) {
    throw "Failed to copy the validated resource base. robocopy ExitCode=$LASTEXITCODE"
}

$manifest = [System.Collections.Generic.List[string]]::new()
$manifest.Add("action`tserver_path`tsource_path`tsha256")

function Copy-OverlayTree {
    param(
        [string]$Source,
        [string]$Destination,
        [string]$ServerPrefix,
        [string]$SourcePrefix
    )

    $sourcePrefixLength = $Source.Length + 1
    foreach ($file in Get-ChildItem -LiteralPath $Source -Recurse -File) {
        $relative = $file.FullName.Substring($sourcePrefixLength)
        $destinationFile = Join-Path $Destination $relative
        $action = if (Test-Path -LiteralPath $destinationFile) { 'replace' } else { 'add' }
        $destinationParent = Split-Path -Parent $destinationFile
        if (-not (Test-Path -LiteralPath $destinationParent)) {
            New-Item -ItemType Directory -Path $destinationParent -Force | Out-Null
        }
        Copy-Item -LiteralPath $file.FullName -Destination $destinationFile -Force
        $hash = (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash
        $serverPath = ($ServerPrefix + '/' + ($relative -replace '\\', '/'))
        $sourcePath = ($SourcePrefix + '/' + ($relative -replace '\\', '/'))
        $manifest.Add("$action`t$serverPath`t$sourcePath`t$hash")
    }
}

Copy-OverlayTree `
    -Source (Join-Path $luaRoot 'Scene') `
    -Destination (Join-Path $targetRoot 'Scripts\Scene') `
    -ServerPrefix 'Scripts/Scene' `
    -SourcePrefix 'lua/Scene'

Copy-OverlayTree `
    -Source (Join-Path $luaRoot 'Quest\Share') `
    -Destination (Join-Path $targetRoot 'Scripts\Quest\Share') `
    -ServerPrefix 'Scripts/Quest/Share' `
    -SourcePrefix 'lua/Quest/Share'

Set-Content -LiteralPath $manifestPath -Value $manifest -Encoding UTF8

Write-Output "GS_Lua overlay complete. Files applied: $($manifest.Count - 1)"
Write-Output "Target: $targetRoot"
Write-Output "Manifest: $manifestPath"
