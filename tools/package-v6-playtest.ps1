[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Version,
    [Parameter(Mandatory)][ValidatePattern('^[a-fA-F0-9]{64}$')][string]$ExpectedHash,
    [Parameter(Mandatory)][string[]]$EvidenceFiles
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$root = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
if ($Version -notmatch '^0\.4\.0-v6\.[0-9]+(?:[-.][A-Za-z0-9]+)*$') { throw 'Unexpected V6 playtest version.' }
$jar = Join-Path $root "build/libs/geolab-$Version.jar"
$hash = (Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash.ToLowerInvariant()
if ($hash -ne $ExpectedHash.ToLowerInvariant()) { throw 'JAR hash changed after verification.' }
$zip = [System.IO.Compression.ZipFile]::OpenRead($jar)
try {
    $reader = [System.IO.StreamReader]::new($zip.GetEntry('META-INF/neoforge.mods.toml').Open())
    try { $metadata = $reader.ReadToEnd() } finally { $reader.Dispose() }
    if ($metadata -notmatch ('(?m)^version\s*=\s*"' + [regex]::Escape($Version) + '"')) {
        throw 'JAR version differs from the package version.'
    }
    if ($null -eq $zip.GetEntry('com/geolab/worldgen/v6/carrier/V6ChunkGenerator.class')) {
        throw 'V6 generator is missing.'
    }
    if (@($zip.Entries | Where-Object { $_.FullName -match '^com/geolab/qa/' }).Count -gt 0) {
        throw 'QA classes must not be shipped in the product JAR.'
    }
    foreach ($entry in $zip.Entries | Where-Object { $_.FullName.EndsWith('.json') }) {
        $jsonReader = [System.IO.StreamReader]::new($entry.Open())
        # Blockstate variants may use the empty key for the default model.
        try { $jsonReader.ReadToEnd() | ConvertFrom-Json -AsHashtable | Out-Null } finally { $jsonReader.Dispose() }
    }
    $classStream = $zip.GetEntry('com/geolab/GeoLab.class').Open()
    try {
        $header = [byte[]]::new(8)
        $classStream.ReadExactly($header)
        if (($header[6] * 256 + $header[7]) -ne 69) { throw 'Expected Java 25 class files.' }
    } finally { $classStream.Dispose() }
} finally { $zip.Dispose() }

$sources = [ordered]@{
    $jar = "geolab-$Version.jar"
    (Join-Path $root 'LICENSE') = 'LICENSE'
    (Join-Path $root "docs/v6/PLAYTEST-$Version.md") = 'PLAYTEST.md'
    (Join-Path $root 'docs/v6/08-IMPLEMENTATION-AUDIT-2026-12-13.md') = 'IMPLEMENTATION-AUDIT.md'
    (Join-Path $root 'docs/v6/DISTANT_HORIZONS_COMPATIBILITY.md') = 'DISTANT-HORIZONS.md'
}
$index = 0
foreach ($relative in $EvidenceFiles) {
    $source = [System.IO.Path]::GetFullPath((Join-Path $root $relative))
    if (-not $source.StartsWith($root + [System.IO.Path]::DirectorySeparatorChar,
            [StringComparison]::OrdinalIgnoreCase) -or -not (Test-Path -LiteralPath $source -PathType Leaf)) {
        throw "Evidence must be an existing workspace file: $relative"
    }
    $sources[$source] = ('evidence/{0:D2}-{1}' -f (++$index), [System.IO.Path]::GetFileName($source))
}
$out = Join-Path $root "dist/GeoLab-$Version-MC26.2-NeoForge-playtest"
$archive = "$out.zip"
if ((Test-Path -LiteralPath $out) -or (Test-Path -LiteralPath $archive)) { throw 'Refusing to overwrite a package.' }
New-Item -ItemType Directory -Path $out | Out-Null
$manifest = [System.Collections.Generic.List[string]]::new()
foreach ($item in $sources.GetEnumerator()) {
    $destination = Join-Path $out $item.Value
    New-Item -ItemType Directory -Path (Split-Path -Parent $destination) -Force | Out-Null
    Copy-Item -LiteralPath $item.Key -Destination $destination
    $sourceHash = (Get-FileHash -LiteralPath $item.Key -Algorithm SHA256).Hash.ToLowerInvariant()
    if ((Get-FileHash -LiteralPath $destination -Algorithm SHA256).Hash.ToLowerInvariant() -ne $sourceHash) {
        throw "Copy verification failed: $destination"
    }
    $manifest.Add("$sourceHash  $($item.Value)")
}
[System.IO.File]::WriteAllLines((Join-Path $out 'SHA256SUMS.txt'), $manifest, [System.Text.UTF8Encoding]::new($false))
[System.IO.Compression.ZipFile]::CreateFromDirectory($out, $archive)
$verify = [System.IO.Compression.ZipFile]::OpenRead($archive)
try {
    foreach ($item in $sources.GetEnumerator()) {
        $entry = $verify.GetEntry($item.Value.Replace('\', '/'))
        if ($null -eq $entry) { throw "Archive entry missing: $($item.Value)" }
        $stream = $entry.Open()
        try { $archivedHash = [Convert]::ToHexString([System.Security.Cryptography.SHA256]::HashData($stream)).ToLowerInvariant() }
        finally { $stream.Dispose() }
        if ($archivedHash -ne (Get-FileHash -LiteralPath $item.Key -Algorithm SHA256).Hash.ToLowerInvariant()) {
            throw "Archive entry mismatch: $($item.Value)"
        }
    }
} finally { $verify.Dispose() }
$archiveHash = (Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash.ToLowerInvariant()
[System.IO.File]::WriteAllText("$archive.sha256", "$archiveHash  $([System.IO.Path]::GetFileName($archive))`n", [System.Text.UTF8Encoding]::new($false))
Write-Output "V6_PLAYTEST_PACKAGE_OK jar_sha256=$hash archive_sha256=$archiveHash path=$archive"
