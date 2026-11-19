# Contiguous Source Partition And Fused Exact Phase Join

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17, Asia/Shanghai. Explicit detached migration path, not production
activation. [Predecessor](EXACT_SOURCE_ARITHMETIC_2026-10-17.md).
[Raw evidence and source epoch](../feedback/evidence/CSG-SOURCE-PARTITION-20261017/README.md).

## Executable Path

`SparseSedimentSourcePartition.compile` integrates ONE rectangular footprint
over `[firstY, firstY+count)`, independently integrates the whole window, and
allocates it to implicit `[firstY+i, firstY+i+1)` cells. No arbitrary list of
overlapping/repeated heights can enter this allocation API. Count is capped
at1023, reserving one slot in the1024-observation batch for the parent.

`Program.partitionSedimentSources` dispatches only to the selected spatial
source capability. No capability means an explicit zero-work refusal, not
legacy particle/nodal fallback. `compileAligned` additionally returns exact
common-bed phase-only/source-only displacement for the independent parent and
each cell. Each directional parent displacement must equal the exact sum of
its children; signed cancellation is not occupancy agreement.

`Program.partitionedSpatialJointCells` uses one certified phase-column plan,
one source-partition execution and the SAME immutable source/alignment cell
objects. The whole request shares one total work allowance. The exact join
retains its independent phase/source residual comparison, intact-rock queries,
contact-projection evidence and unresolved grain/native/mixed-cell obligations.
It does NOT reintegrate sources after obtaining the partition. Existing query
APIs return `Batch.sourcePartition().isEmpty()` and keep their old observers;
the partitioned observer binds its distinct executor and full partition ID.

## Conservation Contract

For `n` cells, independently derived solid/mass observation widths are
`nextDown(originalWidth/(n+1))`. Exact rational multiplication proves
`(n+1)*derivedWidth <= originalWidth`. Underflow refuses; no tolerance,
depth/term/rational/work budget is widened. Solid and mass are integrated
separately, never recovered using a whole-column mean density or porosity.

- Exact summed cell bulk equals independently integrated parent bulk, both
  in total and for EVERY chronological event.
- Source identity is `(firstAcceptedTransfer, sourceId)` plus matching full
  event and geological material. Same source ID in different events remains
  separate. Zero-valued source metadata within positive layers is retained.
- For each source AND aggregate solid/mass, `allocated = sum(cell intervals)`;
  `residual = [parent.lo-allocated.hi, parent.hi-allocated.lo]` contains zero
  and its width is no greater than the ORIGINAL aggregate allowance.
- `common = parent intersection allocated` is an uncertainty interval, not a
  selected quantity or permission to manufacture/erase material. Independent
  interval endpoints cannot be chosen as mutually coherent exact stock debits.
- Source and directional-geometry scratch are invocation-local. No Program,
  FrozenField, mutable map or solver workspace escapes in a receipt.
- Count/coordinate/component/support/precision admission, total work and
  cancellation guard all stages. Late failure exposes NO parent/cell prefix.

This is ONE continuous-window allocation receipt. Independently queried,
overlapping partitions are NOT independently spendable global accounts.
`continuousSourcePartitionProved=true`; `globalStockSpent`,
`nativeQuantizationPerformed`, `publicationAuthorized` remain false.
The exact join likewise does NOT claim integer/native source allocation.

## Evidence Classes And Controls

Independent analytic rectangle: bulk24m3, solid12m3, mass31500kg with two
events and independently computed two-density source stocks. Sloped, variable-
thickness, pinch and ULP cases are mathematical controls, NOT natural-history
closure. One-cell parent reuse is counted once, not twice as an allocation.

Actual accepted-history evidence: nine positive neighboring footprints;
three positive three-epoch windows, including mixed density. Their joint
windows contain seven positive cells:2 locally aligned,5 mismatched. This is
a wider sample than the predecessor's six positive cells (2 aligned/4
mismatched), not a changed result. Nonzero displacement remains an obligation.

