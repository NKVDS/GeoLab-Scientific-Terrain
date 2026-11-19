# Lake topology prefilter: final controlled checkpoint

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Recorded: 2026-10-11 16:27 +08:00. Production default remains OFF. Installed playtest.10 and its immutable distribution were not changed by these experiments.

## Controls and result

Same JAR SHA256 `8cb9c55b0df82b9b788b2650fc85e9caa301d1165a84f8b9cc1f9a304457e540`, sequential OFF/ON/ON/OFF, independent fresh worlds, seed73, origin(56,24), 128 target chunks plus native engine dependencies. Native fill, dedicated rocks, remediation, integer memo and host-support pruning ON; exposure/river/permeability memo, numeric runoff, parallel rivers, geological numeric controls and material binding OFF. Pool4/queue32 and memo24MiB/scope96MiB/global unchanged.

| Run | Prefilter | Complete target wait (s) | Ready targets/s | Tick P95/max (ms) |
| --- | --- | --- | --- | --- |
| perf-topology10-off-20261011-a | OFF | 21.2144830 | 6.0336 | 1.5669 / 83.7573 |
| perf-topology10-on-20261011-a | ON | 17.7618820 | 7.2064 | 3.1824 / 134.9311 |
| perf-topology10-on-20261011-b | ON | 19.0105576 | 6.7331 | 2.3420 / 177.6550 |
| perf-topology10-off-20261011-b | OFF | 19.5617252 | 6.5434 | 2.1938 / 99.9974 |

OFF mean20.3881041s -> ON18.3862198s, point estimate9.818884% less complete waiting, pooled6.27817 ->6.96174 targets/s (1.10888x). Pair A reduction16.2747%; pair B2.8176%. Only two repeats per condition, fixed order, one seed/profile/origin; no randomized statistical or sustained-client evidence. Both ON tick maxima exceed OFF maxima. Do not infer client frame improvement or OOM recovery from server ticks. Preserve candidate OFF pending broader evidence and player's regression retest.

All four: 128 fresh/ready, failure=null, stopped saved-region payload verification PASS. Symmetric target keys and all block/four-heightmap hashes, canonical block-height snapshots, sampled-light hashes/counts, saved-world identity/lifecycle and oriented-rock verification agree. Product hashes agree with installed .10. Scope retained peaks19,111,808 bytes, shared peaks71,194,112/71,391,104 bytes; no memo cap fallbacks. `tools/summarize-lake-topology.ps1` enforces these gates and writes `evidence/LAKE-TOPOLOGY-20261011/summary.json` plus copied result receipts.

## Exact regional scientific publication parity

New QA-only `LakeTopologyPublicationParityTest` compares fresh OFF/ON preparations for all five observed owner regions: (0,0),(-1,0),(1,0),(0,1),(1,1), current remediation profile `ab96beb385a92a2baebfe49fee2eb793c8bff45e21af4d63bb8622caaa0aef03`. A sixth non-remediation materials pair enables ANCIENT_ICE/DEBRIS/LAKES/FLUVIAL and exercises six positive source-funded lake closures; empty-lake cases alone are insufficient.

Structural equality includes eight candidate bounds/dry witnesses/material and lineage fingerprints/water witnesses, full selection contract/result, world/common identity, frozen parents/plan IDs, approved fingerprint, selected event history, scientific audits/composition/withheld reasons, lake-closure receipt fingerprints, resolved recipe/work counts/gate trace. Planning memo global reservations and active scopes return to zero after each preparation. Planning reports contain no timing values. No terrain-array graphs are kept in comparison snapshots.

PASS: 63 checks/6 pairs/6 positive closures; selector84; regional geological coupling48 checks/8 plans/23 deposits/6 lakes; actual default-source cancellation/retry and planning cancellation. `publication-parity-gradle.log`: BUILD SUCCESSFUL. QA test and Gradle task do not enter the production JAR; final SHA remains unchanged. These are sampled deterministic receipts, not a universal proof across all seeds, or proof that the underlying geological model is complete.

## Stage mechanism

Each trial observed five owners; three overlap the target interval. Whole-owner exclusive CPU subtracts direct same-thread child spans; durations are not clipped to the target interval. Cross-thread overlap is accounted as summed CPU, never added to complete wait. Existing `summarize-regional-stages.ps1` validated owner/span completeness and emitted per-run stage JSON/CSV.

For target-overlapping owners, catchment surveys34 in all conditions; forcing/sort34 OFF ->18 ON. Summed climate/material-grid CPU: OFF18.28125/17.625s, ON9.90625/10.484375s; ON additional final-bed-grid CPU0.21875/0.171875s. Sort CPU OFF0.953125/0.921875s ->ON0.46875/0.546875s. This supports the intended necessary-geometry early return and reduced expensive forcing work; it does not remove regional approval barriers. Total overlapping-owner exclusive CPU OFF66.625/62.609375s, ON55.578125/58.96875s. Host patches and parent-river compilation remain major work. Raw JFR retained; no additional JFR execution/allocation summary generated this round.

## Decision and resume boundary

No thresholds, stock accounting, source/receiver obligations, final domain approval, geological model, wire/save format or budgets changed. Installed .10 remains the OOM regression-repair checkpoint. Experiments finished; honor the user's earlier pause request after this task. Before further optimization, ingest .10 live flight/frame/heap/save-exit evidence. If resuming performance work, prioritize proof of dependency-closed demand/publication work reduction; never publish first-ready domains or drop ordered lake settlement/receiver/rebudget obligations. Sustained200-250 fully visible fresh chunks/s remains unachieved and unproven.
