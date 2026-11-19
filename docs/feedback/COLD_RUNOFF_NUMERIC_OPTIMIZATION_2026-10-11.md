# Cold runoff numerical projection - 2026-10-11

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## Decision

Implemented an exact conductivity-only projection for immutable geological catchment queries. **Default OFF:** four same-JAR controls reduce catchment owner CPU but do not establish an end-to-end latency gain. Keep the diagnostic override; do not describe allocation or CPU reductions as completed-chunk throughput improvement.

`SurfaceWeathering.conductivityMPerS` shares the original effective-weather gate/K expression. `GeologicalField.weatheringAt` retains actual geological history/material sampling and weathering receipt arithmetic. The numeric projection avoids constructing final weathered material identity strings where runoff consumes only K. `MetreRegionalEnvironment.permeabilityAtHeight` admits only final immutable `GeologicalEnvironment`; foreign/grid sources retain full-query fallback. Support, cancellation, half-coordinate positioning, floor(y), final/mineral height selection, normalization and runoff operation order are preserved. Approval/rendering continue through authoritative complete material/evidence paths.

No science fixes, reduced checks, worker/heap enlargement or publication-barrier changes. Existing memo limits remain 24 MiB/scope and 96 MiB/global.

## Same-JAR controls

MC26.2 / NeoForge26.2.0.76 / Java25 / Xmx6G / seed73, 128 fresh targets at chunk (56,24). Native/world-native/dedicated/remediation/integer/trace/evidence ON; exposure/river OFF. Sequential OFF A / ON A / ON B / OFF B, independent servers, no concurrent throughput or JFR analysis. SHA256 for all four controls and final undeployed JAR:

`eac237b68d710644661d183a3c53d5a2bf7929c2fd8088b261619566bb803f3f`

| Trial | Target elapsed s | Send-ready/s | Tick P95 ms | Summed overlapping-owner catchment CPU s |
|---|---:|---:|---:|---:|
| OFF A | 29.1651714 | 4.3887964 | 1.2574 | 27.593750 |
| ON A | 27.8661365 | 4.5933888 | 1.5669 | 21.937500 |
| ON B | 28.9656567 | 4.4190263 | 1.5098 | 22.640625 |
| OFF B | 26.8657337 | 4.7644334 | 1.8103 | 24.953125 |

OFF mean 28.01545255 s / pooled 4.5689071 targets/s; ON mean 28.41589660 s / pooled 4.5045209 targets/s. ON full wait is 1.429% higher in this small nonrandomized sample; this is not a general regression estimate. Catchment owner CPU mean 26.2734375 -> 22.2890625 s (-15.17%). Overlapping owner CPU sums are not player wait. The entire eight-domain dependency/publication closure still blocks first output.

## Allocation and CPU evidence

Target-window JFR execution samples in planning: OFF A 8150/8739, ON A 7579/8210, ON B 7682/8323, OFF B 7548/8111. Last-domain-to-publication owner tails remain approximately 4.64-7.19 s. No conclusion of stable full-wait improvement follows from these conditional shares.

The actual JFR table is `allocation_sample_weights.tsv`, not `allocations.tsv`. Statistical allocation weights (bytes represented by samples):

| Trial | All sampled allocation weights | Stacks containing SurfaceWeathering.apply | Stacks containing Receipt.toString |
|---|---:|---:|---:|
| OFF A | 96,746,677,904 | 9,961,063,832 | 5,318,674,024 |
| ON A | 86,135,602,040 | 5,957,668,552 | 3,190,954,768 |
| ON B | 86,430,921,592 | 5,288,668,856 | 2,153,143,848 |
| OFF B | 97,332,037,248 | 10,404,603,824 | 4,653,310,808 |

Categories overlap; do not add them. These are sampled allocation weights, neither exact byte counts nor retained heap/live-set sizes. They support reduced construction pressure while the controlled end-to-end result remains negative. A follow-up import initially referenced a nonexistent filename; the table above comes from successful re-import of the actual files, not null totals from that failed command.

## Correctness and limits

5,636 new comparisons/guards including 240 effective-weather fixtures passed: geological modes, province boundaries, seasonal band, cut/final datum, immutable-source eligibility, fallback, cancellation and runoff formula. Geology 4,332, surface physics 33, material coupling 7 and planning/default-source cancellation regressions passed; JAR build passed. The initial cancellation fixture incorrectly cancelled before entering its scope; corrected to cancel inside, then complete invocation passed. The focused helper is tested directly; actual numeric-ON routing is exercised by the real-MC controls.

All trials: failure=null, 128 fresh/128 send-ready, acceptance=false. Against `perf-cold-20261011-b`, symmetric 128 target keys; semantic/canonical block states and four heightmaps differences=0; sampled-light differences=0; saved MCA target payload verification passed after stop. Canonical snapshots precede stop. No full restart/reopen, first-world client latency or sustained 32-view flight was tested.

Evidence and reproduction: `tools/summarize-runoff-numeric.ps1 -AnalyzeJfr`; retained logs, summary JSON, stages and JFR tables under [RUNOFF-NUMERIC-20261011](evidence/RUNOFF-NUMERIC-20261011/). All servers and analysis commands completed. Final artifact is `build/libs/geolab-0.3.8-playtest.9.jar`, built but not deployed. Integer memo remains ON; exposure, river and numeric-runoff remain OFF. 200-250 fully visible new chunks/s remains unachieved.

## Next candidate

Test conservative jitter-envelope pruning before immutable site-cache lookup, retaining the original contributing-site accumulation order and all raw bits. Offset +3 sites can contribute near a cell's upper edge; a fixed 5x5 reduction is unsafe. Bound floating-point envelopes outward and compare against the preserved original evaluator at support/cell edges, extreme coordinates, cache collisions and concurrent access. Only a controlled full-batch result justifies default adoption.

The structural follow-up remains exact demand/publication closure: source stock, ordered lake settlement, water transfers/receivers, halo, conflicts and final approval. Deleting a join or returning the first completed domain is not a valid optimization.