Every allocated cell is compared to an independently prepared original
compiled-source SINGLE-cell query under the SAME tighter policy. Fused phase,
source, residual, material and obligation records also equal independent
reduced-aligned queries. Complete parent/source/layer/aggregate balances equal
the unaligned partition. Paired measurements check all ten cells and complete
source accounts OUTSIDE timed sections, not merely one empty sentinel.

Exact/one-short whole-request budgets; early/mid/late cancellation, deterministic
retry/concurrent calls; immutable ownership; absent capabilities; count and
coordinate overflow; unsupported footprint; source cap; precision underflow;
128-bit/depth refusal; empty conflicting-material input are covered. A late
source-depth failure withholds a successfully integrated parent; late fused
join failure withholds an already completed source partition as well.

FORMAT5 independent JVM reconstruction now compares three complete source
partitions and fused joint receipts in addition to existing source/phase/local
alignment observations. It rebuilds from saved inputs and a live lab exterior;
no archive format or production saved-world activation is changed. Formats2/3/4
remain in the regression matrix. Finite laboratory walls are NOT natural
evolving cross-domain closure.

Final broad session38107: exit0,2m15s,66 Gradle tasks.35,593 partition/join
checks,4,969 stock checks/202 positive layers; predecessor arithmetic, series,
occupancy, phase, source, fixed-bed, history/index/work/shared/native-detached
controls and FORMAT5/4/3/2 independent-JVM rebuilds pass. Source frozen during
the final run. One earlier component-API TEST used a legacy particle fixture
that refused before the intended capability assertion (`ROCK_PARTICLE_WORK_EXHAUSTED`).
It was replaced by the already-supported nonspatial stratified fixture; no
runtime allowance was enlarged. The failed log is retained separately.

## Local Performance And Blockers

Same final-source JVM,4 warmup/8 alternating pairs. Actual three-epoch
`x=-45,z=-48`,10 cells `[1570,1580)`. Reference runs independent source
partition + existing reduced-aligned joint query at the SAME derived cell
policy; fused path returns both without duplicate source integration and
additionally verifies parent directional occupancy additivity.

| Workload | Median ms | Median Current-Thread Bytes |
| --- | ---: | ---: |
| Separate partition + exact aligned joint | 56.70405 | 39,017,344 |
| Fused partitioned exact joint | 30.29805 | 22,337,856 |
| Eight-cell source partition + independent parent (different fixture) | 8.85015 | 11,036,600 |

Fused elapsed reduction~46.57%; thread-allocation reduction~42.75%. Raw timing
range: reference52.7952..60.4629ms, fused27.165..32.6593ms. These are LOCAL
workloads, not whole-chunk or population estimates. The eight-cell accounting
cost is added functionality, NOT a demonstrated speedup. No cross-epoch gains
are summed. No source changes during final execution.

~22.34MB and~30.30ms for ten cells remains far too costly to call blindly
per voxel. Practical distinct-source integration/representation is still a
production blocker. Upstream history, native blocks, light/FULL, client render,
retained heap/GC/frame tails, save and reopen are excluded. Neither200-250
complete interactive visible fresh chunks/s nor save-OOM/blank-ground repair
has been demonstrated by these detached tests.

Next: canonical nonduplicated whole-component source ownership/debits and
integer mixed-cell allocation/quantization/residual policy; accounted nonzero
geometry representation; natural evolving closure; grain/weathering/refinement;
saved executable activation/dispatch; byte-bounded lifecycle and actual
ServerLevel/FULL/render/reopen/long-flight/save-OOM/view32/33.5m/s acceptance.
M0-M7 and overall migration remain PARTIAL; persistent goal ACTIVE.

Internal playtest.10 JAR unchanged:
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.
No rebuild/deploy/assets/game/player-save/launcher/JVM/heap/pool/default/
commit/push/desktop changes. No new subagents spawned.
