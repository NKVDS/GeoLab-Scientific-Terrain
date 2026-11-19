# Stabilized Packaged Server JFR Diagnostic - 2026-10-04

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

## Scope and identity

Run ID: `natural-stabilize-20261004-default-r1`.

The ordinary `geolab-0.3.8-playtest.1.jar` was staged as the sole GeoLab mod
in the isolated dedicated-server run directory
`build/seeded-v4-runtime/natural-stabilize-20261004-default-r1/`. Trial options
record inline settings enabled, seed `440088799599254137`, and native fill
disabled. Fresh and reopen logs both record
`SEEDED_V4_PACKAGED_RUNTIME_VERIFIED` and
`SEEDED_V4_RUNTIME_OK`; both report candidate SHA-256
`377BCAFB68B9D12D6B3BC2A36E659011E25CBAFF5505438081E632FA733C0EFF`.

Evidence read:

- Fresh log: `build/natural-runtime-default-r1-fresh-20261004.log`.
- Reopen log: `build/natural-runtime-default-r1-reopen-20261004.log`.
- Fresh JFR: `build/seeded-v4-runtime/natural-stabilize-20261004-default-r1/fresh.jfr`.
- Reopen JFR: `build/seeded-v4-runtime/natural-stabilize-20261004-default-r1/reopen.jfr`.
- Trial identity: `build/seeded-v4-runtime/natural-stabilize-20261004-default-r1/trial-options.json` and `candidate-sha256.txt`.

JFR was summarized and inspected using the configured JDK 25.0.2 `jfr.exe`
with `summary`, `view hot-methods`, `view allocation-by-site`,
`view allocation-by-class`, `view gc-pauses`, `view JavaMonitorEnter`,
`view JavaMonitorWait`, and bounded `print --events jdk.ExecutionSample`
stack excerpts. These are process-wide recordings of a dedicated server
started through the development launch runtime. They include JVM/FML startup,
the login/runtime validation probe, fresh world initialization or reopen,
the requested chunk samples, and shutdown. They are not filtered to just the
natural-region compilation or chunk-generation intervals.

## Recording totals

| Recording | JFR duration | Execution samples | Object allocation samples | GC events | Monitor enter / wait events |
| --- | ---: | ---: | ---: | ---: | ---: |
| Fresh | 77 s | 8,990 | 16,969 | 158 (124 young, 34 old) | 15 / 18 |
| Reopen | 61 s | 6,414 | 13,900 | 155 (123 young, 32 old) | 12 / 6 |

Fresh JFR starts at `2026-10-04 02:37:50 UTC`; reopen starts at
`2026-10-04 02:42:57 UTC`. The accompanying game logs use local time. Both
recordings contain one JFR chunk. Execution-sample percentages below are
shares of sampled stack tops, not CPU-time percentages or precise wall-time
fractions. Object-allocation sample counts are sample counts; allocation
pressure percentages are weighted sampling estimates, not exact allocation
bytes or object counts.

## CPU sample findings

Fresh `hot-methods` top entries:

| Method | Samples | Share |
| --- | ---: | ---: |
| `NoiseBasedChunkGenerator.doFill` | 644 | 7.16% |
| `ChunkAccess.setBlockState` | 470 | 5.23% |
| `ProtoChunk.setBlockState` | 444 | 4.94% |
| `StrictMath.hypot` | 434 | 4.83% |
| `HornPeakDensityFunction.nativeSnapshot` | 228 | 2.54% |
| `MetreSummitTopology.observeFinalSurface` | 121 | 1.35% |
| `StagedMetrePatch.sampleFinalDry` | 114 | 1.27% |
| `SpatialMetrePlanCompiler$Frozen.compile` | 80 | 0.89% |

The fresh event stacks connect the 8192-high Minecraft noise fill to
`HornPeakDensityFunction.compute` -> `nativeSnapshot` ->
`ScientificGenerationBridge.chunkSnapshot` ->
`NativeMetreColumnSource.chunkSnapshot` ->
`ByteBudgetSingleFlightCache.get`. The dominant planner stacks run through
`ScientificSpatialPublicationFactory.recipeForFreshWorld` and
`SeededV4PlanSource.prepare`; observed inner work includes
`MetreRegionalEnvironment.sample`/`angle`,
`MetreCatchmentDiscovery.discoverRegionalTopographic` via
`SeededV4MountainAssembler.findMountain`, and final ridge observation via
`MetrePeakRidgeCompiler` -> `MetrePeakRidgeObservation` ->
`MetreSummitTopology.observeFinalSurface`. Some sampled host-construction
stacks also show `MetreRegionalEnvironment.Control.toString` while forming
the environment fingerprint input.

Reopen `hot-methods` top entries:

| Method | Samples | Share |
| --- | ---: | ---: |
| `CrudeIncrementalIntIdentityHashBiMap.grow` | 640 | 9.98% |
| `Long2ObjectOpenHashMap.get` | 534 | 8.33% |
| `StrictMath.hypot` | 433 | 6.75% |
| `Double.isFinite` | 321 | 5.00% |
| `MetreSummitTopology.observeFinalSurface` | 118 | 1.84% |
| `StagedMetrePatch.sampleFinalDry` | 97 | 1.51% |
| `MetreValleyNetwork.rejectCrossings` | 56 | 0.87% |
| `PalettedContainer.pack` | 83 | 1.29% |

Reopen's top sample stacks are weighted toward registry/map operations, chunk
serialization and reuse of saved world data. Do not compare its method shares
to fresh as a controlled same-workload benchmark.

