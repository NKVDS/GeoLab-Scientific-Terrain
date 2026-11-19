# Demand-Scoped Exact Source Columns

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17, Asia/Shanghai. Detached migration QA, NOT production activation.
Predecessors: [prepared source footprints](PREPARED_SOURCE_FOOTPRINTS_2026-10-17.md),
[exact phase/source receipts](EXACT_PHASE_SOURCE_GEOMETRY_JOIN_2026-10-17.md).
[Source/log hashes and reproduction](../feedback/evidence/CSG-COMPILED-SOURCE-COLUMNS-20261017/README.md).

## Implementation And Proof Boundary

Explicit APIs:

- `Program.certifiedFootprintSlicesCompiledMoments`: existing source records.
- `Program.certifiedFootprintSlicesCompiledGeometry`: same exact bulk receipts.
- `CausalRockComponentCompiler.Program.exactSpatialJointCellsCompiledSources`:
  same original-contact phase/source/rock join using the compiled source batch.

Old APIs, recipes/archives, numerical policies, scientific fingerprints and
production defaults remain unchanged. This is an execution scheduling change,
not a new sedimentation law or a different mathematical observer. Receipt
execution/observer identities intentionally remain equal: ALL complete source
interval endpoints, independent mass, event/source identities, exact volumes
and ordered observations are compared, not just overlapping intervals.

For each original triangle/event group, the batch compiler stores immutable
original `(x,z,low,H)` nodes and the exact original-node envelope:

```text
minimumLow = min_i(low_i)
maximumHigh = max_i(low_i + H_i)
empty if slab.maxY <= minimumLow OR slab.minY >= maximumHigh
```

Affine fields on the triangle are convex combinations of their original
nodes; the XZ-clipped footprint is a subset. The bounds therefore prove ZERO
volume, including exact tangency, without centre/corner averaging. They are
sufficient, not necessary: an inconclusive bound executes the existing exact
vertical cut kernel. Positive adjacent-binary/subnormal demands are retained.
Bounds use the chronological exact source stack, not rounded final surface or
a whole-column stock redistributed uniformly over the requested slab.

All original source-group geometry, nonnegative stock, zero-height stock laws,
cross-triangle event/source/material identities and support checks execute
BEFORE pruning. `ColumnGeometry` cannot be borrowed by a foreign triangle or
XZ window. Source solid and mass remain independent positive-moment integrals;
no density substitution, tiny-layer deletion, widened width/bit/depth/term/work
policy, normalization or silent numerical fallback is introduced.

Original-barycentric interpolation of `low,H` on the horizontal polygon is
expanded lazily once per active triangle/event in THIS invocation, then reused
across requested heights. Single-slab requests use the unchanged prepared
path: there is no reuse to amortize. No production cache or program-owned lazy
mutable state is added.

Fully repeated `VerticalSlab` demands reuse their complete immutable source
observation/geometry receipt after its first successful evaluation. The memo
key retains the exact ordered binary64 endpoints, including signed-zero record
semantics. This is observation reuse, NOT stock spending or native allocation;
repeated demands still occupy their original positions in the output. It does
not assume neighboring heights, footprints or independently rounded contacts
are equivalent. Every original source is validated even if all demands repeat
or are empty. Joint component caps/residuals/obligations still run for each cell.

## Boundedness And Controls

All scratch is invocation-local and bounded by admitted original groups and
the pre-copy `maximumSlices` cap (at most1024). Existing source/candidate/layer/
entry caps remain. Compilation, lookup/retention, exact cuts, integration and
output consume the one existing work allowance and cancellation checkpoints.
Outer geometry/joint wrappers include inner consumed work. A late width/depth/
bit/component/work failure exposes NO previously computed or reused prefix.
Scratch does not survive completion or cancellation; output ownership guards
reject retained columns, horizontal clips, mutable programs and field owners.
Count/work bounds are NOT production byte-lifecycle or retained-heap proof.

Tests `verifySparseSedimentCompiledColumns` and
`verifyCausalCompiledSourceColumns` cover:

- 132 translated/sloped/pinch original-geometry observations: exact nodes/fans/
  bulk match the old prepared kernel;42 provably disjoint cases and76 positive
  fallback observations. Separate flat tangency, adjacent binary and subnormal
  controls, foreign window/triangle and zero-height-source negatives.
- Complete source/receipt equality for analytic flat/sloped/variable thickness/
  pinch/tiny/full/partial/reversed/repeated/empty observations;25 distinct
  actual accepted-history positive footprint batches.
