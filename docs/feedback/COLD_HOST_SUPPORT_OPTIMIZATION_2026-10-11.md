# Cold host support pruning - 2026-10-11

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## Decision

Conservative jitter-envelope pruning is **default ON**. Four same-JAR OFF/ON/ON/OFF controls show lower complete target latency; a fifth final-default product trial confirms the no-override route and unchanged target content. This is a bounded implementation optimization, not a scientific-model correction or player flight acceptance.

`NaturalTerrainField` preserves C2 weights, original contributing-site accumulation order, all control components, height/residual/gradient formulas and fingerprints. Before site-cache access it trims only leading/trailing offsets whose entire seed-jitter envelope is outside radial support. Bounds use the same rounded monotone operations as site construction. Original +/-3 support remains where possibly contributing: offset +3 can contribute near a cell's upper edge, so fixed 5x5 reduction is invalid. Actual-site axis/radial guards remain. The same pruning applies to common controls, scalar/gradient and residual sampling.

24 MiB/scope and 96 MiB/global memo limits, site-cache capacity, worker/heap sizing, complete source/receiver/water/receipt checks, approval, cancellation and the eight-domain publication barrier are unchanged. Diagnostic OFF remains available through `geolab.hostSupportPruning=false`; no JVM argument is needed for the default optimization.

## Same-JAR controls

MC26.2 / NeoForge26.2.0.76 / Java25 / Xmx6G / seed73, 128 fresh targets at chunk (56,24). Native/world-native/dedicated/remediation/integer/trace/evidence ON; exposure/river/numeric-runoff OFF. Sequential independent servers; no competing throughput or JFR analysis. All four control products:

`f66520905d8ebeda0c2d47af12716eba613e3c369ba029e59d38cde32788bb13`

| Trial | Target elapsed s | Send-ready/s | Tick P95 ms | Summed overlapping-owner host CPU s | Catchment CPU s |
|---|---:|---:|---:|---:|---:|
| OFF A | 25.0628366 | 5.1071633 | 1.5163 | 16.984375 | 22.750000 |
| ON A | 22.8115803 | 5.6111851 | 1.6865 | 16.734375 | 19.437500 |
| ON B | 21.4617697 | 5.9640934 | 11.6754 | 16.703125 | 19.562500 |
| OFF B | 25.6596052 | 4.9883854 | 1.9509 | 18.187500 | 23.421875 |

OFF mean 25.3612209 s, pooled 5.0470756 targets/s. ON mean 22.1366750 s, pooled 5.7822595 targets/s: **12.7145% complete-wait reduction / 1.1457x pooled throughput** in this small nonrandomized sample. Do not generalize a confidence interval or all-seed player result from two trials per group. ON B tick P95 is higher, so these controls cannot certify absence of stutter.

Overlapping-owner host CPU mean 17.5859375 -> 16.7187500 s; catchment CPU mean 23.0859375 -> 19.5000000 s. These sums are not critical-path target wait. Planning still accounts for approximately 90%-92% of target-window JFR execution samples (OFF A 6311/6871, ON A 5679/6238, ON B 5388/5992, OFF B 6440/7023). Execution sampling excludes waiting. The entire-region closure remains unresolved.

Focused warmed benchmark, seven alternating rounds / 65,536 positions: current OFF 665.1 ns/call vs ON 433.2 ns/call, 1.535x; both 320 bytes/call. Historical original 11873.4 vs optimized 676.3 ns/call includes previous changes and is not this pruning's incremental gain. Microbenchmark ratio is not completed-chunk throughput.

## Final default product

Changed only the production support-pruning default to ON after controls, then rebuilt and ran `perf-support-default-20261011-a` without any support-pruning override:

`e11488370aae8deb11dd9aa1e4b9818468258e2d61f8ba2cfd63f1c7923b7313`

Default selected=true; target elapsed 21.8116228 s / 5.8684308 targets/s; tick P95 2.2507 ms; failure=null; 128 fresh/128 send-ready; saved MCA target payload verified. This final-SHA validation is not pooled into the same-JAR causal comparison above. Artifact `build/libs/geolab-0.3.8-playtest.9.jar` is built but not deployed.

All five runs have symmetric target keys, semantic/canonical block states and four heightmaps differences=0, sampled-light differences=0 against `perf-cold-20261011-b`. Canonical snapshots precede stop; saved payload checks follow stop. No whole restart/reopen, first-world client elapsed time or sustained 32-view flight is measured. Servers exited and saved normally.

## Regression and reproducibility

Final-default natural-field equivalence: 602,070 raw-bit checks against the preserved independent evaluator, both explicit ON/OFF, legacy/regional/remediation fields, positive/negative cell and jitter edges, nextUp/nextDown, large coordinates near 2^53/2^63, cache collisions and concurrent access. Planning cancellation and actual default-source regional preparation cancellation passed. Seasonal test 55 checks includes the separately documented known cold-season forcing contradiction; natural extension 136 assertions passed. These latter tests do not imply a scientific defect was repaired by pruning.

Separate independent hydraulic oracles plus existing fluvial regression: 5,833 assertions passed. First new fixture run failed due to a reused 2,673-column material witness on a 425-column patch; corrected the oracle witness and reran successfully. No production source or product SHA changed for this fixture repair. Final `git diff --check` passed.

Commands: `verifyNaturalTerrainFieldEquivalence -PhostSupportBenchmark=true`; final `verifyNaturalTerrainFieldEquivalence verifyPlanningCancellation verifyRegionalPreparationCancellation verifySeasonalSurfaceCover verifyNaturalExtensionContract jar`, with `--no-daemon --no-configuration-cache`. Throughput overrides use `-PthroughputHostSupportPruning=false/true`; final route omits it. Retained complete logs/results, stage summaries and target-window JFR under [HOST-SUPPORT-20261011](evidence/HOST-SUPPORT-20261011/); `tools/summarize-host-support.ps1 -AnalyzeJfr` verifies the four controls' same SHA, switches, saved payload and content identity. Actual JFR tables include `stacks.tsv`, `categories.tsv`, `allocation_sample_weights.tsv`; an initial attempted read of nonexistent `execution_stacks.tsv` failed and supplies no evidence.

## Remaining high-ROI work

Planning remains the bottleneck. Exact chunk-demand closure must account for source stock, ordered lake settlement, parent river transfers/receivers, halos, conflicts, final composed geometry/material/water and approval before narrowing publication. Returning the first ready domain or dropping a join would invalidate that proof. First preserve existing stage/settlement order in an adapter, then expose immutable dependency facts and prove a narrower demand closure against complete-region output. This potentially reduces unrelated front work and zero-output windows; its speed benefit is not measured yet.

Earlier integer/parent/value-only improvements had a separate same-JAR 48.43% full-wait reduction. Do not add percentages or claim a controlled cumulative gain across different experiment SHAs. Current final default latency is 21.8116 s vs old 51.2138 s (about 57.41% lower as a historical comparison, not an isolated cumulative causal estimate). Numeric-runoff, exposure and river memo remain default OFF after negative/unstable full-wait controls. 200-250 fully visible new chunks/s is not achieved; no claim that all large improvements have been exhausted.
