# GeoLab regional planning/cache architecture audit

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Date: 2026-10-10  
Scope: `build/v4-fixes/src/main/java/com/geolab/` cold regional planning, cache admission, approval, and wait boundaries.  
Method: static source review plus the existing cold-flight log; no build, game run, benchmark, heap dump, JFR, or new experiment was run.

## Evidence boundary

The mechanisms below are source-confirmed unless explicitly marked as a runtime inference.  The log has no key/thread identifiers, so it cannot prove that a particular repeated key, caller, lock, or heap root caused the incident.  In particular, `regional_active=0` does not prove that no regional preparation is running: synchronous cache leaders execute on their caller, and revoked loaders remain represented by cache accounting until their future finishes.

## Severity-ranked findings

### P1: The non-NOISE miss path is a synchronous worldgen barrier

`ScientificGenerationBridge.region` calls `regions.get(cacheKey, generation, () -> prepareRegion(key))` (`worldgen/ScientificGenerationBridge.java:296-308`).  The synchronous cache leader executes `loader.get()` on the caller (`worldgen/performance/ByteBudgetSingleFlightCache.java:65-95`); only `regionAsync` submits a loader to `RegionalPreparationExecutor` (`ScientificGenerationBridge.java:236-249`).  `prepareRegion` then performs seeded preparation, a fresh local planning marker, and `ScientificPublicationBootstrap.preparePublication` before returning (`ScientificGenerationBridge.java:311-320`).  Any FEATURES consumer that reaches `chunkSnapshot` outside the NOISE ThreadLocal scope therefore waits on this complete regional path (`ScientificGenerationBridge.java:191-207`, `269-277`; `AlpineSurfaceFeature.java:116-135`).

This is a confirmed gate, not proof of a particular user-visible stall.  The NOISE mixin scopes pinned snapshots around engine fill only (`ScientificNativeChunkFillMixin.java:18-36`; `ScientificAsyncNoisePreparation.java:13-47`), so it does not carry the prepared regional snapshot into FEATURES.

### P1: Two observed cold children exceed the regional byte budget

The root cache is 768 MiB with at most 16 active flights; 16 is not a ready-entry limit (`ScientificGenerationBridge.java:58-64`).  A native child source reserves 8 MiB for chunk snapshots plus 1 MiB and per-column state for each binding (`NativeMetreColumnSource.java:317-326`); the bridge also reserves 128 MiB for the observation directory (`ScientificGenerationBridge.java:405-409`).  Cold weights observed in the log are 478,150,656-503,316,480 bytes, or 456-480 MiB per child.  A byte-budget admission can retain only one such child at a time even though the flight cap is 16.  LRU eviction removes a ready entry but does not destroy or revoke the source (`ByteBudgetSingleFlightCache.java:153-161`).

This makes eviction/re-admission a deterministic possibility under the stated cold sizes.  It does not by itself prove that the incident performed a same-key replay.

### P2: Evicted sources can remain strongly reachable outside retained-byte accounting

`ChunkColumnSnapshot` strongly owns its `NativeMetreColumnSource`, root authority, and lease closures (`ChunkColumnSnapshot.java:19-24`, `41`, `83-93`, `127-141`).  Column ThreadLocals and the NOISE in-flight map can hold snapshots while the cache has already evicted the ready entry (`HornPeakDensityFunction.java:61-68`, `325-334`; `ScientificAsyncNoisePreparation.java:13-42`).  This is intentionally not an approval revocation: live consumers must remain valid.  It does, however, permit an older owner and a newly admitted same-key owner to coexist.  Heap reachability and duplicate-key reconstruction were not measured in this audit.

### P2: Preparation/compile/approval is repeated across fresh-world and server-create flows; this is not evidence of three physical plans