- Original three-epoch history: six positive joined cells, including one actual
  mixed-density cell. Four formerly repeated-height work-refused batches now
  finish under the SAME4M allowance; every newly completed cell is compared
  against an independent single-cell original-path query, also under4M. Old
  reference multi-request calls STILL refuse; their behavior is not rewritten.
- A positive event retains a zero-valued canonical source from a disjoint
  triangle. Cross-triangle material conflict refuses even all-empty demands.
  Empty128-bit controls, late bit failure after a reused receipt, late directed
  width/depth refusal, exact/one-short total budgets and component cap.
- Early/middle/late cancellation, deterministic retry, input mutation,
  immutable outputs, caps before oversized list reads and concurrent scratch.

The first focused run failed because the test compared non-value `Properties`
objects by identity. It now compares all coordinates, program/history IDs,
reference material, normal envelope, solid fraction and mass fields. No
production logic or numerical threshold changed for that failure. Preserve
the failed log, successful correction and later demand-scoped source epochs.

Final broad process exited0:2m/59 Gradle tasks; new391 kernel/4,507 compiled-
source checks, previous2,096 pure-range/51,371 exact-phase/73,153 raw-phase/
6,863 exact-join checks,202 positive stock layers and FORMAT5/4/3/2 cross-JVM
rebuilds all pass. Prior shared dry/wet, source moments, provenance, index/work,
graph/cancellation and original numerical negatives remain. Synthetic geometry
controls are NOT accepted natural history or actual Minecraft world evidence.

## Performance And Remaining Blockers

Final-source SAME JVM,4 warmup/8 alternating pairs, compilation and complete
receipt output included. Bytes are median CURRENT-THREAD allocated bytes,
not retained heap. No upstream history, native/light/FULL/client/render/save:

| Workload | Reference median ms | Compiled median ms | Reference bytes | Compiled bytes | Reference work | Compiled work |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Actual four-cell joint, one duplicate height | 5.01505 | 3.2266 | 9,536,280 | 5,506,416 | 50,965 | 29,705 |
| Eight distinct source slabs | 10.29625 | 9.80895 | 14,441,536 | 14,128,032 | 81,947 | 80,355 |
| One positive source slab | 6.46995 | 6.3708 | 8,747,952 | 8,747,952 | 49,265 | 49,265 |
| Eight identical positive source slabs | 42.50485 | 6.05245 | 63,525,416 | 8,742,736 | 350,636 | 49,466 |
| One empty slab | 0.6381 | 0.62765 | 941,160 | 941,160 | 6,660 | 6,660 |

The four-cell join reduces this workload's time~35.66%/allocation~42.26%; the
eight-identical case~85.76%/~86.24% mainly by removing repeated observation.
DO NOT extrapolate these gains to distinct-height/footprint gameplay work.
Eight distinct slabs allocate only~2.17% less; the modest time result is NOT
stable evidence: the earlier demand-scoped run was10.7892->10.88015ms (slightly
slower), final10.29625->9.80895ms. Single positive/empty routes execute the same
original path and logical work/bytes; their timing differences are noise, not
an algorithmic speedup. Initial eager one-slab column setup regressed bytes/work
and was replaced by the demand-scoped dispatch, not hidden from the logs.

Source integration remains a serious production blocker: ~14.13MB/eight
distinct slabs and~8.75MB/single positive slab prohibit naive per-voxel use.
This does not establish200-250 complete interactive visible fresh chunks/s,
frame tails, memory-OOM repair or actual flying acceptance. Local gains from
different epochs/workloads must not be multiplied or added.

Next work must address practical distinct-source/interface integration and
pointwise source/phase alignment or explicitly accounted projection before
mixed-native allocation/source debits/quantization/residuals. Signed integral
equality still does NOT discharge local alignment, grains or native authority.
Natural evolving cross-domain closure, grains/weathering/refinement, saved
executable activation/dispatch, production byte lifecycle and actual
ServerLevel/FULL/render/reopen/long-flight/save-OOM/view32/~33.5m/s acceptance
remain open. M0-M7 and the overall migration remain partial; goal ACTIVE.

Internal playtest.10 JAR hash rechecked unchanged:
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.
No rebuild/deploy/assets/game/player-save/launcher/JVM/heap/pool/production-
default/commit/push/desktop changes. This is not the user's next playable build.
