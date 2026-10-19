param([ValidateSet('topology','uncached-height')][string]$Candidate = 'topology')
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$trials = Join-Path $root 'run-chunk-throughput-probe/trials'
$evidence = if ($Candidate -eq 'topology') { 'LAKE-TOPOLOGY-20261011' } else { 'UNCACHED-HEIGHT-20261011' }
$prefix = if ($Candidate -eq 'topology') { 'perf-topology10' } else { 'perf-height10' }
$flag = if ($Candidate -eq 'topology') { 'lake_topology_prefilter_selected' } else { 'uncached_height_projection_selected' }
$out = Join-Path $root "docs/feedback/evidence/$evidence"
$baseline = Get-Content (Join-Path $trials "$prefix-off-20261011-a/throughput-result.json") -Raw | ConvertFrom-Json
$keys = @($baseline.semantic_block_and_height_hashes.PSObject.Properties.Name)
if ($keys.Count -ne 128) { throw 'Invalid baseline targets' }
$expected = [ordered]@{
    native_enabled=$true; world_native_fill_choice=$true; dedicated_rocks_selected=$true
    terrain_remediation_selected=$true; singleton_pack_selected=$true; planning_integer_memo_selected=$true
    host_support_pruning_selected=$true; planning_exposure_memo_selected=$false
    planning_river_memo_selected=$false; planning_runoff_numeric_selected=$false
    parallel_parent_rivers_selected=$false; geological_numeric_controls_selected=$false
    material_binding_fingerprint_selected=$false; planning_permeability_memo_selected=$false
    jfr_enabled=$true; read_from_save=$false
}
if ($Candidate -eq 'uncached-height') { $expected['lake_topology_prefilter_selected'] = $false }
$controls = @(
    @{ run="$prefix-off-20261011-a"; enabled=$false },
    @{ run="$prefix-on-20261011-a"; enabled=$true },
    @{ run="$prefix-on-20261011-b"; enabled=$true },
    @{ run="$prefix-off-20261011-b"; enabled=$false }
)
$rows = foreach ($control in $controls) {
    $trial = Join-Path $trials $control.run
    $result = Get-Content (Join-Path $trial 'throughput-result.json') -Raw | ConvertFrom-Json
    if ($result.run -ne $control.run -or $result.failure -or $result.target_chunks -ne 128 -or
        $result.fresh_noise_targets -ne 128 -or $result.send_ready_targets -ne 128 -or
        !$result.saved_target_region_payloads_verified_after_stop -or $result.elapsed_ms -le 0 -or
        $null -eq $result.$flag -or
        $result.$flag -ne $control.enabled) { throw "Incomplete/wrong trial: $($control.run)" }
    foreach ($name in $expected.Keys) {
        if ($null -eq $result.$name -or $result.$name -ne $expected[$name]) { throw "Unexpected switch $name in $($control.run)" }
    }
    foreach ($name in @('seed','profile','target_origin_x','target_origin_z','target_width','target_depth',
        'saved_world_identity','saved_planning_lifecycle','oriented_rock_blocks_verified')) {
        if ($null -eq $result.$name -or $result.$name -ne $baseline.$name) { throw "Changed invariant $name in $($control.run)" }
    }
    if (@(Compare-Object $keys @($result.semantic_block_and_height_hashes.PSObject.Properties.Name)).Count -or
        @(Compare-Object $keys @($result.save_reopen_chunk_snapshots.PSObject.Properties.Name)).Count) { throw 'Target key mismatch' }
    $semantic = @($keys | Where-Object { $baseline.semantic_block_and_height_hashes.$_ -ne $result.semantic_block_and_height_hashes.$_ })
    $canonical = @($keys | Where-Object { $baseline.save_reopen_chunk_snapshots.$_.block_and_height_sha256 -ne $result.save_reopen_chunk_snapshots.$_.block_and_height_sha256 })
    $light = @($keys | Where-Object { $baseline.save_reopen_chunk_snapshots.$_.light_samples_sha256 -ne $result.save_reopen_chunk_snapshots.$_.light_samples_sha256 -or
        $baseline.save_reopen_chunk_snapshots.$_.light_sample_count -ne $result.save_reopen_chunk_snapshots.$_.light_sample_count })
    if ($semantic.Count -or $canonical.Count -or $light.Count) { throw 'Generated content changed' }
    $jar = Join-Path $trial 'mods/geolab-0.3.8-playtest.10.jar'
    if ((Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash.ToLowerInvariant() -ne $result.product_sha256) { throw 'Staged product SHA mismatch' }
    $log = Get-Content (Join-Path $out "$($control.run)-gradle.log") -Raw
    if (!$log.Contains('BUILD SUCCESSFUL') -or $log.Contains('REGIONAL_TRACE_LIMIT ')) { throw 'Failed/truncated evidence' }
    $memo = @([regex]::Matches($log, 'PLANNING_INTEGER_FIELD_MEMO_DOMAIN[^\r\n]+') | ForEach-Object {
        $fields = @{}
        foreach ($match in [regex]::Matches($_.Value, '(\w+)=(\d+)')) { $fields[$match.Groups[1].Value] = [long]$match.Groups[2].Value }
        [pscustomobject]@{ retained=$fields.peakRetainedBytes; globalPeak=$fields.global_peak_weight_bytes; limit=$fields.byteLimit }
    })
    if (!$memo.Count -or @($memo | Where-Object { $_.retained -gt 24MB -or $_.globalPeak -gt 96MB }).Count) {
        throw "Missing memo evidence or fixed budget exceeded: $($control.run)"
    }
    Copy-Item -LiteralPath (Join-Path $trial 'throughput-result.json') -Destination (Join-Path $out "$($control.run)-result.json")
    [pscustomobject][ordered]@{
        run=$control.run; enabled=$control.enabled; product_sha256=$result.product_sha256
        elapsed_ms=$result.elapsed_ms; calculated_ready_per_second=128000/$result.elapsed_ms
        tick_p95_ms=$result.tick_p95_ms; tick_max_ms=$result.tick_max_ms
        fresh_targets=128; send_ready_targets=128; saved_payload_verified=$true
        semantic_differences=$semantic.Count; canonical_differences=$canonical.Count; sampled_light_differences=$light.Count
        saved_world_identity_unchanged=$true; saved_planning_identity_unchanged=$true
        memo_domains=$memo.Count; integer_field_cap_fallbacks=($memo | Measure-Object limit -Sum).Sum
        peak_scope_weight_bytes=($memo | Measure-Object retained -Maximum).Maximum
        peak_shared_weight_bytes=($memo | Measure-Object globalPeak -Maximum).Maximum
    }
}
if (@($rows | Select-Object -ExpandProperty product_sha256 -Unique).Count -ne 1) { throw 'Different product SHAs' }
$groups = foreach ($enabled in @($false,$true)) {
    $group = @($rows | Where-Object enabled -eq $enabled)
    $elapsed = ($group | Measure-Object elapsed_ms -Sum).Sum
    [pscustomobject][ordered]@{ enabled=$enabled; trials=$group.Count; mean_elapsed_ms=$elapsed/$group.Count
        minimum_elapsed_ms=($group | Measure-Object elapsed_ms -Minimum).Minimum
        maximum_elapsed_ms=($group | Measure-Object elapsed_ms -Maximum).Maximum
        pooled_ready_per_second=128*$group.Count*1000/$elapsed }
}
$off = @($groups | Where-Object { !$_.enabled })[0]
$on = @($groups | Where-Object enabled)[0]
$summary = [ordered]@{
    candidate=$Candidate; switch_field=$flag
    scope='Same-JAR sequential OFF/ON/ON/OFF, fresh seed73, 128 targets plus engine dependencies. Canonical block/four-heightmap hashes and sampled light compare before stop; saved target payload validation after stop is not a reopened-client test. Pool4/queue32/memo24MiB-per-scope/96MiB-global unchanged. No flight/client/32-radius acceptance. Regional scientific-receipt parity is a separate test.'
    trials=@($rows); groups=@($groups); elapsed_reduction_fraction=1-$on.mean_elapsed_ms/$off.mean_elapsed_ms
    throughput_multiplier=$on.pooled_ready_per_second/$off.pooled_ready_per_second
}
[IO.File]::WriteAllText((Join-Path $out 'summary.json'),($summary | ConvertTo-Json -Depth 10),[Text.UTF8Encoding]::new($false))
$summary | ConvertTo-Json -Depth 10
