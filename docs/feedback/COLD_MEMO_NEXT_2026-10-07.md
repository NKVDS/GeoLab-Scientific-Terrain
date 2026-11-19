# Cold integer memo compact representation: 2026-10-07

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Scope: terminal child changes only `PlanningIntegerFieldMemo.java`, adds `PlanningIntegerFieldMemoCompactTest.java` and this report. `MetreRegionalEnvironment.java` was read and compiled but not edited. No bridge, renderer, water, scientific field, option/default, Gradle, game, deployment or live-world changes. Existing dirty files were preserved.

## Implementation and integration

The existing 64x64 private tile retains 11 complete raw-bit arrays even when some fields are identical throughout that tile. The new tile starts with 11 raw-bit constants and the same independent presence bitmap. Each field promotes to a 4096-long dense array only when a successfully evaluated sample has a different `Double.doubleToRawLongBits` value. Promotion fills earlier slots with the exact constant; the presence bitmap alone decides whether a coordinate is cached. There is no approximation, float narrowing, epsilon, geological inference, partial survey or cached verdict. Signed zero and different NaN payloads are distinct for representation purposes.

Scope lookup now uses a bounded `Tile[]` with a primitive relative row-major index. This removes the boxed Long/HashMap lookup allocation on every eligible read. The full index is charged and admitted before allocation; enormous supports are rejected without narrowing/allocating the index. The new index weight is `max(4096, 256 + tileCount*8)` bytes, conservatively allowing 8-byte references. No entry eviction or cache lifetime extension was introduced.

Budget remains **24 MiB per domain, 96 MiB for the entire process**, not 96 MiB per region. Tile metadata/presence is charged 4096 bytes; every dense field is charged `4096*8+64=32832` bytes. These are conservative retained-object weights, not exact heap/RSS. A fully varying 512x512 scope costs at most `4096 + 64*(4096 + 11*32832) = 23379968` weighted bytes, below the original 24 MiB. Constant fields retain no dense array. All required field promotions reserve as one batch before allocating; denial returns the freshly evaluated original value and leaves previous cached slots intact. Rollback after allocation failure removes all newly expanded references before releasing their charge.

The public API and `Statistics` shape are unchanged, so `RegionalLakePlanSource`'s current opt-in scope and logging integrate without changes. Its existing `geolab.experimentalPlanningIntegerMemo` default remains off. Close clears the private index and returns all charged bytes only after actual LIFO/thread-owner scope exit. Cancellation still occurs at the original public sample checkpoint, before any cache hit. Cancellation notification alone cannot release the running worker's charge.

Environment identity/fingerprint, supported frozen source whitelist, finite/support validation, negative-zero/noninteger/foreign/outside fallback, exceptions not becoming present, scope restoration, and scientific approval checks are unchanged. No values survive scope close, no live provider or world authority is cached, and no model identifier changes.

## Verification

Pinned local dependencies copied from existing `build/classes/java/main` into `build/cold-memo-pinned-dependencies`, then compiled only the owned memo, current unchanged environment/cancellation source and focused tests using Adoptium Java **25.0.2.10**, into `build/cold-memo-probe-only`. This is an independent javac check, not a complete new product build.

Results:

```text
PLANNING_INTEGER_FIELD_MEMO_COMPACT_OK checks=87330
PLANNING_INTEGER_FIELD_MEMO_CONCURRENCY peak_scopes=2 peak_weight_bytes=12288 retained_weight_bytes=0
PLANNING_INTEGER_FIELD_MEMO_OK checks=579039
```

New tests use a frozen copy of the original grid evaluator, independently calculating interpolation and angles, plus a separately instantiated geological evaluator and original Control-to-Sample arithmetic. They do not use `sampleUncached` as their differential oracle. Coverage includes negative/unaligned tiles; all four seeds/modes 72..75; all 11 sample fields; raw zero/NaN payload distinctions before and after full promotion; fractional/nextUp/negative-zero input; unchanged environment fingerprint; old-scope invalidation; failed promotion admission preserving old cached points; enormous index pre-allocation denial; worst-case 512-domain budget; cancellation while a worker is held before its next hit; and admission retained until that worker actually exits. Existing tests additionally cover foreign/nested scopes, illegal owner/order close, mutable source rejection, failures not cached, zero/global/domain budgets and simultaneous global cap competition.

An initial giant-index test incorrectly used Control-to-Sample arithmetic as its grid oracle and failed `independent evaluator raw bits`: grid angle interpolation and signed-zero interpolation need the grid path. Corrected that budget-only fixture to obtain its expected public grid sample before opening any scope. The main independent original grid/geology differential tests remain unchanged and pass. Initial compilation also raced the dependency-copy process (`package ...performance does not exist`); compilation was rerun only after the copy completed. No failed check was counted as success.

Commands (workspace root is `build/v4-fixes`, fixed executable paths used):

```powershell
& 'C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot\bin\javac.exe' -cp build/cold-memo-pinned-dependencies -d build/cold-memo-probe-only src/main/java/com/geolab/worldgen/metre/PlanningIntegerFieldMemo.java src/main/java/com/geolab/worldgen/metre/MetreRegionalEnvironment.java src/main/java/com/geolab/worldgen/performance/PlanningCancellation.java src/test/java/com/geolab/worldgen/metre/PlanningIntegerFieldMemoCompactTest.java src/test/java/com/geolab/worldgen/metre/PlanningIntegerFieldMemoTest.java
& 'C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot\bin\java.exe' -Xms256m -Xmx512m -cp 'build/cold-memo-probe-only;build/cold-memo-pinned-dependencies' com.geolab.worldgen.metre.PlanningIntegerFieldMemoCompactTest
& 'C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot\bin\java.exe' -Xms256m -Xmx512m -cp 'build/cold-memo-probe-only;build/cold-memo-pinned-dependencies' com.geolab.worldgen.metre.PlanningIntegerFieldMemoTest
```

