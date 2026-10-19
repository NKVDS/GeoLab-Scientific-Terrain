param([switch]$AnalyzeJfr)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$trialRoot = Join-Path $projectRoot 'run-chunk-throughput-probe/trials'
$outputRoot = Join-Path $projectRoot 'docs/feedback/evidence/COLD-OPT-20261011'
$names = @('perf-cold-20261011-a', 'perf-cold-20261011-b',
    'perf-cold-memo-20261011-a', 'perf-cold-memo-20261011-b',
    'perf-cold-parent4-20261011-a', 'perf-cold-parent4-20261011-b',
    'perf-cold-climate-20261011-a', 'perf-cold-climate-20261011-b',
    'perf-cold-default-20261011-a', 'perf-cold-default-20261011-b', 'perf-cold-final-off-20261011-a')
$trials = @{}
function IsoInstant($value) {
    if ($value -is [DateTime]) { return $value.ToUniversalTime().ToString('o', [Globalization.CultureInfo]::InvariantCulture) }
    return [string]$value
}
$rows = foreach ($name in $names) {
    $dir = Join-Path $trialRoot $name
    $path = Join-Path $dir 'throughput-result.json'
    if (!(Test-Path -LiteralPath $path)) { continue }
    $result = Get-Content -LiteralPath $path -Raw | ConvertFrom-Json
    if ($result.failure -or $result.fresh_noise_targets -ne 128 -or $result.send_ready_targets -ne 128 -or
        !$result.saved_target_region_payloads_verified_after_stop) { throw "Incomplete trial: $name" }
    $trials[$name] = $result
    $analysis = Join-Path $outputRoot $name
    if ($AnalyzeJfr -and $name -notlike 'perf-cold-20261011-*' -and $name -notlike 'perf-cold-memo-20261011-*') {
        $scopePath = Join-Path $analysis 'scope.txt'
        if (Test-Path -LiteralPath $scopePath) {
            $scope = Get-Content -LiteralPath $scopePath -Raw
            $scopeStart = [regex]::Match($scope, '(?m)^start=(.+)$').Groups[1].Value.Trim()
            $scopeEnd = [regex]::Match($scope, '(?m)^end_exclusive=(.+)$').Groups[1].Value.Trim()
            if ([DateTimeOffset]::Parse($scopeStart) -ne [DateTimeOffset]::Parse((IsoInstant $result.started_at)) -or
                [DateTimeOffset]::Parse($scopeEnd) -ne [DateTimeOffset]::Parse((IsoInstant $result.finished_at))) {
                throw "Existing analysis has a different interval: $name"
            }
        } else {
            & java (Join-Path $PSScriptRoot 'PerfEvidenceJfr.java') (Join-Path $dir 'throughput.jfr') (IsoInstant $result.started_at) (IsoInstant $result.finished_at) $analysis | Out-Host
            if ($LASTEXITCODE -ne 0) { throw "JFR analysis failed: $name" }
        }
    }
    [pscustomobject][ordered]@{run=$name; product_sha256=$result.product_sha256; integer_memo=$result.planning_integer_memo_selected
        elapsed_ms=$result.elapsed_ms; ready_per_second=$result.target_ready_per_second
        fresh=$result.fresh_noise_targets; ready=$result.send_ready_targets
        saved_payload_verified=$result.saved_target_region_payloads_verified_after_stop; failure=$result.failure}
}
$baseline = $trials['perf-cold-20261011-b']
$comparisons = foreach ($name in $names | Where-Object { $_ -notlike 'perf-cold-20261011-*' -and $_ -notlike 'perf-cold-memo-20261011-*' }) {
    $right = $trials[$name]
    if (!$right) { continue }
    $keys = @($baseline.semantic_block_and_height_hashes.PSObject.Properties.Name)
    $rightKeys = @($right.semantic_block_and_height_hashes.PSObject.Properties.Name)
    $keyDiff = @(Compare-Object $keys $rightKeys)
    $semantic = @($keys | Where-Object { $baseline.semantic_block_and_height_hashes.$_ -ne $right.semantic_block_and_height_hashes.$_ })
    $canonical = @($keys | Where-Object { $baseline.save_reopen_chunk_snapshots.$_.block_and_height_sha256 -ne $right.save_reopen_chunk_snapshots.$_.block_and_height_sha256 })
    $light = @($keys | Where-Object { $baseline.save_reopen_chunk_snapshots.$_.light_samples_sha256 -ne $right.save_reopen_chunk_snapshots.$_.light_samples_sha256 })
    if ($keys.Count -ne 128 -or $keyDiff.Count -or $semantic.Count -or $canonical.Count -or $light.Count) {
        throw "Output invariance failed: $name"
    }
    [ordered]@{baseline='perf-cold-20261011-b'; trial=$name; compared=$keys.Count
        key_differences=$keyDiff; semantic_differences=$semantic
        canonical_block_height_differences=$canonical; sampled_light_differences=$light}
}
$groups = foreach ($pattern in @('perf-cold-20261011-*', 'perf-cold-memo-20261011-*',
    'perf-cold-parent4-20261011-*', 'perf-cold-climate-20261011-*', 'perf-cold-default-20261011-*', 'perf-cold-final-off-20261011-*')) {
    $group = @($rows | Where-Object { $_.run -like $pattern })
    if (!$group.Count) { continue }
    $elapsed = ($group | Measure-Object elapsed_ms -Sum).Sum
    [ordered]@{pattern=$pattern; repetitions=$group.Count; mean_elapsed_ms=$elapsed/$group.Count
        pooled_ready_per_second=128*$group.Count*1000/$elapsed}
}
$finalOn = @($rows | Where-Object { $_.run -like 'perf-cold-default-*' })
$finalOff = @($rows | Where-Object { $_.run -like 'perf-cold-final-off-*' })
if ($finalOn.Count -and $finalOff.Count -and @(@($finalOn)+@($finalOff) | Select-Object -ExpandProperty product_sha256 -Unique).Count -ne 1) {
    throw 'Final on/off controls must use the same product JAR'
}
$summary = [ordered]@{scope='Fixed 128-target cold server diagnostic; historical controls plus same-JAR final on/off controls, non-randomized; no client/flight acceptance. Canonical snapshots precede stop; light is sampled.'
    trials=@($rows); comparisons=@($comparisons); groups=@($groups)}
[System.IO.Directory]::CreateDirectory($outputRoot) | Out-Null
[System.IO.File]::WriteAllText((Join-Path $outputRoot 'summary.json'), ($summary | ConvertTo-Json -Depth 12), [System.Text.UTF8Encoding]::new($false))
$summary | ConvertTo-Json -Depth 6
