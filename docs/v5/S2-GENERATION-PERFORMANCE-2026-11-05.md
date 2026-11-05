# S2 .41 generation slowdown: measured diagnosis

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

## Required next correction

Stop adding terrain stages until the production chain has a bounded shared
work plan and measured cold-generation budget. Reuse compact final surface
results across overlapping local requests, preserve exact v8 output and
reconstructable histories, and avoid retaining arbitrarily many full history
objects. Treat larger-cache numbers only as causal evidence, not permission
to ship a memory-only workaround. Then measure cold entry/player-spawn work,
adjacent new chunks, eviction and concurrency; do not substitute a warm repeat
or one detached chunk for that gate. No performance fix is claimed here.

## Reproduce

```powershell
javac -cp build/libs/geolab-0.3.8-playtest.41.jar -d build/s2-perf-probe src/test/java/com/geolab/worldgen/v5/S2GenerationCostProbe.java
java -Xmx512m -cp "build/s2-perf-probe;build/libs/geolab-0.3.8-playtest.41.jar" com.geolab.worldgen.v5.S2GenerationCostProbe v8 3 25 16
```

Repeat with `v7 3 25 16`, `snow-flat 3 25 16`, or `v8 3 25 256` for the
other recorded cases. Each process has a 60-second total cancellation limit;
the probe is deliberately excluded from the default test suite.
