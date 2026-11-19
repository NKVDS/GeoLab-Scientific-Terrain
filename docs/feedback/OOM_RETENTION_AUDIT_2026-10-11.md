# OOM Retention Audit (2026-10-11)

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Scope: read-only review of the playtest.9 heap OOM and the proposed V4
snapshot-scope repair. No production code, build, deployment, or runtime
process was changed by this audit.

## Evidence level

The crash report records a Java 25 client with a 5536 MiB maximum/committed
heap and 5484 MiB used. Allocation failed in
`PlanningIntegerFieldMemo$Tile.read:470`, called from `Scope.sample`,
`MetreRegionalEnvironment.sample`, and the cold lake planning path. This is an
allocation failure site, not proof that the memo retained the heap: the memo
has a 24 MiB domain budget and a 96 MiB global budget, and `Scope.close()`
releases its reservation and clears its arrays
(`src/main/java/com/geolab/worldgen/metre/PlanningIntegerFieldMemo.java`).

No heap dump was available. Therefore the relative contribution of the 512
section/light arrays, regional planning graphs, renderer state, and transient
lake work remains unmeasured.

## Confirmed long-lived ownership

### Horn density thread-local (confirmed defect in the pre-repair source)

`HornPeakDensityFunction` owns a `ThreadLocal<ColumnCache>`
(`src/main/java/com/geolab/worldgen/HornPeakDensityFunction.java:61`). Its
`ColumnCache.nativeSnapshot` was a strong reference. The old `nativeSnapshot`
method replaced that value only when the requested chunk changed and never
removed it (`:325-335`).

`ChunkColumnSnapshot` stores a strong `NativeMetreColumnSource owner`
(`src/main/java/com/geolab/worldgen/metre/ChunkColumnSnapshot.java:19,40`).
The source strongly retains its provider, bindings, and world context
(`src/main/java/com/geolab/worldgen/metre/NativeMetreColumnSource.java:119-127`).
Consequently, a live worker thread could retain a complete regional source
graph through a single last-used snapshot even after the regional LRU evicted
that source. This is a proven reachability chain. It is not, by itself, a
measurement that this chain dominated the 5.5 GiB heap.

### `MATERIALS` is an intentional but potentially wide demand pin

`ScientificAsyncNoisePreparation.MATERIALS` is a synchronized `WeakHashMap`
from `ChunkAccess` to `PreparedChunk`
(`src/main/java/com/geolab/worldgen/ScientificAsyncNoisePreparation.java:20-27`).
The value contains a `ChunkColumnSnapshot`, which strongly owns the regional
`NativeMetreColumnSource`. The value does not contain the `ChunkAccess` key, so
there is no demonstrated key/value self-cycle that defeats weak-key cleanup.

The map is populated after NOISE succeeds (`:43-49`) and released when FEATURES
completes or fails (`:88-105, :108-110`). Thus a loaded or stalled chunk whose
FEATURES future has not completed can intentionally keep its regional source
alive beyond regional-cache eviction. The playtest telemetry (`client chunks
1169`) makes this a relevant retention window, but no per-chunk lifetime or
retained-byte measurement was captured; dominance is unproven.

`NaturalMetrePlanSource.preparations` is bounded operationally to completed
seed entries (it removes completed entries after more than four seeds), so it
is not evidence of an unbounded per-region material cache
(`src/main/java/com/geolab/worldgen/natural/NaturalMetrePlanSource.java:39,
115-129`).

## Review of the scope repair

The proposed repair removes the V4 `HornPeakDensityFunction.ColumnCache` native
snapshot field and obtains V4 snapshots through
`bridge.chunkSnapshot(...)`. This is semantically sound provided the legacy
revision-2/3 `ColumnCache.values/samples` path remains unchanged.

The bridge already has a scoped four-snapshot carrier:
`NoiseSnapshotScope` stores the four halo snapshots and a `current` last-hit
snapshot (`src/main/java/com/geolab/worldgen/ScientificGenerationBridge.java:84-90`).
`chunkSnapshot` checks `current` first, then scans the four halo entries, and
throws outside the prepared halo (`:216-235`). `withNoiseSnapshots` validates
all four snapshots and removes the thread-local in `finally` (`:328-337`).
This gives the intended fast path without a worker-lifetime source pin.

Existing executable coverage in
`src/test/java/com/geolab/worldgen/ScientificGenerationBridgeCacheEpochTest.java`
(`asyncNoiseScope`, approximately `:191-235`) already checks four-halo lookup,
last-snapshot reuse, out-of-halo rejection, nested-scope rejection, cleanup
after an exception, cache invalidation while snapshots are pinned, and approval
revocation. Add/retain a focused V4 density fixture that invokes `column`,
`materials`, and `compute` on two adjacent/positive-halo chunks inside one
`withNoiseSnapshots` scope, then asserts a subsequent call outside the scope
does not reuse the old snapshot. Include negative coordinates and a boundary
pair (`floorDiv(x,16)` versus `floorMod(x,16)`).

The non-scoped bridge path remains valid: its chunk cache is still used by
`ScientificGenerationBridge.chunkSnapshot`/`snapshotFrom`. The expected cost is
extra wrapper lookup for non-NOISE direct calls; benchmark those calls rather
than restoring a worker-thread strong cache.

## Shutdown cancellation warning

`ScientificGenerationBridge.invalidateDerivedCaches()` invalidates regional,
publication, and observation caches (`src/main/java/com/geolab/worldgen/ScientificGenerationBridge.java:444-449`).
The regional loader checks its generation and can complete a dependent future
exceptionally. `ScientificRegionalPrefetch.onStopped()` currently clears only
position/hint maps, and telemetry stop clears only telemetry state; no stop hook
currently cancels regional work (`src/main/java/com/geolab/worldgen/ScientificRegionalPrefetch.java:48-51`,
`src/main/java/com/geolab/worldgen/ScientificGenerationTelemetry.java:99-102`).

Do **not** call `invalidateDerivedCaches()` unconditionally at
`ServerStopping`/`ServerStopped`: demand chunk futures may still be consumed by
the engine during save/flush, so revoking them can surface an exceptional
generation future as a fatal shutdown error. The safe boundary must be an
engine-confirmed point after demand generation and save consumers have drained.
Before that boundary, stop only new speculative prefetch admission and let
already-admitted demand work finish (or use an explicit cancellation token that
the engine treats as non-fatal). This requires an actual save/exit integration
test; static listener inspection cannot prove it.

## Residual client-side backlog risk

Even after the Horn pin is removed, client-side section/light work remains a
separate retention and stutter source. The existing telemetry showed repeated
5-second windows with roughly 4.7-5.1 seconds of GC, and a large client chunk
set. A successful server-side regional-cache test therefore does not prove a
playtest fix. Re-run the same playtest with: heap/GC logging, region cache
metrics (entries/retained bytes/active/completed/evicted), snapshot executor
pending/active metrics, and a save/exit cycle. Capture a heap histogram or dump
at the pre-OOM plateau if policy permits; without it, report remaining source
and renderer attribution as unproven.

