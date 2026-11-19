# Cold geological numeric controls: exact projection, no default adoption

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Recorded: 2026-10-11 13:17:55 +08:00. Development tree `build/v4-fixes`, `0.3.8-playtest.9`; built, not deployed. This is execution evidence, not new user playtest feedback.

## Candidate and invariants

`SurfaceWeathering.properties` factors the existing numeric transforms without changing their evaluation order. `GeologicalField.exposedProperties` still executes history, the exposure-envelope guard, `h.sample`, the weather receipt and property validation. `GeologicalEnvironment.at` can use this projection instead of constructing an unused weathered material unit/alteration identity. Full exposed samples, geological fingerprints and material identity remain unchanged.

Diagnostic selection: `geolab.planningGeologicalNumericControls`, Gradle `-PthroughputGeologicalControls`. Production default remains **false**. No science threshold, source history, cancellation, pool size, queue size or heap increase; memo remains 24 MiB/scope and 96 MiB/global.

## Controlled Minecraft results

Sequential fresh servers, same JAR SHA256 `d7e7d512b511922bd332bb4d627d4fd937037cc5caa8e000f23fcf4a5f1b7dcb`, seed 73, 128 fresh targets, chunk origin (56,24), OFF/ON/ON/OFF. Integer memo and host-support pruning ON; exposure memo, river memo, numeric runoff and parallel rivers OFF. Native/world-native/dedicated/remediation, evidence and planning trace ON. No competing heavy test or JFR analysis during trials.

| Trial | Projection | Complete target wait (s) | Target send-ready/s | Server tick P95 (ms) |
|---|---|---:|---:|---:|
| off-a | OFF | 18.3616517 | 6.9710504 | 2.2018 |
| on-a | ON | 19.6633447 | 6.5095741 | 1.1929 |
| on-b | ON | 17.7652869 | 7.2050624 | 1.8052 |
| off-b | OFF | 19.5089817 | 6.5610805 | 1.2100 |

OFF mean 18.9353167 s / pooled 6.7598552 targets/s; ON mean 18.7143158 s / pooled 6.8396837 targets/s. Point estimate: 1.167136% lower wait, 1.011809x throughput. ON's two results differ by 1.8980578 s, much larger than the 0.2210009 s mean difference. Two trials/group, fixed order, no statistical stability claim. **Insufficient evidence of substantial ROI; do not enable by default.**

The overlapping target-region host-patch exclusive CPU sum averaged 12.4140625 s OFF versus 10.8671875 s ON; material/climate-grid averaged 15.515625 s OFF versus 15.2734375 s ON. These owner sums overlap and are not the target critical path. Reduced local host cost did not establish a useful end-to-end improvement.

## Correctness and evidence scope

- Projection: 15,251 assertions, including independent pre-refactor weather formulas/material identity, five geological modes, invalid/boundary cases, negative zero, memo interactions and cancellation.
- Existing geology equivalence 4,332; integer memo 596,604; compact memo 144,790; native fluvial 5,833 assertions passed. JAR build passed.
- All four trials: 128 fresh / 128 ready, failure=null; symmetric target keys, semantic and canonical blocks/four heightmaps and sampled-light hashes have zero differences relative to `perf-support-default-20261011-a`.
- Saved world and planning identities unchanged; post-stop MCA payload verification passed. No complete restart/reopen proof, client frame-time proof, world-creation UI timing or sustained 32-view elytra acceptance.
- Last trial watchdog warning occurs **after** `TRIAL_FINISHED`, in QA `SavedWorldReopenProof.snapshot`; do not attribute it to production generation or include it in target wait.

Raw logs, per-owner stage summaries and `summary.json`: `docs/feedback/evidence/GEOLOGICAL-CONTROLS-20261011`. Reproduce aggregation with `tools/summarize-geological-controls.ps1 -AnalyzeStages`.

## Next direction

Micro-projection is not the decisive blocker. Preserve this exact, default-OFF diagnostic candidate; prioritize explicit regional stage dependencies and demand closure: ordered lake credit conflicts, global receipt identity, final rebudget, positive river transfers and receivers, full physical support/halos, final composed geometry and approval. Publishing a domain before these obligations close would change the scientific contract. Do not remove the regional join on an unproved locality assumption. The 200-250 fully visible chunks/s target remains unmet.
