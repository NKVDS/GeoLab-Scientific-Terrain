param([switch]$AnalyzeJfr)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$trialRoot = Join-Path $projectRoot 'run-chunk-throughput-probe/trials'
$outputRoot = Join-Path $projectRoot 'docs/feedback/evidence/COLD-EXPOSURE-20261011'
$runs = @(
    @{ id = 'perf-cold-exposure-off-20261011-a'; log = 'off-a-gradle.log'; enabled = $false },
    @{ id = 'perf-cold-exposure-on-20261011-a'; log = 'on-a-gradle.log'; enabled = $true },
    @{ id = 'perf-cold-exposure-on-20261011-b'; log = 'on-b-gradle.log'; enabled = $true },
    @{ id = 'perf-cold-exposure-off-20261011-b'; log = 'off-b-gradle.log'; enabled = $false }
)
$baseline = Get-Content (Join-Path $trialRoot 'perf-cold-20261011-b/throughput-result.json') -Raw | ConvertFrom-Json
$baselineKeys = @($baseline.semantic_block_and_height_hashes.PSObject.Properties.Name)
if ($baselineKeys.Count -ne 128) { throw 'Invalid historical baseline' }
$rows = foreach ($run in $runs) {
    $dir = Join-Path $trialRoot $run.id
    $resultPath = Join-Path $dir 'throughput-result.json'
    if (!(Test-Path -LiteralPath $resultPath)) { continue }
    $result = Get-Content -LiteralPath $resultPath -Raw | ConvertFrom-Json
    if ($result.failure -or $result.fresh_noise_targets -ne 128 -or $result.send_ready_targets -ne 128 -or
        !$result.saved_target_region_payloads_verified_after_stop -or !$result.planning_integer_memo_selected -or
        $result.planning_exposure_memo_selected -ne $run.enabled) { throw "Incomplete or misconfigured trial: $($run.id)" }
    $keys = @($result.semantic_block_and_height_hashes.PSObject.Properties.Name)
    $keyDiff = @(Compare-Object $baselineKeys $keys)
    $semantic = @($baselineKeys | Where-Object { $baseline.semantic_block_and_height_hashes.$_ -ne $result.semantic_block_and_height_hashes.$_ })
    $canonical = @($baselineKeys | Where-Object { $baseline.save_reopen_chunk_snapshots.$_.block_and_height_sha256 -ne $result.save_reopen_chunk_snapshots.$_.block_and_height_sha256 })
    $light = @($baselineKeys | Where-Object { $baseline.save_reopen_chunk_snapshots.$_.light_samples_sha256 -ne $result.save_reopen_chunk_snapshots.$_.light_samples_sha256 })
    if ($keyDiff.Count -or $semantic.Count -or $canonical.Count -or $light.Count) { throw "Output invariance failed: $($run.id)" }
    $memoLines = @(Get-Content (Join-Path $outputRoot $run.log) | Where-Object { $_ -match '^PLANNING_INTEGER_FIELD_MEMO_DOMAIN ' })
    $counterRows = foreach ($line in $memoLines) {
        $values = @{}
        foreach ($name in @('exposureHits', 'exposureMisses', 'exposureFallbacks', 'heightHits', 'peakRetainedBytes', 'global_peak_weight_bytes')) {
            $values[$name] = [long][regex]::Match($line, "$name=(\d+)").Groups[1].Value
        }
        [pscustomobject]$values
    }
    if ($AnalyzeJfr) {
        $analysis = Join-Path $outputRoot $run.id
        function Instant($value) {
            if ($value -is [DateTime]) { return $value.ToUniversalTime().ToString('o', [Globalization.CultureInfo]::InvariantCulture) }
            return [string]$value
        }
        if (!(Test-Path (Join-Path $analysis 'scope.txt'))) {
            & java (Join-Path $PSScriptRoot 'PerfEvidenceJfr.java') (Join-Path $dir 'throughput.jfr') (Instant $result.started_at) (Instant $result.finished_at) $analysis | Out-Host
            if ($LASTEXITCODE -ne 0) { throw "JFR analysis failed: $($run.id)" }
        }
        $scope = Get-Content (Join-Path $analysis 'scope.txt') -Raw
        if ([DateTimeOffset]::Parse([regex]::Match($scope, '(?m)^start=(.+)$').Groups[1].Value.Trim()) -ne [DateTimeOffset]::Parse((Instant $result.started_at)) -or
            [DateTimeOffset]::Parse([regex]::Match($scope, '(?m)^end_exclusive=(.+)$').Groups[1].Value.Trim()) -ne [DateTimeOffset]::Parse((Instant $result.finished_at))) {
            throw "JFR interval mismatch: $($run.id)"
        }
    }
    [pscustomobject][ordered]@{ run = $run.id; product_sha256 = $result.product_sha256; exposure_enabled = $run.enabled
        elapsed_ms = $result.elapsed_ms; ready_per_second = $result.target_ready_per_second
        tick_p95_ms = $result.tick_p95_ms; fresh = 128; ready = 128; saved_payload_verified = $true
        compared_against = 'perf-cold-20261011-b'; compared_keys = $keys.Count
        semantic_differences = $semantic.Count; canonical_differences = $canonical.Count; sampled_light_differences = $light.Count
        domain_counter_rows_startup_and_target = $counterRows.Count
        exposure_hits_startup_and_target = ($counterRows | Measure-Object exposureHits -Sum).Sum
        exposure_misses_startup_and_target = ($counterRows | Measure-Object exposureMisses -Sum).Sum
        exposure_fallbacks_startup_and_target = ($counterRows | Measure-Object exposureFallbacks -Sum).Sum
        height_hits_startup_and_target = ($counterRows | Measure-Object heightHits -Sum).Sum
        maximum_domain_weight_bytes = ($counterRows | Measure-Object peakRetainedBytes -Maximum).Maximum
        global_peak_weight_bytes = ($counterRows | Measure-Object global_peak_weight_bytes -Maximum).Maximum }
}
if (@($rows | Select-Object -ExpandProperty product_sha256 -Unique).Count -ne 1) { throw 'Controls require the same product JAR' }
$groups = foreach ($enabled in @($false, $true)) {
    $group = @($rows | Where-Object { $_.exposure_enabled -eq $enabled })
    if (!$group.Count) { continue }
    $elapsed = ($group | Measure-Object elapsed_ms -Sum).Sum
    [pscustomobject][ordered]@{ exposure_enabled = $enabled; repetitions = $group.Count
        mean_elapsed_ms = $elapsed / $group.Count; pooled_ready_per_second = 128 * $group.Count * 1000 / $elapsed }
}
$summary = [ordered]@{ scope = 'Same-JAR fixed 128-target cold server test, OFF/ON/ON/OFF order; not randomized, no client/flight acceptance. Canonical snapshots precede stop; light is sampled. Memo counters include startup and target preparation.'
    trials = @($rows); groups = @($groups) }
[System.IO.File]::WriteAllText((Join-Path $outputRoot 'summary.json'), ($summary | ConvertTo-Json -Depth 8), [System.Text.UTF8Encoding]::new($false))
$summary | ConvertTo-Json -Depth 8
