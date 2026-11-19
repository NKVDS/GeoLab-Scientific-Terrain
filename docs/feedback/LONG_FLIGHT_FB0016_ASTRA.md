# FB0016 long-flight cold-region stall: bounded diagnosis

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Date: 2026-10-07. Scope: `build/v4-fixes`, source inspection, pure Java
mechanism tests, and a bounded snapshot-execution repair. No game run,
Gradle run, deployment, or world modification was performed by this child.
Production files were frozen for the parent's same-binary integration test.

## Incident evidence and limit

The user's `.8` flight first produced fresh chunks, then stopped exposing new
terrain along a narrow loaded strip. `evidence/FB0016-20261007/latest.log`
reports 22 fresh FULL and 16 fresh send-ready at 17:34:47, followed by zero
of both in each five-second window from 17:34:52 through 17:35:12, with
`pending=1146` and `failed=0`. At 17:35:07 the NOISE window has 12 completions
with 24,665 ms mean **including wait**; three SURFACE completions average
0.448 ms. The server thread continued logging. At 17:35:11 the client still
rendered hundreds of frames per interval with light-drain queue zero; JVM
process CPU was about 18 logical cores, heap used about 4.07 GB of 6.78 GB
maximum, and collector time was 246 ms in the five-second sample. These
observations locate missing fresh-chunk progress upstream of client light
drain, but do not identify a blocked thread, region key, or cache state.
The pause began after production had already fallen to zero. The persistent
firework particles are compatible with client visual ticking while the server
entity is not in an available ticking chunk; they are not a separate root-cause
proof. A previous zero-output window at 17:33:32 later recovered, so one
five-second zero window alone would not establish permanent starvation.

There is no incident thread dump, JFR stack/lock timeline, per-region identity,
regional queue age, cache weight/retention event, or physical-planning phase
receipt. Therefore **the exact FB0016 root cause remains unproven**. Neither
"cache bug" nor "deadlock" should be inferred from the pending count alone.

## Mechanisms to distinguish

1. `ScientificGenerationBridge` has a 768 MiB byte-budget region cache (16
   simultaneous flights). A child `regionAsync` prepares a complete region on
   `RegionalPreparationExecutor`, which has two workers and a 32-job FIFO
   queue. Before this repair, `chunkSnapshotAsync` attached synchronous `thenApply(snapshotFrom)`;
   NOISE requests four halo snapshots. `ByteBudgetSingleFlightCache` removes
   the completed flight and frees its slot *before* `future.complete` invokes
   dependent continuations inline. Thus both regional workers can be busy in
   snapshot continuations while `activePreparations==0` and the next region
   is still queued. This is worker occupation, not evidence of a held cache
   lock. The deterministic
   `src/test/java/com/geolab/worldgen/performance/RegionalCompletionStarvationProbe.java`
   reproduces that mechanism and its separation with `thenApplyAsync` on a
   different executor. It does **not** prove that it occurred in FB0016.
   A completed region hit also runs its non-async observer on the requesting
   thread. The original root-region branch constructs the snapshot before
   returning a completed future. Both can therefore put 256-column work on
   the requesting thread; whether that thread was the server in FB0016 is
   not established.
2. A completed region whose estimated weight exceeds the 768 MiB budget is
   delivered to its callers but never retained. Sequential requests for the
   same key then prepare it repeatedly. Even retainable entries can be evicted
   by later regions under LRU pressure. `NativeMetreColumnSource` counts a
   2048 x 1024 region's columns plus hydrology and 16 bytes per material
   deposit per column, with a chunk-cache base and per-binding reserve;
   `ScientificGenerationBridge` may add 128 MiB of observation-directory
   reserve. One deposit per column over a full region adds about 32 MiB to
   the estimate. An oversized *actual* region and repeated same-key leaders
   have not been observed. This is the highest-value cold-boundary measurement,
   not a reason to blindly enlarge the cache.
