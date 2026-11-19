# S2 .41 generation slowdown and .42 bounded-cache correction

> **S2 阶段档案（2026-11-13 对齐说明）**：本文为 S2 演进切片，凡与 **[V5 总纲](README.md)** 冲突之处，均以总纲为准。

## Follow-up evidence review, 2026-11-05

Read back the installed `.43` product: SHA-256 remains
`7ede785425bfe4c1b4118f180d0233c41c48f326f393734a87d6659471aacb17`.
The fixed instance's latest client log still ends at 16:49:15 and identifies `.41`;
it cannot establish a new `.43` client regression or successful client entry.

The preserved `.43` fresh-server log does cover a separate spawn-preparation
interval: `Selecting global world spawn...` at 19:19:33.741, preparation complete
at 19:19:34.988, and the game's elapsed counter of 1,247 ms. Thus the 47-chunk
batch excludes spawn selection, but the earlier spawn stage is not entirely
unmeasured. These are existing server observations, not a new run or GUI timing.
Evidence: `build/s2-snow-world-runtime/trials/s2-perf43-20261105-b/fresh.log`
and that trial's fresh/reopen properties; both product hashes match the installed JAR.

A proposed height-query optimization was withdrawn after review: the original
`getBaseHeight` loop returns at the first matching material, normally within one
or two checks on these solid columns. Its loop bound alone is not evidence of a
full-height scan or a bottleneck. The attempted standalone test failed before
assertions because Minecraft/FML was not initialized; compilation had succeeded.
No candidate optimization, helper, test, or Gradle task was retained or deployed.
The confirmed correction remains compact bounded reuse and bounded concurrent
construction; a further client-specific fix requires a fresh client observation.

## Current result

`.41` 的同范围 47 区块 fresh 批次需要 `46,266,790,400 ns`
（回执记为 46,266 ms）。`.42` 候选包将相同范围降到 `2,000,823,600 ns`
（回执记为 2,000 ms），同一存档独立进程重开为 `353,295,300 ns`
（353 ms）。fresh 的 server level preparation 另由日志记录为 `.41` 12,771 ms、
`.42` 1,532 ms；它与区块批次不是同一计时口径，不能相加或直接替代。

47 区块批次在 global spawn selection 之后开始计时，因此不能描述成 JVM 内全部
缓存都为空的全局冷启动。`.41` 和 `.42` 使用相同位置、顺序和固定 JAR 测试框架，
这里成立的是匹配条件下的 fresh 新世界对照。

本次修正没有改公式、历史或模型身份。它把落石和流水的完整历史对象从重复计算
路径移出，只在有界缓存中保留后续采样真正需要的紧凑结果：落石/流水缓存容量均为
256，另保留 64 个 `32x32` tile 的精确继承地表支持。本次改动的这三组缓存
primitive 常驻载荷相加为 2,891,776 bytes；这不是全局所有缓存的总量，也不含
Java 对象/容器开销或构造期间的临时历史。

通俗地说，`.41` 不是单次公式特别慢，而是一个区块向外取邻域时，小缓存把刚算过的
结果挤掉；相邻区块随后又需要这些结果，于是同一片落石和流水历史被反复重算。
`.42` 保留有界、紧凑的可复用结果，避免这类重复工作，同时不无限保存完整历史。

## User-observed launch

The installed instance's `logs/latest.log` identifies GeoLab .41. On
2026-11-05 (Asia/Shanghai), global spawn selection started at 16:46:38.879,
finished at approximately 16:46:52.139, and player-spawn loading reported
47 chunks at 16:46:52.979. World preparation finished at 16:47:32.821,
with the game's own elapsed counter **53,942 ms**. The roughly 40-second
player-spawn stage is not a per-chunk CPU timing. The game had exited when
the process was inspected; no live thread/profile capture was available.

The earlier dedicated-server QA loaded zero player-spawn chunks and timed
only 12,322 ms for spawn preparation. Its detached-chunk and save/reopen
correctness checks were not a client-entry performance gate. This gap was
missed before deployment. The .40 S1 world uses different terrain and height;
its launch time is not an apples-to-apples S2 comparison.

