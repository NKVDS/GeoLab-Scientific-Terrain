param(
    [Parameter(Mandatory=$true)][ValidatePattern('^[a-fA-F0-9]{64}$')][string]$ProductSha256,
    [string]$ProductJar,
    [string]$RunId = ('legacy-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0,8)),
    [ValidateSet('minecraft:normal','minecraft:flat')][string]$TerrainPreset = 'minecraft:normal',
    [switch]$PrepareOnly
)
$ErrorActionPreference = 'Stop'
$workspace = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$allowed = [IO.Path]::GetFullPath((Join-Path $workspace 'build/ordinary-world-reopen-qa'))
if ($RunId -notmatch '^[A-Za-z0-9_-]+$') { throw 'RunId must contain only letters, numbers, underscore and hyphen.' }
$root = [IO.Path]::GetFullPath((Join-Path $allowed $RunId))
if (-not $root.StartsWith($allowed + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'QA target escapes build/ordinary-world-reopen-qa.'
}
if (Test-Path -LiteralPath $root) { throw 'Refusing to reuse an existing QA directory; preserve failed evidence and select a new RunId.' }
$ProductSha256 = $ProductSha256.ToLowerInvariant()
$properties = Get-Content -LiteralPath (Join-Path $workspace 'gradle.properties')
$versionLine = $properties | Where-Object { $_ -match '^mod_version=' } | Select-Object -First 1
if (-not $versionLine) { throw 'Cannot determine the product artifact version.' }
$productName = 'geolab-' + ($versionLine -split '=',2)[1] + '.jar'
$product = if ($ProductJar) { [IO.Path]::GetFullPath($ProductJar) } else { Join-Path $workspace ('build/libs/' + $productName) }
if (-not (Test-Path -LiteralPath $product -PathType Leaf) -or (Get-FileHash -LiteralPath $product -Algorithm SHA256).Hash.ToLowerInvariant() -ne $ProductSha256) {
    throw 'Product JAR does not match the requested frozen SHA-256. Build/verify it first; this script does not approve a changed artifact.'
}
$game = Join-Path $root 'run-ordinary-legacy'
$world = 'geolab-ordinary-legacy-' + $RunId
New-Item -ItemType Directory -Path (Join-Path $game 'mods') -Force | Out-Null
$utf8 = [Text.UTF8Encoding]::new($false)
$serverProperties = @"
level-name=$world
level-type=$TerrainPreset
level-seed=940256172
server-ip=127.0.0.1
server-port=0
online-mode=false
enable-rcon=false
enable-query=false
enable-status=false
max-players=1
view-distance=2
simulation-distance=2
max-tick-time=120000
pause-when-empty-seconds=-1
generate-structures=false
allow-nether=true
motd=Disposable ordinary legacy isolation QA
"@
[IO.File]::WriteAllText((Join-Path $game 'server.properties'), $serverProperties + "`n", $utf8)
# Do not add custom generator-settings: minecraft:flat uses the locked vanilla
# default bedrock/dirt/grass layers, with structures disabled above. This is an
# extra static fixture, not a replacement for the normal-world A/B investigation.
# No EULA file is authored by the harness. The locked NeoForge 26.2 dev launch
# uses SharedConstants.IS_RUNNING_IN_IDE in Eula.java, like the existing QA runs.
$relative = 'build/ordinary-world-reopen-qa/' + $RunId
$init = Join-Path $workspace 'tools/qa-ordinary-world-reopen.init.gradle'
$common = @('--no-daemon','--no-configuration-cache','--no-problems-report','-I',$init,
    ('-PordinaryReopenQaDir=' + $relative),('-PordinaryReopenWorld=' + $world),
    ('-PordinaryTerrainPreset=' + $TerrainPreset),
    ('-PordinaryProductSha=' + $ProductSha256),'-x','downloadAssets','--console=plain')
$manifest = [ordered]@{
    schema=3; runId=$RunId; gameDirectory=$game; world=$world; productSha256=$ProductSha256;
    productFileName=$productName; artifactSource=$product;
    terrainPreset=$TerrainPreset;
    fixture=$(if ($TerrainPreset -eq 'minecraft:flat') { 'additional_vanilla_default_flat_static_ordinary_chunks' } else { 'vanilla_normal_dynamic_ordinary_chunks' });
    baseline='Minecraft 26.2 + NeoForge 26.2.0.76 with NO GeoLab or QA mod';
    reopen='same saved world with exact product JAR only';
    commands=@(
        '.\gradlew.bat ' + (($common + '-PordinaryReopenPhase=baseline' + 'verifyOrdinaryWorldSaveReopen') -join ' '),
        '.\gradlew.bat ' + (($common + '-PordinaryReopenPhase=reopen' + 'verifyOrdinaryWorldSaveReopen') -join ' ')
    );
    notProven='Older Minecraft save upgrades, client, multiplayer, Nether/End block preservation, scientific admission denial, natural normal-world no-mod A/B comparison'
}
[IO.File]::WriteAllText((Join-Path $root 'request.json'), ($manifest | ConvertTo-Json -Depth 6) + "`n", $utf8)
$frozenProduct = Join-Path $root 'frozen-product.jar'
Copy-Item -LiteralPath $product -Destination $frozenProduct
if ((Get-FileHash -LiteralPath $frozenProduct -Algorithm SHA256).Hash.ToLowerInvariant() -ne $ProductSha256) { throw 'Frozen copy differs from requested product hash.' }
[IO.File]::WriteAllText((Join-Path $root 'frozen-product.properties'), "filename=$productName`nsha256=$ProductSha256`n", $utf8)
Write-Output "Prepared isolated QA directory: $root"
if ($PrepareOnly) { Write-Output 'PREPARED_ONLY: no Gradle tasks or game process started.'; return }
$oldGradleHome = $env:GRADLE_USER_HOME
$env:GRADLE_USER_HOME = Join-Path $workspace '.gradle-local-4'
Push-Location $workspace
try {
    foreach ($phase in @('baseline','reopen')) {
        if ((Get-FileHash -LiteralPath $frozenProduct -Algorithm SHA256).Hash.ToLowerInvariant() -ne $ProductSha256) {
            throw 'Frozen artifact changed between phases; do not continue or reuse prior evidence.'
        }
        $launchArgs = $common + ('-PordinaryReopenPhase=' + $phase) + 'verifyOrdinaryWorldSaveReopen'
        & .\gradlew.bat @launchArgs 2>&1 | Tee-Object -FilePath (Join-Path $root ($phase + '-gradle.log'))
        if ($LASTEXITCODE -ne 0) { throw "Ordinary legacy $phase phase failed; evidence remains at $root" }
        if (-not (Test-Path -LiteralPath (Join-Path $root ($phase + '-verification.txt')) -PathType Leaf)) {
            throw "Missing $phase verification receipt; Gradle success alone does not pass this smoke."
        }
    }
    if ((Get-FileHash -LiteralPath $frozenProduct -Algorithm SHA256).Hash.ToLowerInvariant() -ne $ProductSha256) {
        throw 'Frozen artifact changed before completion.'
    }
    [IO.File]::WriteAllText((Join-Path $root 'complete.txt'),
        "ORDINARY_LEGACY_SMOKE_OK`nproduct_sha256=$ProductSha256`nterrain_preset=$TerrainPreset`nnot_proven=complete_H1b_or_all_legacy_worlds_or_natural_normal_AB`n", $utf8)
    Write-Output "ORDINARY_LEGACY_SMOKE_OK product_sha256=$ProductSha256 terrain_preset=$TerrainPreset evidence=$root"
} finally {
    Pop-Location
    $env:GRADLE_USER_HOME = $oldGradleHome
}
