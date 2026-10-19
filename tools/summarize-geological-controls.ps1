param([switch]$AnalyzeStages)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$trials = Join-Path $root 'run-chunk-throughput-probe/trials'
$out = Join-Path $root 'docs/feedback/evidence/GEOLOGICAL-CONTROLS-20261011'
$baseline = Get-Content (Join-Path $trials 'perf-support-default-20261011-a/throughput-result.json') -Raw | ConvertFrom-Json
$keys = @($baseline.semantic_block_and_height_hashes.PSObject.Properties.Name)
if ($keys.Count -ne 128) { throw 'Invalid baseline targets' }
$controls = @(
    @{ run='perf-geology-controls-off-20261011-a'; enabled=$false; log='off-a-gradle.log' },
    @{ run='perf-geology-controls-on-20261011-a'; enabled=$true; log='on-a-gradle.log' },
    @{ run='perf-geology-controls-on-20261011-b'; enabled=$true; log='on-b-gradle.log' },
    @{ run='perf-geology-controls-off-20261011-b'; enabled=$false; log='off-b-gradle.log' }
)
$rows = foreach ($control in $controls) {
    $result = Get-Content (Join-Path $trials "$($control.run)/throughput-result.json") -Raw | ConvertFrom-Json
    if ($result.failure -or $result.fresh_noise_targets -ne 128 -or $result.send_ready_targets -ne 128 -or
        !$result.saved_target_region_payloads_verified_after_stop -or !$result.planning_integer_memo_selected -or
        !$result.host_support_pruning_selected -or !$result.native_enabled -or !$result.world_native_fill_choice -or
        !$result.dedicated_rocks_selected -or !$result.terrain_remediation_selected -or
        $result.planning_exposure_memo_selected -or $result.planning_river_memo_selected -or
        $result.planning_runoff_numeric_selected -or $result.parallel_parent_rivers_selected -or
        $null -eq $result.geological_numeric_controls_selected -or $result.geological_numeric_controls_selected -ne $control.enabled) {
        throw "Wrong switches or incomplete trial: $($control.run)"
    }
    if (@(Compare-Object $keys @($result.semantic_block_and_height_hashes.PSObject.Properties.Name)).Count) { throw 'Target mismatch' }
    if (@(Compare-Object $keys @($result.save_reopen_chunk_snapshots.PSObject.Properties.Name)).Count) { throw 'Snapshot key mismatch' }
    $semantic = @($keys | Where-Object { $baseline.semantic_block_and_height_hashes.$_ -ne $result.semantic_block_and_height_hashes.$_ })
    $canonical = @($keys | Where-Object { $baseline.save_reopen_chunk_snapshots.$_.block_and_height_sha256 -ne $result.save_reopen_chunk_snapshots.$_.block_and_height_sha256 })
    $light = @($keys | Where-Object { $baseline.save_reopen_chunk_snapshots.$_.light_samples_sha256 -ne $result.save_reopen_chunk_snapshots.$_.light_samples_sha256 })
    if ($semantic.Count -or $canonical.Count -or $light.Count) { throw 'Content changed' }
    if ($baseline.saved_world_identity -ne $result.saved_world_identity -or
        $baseline.saved_planning_lifecycle -ne $result.saved_planning_lifecycle) { throw 'Saved identity changed' }
    $stageEvidence = $null
    if ($AnalyzeStages) {
        & (Join-Path $PSScriptRoot 'summarize-regional-stages.ps1') -Run $control.run -LogName $control.log -EvidenceDirectory 'GEOLOGICAL-CONTROLS-20261011' | Out-Host
        $stageEvidence = Get-Content (Join-Path $out "$($control.run)-summary.json") -Raw | ConvertFrom-Json
    }
    [pscustomobject][ordered]@{
        run=$control.run; geological_numeric_controls_enabled=$control.enabled; product_sha256=$result.product_sha256
        elapsed_ms=$result.elapsed_ms; ready_per_second=$result.target_ready_per_second; tick_p95_ms=$result.tick_p95_ms
        saved_payload_verified=$true; semantic_differences=$semantic.Count; canonical_differences=$canonical.Count
        sampled_light_differences=$light.Count; saved_world_identity_unchanged=$true; saved_planning_identity_unchanged=$true
        overlapping_owner_host_stage=@($stageEvidence.target_overlapping_owners_stage_totals | Where-Object stage -eq 'host-patch')
        overlapping_owner_material_stage=@($stageEvidence.target_overlapping_owners_stage_totals | Where-Object stage -eq 'catchment-material-climate-grid')
    }
}
if (@($rows | Select-Object -ExpandProperty product_sha256 -Unique).Count -ne 1) { throw 'Different product SHAs' }
$groups = foreach ($enabled in @($false,$true)) {
    $group = @($rows | Where-Object geological_numeric_controls_enabled -eq $enabled)
    $elapsed = ($group | Measure-Object elapsed_ms -Sum).Sum
    [pscustomobject][ordered]@{ enabled=$enabled; trials=$group.Count; mean_elapsed_ms=$elapsed/$group.Count
        pooled_ready_per_second=128*$group.Count*1000/$elapsed }
}
$off = @($groups | Where-Object { !$_.enabled })[0]
$on = @($groups | Where-Object enabled)[0]
$summary = [ordered]@{ scope='Same-JAR OFF/ON/ON/OFF cold128; same worker/queue/heap/memo budgets. Saved payload verified, canonical pre-stop snapshots and sampled light; no client flight acceptance. Owner stage sums overlap, not critical path.'
    trials=@($rows); groups=@($groups); elapsed_reduction_fraction=1-$on.mean_elapsed_ms/$off.mean_elapsed_ms
    throughput_multiplier=$on.pooled_ready_per_second/$off.pooled_ready_per_second }
[IO.File]::WriteAllText((Join-Path $out 'summary.json'),($summary | ConvertTo-Json -Depth 10),[Text.UTF8Encoding]::new($false))
$summary | ConvertTo-Json -Depth 10
