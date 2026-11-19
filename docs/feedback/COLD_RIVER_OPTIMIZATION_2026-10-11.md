# Cold river optimization - 2026-10-11

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## Decision and boundary

Implemented exact immutable alpine host reuse inside each parent transfer solve. `adopt(checkHost=true)` still compares every column; neither acceptance predicates nor candidate order, liquid phase, routed supply, water/material conservation, approval, cancellation or ownership changed. The second height evaluation becomes an exact memo read when admitted. The cache obeys the existing 24 MiB/scope and 96 MiB/global limits, restores nested scopes and releases on failure.

**Default OFF after four controls:** the revalidation hotspot is substantially reduced, but the full cold batch did not demonstrate a stable latency improvement. Retain the explicit `geolab.planningRiverMemo` diagnostic override for further controlled investigation. Do not report the first ON run alone as an end-to-end gain.

## Same-JAR controls

MC26.2 / NeoForge26.2.0.76 / Java25 / Xmx6G / seed73, fixed 128 fresh targets at (56,24); native, world-native, dedicated rocks, remediation, integer memo and planning trace ON; exposure memo OFF. Independent servers, OFF/ON/ON/OFF order; no concurrent throughput/JFR analysis. Four runs used product SHA256 `c337eb80eb580c097fed225cc22fc4c0ab31cf922cc5b39210bf7cef9be7e868`. The later default-only edit is not part of this tested JAR.

| Trial | Target elapsed s | Send-ready/s | Summed overlapping-owner river CPU s | Summed owner publication tail s |
|---|---:|---:|---:|---:|
| OFF A | 43.4762806 | 2.9441341 | 27.375000 | 29.2473754 |
| ON A | 28.1156679 | 4.5526217 | 11.718750 | 12.2247099 |
| ON B | 47.1656302 | 2.7138406 | 16.125000 | 17.1458020 |
| OFF B | 29.5124780 | 4.3371485 | 16.609375 | 17.9412850 |

OFF mean elapsed 36.4943793 s, pooled 3.5073894/s; ON mean 37.6406491 s, pooled 3.4005790/s. ON elapsed is 3.141% higher in these two samples/group; large within-group variation and non-randomized order preclude claiming a general regression of that size. Summed owner tail averages 23.5943302 -> 14.6852560 s; river exclusive CPU averages 21.9921875 -> 13.921875 s. Owner sums overlap and are not player wait. Other stages varied substantially: catchment CPU OFF A/B 41.578125/25.468750 s, ON A/B 26.156250/57.218750 s. No controlled causal explanation of this variance is established.

Target-window JFR: revalidation/all-river samples OFF A 1009/2168, OFF B 632/1351; ON A 37/785, ON B 43/1147. This corroborates elimination of redundant field computation, not end-to-end throughput acceptance. Planning remains the dominant active CPU workload. Statistical allocation weights identify runoff's full weathered material/string construction as a next candidate; weights are not retained heap.

## Correctness evidence

All four trials: 128 fresh / 128 ready, failure=null, acceptance=false; symmetric target keys against `perf-cold-20261011-b`, semantic/canonical block states and four heightmaps differences=0, sampled light differences=0. Saved MCA target payload validation passed after stop. Canonical snapshots precede stop; no claim of full save-reopen or all-world/all-seed equivalence.

`verifyTerrainRemediation`: `RIVER_MEMO_EQUIVALENCE solved=1 withheld=13`, `TERRAIN_REMEDIATION_OK checks=82787`. Positive-discharge transfers use legacy and remediation layouts; OFF/ON full result fingerprints, witnesses, materials, reaches, support, raw-bit heads/energy, visible water, verifier results and rejected exception class/message matched; at least one successful solve is mandatory. This selected transfer sample is **not** a representative rejection-rate estimate. Memo algebra, budget, scope cleanup, source isolation and cancellation regressions also passed before controls. See prior stage report for baseline attribution.

## Reproduction and next step

Run `tools/summarize-river-optimization.ps1 -AnalyzeJfr`; four retained logs and per-run CSV/JSON plus target-window JFR tables are under `docs/feedback/evidence/RIVER-OPT-20261011/`. All Gradle servers completed successfully; JFR analysis ran afterward. Default OFF is a later edit and needs the subsequent build/regression verification.

Next: exact numerical material queries for catchment runoff, avoiding metadata/receipt string construction where only conductivity is consumed. Full geological sample/receipt paths remain authoritative for rendering and scientific approval. Prioritize measured full-batch benefit, unchanged outputs, fail-closed behavior and allocation pressure; do not introduce approximation or increase workers/heap.

No deployment, client flight or 32-view acceptance this round. 200-250 fully visible new chunks/s remains unachieved; historical warm/cold measurements and different SHA results must not be pooled into a causal gain.
