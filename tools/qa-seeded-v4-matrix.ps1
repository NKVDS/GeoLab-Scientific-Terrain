param(
    [long[]]$Seeds = @([long]440088799599254137, [long]41, [long]42),
    [switch]$IncludePackagedRuntime,
    [switch]$CaptureJfr,
    [switch]$SkipTests,
    [switch]$SkipSyntheticBenchmark
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$gradle = Join-Path $root 'gradlew.bat'
$runId = 'matrix-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$evidence = Join-Path $root (Join-Path 'build/qa-evidence/seeded-v4' $runId)
New-Item -ItemType Directory -Path $evidence -Force | Out-Null
$summary = [System.Collections.Generic.List[object]]::new()

function Invoke-GradleEvidence([string]$Name, [string[]]$Arguments) {
    $log = Join-Path $evidence ($Name + '.log')
    Push-Location $root
    try {
        & $gradle @Arguments *> $log
        $exitCode = $LASTEXITCODE
    } finally { Pop-Location }
    if ($exitCode -ne 0) { throw "Gradle failed ($exitCode): $Name; see $log" }
    [pscustomobject]@{ name = $Name; exitCode = $exitCode; log = [IO.Path]::GetRelativePath($root, $log) }
}

try {
    if (-not $SkipTests) {
        $summary.Add((Invoke-GradleEvidence 'contract-and-regression-tests' @('test', 'verifySeededV4')))
    }
    if (-not $SkipSyntheticBenchmark) {
        $summary.Add((Invoke-GradleEvidence 'synthetic-snapshot-benchmark' @('benchmarkChunkSnapshotSynthetic')))
    }

    if ($IncludePackagedRuntime) {
        foreach ($seed in $Seeds) {
            $safeSeed = $seed.ToString([Globalization.CultureInfo]::InvariantCulture)
            $trial = 's' + ([Math]::Abs($seed)).ToString() + '-' + [guid]::NewGuid().ToString('N').Substring(0, 6)
            foreach ($phase in @('fresh', 'reopen')) {
                $args = @(
                    '-I', 'tools/seeded-v4-runtime.init.gradle',
                    "-PseededV4RunId=$trial",
                    "-PseededV4Seed=$safeSeed",
                    "-PseededV4Phase=$phase",
                    '-PseededV4InlineSettings=false',
                    '-PseededV4NativeFill=false',
                    '-PseededV4Jfr=' + ([bool]$CaptureJfr).ToString().ToLowerInvariant(),
                    'runSeededV4Runtime'
                )
                $result = Invoke-GradleEvidence ("runtime-$safeSeed-$phase") $args
                $summary.Add($result)
                $trialPath = Join-Path $root "build/seeded-v4-runtime/$trial"
                $verifiedLog = Join-Path $trialPath "verified-$phase.log"
                if (-not (Test-Path -LiteralPath $verifiedLog)) { throw "Missing verified runtime log: $verifiedLog" }
                $runtimeText = Get-Content -LiteralPath $verifiedLog -Raw
                $samples = [regex]::Matches($runtimeText, 'SEEDED_V4_SAMPLE_OK[^\r\n]*elapsed_ms=(\d+)') |
                    ForEach-Object { [long]$_.Groups[1].Value }
                $summary.Add([pscustomobject]@{
                    name = "runtime-samples-$safeSeed-$phase"
                    seed = $safeSeed
                    phase = $phase
                    sampleCount = @($samples).Count
                    sampleElapsedMs = @($samples)
                    candidateMarker = [regex]::Match($runtimeText, 'SEEDED_V4_RUNTIME_OK[^\r\n]*').Value
                    log = [IO.Path]::GetRelativePath($root, $verifiedLog)
                })
            }
        }
    }

    $summaryPath = Join-Path $evidence 'summary.json'
    $summary | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $summaryPath -Encoding utf8
    Write-Output "QA_EVIDENCE=$evidence"
    Write-Output "QA_SUMMARY=$summaryPath"
    if (-not $IncludePackagedRuntime) {
        Write-Output 'RUNTIME_NOT_RUN=true (pass -IncludePackagedRuntime for fresh/reopen server evidence)'
    }
    if (-not $CaptureJfr) {
        Write-Output 'JFR_NOT_REQUESTED=true (pass -CaptureJfr with -IncludePackagedRuntime to record process-wide JFR)'
    }
} catch {
    $_ | Out-String | Set-Content -LiteralPath (Join-Path $evidence 'FAILED.txt') -Encoding utf8
    throw
}
