param([switch]$AnalyzeJfr)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$trials = Join-Path $root 'run-chunk-throughput-probe/trials'
$out = Join-Path $root 'docs/feedback/evidence/HOST-SUPPORT-20261011'
$baseline = Get-Content (Join-Path $trials 'perf-cold-20261011-b/throughput-result.json') -Raw | ConvertFrom-Json
$keys = @($baseline.semantic_block_and_height_hashes.PSObject.Properties.Name)
if ($keys.Count -ne 128) { throw 'Invalid baseline' }
$controls = @(
    @{ run='perf-support-off-20261011-a'; enabled=$false; log='off-a-gradle.log' },
    @{ run='perf-support-on-20261011-a'; enabled=$true; log='on-a-gradle.log' },
    @{ run='perf-support-on-20261011-b'; enabled=$true; log='on-b-gradle.log' },
    @{ run='perf-support-off-20261011-b'; enabled=$false; log='off-b-gradle.log' }
)
function IsoInstant($value) {
    if ($value -is [DateTime]) { return $value.ToUniversalTime().ToString('o', [Globalization.CultureInfo]::InvariantCulture) }
    return [string]$value
}
$rows = foreach ($control in $controls) {
    $result = Get-Content (Join-Path $trials "$($control.run)/throughput-result.json") -Raw | ConvertFrom-Json
    if ($result.failure -or $result.fresh_noise_targets -ne 128 -or $result.send_ready_targets -ne 128 -or
        !$result.saved_target_region_payloads_verified_after_stop -or !$result.planning_integer_memo_selected -or
        $result.planning_exposure_memo_selected -or $result.planning_river_memo_selected -or
        $result.planning_runoff_numeric_selected -or $null -eq $result.host_support_pruning_selected -or
        $result.host_support_pruning_selected -ne $control.enabled) { throw "Incomplete or wrong switches: $($control.run)" }
    if (@(Compare-Object $keys @($result.semantic_block_and_height_hashes.PSObject.Properties.Name)).Count) { throw 'Target mismatch' }
    $semantic = @($keys | Where-Object { $baseline.semantic_block_and_height_hashes.$_ -ne $result.semantic_block_and_height_hashes.$_ })
    $canonical = @($keys | Where-Object { $baseline.save_reopen_chunk_snapshots.$_.block_and_height_sha256 -ne $result.save_reopen_chunk_snapshots.$_.block_and_height_sha256 })
    $light = @($keys | Where-Object { $baseline.save_reopen_chunk_snapshots.$_.light_samples_sha256 -ne $result.save_reopen_chunk_snapshots.$_.light_samples_sha256 })
    if ($semantic.Count -or $canonical.Count -or $light.Count) { throw 'Content changed' }
    if ($AnalyzeJfr) {
        $jfrOut = Join-Path $out "jfr-$($control.run)"
        if (!(Test-Path (Join-Path $jfrOut 'scope.txt'))) {
            & java (Join-Path $PSScriptRoot 'PerfEvidenceJfr.java') (Join-Path $trials "$($control.run)/throughput.jfr") (IsoInstant $result.started_at) (IsoInstant $result.finished_at) $jfrOut | Out-Host
            if ($LASTEXITCODE -ne 0) { throw "JFR analysis failed: $($control.run)" }
        }
    }
    & (Join-Path $PSScriptRoot 'summarize-regional-stages.ps1') -Run $control.run -LogName $control.log -EvidenceDirectory 'HOST-SUPPORT-20261011' | Out-Host
    $stages = Get-Content (Join-Path $out "$($control.run)-summary.json") -Raw | ConvertFrom-Json
    [pscustomobject][ordered]@{ run=$control.run; host_support_pruning_enabled=$control.enabled; product_sha256=$result.product_sha256
        elapsed_ms=$result.elapsed_ms; ready_per_second=$result.target_ready_per_second; tick_p95_ms=$result.tick_p95_ms
        fresh=128; ready=128; saved_payload_verified=$true; semantic_differences=$semantic.Count
        canonical_differences=$canonical.Count; sampled_light_differences=$light.Count
        summed_host_cpu_s=($stages.target_overlapping_owners_stage_totals | Where-Object stage -eq 'host-patch' | Measure-Object exclusive_cpu_s -Sum).Sum
        summed_catchment_cpu_s=($stages.target_overlapping_owners_stage_totals | Where-Object stage -eq 'catchment-material-climate-grid' | Measure-Object exclusive_cpu_s -Sum).Sum }
}
if (@($rows | Select-Object -ExpandProperty product_sha256 -Unique).Count -ne 1) { throw 'Different JAR controls' }
$groups = foreach ($enabled in @($false,$true)) {
    $group = @($rows | Where-Object host_support_pruning_enabled -eq $enabled)
    $elapsed = ($group | Measure-Object elapsed_ms -Sum).Sum
    [pscustomobject][ordered]@{ host_support_pruning_enabled=$enabled; trials=$group.Count; mean_elapsed_ms=$elapsed/$group.Count
        pooled_ready_per_second=128*$group.Count*1000/$elapsed
        mean_summed_host_cpu_s=($group | Measure-Object summed_host_cpu_s -Average).Average
        mean_summed_catchment_cpu_s=($group | Measure-Object summed_catchment_cpu_s -Average).Average }
}
$off = @($groups | Where-Object { !$_.host_support_pruning_enabled })[0]
$on = @($groups | Where-Object host_support_pruning_enabled)[0]
$summary = [ordered]@{ scope='Same-JAR cold128 OFF/ON/ON/OFF; integer/trace ON; exposure/river/runoff OFF. Canonical snapshots precede stop; sampled light; no client/flight acceptance. Summed owner CPU overlaps, not target wait.'
    trials=@($rows); groups=@($groups); elapsed_reduction_fraction=1-$on.mean_elapsed_ms/$off.mean_elapsed_ms
    throughput_multiplier=$on.pooled_ready_per_second/$off.pooled_ready_per_second }
[IO.File]::WriteAllText((Join-Path $out 'summary.json'),($summary | ConvertTo-Json -Depth 8),[Text.UTF8Encoding]::new($false))
$summary | ConvertTo-Json -Depth 8