## Allocation pressure

Top sampled allocation sites, as weighted pressure:

| Allocation site | Fresh | Reopen |
| --- | ---: | ---: |
| `PalettedContainer.reencodeContents` | 32.52% | 36.40% |
| `DensityFunctions$Ap2.fillArray` | 8.76% | not in top list |
| `MetreResidualRidgeNetwork$Crest.nearest` | 6.16% | 6.05% |
| `MetreValleyNetwork.parameters` | 5.03% | 5.04% |
| `MetreRegionalEnvironment.sample` | 4.66% | 4.26% |
| `SeededV4WetAssembler.selectClosedCatchment` | 1.97% | 1.39% |
| `StagedMetrePatch.sampleFinalDry` | 1.51% | 1.77% |

Fresh allocation-by-class pressure was led by `int[]` (36.28%), `double[]`
(14.31%), `MetreResidualRidgeNetwork$Frame` (6.17%),
`MetreValleyNetwork$Section` (5.03%), and
`MetreRegionalEnvironment$Sample` (3.22%). Reopen led with `int[]` (40.03%),
`MetreResidualRidgeNetwork$Frame` (6.06%),
`MetreValleyNetwork$Section` (5.04%), `byte[]` (4.36%), and
`MetreRegionalEnvironment$Sample` (3.24%). These figures identify candidate
allocation paths, not byte totals. `PalettedContainer` belongs to Minecraft's
chunk state packing; it is not by itself proof of a GeoLab leak.

## GC and monitor observations

Fresh JFR reports 192 GC pause intervals, totaling 2.69 s: median 3.69 ms,
P95 68.6 ms, P99 101 ms, maximum 149 ms. Reopen reports 187 pause intervals,
totaling 2.76 s: median 5.18 ms, P95 62.8 ms, P99 107 ms, maximum 118 ms.
The interval count differs from the `jdk.GarbageCollection` event count;
these are different JFR event levels. Aggregate pause totals cover the whole
JVM recording and cannot be assigned solely to terrain generation.

Fresh `JavaMonitorEnter` shows class-loading serialization during startup,
one 15.0 ms `ByteBudgetSingleFlightCache.get`, and one 28.5 ms synchronized
fastutil map lookup. Its monitor-wait events also include a 57.5 s `main`
thread wait for the `Server thread`, consistent with the launcher/test
lifecycle spanning a still-running server rather than CPU work on `main`.
The JFR monitor-enter summary for reopen contains short file-channel,
NeoForge class-loader, and chunk-storage contention; no GeoLab monitor site
is prominent there. `ThreadPark` counts are 3,096 fresh and 1,806 reopen,
but do not alone establish a blocking defect.

The runtime log separately records a reopen `Can't keep up` warning of
9,899 ms / 197 ticks while sampling a new region. This is useful operational
evidence for that server run, but it is not a frame-time result or a
repeatable performance threshold.

## Generation and probe correlation

Both phases use seed `440088799599254137`, height 8192, and compiled region
keys `(0,0)`, `(1,0)`, and `(-1,0)`. The fresh log reports `Done (4.468s)`;
reopen reports `Done (10.952s)`. Both record 7 successful requested chunk
samples and `SCIENTIFIC_LOGIN_RUNTIME_OK assertions=22`. The selected probe
sample `elapsed_ms` ranges from 4 to 15,520 ms fresh and 91 to 2,492 ms
reopen; the logged `validation_ms` ranges from 536 to 786 ms fresh and 574
to 11,217 ms reopen. Treat these as per-probe observations with distinct
validation work, not a controlled fresh-versus-reopen benchmark.

The fresh packaged marker says `native_fill_requested=false`,
`fill_mode=vanilla_noise_scientific_bridge`, and
`native_fill_applied=false`. Reopen says
`fill_mode=existing_chunks_no_noise_fill_observed`. `minecraft.ChunkGeneration`
has zero recorded events in both JFR summaries, so it cannot be used as a
generation count. Fresh noise fill is instead evidenced by the log's
successful actual chunks plus sampled `NoiseBasedChunkGenerator.doFill` /
GeoLab density bridge stacks. Reopen should be treated as saved-chunk
validation/reopen work, not as a second 8192-noise generation pass.

## Diagnostic interpretation and next targets

The strongest source-level follow-up candidates are:

1. Profile `MetreSummitTopology.observeFinalSurface` and its
   `MetrePeakRidgeObservation` callers. The execution samples include
   `Arrays.sort(long[])` under this path, suggesting repeated full-support
   ordering may merit a focused algorithmic review.
2. Profile repeated `MetreRegionalEnvironment.sample` work in host-patch
   construction and topographic catchment discovery. The sampled stacks
   include repeated `hypot`/angle evaluation; test reuse opportunities only
   after preserving the same numerical outputs and support guarantees.
3. Inspect native snapshot/density evaluation frequency and cache behavior
   in the 8192-high vanilla-noise bridge. The cache is already present and
   `HornPeakDensityFunction.nativeSnapshot` is 2.54% of fresh execution
   samples, so measure per-chunk calls/hits before changing it.
4. Separate Minecraft palette re-encoding and chunk writes from GeoLab
   planning before attributing their allocation pressure or time to the mod.

These are hypotheses for isolated follow-up measurements, not fixes or proof
of bottlenecks under gameplay load. This run is a dedicated server profile;
it provides no GPU, rendered-client, player-network, view-distance 8/12/32,
or real-player performance evidence. Do not infer those acceptance states
from server JFR, `ClientFps` event availability, sample hashes, or the
absence of logged errors.