## Reproduction on the delivered product

`S2GenerationCostProbe` compiles against the unchanged .41 JAR, SHA-256
`6382a0d3093fbed423422e433b773b7d89c37cf5417c440fb212e8e4b333e405`.
It samples every column of nine adjacent chunks, x/z chunk25..27, seed73,
then immediately repeats. A test-only reflection wrapper counts the existing
LRU operations without changing the default capacity or eviction policy.
No production source or installed JAR was changed.

| Case | Cold ms | Warm ms | Rockfall builds | Runoff builds | Snow builds |
| --- | ---: | ---: | ---: | ---: | ---: |
| v7, existing capacity16 | 607.557 | 19.170 | 9 | 1 | n/a |
| v8, existing capacity16 | 11487.677 | 11.203 | 381 | 99 | 4 |
| Snow math over a flat synthetic surface | 24.579 | 2.776 | n/a | n/a | 4 |
| v8, diagnostic capacity256 | 2035.739 | 9.836 | 64 | 36 | 4 |

Default v8 evicted 365 rockfall and 83 runoff patches. The capacity256
counterfactual had no evictions, retaining only 64/36/4 respective patches.
Both v8 runs produced the identical continuous-column SHA-256:
`d56c404b49797cd43ad28f15b1ae6c7a5a1c3cfd34857dae872b89824a26ff39`.
Every immediate warm repeat also matched its cold digest and built no new
patches. Timings are single bounded diagnostic runs, include hashing/JVM/GC
overhead, and do not constitute a statistically controlled client benchmark.
The flat case isolates the cheap snow stage but is not equivalent terrain.

## Cause

1. Snow computes 4x4 output cells but requires 14x14 surface samples with its
   exact causal halo. Those samples span 5x5 underlying runoff patch keys.
2. Every missing runoff patch evaluates 41x41 rockfall samples. Every missing
   rockfall patch evaluates 16 hillslope steps on an 89x89 grid.
3. Both lower layers retain only 16 complete history patches. Expanded and
   overlapping requests evict results needed again shortly thereafter.
   The counterfactual proves this causes substantial redundant construction:
   381 versus64 rockfall builds, and99 versus36 runoff builds, for identical
   output. The remaining cold work is still larger than v7 even without
   evictions, so cache capacity alone does not remove demand expansion.
4. Patch construction happens while holding each layer's shared monitor;
   `fillFromNoise` also performs the work synchronously. These are additional
   concurrency concerns from code inspection, not measured contention claims.

This is a local nested-work amplification problem, not evidence that the old
whole-region/8192-height V4 route has accidentally been selected. Its risk is
similar: a small visible request triggers much larger hidden computation.

## Implemented correction and remaining gates

`.42` implements the bounded compact reuse described above rather than retaining
arbitrarily many full history objects. The earlier capacity256 diagnostic remains
causal evidence only; it is not itself the production implementation.

The prior pure nine-chunk `.42` probe recorded 882.991 ms cold and 7.591 ms warm.
Its continuous-column SHA-256 was
`d56c404b49797cd43ad28f15b1ae6c7a5a1c3cfd34857dae872b89824a26ff39`,
the same as `.41`. Earlier focused checks also passed: relief 11,757,
rockfall 2,643, runoff 4,711, and snow 325.

The subsequent direct-Java `S2SurfaceCacheEquivalenceTest`, using the isolated
`.41` JAR as the reference, passed all 53 checks: 32 relief points, 8 column
points, warm reuse, a shared four-thread case, cancellation/retry, and compact
payload shape. `testClasses` also completed with `BUILD SUCCESSFUL`. These are
targeted gates; no full repository suite was run.

