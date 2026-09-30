param(
    [Parameter(Mandatory=$true)][ValidatePattern('^[a-fA-F0-9]{64}$')][string]$ProductSha256,
    [string]$ProductJar,
    [string]$RunId = ('normal-ab-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0,8)),
    [ValidateSet('Prepare','Run')][string]$Mode = 'Prepare',
    [ValidateSet('control','product')][string]$FirstBranch = 'control'
)
$ErrorActionPreference = 'Stop'
$workspace = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$allowed = [IO.Path]::GetFullPath((Join-Path $workspace 'build/ordinary-world-reopen-qa'))
if ($RunId -notmatch '^[A-Za-z0-9_-]+$') { throw 'Invalid bounded QA RunId.' }
$root = [IO.Path]::GetFullPath((Join-Path $allowed $RunId))
if (-not $root.StartsWith($allowed + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) { throw 'A/B batch escapes QA root.' }
$ProductSha256 = $ProductSha256.ToLowerInvariant()
$utf8 = [Text.UTF8Encoding]::new($false)
function Write-NewText([string]$Path, [string]$Text) {
    if (Test-Path -LiteralPath $Path) { throw "Refusing to overwrite evidence: $Path" }
    [IO.File]::WriteAllText($Path, $Text, $utf8)
}
function Hash([string]$Path) { return (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash.ToLowerInvariant() }
function Assert-NoLinks([string]$Path) {
    foreach ($item in @(Get-Item -LiteralPath $Path) + @(Get-ChildItem -LiteralPath $Path -Recurse -Force)) {
        if (($item.Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0) { throw "QA copy refuses reparse point: $($item.FullName)" }
    }
}
function Copy-NewTree([string]$Source,[string]$Target) {
    $sourceFull = [IO.Path]::GetFullPath($Source); $targetFull = [IO.Path]::GetFullPath($Target)
    foreach ($p in @($sourceFull,$targetFull)) {
        if (-not $p.StartsWith($root + [IO.Path]::DirectorySeparatorChar,[StringComparison]::OrdinalIgnoreCase)) { throw 'Copy must stay in this new A/B batch.' }
    }
    if (Test-Path -LiteralPath $targetFull) { throw 'A/B target already exists; never replace or merge a branch.' }
    Assert-NoLinks $sourceFull
    Copy-Item -LiteralPath $sourceFull -Destination $targetFull -Recurse
    Assert-NoLinks $targetFull
}
function File-Inventory([string]$Directory) {
    $base = [IO.Path]::GetFullPath($Directory).TrimEnd('\','/')
    return @(Get-ChildItem -LiteralPath $base -Recurse -File -Force | Sort-Object FullName | ForEach-Object {
        [ordered]@{ path=$_.FullName.Substring($base.Length+1).Replace('\','/'); bytes=$_.Length; sha256=(Hash $_.FullName) }
    })
}
$baseline = Join-Path $root 'baseline'
$world = 'geolab-ordinary-legacy-' + $RunId
$gameName = 'run-ordinary-legacy'
$relativeRoot = 'build/ordinary-world-reopen-qa/' + $RunId
$requestFile = Join-Path $root 'ab-request.json'
if ($Mode -eq 'Prepare') {
    if (Test-Path -LiteralPath $root) { throw 'A/B batch exists; choose a new RunId. Old failed evidence is not a replayable baseline.' }
    $versionLine=Get-Content -LiteralPath (Join-Path $workspace 'gradle.properties') | Where-Object { $_ -match '^mod_version=' } | Select-Object -First 1
    $productName='geolab-' + ($versionLine -split '=',2)[1] + '.jar'
    $product=if($ProductJar){[IO.Path]::GetFullPath($ProductJar)}else{Join-Path $workspace ('build/libs/' + $productName)}
    if((Hash $product) -ne $ProductSha256){throw 'Product artifact differs from the requested frozen hash.'}
    New-Item -ItemType Directory -Path (Join-Path $baseline "$gameName/mods") -Force | Out-Null
    $props=@"
level-name=$world
level-type=minecraft:normal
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
motd=Disposable natural ordinary A-B control QA
"@
    Write-NewText (Join-Path $baseline "$gameName/server.properties") ($props + "`n")
    Copy-Item -LiteralPath $product -Destination (Join-Path $baseline 'frozen-product.jar')
    if((Hash (Join-Path $baseline 'frozen-product.jar')) -ne $ProductSha256){throw 'Frozen copy differs from requested artifact.'}
    Write-NewText (Join-Path $baseline 'frozen-product.properties') "filename=$productName`nsha256=$ProductSha256`n"
    $request = [ordered]@{schema=2; runId=$RunId; world=$world; productSha256=$ProductSha256; terrainPreset='minecraft:normal';
        productFileName=$productName; artifactSource=$product;
        role='new baseline plus two independent full-save copies'; firstBranch=$FirstBranch;
        comparison='full three-chunk block/biome/block-entity/structure; all baseline and pair deltas retained';
        timing='same console sequence; freeze after native loaded markers, NOT identical tick counts';
        notProven='causal exclusion of product effects, all ordinary worlds, release readiness'}
    Write-NewText $requestFile (($request | ConvertTo-Json -Depth 6) + "`n")
    Write-Output "AB_PREPARED_ONLY root=$root RunId=$RunId"
    return
}
if (-not (Test-Path -LiteralPath $requestFile -PathType Leaf)) { throw 'Run requires an already prepared new A/B batch.' }
Assert-NoLinks $root
$request = Get-Content -LiteralPath $requestFile -Raw | ConvertFrom-Json
if ($request.productSha256 -ne $ProductSha256 -or $request.world -ne $world -or $request.firstBranch -ne $FirstBranch) { throw 'Run arguments differ from the A/B request.' }
$frozenProduct = Join-Path $baseline 'frozen-product.jar'
if ((Hash $frozenProduct) -ne $ProductSha256) { throw 'Frozen artifact changed.' }
if ((Test-Path -LiteralPath (Join-Path $root 'ab-baseline-manifest.json')) -or (Test-Path -LiteralPath (Join-Path $baseline 'baseline-gradle.log'))) {
    throw 'Run has already started; preserve partial evidence and resume explicitly rather than replaying baseline.'
}
$init = Join-Path $workspace 'tools/qa-ordinary-world-reopen.init.gradle'
$common = @('--no-daemon','--no-configuration-cache','--no-problems-report','-I',$init,
    ('-PordinaryReopenWorld=' + $world),('-PordinaryProductSha=' + $ProductSha256),
    '-PordinaryTerrainPreset=minecraft:normal','-x','downloadAssets','--console=plain')
$oldGradleHome=$env:GRADLE_USER_HOME; $env:GRADLE_USER_HOME=Join-Path $workspace '.gradle-local-4'
Push-Location $workspace
try {
    $launch = $common + ('-PordinaryReopenQaDir=' + $relativeRoot + '/baseline') + '-PordinaryReopenPhase=baseline' + 'verifyOrdinaryWorldSaveReopen'
    & .\gradlew.bat @launch 2>&1 | Tee-Object -FilePath (Join-Path $baseline 'baseline-gradle.log')
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath (Join-Path $baseline 'baseline-verification.txt'))) { throw 'New baseline did not verify; A/B branches not created.' }
    $baselineGame=Join-Path $baseline $gameName
    $frozenGame=Join-Path $root 'frozen-baseline-game'
    Copy-NewTree $baselineGame $frozenGame
    $inventory = File-Inventory (Join-Path $frozenGame $world)
    $manifest=[ordered]@{schema=1;world=$world;productSha256=$ProductSha256;files=$inventory;
        baselineLogSha256=(Hash (Join-Path $baseline 'baseline-server.log'));
        baselineVerificationSha256=(Hash (Join-Path $baseline 'baseline-verification.txt'))}
    $manifestFile=Join-Path $root 'ab-baseline-manifest.json'
    Write-NewText $manifestFile (($manifest | ConvertTo-Json -Depth 8) + "`n")
    foreach($role in @('control','product')) {
        $branch=Join-Path $root $role
        New-Item -ItemType Directory -Path $branch | Out-Null
        Copy-NewTree $frozenGame (Join-Path $branch $gameName)
        foreach($file in Get-ChildItem -LiteralPath $baseline -File) {
            if($file.Name -match '^baseline-(snapshot-.*\.nbt|raw-.*\.nbt|launch\.json|server\.log|verification\.txt)$' -or $file.Name -in @('frozen-product.jar','frozen-product.properties')) {
                Copy-Item -LiteralPath $file.FullName -Destination (Join-Path $branch $file.Name)
            }
        }
        $fork=[ordered]@{schema=1;role=$role;world=$world;productSha256=$ProductSha256;baselineManifestSha256=(Hash $manifestFile)}
        Write-NewText (Join-Path $branch 'ab-fork.json') (($fork|ConvertTo-Json) + "`n")
    }
    $order=if($FirstBranch -eq 'control'){@('control','product')}else{@('product','control')}
    foreach($role in $order) {
        if((Hash $frozenProduct) -ne $ProductSha256){throw 'Frozen artifact changed between A/B launches.'}
        if((Hash (Join-Path $root "$role/frozen-product.jar")) -ne $ProductSha256){throw 'Branch frozen artifact differs.'}
        $phase=if($role -eq 'control'){'control'}else{'reopen'}
        $launch=$common + ('-PordinaryReopenQaDir=' + $relativeRoot + '/' + $role) + ('-PordinaryReopenPhase=' + $phase) + '-PordinaryEvidenceMode=ab-observe' + 'observeOrdinaryWorldAbReopen'
        & .\gradlew.bat @launch 2>&1 | Tee-Object -FilePath (Join-Path $root "$role/$phase-gradle.log")
        if($LASTEXITCODE -ne 0 -or -not(Test-Path -LiteralPath (Join-Path $root "$role/$phase-observation.txt"))){throw "A/B $role did not record complete observations."}
    }
    $compare=$common + ('-PordinaryReopenQaDir=' + $relativeRoot + '/product') + '-PordinaryReopenPhase=reopen' + '-PordinaryEvidenceMode=ab-observe' + 'compareOrdinaryWorldAbControl'
    & .\gradlew.bat @compare 2>&1 | Tee-Object -FilePath (Join-Path $root 'ab-comparison-gradle.log')
    if($LASTEXITCODE -ne 0 -or -not(Test-Path -LiteralPath (Join-Path $root 'ab-comparison.txt'))){throw 'A/B comparison did not finish.'}
    Write-Output "ORDINARY_AB_DIAGNOSTIC_RECORDED root=$root release_pass=false"
} finally { Pop-Location; $env:GRADLE_USER_HOME=$oldGradleHome }