`ScientificSpatialPublicationFactory` calls `selectedSource.prepare` for fresh approval and for server creation (`ScientificSpatialPublicationFactory.java:107-140`); recipe construction also invokes `prepare` (`90-100`).  `ScientificPublicationBootstrap.preparePublication` validates the exact envelope and compiles the frozen plan (`ScientificPublicationBootstrap.java:52-80`), while the later compile path invokes `preparePublication` again (`42-43`).  A source-level single cached `(seed,region)` diagnostic and in-flight map can make these calls cache hits (`RegionalAlpinePlanSource.java:18-21`, `49-79`).  Therefore the confirmed mechanism is repeated orchestration/compile-and-bind boundaries; “initialization three times” or three physical regional replans is unproven.

### P2: Lake closure conflicts have an explicit serial whole-domain rerun and a serial tail

`RegionalLakePlanSource` splits the 2048x1024 region into eight 512x512 physical-domain jobs (`RegionalLakePlanSource.java:31-36`) and awaits them in original order (`38-54`).  If a new closure conflicts with the original budget, it re-runs that domain synchronously on the outer caller with accepted receipts (`42-48`).  It then performs serial final rebudget/parent-transfer compilation (`55-58`) and per-domain flow projection/geometry checks (`61-79`) before freezing (`82-84`).  The closure controls and hydrology budget series are reused within a domain (`156-183`), so the source does not establish that all hydrology geometry is rebuilt on every retry.  The contingent conflict branch and its execution count were not observed in the supplied log.

## Regional materials/alpine/lake trace

1. `prepareRegion` enters the selected regional source and publication bootstrap (`ScientificGenerationBridge.java:311-320`).
2. Regional options route to `RegionalAlpinePlanSource` (`ScientificSpatialPublicationFactory.java:68-80`), which routes enabled modules through `RegionalMaterialsPlanSource` to the lake source (`RegionalAlpinePlanSource.java:80-83`; `RegionalMaterialsPlanSource.java:15-39`).
3. `RegionalLakePlanSource` discovers drainage bounds, freezes the geological/alpine environment, submits eight 512x512 domain tasks, and awaits all receipts (`RegionalLakePlanSource.java:19-54`).
4. Any closure conflict enters the serial rebudget/retry branch; accepted receipts then feed serial final rebudget, river transfer, flow projection, and exact geometry checks (`42-79`).
5. The final classifier uses the exact keyed audit receipt rather than a second modern lake/material survey, then freezes the natural soft target and creates `Prepared` (`80-84`, `180-189`).
6. Publication compile validates world/seed/envelope/evidence, compiles the frozen plan, consumes feasible approval, and binds the exact selected bindings (`ScientificPublicationBootstrap.java:52-89`; `SpatialMetrePlanCompiler.java:271-365`).
7. Alpine placement later calls synchronous `chunkSnapshot`, prevalidates all 256 columns/materials/geology/snow, and performs bounded section writes under the bridge lease (`AlpineSurfaceFeature.java:116-163`).

## Executor and lock boundary table

| Boundary | Execution context | What can wait | Lock/lease rule |
|---|---|---|---|
| `region(...)` cache miss | Calling worldgen thread; no regional executor or cancellation wrapper | Whole `prepareRegion`, including publication preparation (`ScientificGenerationBridge.java:296-320`) | Cache loader is outside cache bookkeeping monitor (`ByteBudgetSingleFlightCache.java:140-147`); no approval lease is held by this callsite |
| `regionAsync(...)` miss | `RegionalPreparationExecutor`: pool 2, queue 32, `AbortPolicy` (`RegionalPreparationExecutor.java:11-21`; bridge `236-249`) | Future join/consumer wait; executor saturation rejects rather than caller-runs | Cache flight bookkeeping is separate from pool metrics |
| Eight lake domains | `RegionalPlanningWork`: max(1, min(4, CPU-2)) workers, queue 32, `CallerRunsPolicy` (`RegionalPlanningWork.java:12-20`) | `await` polls `future.get` in 25 ms increments and propagates cancellation (`22-33`) | Saturated physical work may run on submitter; this was not observed in the log |
| Async snapshot preparation | `SnapshotPreparationExecutor`: bounded pool, `AbortPolicy`; global pool 2/8192 (`SnapshotPreparationExecutor.java:22-83`; bridge `60-63`, `218-229`) | Async snapshot futures; continuation/callback time is not included in `workNanos` | Does not intercept synchronous `bridge.region` misses |
| Approval read/write | `ApprovedPlanProvider.withApprovalRead` takes the fair read lock; revoke/publish failure uses write lock (`ApprovedPlanProvider.java:57-105`) | Ordinary reads use a volatile fast handle; lock waits are possible for revocation/write, but no contention sample exists | No planning, future wait, or revoke may occur under approval read/write lease; read-to-write upgrade is rejected (`77-83`, `99-115`) |

