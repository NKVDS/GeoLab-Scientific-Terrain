# Uncached height projection: controlled experiment

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## Delivery boundary

Installed regression repair remains `0.3.8-playtest.10`, SHA256 `8cb9c55b0df82b9b788b2650fc85e9caa301d1165a84f8b9cc1f9a304457e540`. User explicitly reports that .10 has not been tested. No live-client OOM/stutter acceptance exists. Original .9 incident remains the latest player log (2026-10-11 14:48:56).

Local `build/libs/geolab-0.3.8-playtest.10.jar` now contains experimental code and has SHA256 `40d0bc52e6ec666e4267bd2c1fc2e568be7e12e7df9f2afe9291b81e5dbcf916`. It is NOT the frozen installed package. Do not deploy it under the existing version or overwrite the immutable distribution. Candidate defaults OFF; installed package and frozen ZIP have not been changed.

## Mechanism and invariants

Diagnostic `geolab.uncachedHeightProjection` / Gradle `-PthroughputUncachedHeightProjection` selects a scalar height path only outside `PlanningIntegerFieldMemo` scopes, and only for known immutable alpine/geological environments. Generic continuous fields and grid controls retain full sample fallback. Scope-local full sample prewarming, admission, cancellation, coordinate/support checks, natural envelope checks, and datum arithmetic remain intact.

`NaturalTerrainField` retains original ordered macro/residual value arithmetic while skipping unused gradient accumulators. `RegionalAlpineEnvironment` applies original parent-drainage conversion; `GeologicalEnvironment` delegates the inherited height. No new memo/cache/retention owner, approximation, terrain fingerprint, approval bypass, stock/receiver omission, or budget increase is introduced. Full regional preparation and ordered publication barriers remain.

JFR motivation: prior host-support ON-A captured river host/revalidation 996/6238 execution samples, roughly 16%; this is sampled CPU activity, not predicted end-to-end savings. Projection may lose useful small parent/control-cache warming, so source-level work removal alone does not establish benefit.

## Equivalence verification

Completed sequential command:

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyUncachedHeightProjection verifyNaturalTerrainFieldEquivalence verifyPlanningIntegerFieldMemoCompact verifyPlanningCancellation verifyRegionalPreparationCancellation jar
```

BUILD SUCCESSFUL in 1m34s (session 68076; markers observed, full transcript not archived).

- `UNCACHED_HEIGHT_PROJECTION_OK checks=112608 actual_game=false`: seeds72-75, legacy/remediation, positive/negative boundaries, fractional/signed-zero/large coordinates, independent full-control raw-bit oracle, alpine/geology/parent drainage, host witnesses/every column, lineage fingerprint AND nodes, memo warming, generic/grid fallback, rejection/cancellation/cleanup.
- `UNCACHED_HEIGHT_PUBLICATION_PARITY_OK checks=63 pairs=6 positive_closures=6 actual_game=false`: complete candidate/contract/material/lineage/audit/recipe/approval receipts across five remediation owners and positive non-remediation lakes. Initial fixture incorrectly used identity equality for Lineage; replaced with fingerprint and node content equality without changing production code.
- `NATURAL_TERRAIN_FIELD_EQUIVALENCE_TEST_OK checks=602070`.
- `PLANNING_INTEGER_FIELD_MEMO_COMPACT_OK checks=144790`; both planning/default-source cancellation gates PASS.

These are sampled deterministic equivalence checks, not universal scientific completeness or client performance evidence.

## Performance controls

Four same-JAR sequential OFF/ON/ON/OFF fresh-process controls, seed73, origin(56,24), 128 targets plus engine dependencies. Native/world-native, dedicated rocks, remediation, integer memo and host-support pruning ON; other candidates OFF. Physical pool4/queue32 and memo24MiB/scope96MiB/global unchanged. JFR/planning trace enabled. Evidence directory `evidence/UNCACHED-HEIGHT-20261011`; summary script `tools/summarize-lake-topology.ps1 -Candidate uncached-height`.

All four BUILD SUCCESSFUL; 128 fresh/send-ready, failure=null, stopped saved-payload verification PASS in each. Enforced same staged SHA, selector and invariant defaults, symmetric target keys, all block/four-heightmap/canonical snapshots and sampled-light hashes/counts, world/planning identity, oriented-rock gate and bounded memo. No differences vs OFF baseline. Separate stage summarizer also checked historical cold baseline: zero semantic/canonical/light differences in all four.

| Trial | Wait seconds | Targets/s | Tick P95 ms | Tick max ms |
| --- | ---: | ---: | ---: | ---: |
| OFF A | 20.4639866 | 6.25489 | 1.9408 | 168.3787 |
| ON A | 21.6606617 | 5.90933 | 1.7227 | 255.1867 |
| ON B | 21.6132763 | 5.92229 | 2.0205 | 88.7675 |
| OFF B | 21.3616234 | 5.99205 | 2.0291 | 144.0342 |

OFF mean20.912805s / pooled6.12065 targets/s; ON mean21.636969s / pooled5.91580 targets/s. Observed wait INCREASE3.46278%, throughput multiplier0.966531. Two repeats per condition, fixed order, one seed/profile/origin; no significance claim. This is sufficient to reject default promotion, not prove a universal slowdown. No frame/OOM conclusions from dedicated-server tick counters.

40 memo domains per trial, scope peak19,111,808 bytes and shared peak71,194,112 bytes, no cap fallbacks. Raw logs/JFR/results and compact JSON/CSV stage receipts preserved. No JFR allocation/heap attribution added this round.

## Stage evidence and decision

Five regional owners per trial; three overlap the target interval. Summed exclusive CPU for those whole owners (not clipped to target window): OFF66.59375/66.15625s, ON67.90625/67.5625s. Parent-river compile CPU improves OFF9.09375/9.359375s -> ON8.15625/7.71875s, but host-patch CPU rises OFF15.359375/14.78125s -> ON16.15625/16.09375s. Catchment material/climate CPU OFF18.109375/18.75s -> ON18.734375/19.40625s. Counts identical:34 forcing surveys,24 host patches,3 parent rivers,87 scientific checks. Concurrent summed CPU cannot be added to elapsed wait. Reduced parent/control-cache warming is a plausible mechanism, not an isolated measured cause.

Candidate remains OFF; do not spend further work on default promotion without a substantially different mechanism. Region approval/dependency work reduction remains a higher-potential direction, subject to exact source/receiver/halo/conflict/ordered lake settlement/rebudget/final admission closure. No such new implementation is included here.

No player save, launcher parameter, view distance, or installed mod changed. Installed JAR/frozen ZIP hashes re-read unchanged after all controls. User-requested stop applies after this task: all test processes completed, preserve experimental source/evidence, pause optimization and ingest .10 live flight/frame/heap/save-exit feedback before resuming. Target200-250 fully visible fresh chunks/s remains unachieved.