The fresh/reopen world task completed successfully for
`build/s2-snow-world-runtime/trials/s2-perf42-20261105-a/`. Both receipts identify
product SHA-256
`e584834182cf9203dc13d03f42a7cb06551b69b8b3bfb27e998d5f215a83322d`,
QA SHA-256
`507b8d40edf2566a1763d56a228e00c4592c1a1e110df729403f671eed447a1d`,
and target semantic SHA-256
`68ad30ca7a4e7d4b884c8ddc9b3830a5fd6d5d2e097709f4a3a7d85e984edeae`.
That target digest is also the recorded `.41` value. All 47 generated chunks
reached FULL status, but only target chunk `(25,25)` received the detailed
98,304 block, 1,024 height and 256 light reads. This is not a claim that all
47 chunks were checked bit-for-bit.

`.42` was deployed to the fixed PCL2 instance. The mods directory was read back
with exactly one active GeoLab JAR whose SHA-256 matches the product above; the
other three active mod hashes were unchanged. The replaced `.41` JAR is backed
up under
`playtest-backups/deploy-20261105-174159/original-geolab-jars/`.

No GUI entry, long-distance flight, FPS, memory, long-running client, cold
concurrency or eviction measurement exists yet. This engineering performance
correction is separate from full S2 scientific acceptance.

## Reproduce

```powershell
javac -cp build/libs/geolab-0.3.8-playtest.41.jar -d build/s2-perf-probe src/test/java/com/geolab/worldgen/v5/S2GenerationCostProbe.java
java -Xmx512m -cp "build/s2-perf-probe;build/libs/geolab-0.3.8-playtest.41.jar" com.geolab.worldgen.v5.S2GenerationCostProbe v8 3 25 16
```

Repeat with `v7 3 25 16`, `snow-flat 3 25 16`, or `v8 3 25 256` for the
other recorded cases. Each process has a 60-second total cancellation limit;
the probe is deliberately excluded from the default test suite.

## Bounded parallel patch construction follow-up

After `.42`, code inspection found that the bounded-cache correction still held
one layer-wide monitor while constructing each cold rockfall, runoff, and snow
patch. Distinct neighboring chunks could therefore queue behind unrelated patch
misses even though their results were independent. This was a code-path finding,
not a measured explanation for any one client's remaining delay.

`S2BoundedPatchCache` now keeps the completed LRU bounded and runs a patch build
outside the LRU lock. Concurrent requests for the same key share one in-flight
result; distinct keys may build concurrently. A semaphore separately limits
active builds to at most four per layer, further bounded by processor count and
cache size; retention capacity is not treated as a CPU-concurrency setting.
Cancellation is polled while waiting, and failed or cancelled builds are not
published. A cache recheck after single-flight registration closes the race with
a just-completed build. Rockfall and runoff retain their 256-entry limits; snow
retains its 16-entry limit. No terrain equations, source history, interpolation,
or cache payloads changed.

Focused verification passed `S2AlpineSnowHistoryTest` (325 checks, including
different-key parallelism, same-key single-flight, failure/retry, and bounded
retention) and `S2SurfaceCacheEquivalenceTest` (53 checks against the preserved
`.41` product, including multithreaded sampling and cancellation/retry).
`git diff --check` passed. The project `compileJava` task reached `:compileJava`
but Gradle exited with a `FileAlreadyExistsException` while moving its shared
problems report; full Minecraft-facing compilation is therefore unconfirmed.
No full test suite, current-client startup, fresh cold concurrency benchmark,
or new playtest package has been completed. Runtime speedup from this follow-up
must not be claimed until one of those runtime measurements is collected.

## Concurrent-build regression risk found after `fe63378`

The first parallel-cache implementation used completed-cache capacity as its
construction concurrency limit. That was appropriate for retention, but not
for CPU and temporary-memory pressure: rockfall and runoff could each admit up
to 256 cold patch builders, while snow could admit 16. Minecraft supplies the
calling generation threads; the cache does not create threads itself. Static
inspection therefore identifies a credible CPU/allocation storm when many cold
chunks enter together, not proof of the exact simultaneous count in the client.