3. `ScientificRegionalPrefetch` retains one hint per bridge. A still-running
   hint for an obsolete trajectory suppresses a new hint after a turn; a
   completed same-key hint is not retried. Speculation and demanded regions
   share the two FIFO workers, with no demand promotion. This can lengthen
   cold-region latency, but the incident has no hint/queue receipts and
   actual demand is submitted independently of the hint. Do not cancel a
   shared leader or drop a demanded region to change priority.

The cache's epoch check and rejection cleanup are present on inspection. No
actual awaited-pool cycle, permanently poisoned flight, or approval bypass
was demonstrated. A missing/UNKNOWN snapshot must never be converted to AIR
or treated as a valid completed region.

## Implemented repair and overload contract

`SnapshotPreparationExecutor<K,V>` now owns two daemon workers, an 8192-task
FIFO `ArrayBlockingQueue`, and `AbortPolicy`. The bridge's root and child
`chunkSnapshotAsync` paths submit lightweight suppliers to it. No 256-column
snapshot construction runs in the caller or regional completion continuation.
The in-flight key is `(root bridge, child owner, chunkX, chunkZ)`; concurrent
requests share a leader through independent future copies. Cancelling a
reader cannot cancel the shared leader. Pending entries are removed after
work, including failure; no completed snapshots or failed keys are retained
in this scheduler. The existing byte-bounded snapshot cache remains the
retention authority. `snapshotFrom` checks live root approval before work,
the child source checks its own approval, and the existing post-work root
check remains. Existing write leases and pinned-snapshot live checks remain.

At most 8192 queued lightweight tasks plus two executing workers are admitted.
The queue capacity matches the parent's chosen bounded demand envelope; it
is **not** a measured optimal capacity. Tasks can keep their child owner alive
while queued; zero prebuilt column arrays does not mean zero retained-owner
memory. Overload fails the associated future with `RejectedExecutionException`
and increments a counter, never runs inline, creates AIR, silently discards,
or caches the failure. A later submission for that key can succeed after
capacity drains. This is explicit fail-closed overload, not automatic retry
or proof that the engine recovers failed NOISE requests. The parent explicitly
approved this finite-capacity tradeoff; arbitrary nonblocking unbounded demand
cannot be promised lossless service with finite memory. Shutdown drains
admitted tasks in the test/lifecycle API instead of abandoning queued futures.

The two workers separate stages, not double regional planning concurrency.
Future engine continuations can still execute inline on a snapshot worker;
this repair stops them occupying regional preparation workers but does not
prove that two snapshot workers sustain the target arrival rate. The parent
must verify snapshot queue convergence and CPU/heap behavior under cold flight.
The synchronous `chunkSnapshot` API remains synchronous by contract.

Compact cumulative O(1) getters were added: `bridge.regionCacheMetrics()`,
`ScientificGenerationBridge.snapshotMetrics()` and
`RegionalPreparationExecutor.metrics()`. They expose cache loads/hits/joins,
oversize/eviction/rejection/failure counts, current and maximum weights,
retained entries/bytes and active slots; snapshot active/queued/pending/peak,
submitted/joined/completed/failed/rejected and queue-wait/work totals; and
regional worker active/queued/completed counts. They do not scan keys or
queues. Counter growth cannot by itself identify a repeated RegionKey;
key/phase correlation remains a diagnostic gap. Logging integration belongs
to the parent and is not part of this child's edits.

## Next observation and safe decision gate

Add bounded, sampled receipts for each region key and root/child approval
epoch: demand versus speculative submit time, queue wait, worker start/end,
current planning phase and duration, leader/join/load/evict counts, result
weight, budget, retained flag, and reason for nonretention. Record snapshot
continuation count/CPU/wall duration and thread name, oldest demanded-region
age, active regional workers, physical-domain queue/workers, and cancellation
or rejection reason. Correlate these with NOISE wait, FULL/send-ready, actual
client visibility, process CPU/GC and post-flight drain. Use cardinality-
bounded diagnostics; do not log every chunk or retain per-key references
indefinitely.