## Cold log evidence

From `run-chunk-throughput-probe/trials/long-flight-cold-20261007-a/logs/latest.log`:

| Log lines | Observation | Honest interpretation |
|---|---|---|
| 155-180 | First NOISE mean about 19.6 s; only 36 snapshot work items; regional active 2, queued 1 | Regional work and snapshot work overlap; snapshot CPU total is not a regional wall-time measure |
| 182-198 | Cache loads 4, completed 2-3, evictions 1-2, one entry, weight 478,150,656-482,344,960 bytes (456-460 MiB) | Consistent with large-child byte admission and eviction; no key identity |
| 209-223 | Regional active 0/queued 0/completed 4; snapshot submitted 387/completed 387; cache loads 5-6 with 3-4 evictions, one entry, weight up to 503,316,480 bytes (480 MiB) | Regional executor no longer reports work while cache work can still be a synchronous caller or a revoked loader; same-key replay is unproven |
| 225-247 | FEATURES waits remain high while cache loads/evictions rise to 7/6 and 5; log marks `repeated_key_loads_unproven=true`, `acceptance=false`, `rendered=false` | Co-occurrence only; no causal attribution or game acceptance proof |

## Top three fixes to evaluate (proposal only)

1. Admit and await every regional miss before entering worldgen consumer stages; keep synchronous consumption ready-only where possible, and transfer an explicit chunk-lifecycle handoff rather than waiting inside section writes or leases.
2. Size/admit residency for the actual regional workset: distinguish origin/pinned/in-use weights from evictable ready entries, and ensure prefetch cannot evict demand owners.  Increasing the raw cache alone is not sufficient without accounting for external owners.
3. Reuse one immutable `Prepared`/compiled identity for the same recipe/epoch, and add per-key, loader-thread, stage, reload, and rebudget counters before optimizing.  This separates orchestration repetition from physical planning repetition.

## Scientific constraints to preserve

- Preserve the shared global datum, closed support, parent drainage/material conservation, and the full denominator; do not introduce AIR or unapproved fallback.
- Preserve exact candidate/geometry/material/water witnesses and root+child world/recipe/contract/epoch checks, including revocation semantics.
- Keep bounded section write callbacks; never wait on futures or plan under an approval read/write lease or section lock.
- Reuse receipts only for identical geometry and lineage.  A lake rebudget conflict must remain a real conflict check, not be skipped for latency.

## Smallest proof/falsification plan (not executed)

1. A deterministic lightweight cache sequence `A, B, A` with a budget that retains one cold child can prove eviction plus two live owners without running worldgen.  Record key, loader thread, stage, and owner release/revoke events.
2. If separately authorized, run only 2-3 regions in the existing cold scenario with unchanged scientific settings, comparing prefetch on/off and resident budget against the measured workset.  Stop on decisive evidence; do not infer a 200/250 target or game acceptance.
3. Falsifiers: no repeated keys means distinct-region loading explains the counts; no FEATURES loader stacks shifts investigation to another blocker; no post-lifecycle heap roots rejects retention accumulation as the cause.
