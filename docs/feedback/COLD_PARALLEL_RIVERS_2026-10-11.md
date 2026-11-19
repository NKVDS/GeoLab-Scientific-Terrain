# Bounded parallel parent rivers - 2026-10-11

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## Disposition

`geolab.parallelParentRivers` remains **default OFF**. The four same-JAR controls have a positive pooled point estimate, but do not establish a stable complete-wait improvement. Keep this as an isolated diagnostic candidate; do not claim that adding parallelism solves cold-region publication or player stutter.

`RegionalPlanningWork.mapOrdered` admits at most the existing worker count per owner, uses the existing shared four-worker/32-queue pool and collects in original transfer order. A planning worker cannot join its own pool. Cancellation, failure and abandoned-window cleanup are propagated. `RegionalLakePlanSource` compiles each positive final-rebudget transfer through the same helper on both paths; it preserves per-transfer verification and original diagnostic ordering. Domain preparation, ordered lake-prefix conflict settlement, final rebudget, final water projection, final checks and whole-region freeze are unchanged. No worker, heap, memo-budget or scientific-model increase.

## Same-product evidence

MC26.2 / NeoForge26.2.0.76 / Java25 / Xmx6G / seed73 / 128 fresh target chunks at (56,24). Native/world-native/dedicated/remediation/integer memo/host-support pruning/evidence/trace ON; exposure memo/river memo/numeric runoff OFF. Sequential fresh servers; no competing throughput or JFR analysis. Product SHA256 for all four trials:

`451392d4f89bc91987649d55566b7550f4a089c7c4744b2317f8faae2b8b1b31`

| Trial | Parallel rivers | Target wait s | Send-ready/s | Server tick P95 ms |
|---|---|---:|---:|---:|
| OFF A | false | 18.0645417 | 7.0857043 | 1.7866 |
| ON A | true | 17.8614392 | 7.1662758 | 2.0864 |
| ON B | true | 20.1613614 | 6.3487776 | 1.7508 |
| OFF B | false | 23.7609981 | 5.3869791 | 2.4366 |

OFF mean 20.9127699s / pooled 6.1206622 targets/s; ON mean 19.0114003s / pooled 6.7328023 targets/s: point estimate **9.0919% lower complete wait / 1.1000x pooled throughput**. Only two runs per condition, not randomized. OFF B is approximately 31.5% slower than OFF A, while the first adjacent pair improves only approximately 1.1%. This variability exceeds the pooled effect; there is no confidence interval, host-drift attribution or all-seed evidence. Neither assert a stable gain nor conclude a proven regression.

Trace shows the shared-resource tradeoff. OFF A overlapping owners spend roughly 2.57-2.81s after their last domain candidate; ON A two overlapping owners instead spend roughly 5.00-5.31s and another 0.85s. ON B likewise includes 5.29-5.78s tails. The parallel owner waits for its river tasks on the same pool as other owners' domain tasks. This is direct queue/timeline evidence of contention opportunity, not proof of the entire target-time difference. OFF traces place work inside `parent-river-compile`; ON traces place computation on worker `parent-river-transfer` children. Compare the corresponding CPU totals across those locations, not owner-thread CPU alone. Stage sums across owners are not target critical-path elapsed time.

All trials: 128 fresh/128 send-ready; failure=null; saved target MCA payload verification after stop=true. Against the historical final-default host-support run: symmetric target keys; semantic and canonical block/four-heightmap differences=0; sampled-light differences=0; saved world/planning identities unchanged. Canonical snapshots are taken before stop; this is not a complete restart/reopen test. No client rendering/mesh measurement, frame P95, first-world client elapsed time or sustained 32-view flight acceptance. 200-250 fully visible new chunks/s remains unmet.

## Verification and artifact state

`verifyRegionalPlanningWork verifyPlanningCancellation verifyRegionalPreparationCancellation verifyNativeMetreFluvialBatch jar` passed with `--no-daemon --no-configuration-cache`. Fluvial suite: 5,833 assertions, including independent hydraulic controls. Pool tests cover worker/queue bounds, saturation failure, no caller-run fallback, input-order return, cancellation, failure, initial admission window and own-pool join rejection. Actual default-source cancellation/retry exercises early preparation, not specifically cancellation during parallel river compilation. No new science correction is implied by these regressions.

`tools/summarize-parallel-rivers.ps1 -AnalyzeStages` completed, validates same SHA, switches, target content and saved payloads, and writes [summary.json](evidence/PARALLEL-RIVERS-20261011/summary.json). Full logs and owner stage summaries remain in that directory. The first attempt to run OFF B failed on the Gradle user-cache wrapper lock with access denied before launching Minecraft; the approved cache-access retry completed normally. That failed launcher is not a throughput observation.

Current `build/libs/geolab-0.3.8-playtest.9.jar` contains this candidate with default OFF and the SHA above. It supersedes the file at that path with historical host-support default SHA `e11488370aae8deb11dd9aa1e4b9818468258e2d61f8ba2cfd63f1c7923b7313`; the older report describes its historical artifact/run, not the current file. No deployment or client acceptance this round. Installed playtest remains unchanged.

## Next substantial candidate

The complete-region barrier is still intact. Expose typed immutable stages for parent facts, per-domain candidates, ordered prefix settlement, final rebudget, parent flows, final domain composition and approval without changing execution order. Then derive demand closure including source stock, positive transfers, receivers, halos and conflict/rebudget influence. A narrower publication is eligible only after comparing complete-region canonical output and scientific receipts across boundary, conflict and cancellation fixtures. Returning a first ready domain, omitting an unsolved positive transfer or deleting a join is not that proof. Potential benefit is less unrelated front work; no speedup is yet measured.

Scientific follow-up stays separately versioned: scoped REQUIRED/OPTIONAL/DISABLED obligations, cold-season forcing semantics, broader supported hydraulics and independent final morphology evidence. See [parent scientific review](SCIENTIFIC_CHECKER_REVIEW_2026-10-11.md). Exact performance equivalence cannot fix those deficiencies.
