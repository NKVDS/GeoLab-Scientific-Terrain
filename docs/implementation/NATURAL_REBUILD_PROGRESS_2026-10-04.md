# Natural Rebuild Evidence - 2026-10-04

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

> This is the dated 2026-10-04 record. For the frozen 2026-10-05 source
> snapshot, use [current status](CURRENT_STATUS_2026-10-05_ZH.md),
> [open gates](OPEN_GATES_2026-10-05.md), and
> [verification](NATURAL_SNAPSHOT_VERIFICATION_2026-10-05.md).
> Earlier successful runs below do not certify the current source or JAR.

## Evidence status

This report records the completed natural-foundation contract run and the
seeded V4 plan-source regression available on 2026-10-04. It does not declare
the full natural plan, a new natural world, DEM calibration, or gameplay
acceptance complete.

## Current checkpoint - 22:09 regression

The full objective remains active: every enabled family must have an executed
scientific history and final morphology evidence. Normal:special 3:2 is a
soft target over complete approved plans, not an area ratio, hard quota,
striping rule, or permission to invent SPECIAL candidates.

`logs/qa-natural-seeded-regression-20261004-220915.log` records
`compileJava compileTestJava verifyNaturalFoundation verifySeededV4` with
`BUILD SUCCESSFUL in 1m 35s`, exit code 0 and 33 actionable tasks.
Before/after SHA-256 lists cover 131 candidate source/test/build files;
`SparseLandscapeEvolution.java` changed during this run. This is a successful
regression of the compiled classes, not acceptance of a completely frozen
source snapshot. A final source-freeze rerun remains required.

New evidence in that run includes:

- Soft-target selection: 157 assertions; spatial soft-target selection: 46.
- Shared parent: 2,897 checks; shared observations: 86 checks. Production
  exterior history was still UNKNOWN; these successful parents are fixtures.
- Glacier history: 221 assertions, including atomic rejection when incoming
  ice exceeds the solver's shallow-ice support. Production integration and
  scientifically demonstrated horns/aretes remain absent.
- Whole finite-parent native realization: 810 checks. Measured native rock
  stock was 159 cubic metres, deposition bulk 114 cubic metres in the fixture.
  The result is explicitly dry-only, cannot publish, and is not actual chunks.
- Joint material state: 100 assertions; stacked strata, history inheritance
  and incremental inventory gates passed.
- Host evaluator: 96,950 raw-bit equivalence checks; reconstruction spatial
  index: 1,250,735 checks. Their focused speedups are not game throughput.

The source now also has ongoing multiprocess continuation work and a final
basin water implementation in progress. Do not attribute unfinished changes
to this regression or to the deployed playtest JAR. No new JAR was packaged
or deployed for this checkpoint, and no graphics-client acceptance occurred.

Visible-effect status: physical erosion, transport, deposition and basic ice
activity run in independent tests. Complete new-world generation, final lakes
and rivers, authentic alpine special morphology, full enabled-family coverage,
actual chunk speed and held-out DEM acceptance remain unfinished.

The old pre-stabilization artifact is
`build/libs/geolab-0.3.8-pre-stabilization-c13fee30.jar`, SHA-256
`C13FEE309A0D087A08913E268A5A387EE2122422ED13D843B1FD9918B0A961EC`.
That digest was independently verified before the copy. It is a frozen
pre-stabilization reference only. Do not attribute subsequent source or test
results to that JAR.

`build/natural-foundation-stabilization-20261004.log` completed successfully
in 27 seconds (14 actionable tasks: 11 executed, 3 up-to-date).
`build/seeded-v4-stabilization-20261004.log` completed successfully in 55
seconds (7 actionable tasks: 3 executed, 4 up-to-date), ending with
`SEEDED_V4_PLAN_SOURCE_OK`. These are Gradle test/plan-source runs, not a
Minecraft server matrix. No completed 2026-10-04 full runtime or JFR result
was available at report time. The new runtime digest/JFR probe remains
pending; no stabilized JAR hash or runtime success is asserted here.

## Requirements matrix

