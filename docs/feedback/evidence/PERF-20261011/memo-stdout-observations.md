# Integer memo stdout observations - 2026-10-11

Source: Gradle `runChunkThroughputProbe` tool outputs, `perf-cold-memo-20261011-a/b`. Production prints these with `System.out.println`, so they are not present in `logs/latest.log`. This file preserves representative observed lines, not an exhaustive raw stdout capture or a summary of every scope.

Memo-a observed:

```text
x=512,z=-512 attempts=2123691 hits=1861543 misses=262144 outside=4 byteLimit=0 uncached=262148 tiles=64 retainedBytes=15959936
x=-1024,z=0 attempts=2910334 hits=2648058 misses=262144 outside=132 byteLimit=0 uncached=262276 retainedBytes=16616576
global_peak_weight_bytes=62789120 peak_parallel_scopes=4
```

Memo-b completion output observed:

```text
statistics=Statistics[attempts=2123695, hits=1861547, misses=262144, foreign=0, nonInteger=0, outside=4, byteLimit=0, uncached=262148, tiles=64, retainedBytes=15368960, peakRetainedBytes=15368960, closed=false] global_weight_bytes=31000576 global_peak_weight_bytes=62789120 active_scopes=2 peak_parallel_scopes=4
PLANNING_INTEGER_FIELD_MEMO_DOMAIN x=2048 z=1024 statistics=Statistics[attempts=2910339, hits=2648063, misses=262144, foreign=0, nonInteger=0, outside=132, byteLimit=0, uncached=262276, tiles=64, retainedBytes=15631616, peakRetainedBytes=15631616, closed=false] global_weight_bytes=15631616 global_peak_weight_bytes=62789120 active_scopes=1 peak_parallel_scopes=4
PLANNING_INTEGER_FIELD_MEMO_COMPACT_OK checks=87330
BUILD SUCCESSFUL in 2m 4s
```

Statistics are printed before try-with-resources closes each scope; `closed=false` is expected at that point. Weight is byte-budget accounting, not a heap-dump retained-size measurement. Missing scope lines were not reconstructed.