The construction limit is now independent from retention. Rockfall, runoff and
snow keep their existing completed-cache capacities, but each admits at most
four active patch builders. A newly registered builder also rechecks the
completed cache before doing work, closing a publication race that could rebuild
a value completed between the initial lookup and in-flight registration. No
terrain equation, history source, output payload or retention capacity changed.

Focused verification on 2026-11-05 passed the five-check bounded-cache test,
including a measured maximum of two active builders for a test cache configured
with a build limit of two. One bounded serial 3x3 v8 probe with production caches
untouched recorded 972.070 ms cold and 8.075 ms warm; both passes produced
SHA-256 `d56c404b49797cd43ad28f15b1ae6c7a5a1c3cfd34857dae872b89824a26ff39`.

The worktree based on `28081c526734aecdf03397b41b9eabba89915eb6` compiled into
`build/libs/geolab-0.3.8-playtest.43.jar` (SHA-256
`7ede785425bfe4c1b4118f180d0233c41c48f326f393734a87d6659471aacb17`). The
isolated NeoForge fresh/save/reopen QA completed successfully as run
`s2-perf43-20261105-b`. The fresh world generated 47 FULL chunks in
`1,756,338,700 ns` (1,756 ms); the server's separate spawn-preparation counter
was 1,247 ms. Reopen generated/validated the same batch in `305,179,400 ns`
(305 ms), with the game counter at 12 ms. These counters have different timing
boundaries and are not added together.

Both phases preserved model `s2-finite-seasonal-snow-history-v8`, seed 73,
the three-layer snow witness `(400,118,400)`, and semantic digest
`68ad30ca7a4e7d4b884c8ddc9b3830a5fd6d5d2e097709f4a3a7d85e984edeae`.
Against the earlier matched `.41` 47-chunk result of 46,266 ms, the fresh
`.43` batch is about 26 times faster. This verifies the bounded-build source
inside the real Minecraft server world-generation path and its save/reopen
behavior. It is not a graphical-client first-entry measurement. The worktree
also contained the then-untracked `S2SharedSummitApproaches` geometry class;
that class has no call from the world generator and was not exercised by this
runtime QA. Therefore the artifact is identified by its hash, not as a clean
build of the Git commit. Later edits of that geometry class are not in `.43`.
The isolated QA companion now accepts `.43` (exclusive upper bound `.44`);
its source and resource hashes differ from the original `.41` companion.

The preserved `.43` JAR was also used as the production classpath for a freshly
compiled `S2SurfaceCacheEquivalenceTest`. One JFR-profiled process passed 53
checks against the isolated `.41` JAR; four-thread cold 9-chunk sampling took
741.763 ms with unchanged continuous-column SHA-256
`d56c404b49797cd43ad28f15b1ae6c7a5a1c3cfd34857dae872b89824a26ff39`.
`build/s2-perf43-profile/cold-lock.jfr` contains zero `jdk.JavaMonitorEnter`
events at the default profile threshold. That is not proof of no short lock
waits or no contention under other workloads. The whole 17-second recording
includes expensive old-version reference sampling, so its total GC time or
sample counts cannot be assigned to the `.43` cold phase.

At 19:32 on 2026-11-05, `tools/deploy-playtest.ps1` installed the same verified
`.43` hash in the fixed PCL2 instance, verified exactly one active GeoLab JAR,
and preserved all three other mod hashes. The former `.42` is backed up in
`playtest-backups/deploy-20261105-193207/original-geolab-jars/` under the instance.
No graphical-client entry, flight, peak-memory or long-running workload claim
is made. Those performance acceptance gates remain open.

## Subsequent player feedback, 2026-11-05

The user subsequently reported actual world entry and world generation as very
fast, with slight stuttering during play. This adds positive player-observed
client experience to the server measurements above. It is not a new instrumented
client timing, FPS/memory capture, or an independently re-read client JAR identity.
The reported stutter has not been attributed to a subsystem. No further speculative
height-query optimization was introduced in response to this feedback.

The next inherited-glacier experiment is a separate bounded model entry point;
the existing S2 generator and its cache path do not invoke it. Its model tests
must not be presented as fresh Minecraft performance measurements.
