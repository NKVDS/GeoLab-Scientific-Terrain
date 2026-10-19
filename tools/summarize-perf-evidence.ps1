param([switch]$AnalyzeJfr)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$evidenceRoot = Join-Path $projectRoot 'docs/feedback/evidence/PERF-20261011'
$trialRoot = Join-Path $projectRoot 'run-chunk-throughput-probe/trials'
$runNames = @('perf-cold-20261011-a', 'perf-cold-20261011-b',
    'perf-warm-native-20261011-a', 'perf-warm-vanilla-20261011-a',
    'perf-cold-memo-20261011-a', 'perf-cold-memo-20261011-b')
$trials = @{}
function ConvertTo-IsoInstant($value) {
    if ($value -is [DateTime]) { return $value.ToUniversalTime().ToString('o', [Globalization.CultureInfo]::InvariantCulture) }
    if ($value -is [DateTimeOffset]) { return $value.ToUniversalTime().ToString('o', [Globalization.CultureInfo]::InvariantCulture) }
    return [string]$value
}
$rows = foreach ($runName in $runNames) {
    $trialDir = Join-Path $trialRoot $runName
    $resultPath = Join-Path $trialDir 'throughput-result.json'
    if (!(Test-Path -LiteralPath $resultPath)) { continue }
    $result = Get-Content -LiteralPath $resultPath -Raw | ConvertFrom-Json
    $trials[$runName] = $result
    $analysisDir = Join-Path $evidenceRoot "current/$runName"
    if ($AnalyzeJfr -and !(Test-Path -LiteralPath (Join-Path $analysisDir 'scope.txt'))) {
        & java (Join-Path $PSScriptRoot 'PerfEvidenceJfr.java') (Join-Path $trialDir 'throughput.jfr') (ConvertTo-IsoInstant $result.started_at) (ConvertTo-IsoInstant $result.finished_at) $analysisDir | Out-Host
        if ($LASTEXITCODE -ne 0) { throw "JFR analysis failed: $runName" }
    }
    $log = Get-Content -LiteralPath (Join-Path $trialDir 'logs/latest.log')
    $regionBegins = @($log | Where-Object { $_ -match 'QA_REGION_BEGIN' })
    $regionKeys = @($regionBegins | ForEach-Object { if ($_ -match 'key=(RegionKey\[[^\]]+\])') { $Matches[1] } })
    $gcPauseNanos = 0L
    $categoryRows = @()
    if (Test-Path -LiteralPath (Join-Path $analysisDir 'scope.txt')) {
        $categoryRows = @(Import-Csv (Join-Path $analysisDir 'categories.tsv') -Delimiter "`t")
        $gcRows = @(Import-Csv (Join-Path $analysisDir 'duration_nanos.tsv') -Delimiter "`t" | Where-Object { $_.key -like 'jdk.GCPhasePause |*' })
        foreach ($gcRow in $gcRows) { $gcPauseNanos += [long]$gcRow.count_or_value }
    }
    [ordered]@{
        run=$runName; product_sha256=$result.product_sha256; native=$result.native_enabled
        integer_memo=$result.planning_integer_memo_selected; elapsed_ms=$result.elapsed_ms
        started_at=(ConvertTo-IsoInstant $result.started_at); finished_at=(ConvertTo-IsoInstant $result.finished_at)
        fresh_targets=$result.fresh_noise_targets; send_ready_targets=$result.send_ready_targets
        saved_target_payloads_verified=$result.saved_target_region_payloads_verified_after_stop
        target_ready_per_second=$result.target_ready_per_second; failure=$result.failure
        queries=$result.qa_height_query_evidence_cumulative
        region_begin_keys=$regionKeys; duplicate_region_keys=@($regionKeys | Group-Object | Where-Object Count -gt 1 | Select-Object Name,Count)
        region_end_lines=@($log | Where-Object { $_ -match 'QA_REGION_END' })
        samples=($categoryRows | Measure-Object count_or_value -Sum).Sum
        categories=$categoryRows; gc_phase_pause_nanos=$gcPauseNanos
        gc_pause_fraction=$gcPauseNanos / ($result.elapsed_ms * 1e6)
    }
}
$comparisons = foreach ($pair in @(
    @('perf-cold-20261011-a','perf-cold-20261011-b'),
    @('perf-warm-native-20261011-a','perf-warm-vanilla-20261011-a'),
    @('perf-cold-20261011-b','perf-cold-memo-20261011-a'),
    @('perf-cold-20261011-b','perf-cold-memo-20261011-b'),
    @('perf-cold-memo-20261011-a','perf-cold-memo-20261011-b'))) {
    $left = $trials[$pair[0]]; $right = $trials[$pair[1]]
    if (!$left -or !$right) { continue }
    $keys = @($left.semantic_block_and_height_hashes.PSObject.Properties.Name)
    $rightKeys = @($right.semantic_block_and_height_hashes.PSObject.Properties.Name)
    $keyDifferences = @(Compare-Object $keys $rightKeys | Select-Object InputObject,SideIndicator)
    $semanticDiff = @($keys | Where-Object { $left.semantic_block_and_height_hashes.$_ -ne $right.semantic_block_and_height_hashes.$_ })
    $savedDiff = @($keys | Where-Object { $left.save_reopen_chunk_snapshots.$_.block_and_height_sha256 -ne $right.save_reopen_chunk_snapshots.$_.block_and_height_sha256 })
    $lightDiff = @($keys | Where-Object { $left.save_reopen_chunk_snapshots.$_.light_samples_sha256 -ne $right.save_reopen_chunk_snapshots.$_.light_samples_sha256 })
    [ordered]@{left=$pair[0]; right=$pair[1]; compared=$keys.Count; target_key_differences=$keyDifferences; semantic_differences=$semanticDiff; canonical_snapshot_block_height_differences=$savedDiff; sampled_light_differences=$lightDiff}
}
$clientLog = Join-Path $projectRoot 'docs/feedback/evidence/FB0016-20261007/latest.log'
$clientLines = Get-Content -LiteralPath $clientLog
$drains = @($clientLines | Where-Object { $_ -match 'GEOLAB_CLIENT_LIGHT_DRAIN' } | ForEach-Object {
    $values = @{}
    foreach ($match in [regex]::Matches($_, '(\w+)=([0-9.]+)')) { $values[$match.Groups[1].Value] = [double]$match.Groups[2].Value }
    [pscustomobject]$values
})
$queues = @($clientLines | Where-Object { $_ -match 'GEOLAB_CLIENT_RESOURCES' } | ForEach-Object {
    if ($_ -match 'light_update_queue_depth=(\d+)') { [int]$Matches[1] }
})
$summary = [ordered]@{
    scope='Offline aggregation; fixed 128-target server probes, no player/client acceptance. Execution sample fractions are not wall-time fractions.'
    trials=@($rows); comparisons=@($comparisons)
    historical_client=[ordered]@{source=$clientLog; drain_windows=$drains.Count
        completed=($drains | Measure-Object completed -Sum).Sum
        budget_stops=($drains | Measure-Object budget_stops -Sum).Sum
        action_cap_stops=($drains | Measure-Object action_cap_stops -Sum).Sum
        failures=($drains | Measure-Object failures -Sum).Sum
        queue_observations=$queues.Count; queue_max=($queues | Measure-Object -Maximum).Maximum
        queue_zero_observations=@($queues | Where-Object { $_ -eq 0 }).Count}
}
[System.IO.Directory]::CreateDirectory($evidenceRoot) | Out-Null
[System.IO.File]::WriteAllText((Join-Path $evidenceRoot 'summary.json'), ($summary | ConvertTo-Json -Depth 12), [System.Text.UTF8Encoding]::new($false))
$summary | ConvertTo-Json -Depth 6