| Requirement | Implemented contract or fixture evidence | Production or acceptance status |
| --- | --- | --- |
| Versioned extension registry, saved definition identity, selected module/variant closure, typed facts and provider authority | `NaturalExtensionContractTest` E01-E12 passed with 136 assertions; `NaturalExtensionRegistry` and `ExtensionCompiler` are executable Java contracts. | Production registry freeze, persisted profile identity, and real plugin lifecycle have not been verified in a packaged runtime. |
| Deterministic keyed draws and unrelated-module isolation | Fixture uses seed `440088799599254137`, a fixed owner/slot and a real `NaturalMetrePlanSource.extend` path; it checks unchanged independent draws/columns when an unrelated extension is registered and selected, while the full recipe signature changes. | This is an 8x8 synthetic/native-model fixture, not a world-seed server matrix or gameplay result. |
| Complete support, bounded work, transactional effects and replay | E01-E12 fixtures exercise support/halo checks, work limits, rollback, detections, immutable snapshots and replay behavior. `TerrainExtensionAdapter` refuses insufficient sampling rather than clipping support. | No full natural-world candidate was accepted and published by the stabilized build. |
| Physical accounting and hydrology invalidation | Contract fixtures cover per-column geometry/material agreement, solid-volume transfers, source debits, replay IDs, and basin-scoped invalidation/recompute behavior. | The native final geometry/material/water bridge is incomplete. Existing native stock, exact body identity, integer block realization, final basin solve, and water publication are not jointly verified in Minecraft. |
| Seeded host geometry and negative addressing | `NaturalTerrainModelTest` passed 28,598 checks. It tests deterministic global fields and adjacent-region continuity; `regionAt(-1025,-513)` maps to `(-1,-1)` with the expected support. | The negative-boundary check is pure Java only. It is not an actual-server sample using the fixed seed above. |
| Seeded plan-source stability and option isolation | `verifySeededV4` passed. Log samples include seed 41 at regions `(0,0)` and `(-1,-1)`, seed 42 at `(0,0)`, and selected-module changes including no modules. | These are plan-source test runs, not server saves, client tests, or a complete production candidate matrix. |
| Final classification, SPECIAL evidence and soft-target integrity | The new natural selection and spatial selection tests optimize complete valid plans toward 3:2 without requiring an exact ratio. Generic high relief stays ORDINARY and missing morphology stays UNKNOWN. Older strict selection APIs remain separately scoped. `NaturalFinalGeometryClassifier` treats large wet/deposit observations as UNKNOWN until canonical physical focus and sole accounting owner are proved. | Complete basin/support, canonical focus, sole-owner proof, and production SPECIAL classification remain missing. Natural publication is still UNKNOWN because physical evidence is absent, not merely because the soft ratio is unmet. No fabricated SPECIAL share is accepted. |
| Native module execution and world publication | A height-only custom cut fixture changes final model columns and binds the resulting material witness. Unsupported material realization is rejected before mutation; defaults do not claim FEASIBLE without producers. | Native final geometry/material/water integration remains incomplete. Do not call the full natural plan or a natural world complete. |
| Independent scientific calibration | No independent DEM held-out calibration result was present in the reviewed evidence. | Independent DEM held-out calibration and process validation remain open. The virtual teaching model and synthetic fixtures are not calibration evidence. |
| Real client and multiplayer behavior | No graphics-client acceptance evidence was present for the stabilization run. | Graphics client, view distances 8/12/32, network/player connection, long-duration fluid behavior, and client performance are unverified. |

## Actual test output

The completed `verifyNaturalFoundation` run recorded:

- `NaturalCommandCatalogTest assertions=13`.
- `NATURAL_TERRAIN_MODEL_TEST_OK checks=28598`.
- `BYTE_BUDGET_SINGLE_FLIGHT_OK assertions=27`.
- `ScientificTerrainSelectionModelTest assertions=72`.
- `NaturalExtensionContractTest E01-E12 assertions=136`.
- `CHUNK_COLUMN_SNAPSHOT_OK assertions=2688 height=8192 stage_only=true`.
- `SCIENTIFIC_NATIVE_CHUNK_FILL_OK assertions=12338`, explicitly scoped to an approved synthetic snapshot and section loop, not an actual chunk or runtime.
- `verifyScientificGenerationOptions` passed with no assertion-count marker in the log.
- Synthetic snapshot microbenchmark completed with equal checksum `fab62a9f78000001`: per-Y median 99.411 ms and 474,677,248 allocated bytes; snapshot median 6.207 ms and 0 allocated bytes; reported ratio 16.016.

The benchmark states `not_installed_jar_baseline=true` and
`not_client_performance=true`; it uses 512 synthetic columns, height 8192,
4,194,304 reads per path, prebuilt snapshot data, and excludes preparation.
It is not JMH and makes no statistical or live-game acceptance claim. Density
sampling excludes water by contract, and the existing per-Y path already uses
the cheap approval handle. Do not extrapolate the ratio to world generation,
an installed JAR, or a client frame rate.

## Seed and server-matrix distinction

The fixed seed `440088799599254137` appears in the pure model's
`actualAdapterRandomIsolation` test. Its negative region owner is
`(-1,2)`; the separate floor-division boundary assertion is at world
coordinate `(-1025,-513)`. Neither is an actual server matrix for that seed.

The latest prior actual packaged-server evidence reviewed here is the
pre-stabilization 0.3.8 run under
`build/seeded-v4-runtime/seeded-v4-20261003-login-f/`. Its recorded world seed
is `-7503193115910953007`, not `440088799599254137`; it sampled
`(0,0)`, `(1536,64)`, `(-1536,-64)`, `(-256,-256)`, and `(813,263)` on
fresh and reopen, with 3 regions, 1 wet column, and 1 deposit column. Those
logs carry the pre-stabilization digest above. They do not validate the
stabilized build, the natural model's negative boundary, or graphical-client
behavior. The 2026-10-04 seeded stabilization log is a plan-source test only;
it reports seeds 41/42 and regions `(0,0)` / `(-1,-1)`, not a server run.

## Remaining gates

1. Complete the native final geometry/material/water bridge with actual source
   inventory, body identity, solid-to-bulk conversion, integer realization,
   complete basin support and final hydrology/classification.
2. Establish complete physical feature support, a canonical SPECIAL focus,
   and one sole accounting owner. Keep missing morphology UNKNOWN; optimize
   valid complete plans toward the soft 3:2 target without synthetic relief.
3. Run independent DEM held-out calibration; report its data, geography,
   metrics, and limits separately from synthetic fixtures.
4. Complete the stabilized packaged-server digest/runtime/JFR probe, then
   separately test a real graphics client at view distances 8, 12, and 32,
   including network/player behavior. Record actual artifact identity and
   observed results before updating this report.

Do not label the complete natural plan, a new natural world, DEM/gameplay
acceptance, or the pending stabilized runtime/JFR probe as complete until the
corresponding evidence is read and recorded.