Classify the first cold-boundary stall before changing code:

- Same key loads repeatedly with `retained=false` or eviction: quantify
  actual weights and memory headroom; only then consider a narrower retained
  representation, bounded budget adjustment, or avoiding unnecessary region
  materialization. Keep approval, cancellation, leases and snapshot pinning.
- Cache slots free but both regional workers in synchronous continuations:
  the implemented separation removes this specific route; verify the real
  engine now drains its snapshot queue. Merely adding threads may move the
  bottleneck to physical planning or heap.
- Workers inside planning/await or FIFO queue dominated by speculation:
  inspect phases and dependencies, then consider demand promotion without
  invalidating an already shared flight. No priority fix is justified by the
  current log alone.

## Reproducible cold target

`SeededV4PlanSource` uses root support `x=[-1024,1024)`, `z=[-512,512)`
blocks, with each next region 2048 x 1024 blocks. Thus the positive region
boundaries are block X=1024 (chunk X=64) and block Z=512 (chunk Z=32).
`ChunkThroughputQa` accepts JVM properties `geolab.throughputOriginX` and
`geolab.throughputOriginZ` and targets a 16 x 8 chunk rectangle. A fresh
isolated trial with origins `(56,28)` targets X=56..71 and Z=28..35, crossing
both boundaries with 128 target chunks. Separate `(56,8)` and `(8,28)` runs
isolate X and Z respectively; `(8,8)` is the current root-interior default.
These are suggested **QA target rectangles**, not confirmed coordinates of
the user's flight. Origin forwarding was absent at diagnosis; the parent has
since wired `-PthroughputOriginX=56 -PthroughputOriginZ=28` to the QA JVM's
properties in `build.gradle`. That wiring was read back, but no runtime result
is claimed here. Do not assume `-D` on Gradle itself reaches the forked game.
Use unique fresh trial names and never overwrite an existing saved trial.

The 128-chunk QA has no player client, actual flight, or full 32-radius view;
it only helps classify cold planning. The acceptance gate remains a 10-20
minute same-world, same-science/approval, same-view flight with repeated cold
crossings and turns, complete FULL + light + send + visible chunks, bounded
queue/oldest-demand/tick/frame/heap tails, followed by demand-stop save/drain.
Record content and science receipts and preserve root-before-child lease,
epoch and cancellation behavior in focused tests. The target of at least 200
fresh send-ready chunks/s, with 250 as the margin target, has not been met by
this diagnostic.

## Probe verification

JDK 25.0.2 `javac` compiled the cache, regional executor, snapshot executor and four
pure test classes. All four test entry points passed:

- `REGIONAL_COMPLETION_PROBE PASS scenarios=4 incident_cause_proven=false`
- `SNAPSHOT_PREPARATION_EXECUTOR PASS checks=38 scenarios=6`
- `BYTE_BUDGET_SINGLE_FLIGHT_OK assertions=61`
- `ASYNC_SINGLE_FLIGHT_CACHE_OK checks=25`

The mechanism scenarios cover inline worker occupation, separate async
continuations, completed-hit caller execution and repeated loading of an
oversized nonretained entry. Scheduler tests cover two busy workers plus full
queue, deduplication at capacity, explicit rejection with no inline execution,
capacity recovery/retry, isolated reader cancellation, queued work checking
a revoked approval before its simulated columns, failure/Error key cleanup,
shutdown rejection cleanup, draining running/queued work during shutdown,
completed-region execution off caller, and third
region progress while both actual snapshot workers remain blocked. Existing
cache tests preserve invalidation, rejection and epoch behavior. The approval
test is a generic supplier-level model, not a transformed Minecraft proof.
The parent reported successful final `.9` Gradle main compilation and frozen
product SHA-256 `b35e7bbdbcd4bbd51e9e0a73a4948aaec7c4697286d360b5d1efe3d59edf3dbb`;
this child did not perform that build. Cold-boundary/same-world runtime tests
are the parent's next gate. These results do not establish FB0016 as fixed.
