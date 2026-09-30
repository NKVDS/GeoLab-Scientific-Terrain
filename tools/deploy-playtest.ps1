[CmdletBinding(SupportsShouldProcess = $true, ConfirmImpact = 'High')]
param(
    [Parameter(Mandatory = $true)]
    [ValidateNotNullOrEmpty()]
    [string]$JarPath,

    [Parameter(Mandatory = $true)]
    [ValidatePattern('^[A-Fa-f0-9]{64}$')]
    [string]$ExpectedSHA256,

    [Parameter()]
    [ValidatePattern('^\S+$')]
    [string]$ExpectedMetadataVersion = '0.3.6-playtest.1',

    # Deliberately opt-in: without this switch the script is read-only preflight.
    [switch]$Execute
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$targetMods = 'C:\Users\aaabb\Desktop\.minecraft\versions\26.2-NeoForge_26.2.0.76\mods'
$targetMods = [System.IO.Path]::GetFullPath($targetMods)

function Get-Sha256([string]$Path) {
    (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash.ToUpperInvariant()
}

function Assert-EqualHash([string]$Path, [string]$Expected, [string]$Label) {
    $actual = Get-Sha256 $Path
    if ($actual -ne $Expected.ToUpperInvariant()) {
        throw "$Label SHA-256 mismatch: expected $Expected; got $actual."
    }
    return $actual
}

function Get-TopLevelJars([string]$Directory) {
    return ,@(Get-ChildItem -LiteralPath $Directory -File -Filter '*.jar' -ErrorAction Stop)
}

function Get-ModId([string]$Path) {
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::OpenRead($Path)
    try {
        $entry = $zip.GetEntry('META-INF/neoforge.mods.toml')
        if ($null -eq $entry) { throw "JAR has no META-INF/neoforge.mods.toml: $Path" }
        $reader = [System.IO.StreamReader]::new($entry.Open())
        try { $metadata = $reader.ReadToEnd() } finally { $reader.Dispose() }
    }
    finally { $zip.Dispose() }

    $match = [regex]::Match($metadata, '(?m)^\s*modId\s*=\s*["'']([^"'']+)["'']\s*(?:#.*)?$')
    if (-not $match.Success) { throw "Could not read a literal modId from META-INF/neoforge.mods.toml: $Path" }
    return $match.Groups[1].Value
}

function Get-ModMetadataVersion([string]$Path) {
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::OpenRead($Path)
    try {
        $entry = $zip.GetEntry('META-INF/neoforge.mods.toml')
        if ($null -eq $entry) { throw 'JAR has no META-INF/neoforge.mods.toml.' }
        $reader = [System.IO.StreamReader]::new($entry.Open())
        try { $metadata = $reader.ReadToEnd() } finally { $reader.Dispose() }
    }
    finally { $zip.Dispose() }

    $match = [regex]::Match($metadata, '(?m)^\s*version\s*=\s*["'']([^"'']+)["'']\s*(?:#.*)?$')
    if (-not $match.Success) { throw 'Could not read a literal version from META-INF/neoforge.mods.toml.' }
    return $match.Groups[1].Value
}

function Restore-OldJars([string]$RemovedDirectory, [string]$Destination) {
    if (-not (Test-Path -LiteralPath $RemovedDirectory -PathType Container)) { return }
    foreach ($jar in (Get-TopLevelJars $RemovedDirectory)) {
        $restorePath = Join-Path $Destination $jar.Name
        if (Test-Path -LiteralPath $restorePath) { throw "Rollback collision at $restorePath." }
        Move-Item -LiteralPath $jar.FullName -Destination $restorePath -ErrorAction Stop
    }
}

# Read-only preflight: resolve and validate the fixed instance before considering writes.
if (-not (Test-Path -LiteralPath $targetMods -PathType Container)) {
    throw "Fixed playtest mods directory does not exist: $targetMods"
}
$resolvedTarget = (Resolve-Path -LiteralPath $targetMods).Path
if ($resolvedTarget -ne $targetMods) {
    throw "Refusing redirected target; expected exactly $targetMods, resolved $resolvedTarget."
}

$source = Get-Item -LiteralPath $JarPath -Force
if ($source.PSIsContainer -or $source.Extension -ne '.jar') { throw 'JarPath must name an existing .jar file.' }
$sourcePath = $source.FullName
if ([System.StringComparer]::OrdinalIgnoreCase.Equals($source.DirectoryName, $targetMods)) {
    throw 'JarPath must not already be in the fixed playtest mods directory.'
}

$sourceHash = Assert-EqualHash $sourcePath $ExpectedSHA256 'Source JAR'
$sourceModId = Get-ModId $sourcePath
if ($sourceModId -ne 'geolab') {
    throw "Source JAR modId mismatch: expected geolab; got $sourceModId."
}
$metadataVersion = Get-ModMetadataVersion $sourcePath
if ($metadataVersion -ne $ExpectedMetadataVersion) {
    throw "NeoForge metadata version mismatch: expected $ExpectedMetadataVersion; got $metadataVersion."
}
$existingJars = Get-TopLevelJars $targetMods
$existingGeoLabJars = @($existingJars | Where-Object { (Get-ModId $_.FullName) -eq 'geolab' })
$existingOtherJars = @($existingJars | Where-Object { (Get-ModId $_.FullName) -ne 'geolab' })
$existingOtherHashes = @{}
foreach ($jar in $existingOtherJars) {
    $existingOtherHashes[$jar.FullName] = Get-Sha256 $jar.FullName
}

Write-Host "Preflight passed: $sourcePath"
Write-Host "Source SHA-256: $sourceHash"
Write-Host "NeoForge metadata version: $metadataVersion"
Write-Host "Fixed target: $targetMods"
Write-Host "Current top-level active JAR count: $($existingJars.Count)"
Write-Host "Current active GeoLab JAR count: $($existingGeoLabJars.Count)"
Write-Host "Unchanged non-GeoLab JAR count: $($existingOtherJars.Count)"
if (-not $Execute) {
    Write-Host 'Read-only mode complete. Re-run with -Execute only after external-write approval.'
    return
}
# Preserve native -WhatIf/-Confirm semantics. An authorized non-interactive
# invocation may pass -Confirm:$false; a prompt failure must never permit writes.
# Source: learn.microsoft.com/powershell/scripting/learn/deep-dives/everything-about-shouldprocess
if (-not $PSCmdlet.ShouldProcess($targetMods, 'Back up active GeoLab JARs and activate the verified playtest JAR')) {
    Write-Host 'No changes made.'
    return
}

# All writes below are confined to the fixed instance directory and its instance-local backup folder.
# Match the explicitly named instance path, never a generic java.exe name or
# an old PID. Do not expose command lines (Minecraft may include access tokens).
$instanceRoot = Split-Path -Parent $targetMods
$javaProcesses = @(Get-CimInstance Win32_Process -Filter "Name='java.exe' OR Name='javaw.exe'" -ErrorAction Stop)
if (@($javaProcesses | Where-Object { [string]::IsNullOrWhiteSpace($_.CommandLine) }).Count -gt 0) {
    throw 'Cannot verify Java instance identity; no deployment writes performed. No process will be stopped.'
}
$runningTarget = @($javaProcesses | Where-Object {
    $_.CommandLine.Replace('/', '\').IndexOf($instanceRoot, [StringComparison]::OrdinalIgnoreCase) -ge 0
})
if ($runningTarget.Count -gt 0) {
    $ids = ($runningTarget | ForEach-Object { $_.ProcessId }) -join ', '
    throw "The named Minecraft instance is still active (PID: $ids); no deployment writes performed. Exit that instance yourself before retrying. No process will be stopped."
}
# Refuse a live/locked JAR before any backup or activation writes. Never identify
# or stop a process on the user's behalf to make a deployment succeed.
foreach ($jar in $existingGeoLabJars) {
    try {
        $probe = [System.IO.File]::Open($jar.FullName, [System.IO.FileMode]::Open, [System.IO.FileAccess]::Read, [System.IO.FileShare]::None)
        $probe.Dispose()
    }
    catch {
        throw "Active JAR is in use or unreadable; no deployment writes performed: $($jar.FullName). Exit the intended Minecraft instance yourself before retrying. No process will be stopped. $($_.Exception.Message)"
    }
}
$backupRoot = Join-Path (Join-Path $instanceRoot 'playtest-backups') ("deploy-" + (Get-Date -Format 'yyyyMMdd-HHmmss'))
$backupOriginal = Join-Path $backupRoot 'original-geolab-jars'
$removedJars = Join-Path $backupRoot 'removed-geolab-jars'
$stagePath = Join-Path $targetMods ('.geolab-stage-' + [guid]::NewGuid().ToString('N') + '.tmp')
$activePath = Join-Path $targetMods $source.Name
$newActivated = $false

try {
    New-Item -ItemType Directory -Path $backupOriginal -Force | Out-Null
    New-Item -ItemType Directory -Path $removedJars -Force | Out-Null

    # Make and verify a complete independent copy before moving any active JAR.
    foreach ($jar in $existingGeoLabJars) {
        Copy-Item -LiteralPath $jar.FullName -Destination (Join-Path $backupOriginal $jar.Name) -ErrorAction Stop
    }
    foreach ($jar in $existingGeoLabJars) {
        Assert-EqualHash (Join-Path $backupOriginal $jar.Name) (Get-Sha256 $jar.FullName) "Backup $($jar.Name)" | Out-Null
    }

    # Non-recursive removal: move only the jars observed during preflight.
    foreach ($jar in $existingGeoLabJars) {
        Move-Item -LiteralPath $jar.FullName -Destination (Join-Path $removedJars $jar.Name) -ErrorAction Stop
    }

    Copy-Item -LiteralPath $sourcePath -Destination $stagePath -ErrorAction Stop
    Assert-EqualHash $stagePath $ExpectedSHA256 'Staged JAR' | Out-Null
    Move-Item -LiteralPath $stagePath -Destination $activePath -ErrorAction Stop
    $newActivated = $true

    foreach ($path in $existingOtherHashes.Keys) {
        if (-not (Test-Path -LiteralPath $path -PathType Leaf)) {
            throw "Non-GeoLab JAR disappeared during deployment: $path"
        }
        Assert-EqualHash $path $existingOtherHashes[$path] "Preserved non-GeoLab JAR $([System.IO.Path]::GetFileName($path))" | Out-Null
    }
    $activeJars = Get-TopLevelJars $targetMods
    $activeGeoLabJars = @($activeJars | Where-Object { (Get-ModId $_.FullName) -eq 'geolab' })
    if ($activeGeoLabJars.Count -ne 1 -or $activeGeoLabJars[0].FullName -ne $activePath) {
        throw "Unique active GeoLab JAR verification failed; found $($activeGeoLabJars.Count) active GeoLab JAR(s)."
    }
    Assert-EqualHash $activePath $ExpectedSHA256 'Activated JAR' | Out-Null
    Write-Host "Deployment verified: exactly one active JAR at $activePath"
    Write-Host "Backup verified: $backupOriginal"
}
catch {
    $failure = $_
    Write-Warning "Deployment failed; attempting rollback: $($failure.Exception.Message)"
    try {
        if (Test-Path -LiteralPath $stagePath -PathType Leaf) {
            Move-Item -LiteralPath $stagePath -Destination (Join-Path $backupRoot ('failed-stage-' + [guid]::NewGuid().ToString('N') + '.tmp')) -ErrorAction Stop
        }
        if ($newActivated -and (Test-Path -LiteralPath $activePath -PathType Leaf)) {
            Move-Item -LiteralPath $activePath -Destination (Join-Path $backupRoot ('failed-new-' + $source.Name)) -ErrorAction Stop
        }
        Restore-OldJars $removedJars $targetMods
        Write-Warning 'Rollback restored the previously active top-level JARs.'
    }
    catch {
        throw "Deployment failed and rollback also failed: $($_.Exception.Message) Original failure: $($failure.Exception.Message)"
    }
    throw $failure
}
