# Exact scientific skylight source pass

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Date: 2026-10-07. Scope: source pass only in `build/v4-fixes`; no Gradle, game launch, download, deployment, or existing-world write. This is an operation-count optimization, not a measured throughput claim or a complete fix for flight stalls.

## Implementation

- `ScientificSkyLightPipeline.sources` captures 256 center heights and the four touching 16-column neighbor edges once per call. Missing neighbors retain `ChunkSkyLightSources`' MIN_VALUE default. MAX_VALUE source heights remain valid in the independent fixtures.
- A present section is wholly source only when the maximum captured center height is at or below its minimum block Y. It calls the root-owned `geolab$fillSkySourceSection(long)` bulk-15 method. Partial sections keep per-voxel exact writes; absent sections are skipped without terminating the descending scan. If the bulk method declines, the original voxel write fallback is retained.
- The source event predicate is unchanged: DOWN at `y == lowest`, each horizontal direction at `y < thatNeighborLowest`. The union is the contiguous interval below the greatest neighbor height, plus the source-bottom event when it is otherwise isolated. The pass starts directly at the highest event Y instead of scanning non-event source voxels. It preserves section descending, Z ascending, X ascending, Y descending queue order and complete native QueueEntry long values. `neighborLowest - 1` is evaluated only when `neighborLowest > sourceMinY`, so MIN_VALUE cannot underflow. The existing enable calculation's `highest - 1` overflow behavior is deliberately unchanged.
- `ScientificSkyLightEngineMixin` now calls `enableAndSources` once. An existing center is enabled once; a missing center still gets the original wrapper's enable side effect. Direct `sources` with a missing center remains a no-op; direct `enable` remains available. Existing enable-time empty bulk fill and equal-value setter guard are retained.
- Propagation processing, roof/contact/occlusion logic, source-removal logic, full XYZ node identity and queue draining remain unchanged. Bulk writes do not suppress source events even when the original nibbles were already 15.

## Independent evidence obtained

Pinned JDK 25.0.2 `javac -proc:none -implicit:none` compiled both changed product classes, the current root-owned storage interface, and both new probes against the already-present Minecraft 26.2 / NeoForge 26.2.0.76 patched JAR and existing dependency classpath. Isolated output and argument files are under `build/sky-source-events-sol`; no shared Gradle output was changed. An initial direct long Windows command failed with `File name or extension too long`; the javac argument file succeeded.

`ScientificSkySourceEventsTest` passed:

```text
SCIENTIFIC_SKY_SOURCE_INTERVAL_OK checks=5297152 exhaustive_cases=131072 random_cases=200000 extrema=true actual_world=false
```

The exhaustive set tests all five-height combinations of MIN_VALUE, MAX_VALUE, values below/at/inside/above each section, across bases -2048, 0, 4096 and 6128. A separate direct boolean predicate over all 16 Y positions is the oracle. Seeded random heights add 200000 cases.

`ScientificSkySourceEventsProbe.main` passed:

```text
SCIENTIFIC_SKY_SOURCE_EVENTS_OK checks=7150945 cases=192 exact_order_masks_nibbles=true center_reads=256 outer_reads=64 whole_partial_missing_layers=true null_enable_semantics=true actual_world=false
```

An independent pre-optimization nested-loop oracle includes the original enable fill and stopping rules, and compares every emitted node and QueueEntry long in order plus all 16384 stored nibble positions per fixture. Four section bases include scientific high Y without packed BlockPos addressing. The 192 bounded fixtures cover nonzero mixed initial nibbles, all-15 and empty layers, partial source layers, missing interior layers, missing neighbors, source-bottom section boundaries, MIN/MAX extremes, and declined bulk-fill fallback. Uniform all-source fixtures require four bulk calls and zero voxel setter calls; a partial fixture requires its exact 3072 voxel writes. Reads are counted: 256 center and 16 per present neighbor. SLF4J reported multiple providers in the inherited standalone classpath; tests nevertheless exited 0. `git diff --check` for owned product/probe files passed.

## Parent integration and remaining gates

The root owns and supplies `ScientificSkyLightStorage.geolab$fillSkySourceSection(long): boolean` and its storage mixin implementation; this child did not edit either storage file. The method must report true only for an existing complete stored layer filled to 15, retain COW/visible snapshots, and preserve root's affected-section notification union. Root's dedicated storage probe covers those notification/COW mechanics.

Call `ScientificSkySourceEventsProbe.verifyTransformed()` from the existing materials FML QA runner after registry bootstrap. It tests 64 fixtures against the actual transformed storage and the same old-loop queue/nibble oracle, and checks the transformed engine wrapper actually enables an absent center. Its temporary synthetic tall-registry opt-in property is restored in `finally`. This entry point was compiled but **not executed by this child**. Parent must run it with the newly packaged product and retain the existing `TallSkyLightRuntimeProbe` roof/slab/water/gap/add/remove fixtures; standalone evidence does not prove transformed FML storage, native roof propagation, saved-world behavior, or runtime throughput.

New test entry point `com.geolab.worldgen.height.lighting.ScientificSkySourceEventsTest` can be added to the parent's focused verification graph. No existing QA registration, probe, build file or game/world directory was edited here. Source changes invalidate earlier same-binary runtime claims. Flight/cold generation backlog and all other stages still need measured attribution and full integration acceptance.
