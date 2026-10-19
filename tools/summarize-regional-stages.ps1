param(
    [string]$Run = 'perf-stages-cold-20261011-a',
    [string]$LogName = 'cold-a-gradle.log',
    [string]$EvidenceDirectory = 'REGIONAL-STAGES-20261011'
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$out = Join-Path $root "docs/feedback/evidence/$EvidenceDirectory"
$trial = Join-Path $root "run-chunk-throughput-probe/trials/$Run"
$result = Get-Content (Join-Path $trial 'throughput-result.json') -Raw | ConvertFrom-Json
if ($result.failure -or $result.fresh_noise_targets -ne 128 -or $result.send_ready_targets -ne 128 -or
    !$result.saved_target_region_payloads_verified_after_stop -or !$result.planning_integer_memo_selected -or
    $result.planning_exposure_memo_selected) { throw 'Incomplete or unexpected trial' }
$baseline = Get-Content (Join-Path $root 'run-chunk-throughput-probe/trials/perf-cold-20261011-b/throughput-result.json') -Raw | ConvertFrom-Json
$keys = @($baseline.semantic_block_and_height_hashes.PSObject.Properties.Name)
if ($keys.Count -ne 128 -or @(Compare-Object $keys @($result.semantic_block_and_height_hashes.PSObject.Properties.Name)).Count) {
    throw 'Target key mismatch'
}
$semantic = @($keys | Where-Object { $baseline.semantic_block_and_height_hashes.$_ -ne $result.semantic_block_and_height_hashes.$_ })
$canonical = @($keys | Where-Object { $baseline.save_reopen_chunk_snapshots.$_.block_and_height_sha256 -ne $result.save_reopen_chunk_snapshots.$_.block_and_height_sha256 })
$light = @($keys | Where-Object { $baseline.save_reopen_chunk_snapshots.$_.light_samples_sha256 -ne $result.save_reopen_chunk_snapshots.$_.light_samples_sha256 })
if ($semantic.Count -or $canonical.Count -or $light.Count) { throw 'Generated content changed' }
$owners = @{}
$spans = [Collections.Generic.List[object]]::new()
foreach ($line in Get-Content (Join-Path $out $LogName)) {
    if ($line -match '^REGIONAL_TRACE_LIMIT ') { throw 'Truncated stage evidence' }
    if ($line -notmatch '^REGIONAL_TRACE_(OWNER|SPAN) ') { continue }
    $values = @{}
    foreach ($match in [regex]::Matches($line, '(\w+)=([^ ]+)')) { $values[$match.Groups[1].Value] = $match.Groups[2].Value }
    if ($line.StartsWith('REGIONAL_TRACE_OWNER ')) {
        if ($owners.ContainsKey($values.owner)) { throw 'Duplicate owner' }
        $owners[$values.owner] = $values
    } else {
        $span = [pscustomobject]@{
            owner = $values.owner; span = [int]$values.span; parent = [int]$values.parent
            stage = $values.stage; domain = $values.domain; thread = [long]$values.thread
            start_ns = [long]$values.start_ns; end_ns = [long]$values.end_ns
            wall_ns = [long]$values.wall_ns; cpu_ns = [long]$values.cpu_ns; queue_ns = [long]$values.queue_ns
            outcome = $values.outcome; exclusive_cpu_ns = [long]0
        }
        if ($span.end_ns - $span.start_ns -ne $span.wall_ns -or $span.wall_ns -lt 0 -or $span.queue_ns -lt 0) {
            throw 'Invalid stage duration'
        }
        $spans.Add($span)
    }
}
if (!$owners.Count -or !$spans.Count) { throw 'Missing stage evidence' }
foreach ($span in $spans) {
    if (!$owners.ContainsKey($span.owner)) { throw 'Unknown owner' }
    $children = @($spans | Where-Object { $_.owner -eq $span.owner -and $_.parent -eq $span.span -and $_.thread -eq $span.thread })
    if ($span.cpu_ns -lt 0 -or @($children | Where-Object cpu_ns -lt 0).Count) {
        $span.exclusive_cpu_ns = -1
    } else {
        $childCpu = ($children | Measure-Object cpu_ns -Sum).Sum
        $span.exclusive_cpu_ns = $span.cpu_ns - $childCpu
        if ($span.exclusive_cpu_ns -lt 0) { throw 'Negative exclusive CPU: incomplete nesting' }
    }
}
function EpochMillis($value) {
    if ($value -is [DateTime]) { return [DateTimeOffset]::new($value.ToUniversalTime()).ToUnixTimeMilliseconds() }
    return [DateTimeOffset]::Parse([string]$value).ToUnixTimeMilliseconds()
}
$targetStart = EpochMillis $result.started_at
$targetEnd = EpochMillis $result.finished_at
$ownerRows = foreach ($id in $owners.Keys | Sort-Object { [int]$_ }) {
    $owner = $owners[$id]
    $all = @($spans | Where-Object owner -eq $id)
    $whole = @($all | Where-Object stage -eq 'regional-owner')
    if ($whole.Count -ne 1 -or @($all | Group-Object span | Where-Object Count -gt 1).Count) { throw 'Incomplete owner or duplicate span' }
    foreach ($span in $all | Where-Object parent -ne 0) {
        $parent = @($all | Where-Object span -eq $span.parent)
        if ($parent.Count -ne 1 -or $span.start_ns -lt $parent[0].start_ns -or $span.end_ns -gt $parent[0].end_ns) {
            throw 'Invalid parent interval'
        }
    }
    $domains = @($all | Where-Object stage -eq 'domain-candidate')
    if ($domains.Count -ne 8 -or @($domains | Select-Object -ExpandProperty domain -Unique).Count -ne 8) { throw 'Unexpected domain count' }
    $lastDomain = ($domains | Measure-Object end_ns -Maximum).Maximum
    $startMs = [long]$owner.epoch_ms
    $endMs = $startMs + $whole[0].end_ns / 1e6
    $overlap = $startMs -lt $targetEnd -and $endMs -gt $targetStart
    $grouped = foreach ($group in $all | Group-Object stage) {
        [pscustomobject][ordered]@{ stage = $group.Name; count = $group.Count
            summed_inclusive_wall_s = ($group.Group | Measure-Object wall_ns -Sum).Sum / 1e9
            summed_inclusive_cpu_s = ($group.Group | Measure-Object cpu_ns -Sum).Sum / 1e9
            summed_exclusive_cpu_s = ($group.Group | Measure-Object exclusive_cpu_ns -Sum).Sum / 1e9
            maximum_queue_s = ($group.Group | Measure-Object queue_ns -Maximum).Maximum / 1e9 }
    }
    [pscustomobject][ordered]@{ owner = [long]$id; seed = $owner.seed
        region_x = [int]$owner.region_x; region_z = [int]$owner.region_z; source_identity = $owner.source_identity
        overlaps_target_interval = $overlap; duration_s = $whole[0].wall_ns / 1e9
        owner_cpu_s = $whole[0].cpu_ns / 1e9; spans = $all.Count
        last_candidate_end_s = $lastDomain / 1e9; tail_after_last_candidate_s = ($whole[0].end_ns - $lastDomain) / 1e9
        domain_candidates = @($domains | Select-Object domain, thread, start_ns, end_ns, wall_ns, cpu_ns, queue_ns)
        stages = @($grouped | Sort-Object summed_exclusive_cpu_s -Descending) }
}
$targetOwners = @($ownerRows | Where-Object overlaps_target_interval)
$targetStages = @($targetOwners | ForEach-Object { $_.stages })
$totalCpu = ($targetStages | Measure-Object summed_exclusive_cpu_s -Sum).Sum
$stageTotals = foreach ($group in $targetStages | Group-Object stage) {
    $cpu = ($group.Group | Measure-Object summed_exclusive_cpu_s -Sum).Sum
    [pscustomobject][ordered]@{ stage = $group.Name
        count = ($group.Group | Measure-Object count -Sum).Sum
        exclusive_cpu_s = $cpu; exclusive_cpu_fraction = $cpu / $totalCpu
        maximum_queue_s = ($group.Group | Measure-Object maximum_queue_s -Maximum).Maximum }
}
$jfrOut = Join-Path $out "jfr-$Run"
if (!(Test-Path -LiteralPath $jfrOut)) {
    $jfrOut = Join-Path $out ('jfr-' + $Run.Substring($Run.Length - 1))
}
$jfrSummary = $null
if (Test-Path (Join-Path $jfrOut 'scope.txt')) {
    $scope = Get-Content (Join-Path $jfrOut 'scope.txt')
    $scopeStart = @($scope | Where-Object { $_.StartsWith('start=') })
    $scopeEnd = @($scope | Where-Object { $_.StartsWith('end_exclusive=') })
    if ($scopeStart.Count -ne 1 -or $scopeEnd.Count -ne 1 -or
        (EpochMillis $scopeStart[0].Substring(6)) -ne $targetStart -or
        (EpochMillis $scopeEnd[0].Substring(14)) -ne $targetEnd) { throw 'JFR interval mismatch' }
    $categories = @(Import-Csv (Join-Path $jfrOut 'categories.tsv') -Delimiter "`t")
    $stackRows = @(Import-Csv (Join-Path $jfrOut 'stacks.tsv') -Delimiter "`t")
    $allSamples = ($categories | Measure-Object count_or_value -Sum).Sum
    $planningSamples = ($categories | Where-Object key -eq regional_planning | Measure-Object count_or_value -Sum).Sum
    $subgroups = foreach ($entry in @(
        @('river-all', 'RegionalParentDrainage.compile', ''),
        @('river-host', 'RegionalParentDrainage.compile', 'MetreRegionalEnvironment.hostPatch'),
        @('river-host-revalidation', 'RegionalParentDrainage.compile', 'MetreRegionalEnvironment.adopt'),
        @('river-route-survey', 'RegionalParentDrainage.compile', 'DownhillMetreRoute.survey'),
        @('permeability-all', 'MaterialRunoff.permeability', ''),
        @('permeability-weather', 'MaterialRunoff.permeability', 'GeologicalField.weather'),
        @('permeability-inherited-sample', 'MaterialRunoff.permeability', 'MetreRegionalEnvironment.sampleUncached'))) {
        $samples = [long](($stackRows | Where-Object {
            $_.key.Contains($entry[1]) -and (!$entry[2] -or $_.key.Contains($entry[2]))
        } | Measure-Object count_or_value -Sum).Sum)
        [pscustomobject]@{ group = $entry[0]; samples = $samples; fraction_of_all_samples = $samples / $allSamples }
    }
    $jfrSummary = [ordered]@{ all_samples = $allSamples; planning_samples = $planningSamples
        planning_fraction = $planningSamples / $allSamples; stack_subgroups = @($subgroups)
        scope = 'Target interval execution samples only. Subgroups overlap; sample fractions are not wall-time fractions. Duration events are not clipped and are not used for latency attribution.' }
}
$summary = [ordered]@{
    scope = 'Whole-owner spans, separated by overlap with target interval; durations are not clipped. Inclusive wall/CPU overlap; exclusive CPU subtracts only direct children on the same thread. Row cap checked. Clock alignment has millisecond precision. No client/flight evidence.'
    run = $Run; product_sha256 = $result.product_sha256; elapsed_ms = $result.elapsed_ms
    target_ready_per_second = $result.target_ready_per_second; fresh = 128; ready = 128
    semantic_differences = $semantic.Count; canonical_differences = $canonical.Count; sampled_light_differences = $light.Count
    owners = @($ownerRows)
    target_overlapping_owners_exclusive_cpu_s = $totalCpu
    target_overlapping_owners_stage_totals = @($stageTotals | Sort-Object exclusive_cpu_s -Descending)
    jfr = $jfrSummary
}
$spans | Export-Csv (Join-Path $out "$Run-spans.csv") -NoTypeInformation -Encoding utf8
[IO.File]::WriteAllText((Join-Path $out "$Run-summary.json"), ($summary | ConvertTo-Json -Depth 10), [Text.UTF8Encoding]::new($false))
$ownerRows | Select-Object owner,region_x,region_z,overlaps_target_interval,duration_s,tail_after_last_candidate_s | Format-Table | Out-Host
foreach ($owner in $ownerRows | Where-Object overlaps_target_interval) {
    "owner=$($owner.owner) region=$($owner.region_x),$($owner.region_z)" | Out-Host
    $owner.stages | Format-Table -AutoSize | Out-Host
}