## Bounded isolated allocation/time probe

Comparison uses the same new probe, current unchanged environment, cancellation and pinned dependency classes in both JVMs. Only the old memo classes are prepended in the baseline classpath. The original memo classes were pinned before editing in `build/cold-memo-pinned-dependencies`, then copied alone to `build/cold-memo-previous-memo`; no old environment is prepended. Every probe executes three complete passes of a 512x512 support, four scopes sequentially, no world compilation or game. Every scope has 262144 misses, 524288 hits, no byte-limit fallback, then zero global retained bytes/active scopes. Measurements use current-thread `ThreadMXBean` allocated bytes and CPU, and whole-probe wall time; Windows CPU has coarse 15.625 ms resolution. Same-machine concurrent load was not isolated. This is one baseline/new pair of JVMs, not randomized multi-JVM proof of a latency win.

| Probe | Memo | Round | Wall ms | CPU ms | Allocated bytes | Peak weight bytes |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| grid | old | 0 | 98.5334 | 109.375 | 143265360 | 23859200 |
| grid | old | 1 | 86.6226 | 93.750 | 142385336 | 23859200 |
| grid | old | 2 | 87.2698 | 78.125 | 142385336 | 23859200 |
| grid | old | 3 | 85.6546 | 78.125 | 142385336 | 23859200 |
| grid | new | 0 | 99.0505 | 93.750 | 112059360 | 8671232 |
| grid | new | 1 | 86.4701 | 93.750 | 111200344 | 8671232 |
| grid | new | 2 | 87.8541 | 78.125 | 111200344 | 8671232 |
| grid | new | 3 | 86.4212 | 62.500 | 111200344 | 8671232 |
| geological seed 73 | old | 0 | 399.5346 | 375.000 | 1014839128 | 23859200 |
| geological seed 73 | old | 1 | 343.5543 | 343.750 | 1026176112 | 23859200 |
| geological seed 73 | old | 2 | 348.3255 | 343.750 | 1026176112 | 23859200 |
| geological seed 73 | old | 3 | 360.3138 | 343.750 | 1026176112 | 23859200 |
| geological seed 73 | new | 0 | 401.6221 | 375.000 | 993946296 | 14646656 |
| geological seed 73 | new | 1 | 346.9888 | 312.500 | 1000957808 | 14646656 |
| geological seed 73 | new | 2 | 359.7650 | 328.125 | 1000957808 | 14646656 |
| geological seed 73 | new | 3 | 359.0990 | 359.375 | 1000957808 | 14646656 |

The repeat-round grid allocation reduction is **21.90%**, retained weight reduction **63.66%**. The real geological field repeat-round allocation reduction is **2.46%**, retained weight reduction **38.61%** (22.754 MiB -> 13.968 MiB per sampled 512 domain). Four such domains would charge about 55.873 MiB rather than 91.016 MiB, but this multiplication is a capacity illustration, not a measured four-worker peak. The geological evaluator's temporary allocations remain roughly 1 GB per three-pass scope; this compact cache does not solve those leaf allocations. Grid and geology wall times are similar/slightly worse in this pair; **no cold-planning latency speedup is claimed**.

```powershell
# baseline: override only original memo classes
& 'C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot\bin\java.exe' -Xms256m -Xmx512m -cp 'build/cold-memo-previous-memo;build/cold-memo-probe-only;build/cold-memo-pinned-dependencies' com.geolab.worldgen.metre.PlanningIntegerFieldMemoCompactTest benchmark 512
# candidate
& 'C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot\bin\java.exe' -Xms256m -Xmx512m -cp 'build/cold-memo-probe-only;build/cold-memo-pinned-dependencies' com.geolab.worldgen.metre.PlanningIntegerFieldMemoCompactTest benchmark 512
```

Memo outer class SHA256: old `CB21000F73DD11DAD6D474F8CED20E69692472C65FC72ACEC3FCB72CA18E77C8`; new `DA5BF1639118DE7054DD76083D395814FBA9BFD6B72ED06FE66CC1E928D76850`. Same recompiled environment in both final probe arms: `AFBCB637B47D6286036942BCD3CBBF05BD09E08F94E596F00FFC6F06E770FF19`. Nested memo classes are also overridden together by the old-only directory.

## Remaining gate

Run parent-controlled same-binary opt-in/off preparation differential and the default scientific audit/snapshot checks, separately from this representation comparison. The previously reported 17 s -> 11.5 s QA result and 95 MiB peak were not rerun here. Full cold domain worker/region CPU, GC, P95 wait, cancellation during actual prepare, audits/check counts, publication approval/epoch behavior and 200-250 new visible chunks/s remain unverified. The cache lifetime stays domain-private, so combined inspection after worker scope exit and reprepare get fresh values as before. Keep default off until those gates provide evidence; this change establishes exactness and a materially smaller bounded cache, not game readiness.
