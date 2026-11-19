# Prepared Horizontal Source Footprints And Sparse Active Events

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17, Asia/Shanghai. Explicit QA batch path; no production activation.
Parent: [migration register](CAUSAL_MIGRATION_LEDGER_2026-10-15.md).
Previous: [positive source moments](SHARED_SOURCE_BASIS_MOMENTS_2026-10-17.md).

## Actual Work Removed

The preceding moment batch prepared the indexed footprint/source jobs once,
but regrouped jobs by triangle/event for each requested slab. Each event also
repeated the SAME XZ triangle/rectangle clipping at each intersecting height.
Even an exactly empty slab repeated source validation/error reconstruction and
allocated event/source accumulators. This is demand work, not a physical solve.

New explicit `certifiedFootprintSlicesPreparedMoments` and
`Program.spatialJointCellsPreparedMoments` implement one bounded atomic batch:

1. Preserve caller slab order and duplicates; reject count caps BEFORE reads.
2. Construct the SAME indexed footprint/event/source jobs and denominator for
   per-job error allocation. Group once, preserving original insertion order.
3. Validate every source's original geometry, positivity/zero-height law and
   cross-triangle event/source/material identity before empty-demand pruning.
4. Lazily clip each original triangle against XZ ONCE, carrying exact original
   barycentric coordinates. Reuse only within this invocation/footprint.
5. Reconstruct each event's low/H at clipped vertices by exact rational affine
   interpolation. Clip/split against each actual requested vertical slab using
   the SAME vertical fan compiler. No reuse across different physical layers.
6. If the resulting exact fan list is empty, omit source integration and its
   per-slab accumulator. For an active event, seed ALL canonical source IDs/
   rocks, including sources with exactly zero contribution from disjoint
   triangles, then accumulate actual nonempty geometry in the original order.
7. Execute the unchanged per-source or positive-moment integrator, error
   allocations, directed enclosures, event/source sums and width checks. Join
   with unchanged raw rock/sediment/water/air phases and residual obligations.
8. Return immutable output only when the entire ordered batch succeeds.

There is no centre/corner approximation, column-stock allocation, source/layer
discard, changed history, new grain/fabric law or depth/bit/error/work increase.
Source validation is performed once for the empty shortcut, not removed.
Skipping an empty event is NOT permission to suppress a conflicting source.

## Equivalence Argument And Identity

Horizontal clipping computes exact barycentric weights at the same original
triangle/rectangle intersections. Both layer low and H are affine over the
ORIGINAL triangle. Exact reconstruction sum_i(lambda_i*value_i) therefore equals
the original repeated edge interpolation at every clipped vertex. Plane order,
polygon winding, vertical splits, fan triangulation and all subsequent source
integration order stay unchanged. Kernel controls compare complete private
`Prepared` nodes/fans/bulk, not only bounding boxes or integral overlap.

Unlike the preceding different numerical moment observer, this prepared batch
retains the SAME observer/model/policy/fingerprint and every output enclosure
record. The new entry point is an explicit execution strategy, not a new
scientific model or saved executor. Logical work consumed differs and can
change resource refusals. The extracted grouping helper charges its explicit
copies conservatively (the prior moment batch192,535 work is195,119 in this
epoch); different source epochs are not pooled. Independent legacy slab/
spatial/default routes remain available; no automatic fallback after refusal.

Horizontal scratch binds all three original XY positions and the exact four
footprint bounds; foreign geometry/footprint refuses. It owns no sources,
solver, history, exterior or approved program. Group/source identity scratch
has at most the already admitted jobs/events/source entries and triangle
candidates; it is local to the batch. Cancellation leaves no shared mutable
cache. These count/work bounds are NOT proof of byte-bounded production heap.

## Evidence And Test Corrections

- Independent synthetic kernel:108 layer/slab/translation combinations compare
  EVERY exact prepared node, fan and bulk record against independent horizontal
  clipping; foreign footprint/triangle rejection leaves the original basis
  reusable. Shared source validation rejects late geometry mismatch and positive
  inventory at zero thickness. Existing angular/Dirichlet/independent-mass and
  directed rounding controls remain, not replaced by mutual overlap alone.
- Initial test redundantly executed source integration for every geometry pair
  and hit the suite's100,000,000-work watchdog. All108 geometry cases remain,
  now checked by complete exact compiler-state equality; original source
  integration oracles and actual histories run separately. Budget unchanged.
- The first joint test compared `Batch.equals`, whose nested `Cell` deliberately
  has object-identity equality. It was corrected to existing complete semantic
  snapshots: phase geometry, intact-rock properties/normal/mass identity,
  material resolution, all source interval records, residuals and obligations.
  No production equality or scientific output was changed to satisfy the test.
- Actual accepted histories:25 distinct positive eight-slab neighbor batches;
  contiguous, ordered/repeated/overlapping/full/empty demands; exact equality
  of ALL moment observer records. Three original positive multiepoch stock
  joint cells retain phase/source/residual/native obligations. Four repeated-
  height joint requests still explicitly refuse work in both paths; no success
  or source correctness is claimed for them.
- FORMAT5 restart snapshots assert the SAME original three positive cells also
  match the prepared route in writer/reader JVMs. No saved layout change, easy
  cell substitution or saved-world reopening claim.
- Synthetic sparse-identity witness has positive event bulk, while source `a`
  from a vertically disjoint triangle contributes exactly zero solid AND mass;
  its metadata is retained. A malformed same-ID/different-rock source on the
  other triangle is refused even for an entirely empty vertical request.
  These are mathematical negatives, not accepted natural-history examples.
- Exact/one-short total source/joint allowances, input/candidate/event/source
  caps, cancellation at early/middle/late stages, clean retry and concurrent
  queries preserve all-or-nothing output. Late output-width, integration-depth
  and rational-bit refusals retain the unchanged requested policies.

Final broad source passes exit0/1m48s/53 actionable tasks:88 new prepared
controls,48,980 moment,11,788 kernel,4,893 stock,5,011 original join,42,138
spatial,4,204 FORMAT4 checks; FORMAT5/4/3/2 cross-JVM, original index/work,
shared dry/wet/provenance/graph regressions. Six raw logs, including both test
failures, and source identities: [evidence](../feedback/evidence/CSG-PREPARED-MOMENTS-20261017/README.md).

## Local Cost And Remaining Gates

Final broad-source JVM,4 warmup/8 alternating measured pairs, same eight
contiguous1m slabs over1x1m footprint x=-32,z=-32, firstY=
`0x1.8792bdf1c47cfp10`. Full horizontal preparation is inside both timed paths;
entire output records match, not just a checksum of a positive cell.

| Quantity | Repeated geometry moments | Prepared sparse moments |
| --- | --- | --- |
| Median elapsed |16.1369ms|10.9009ms (~32.45% less) |
| Median current-thread allocated bytes |21,889,704|14,394,824 (~34.24% less) |
| Charged logical work |195,119|81,880 (~58.04% less) |

This gain is NOT multiplied with previous epochs' claimed percentages. The
first horizontal-only experiment reduced allocation only about4%; validated
empty-demand handling removed materially more work. Historical intermediate
logs show separate source/JVM epochs and are not pooled timing samples.

The candidate STILL allocates~14.39MB per eight-slab source query. Independent
per-voxel invocation is unacceptable; native source debit/allocation, vertical
demand compaction and production ownership/lifecycle remain necessary.
Upstream history planning, native blocks/light/FULL/network/client, retained
heap, GC/frame tails and saving are excluded. No actual complete-visible chunk/s
rate or player-OOM remedy follows from this allocation experiment.

Natural evolving cross-domain input/receiver/physical closure, grains/
weathering/refinement, mixed-cell native quantization/residuals, saved executable
activation/world dispatch and production byte lifecycle remain open. Actual
ServerLevel/FULL/render/reopen/long-range updates/flight/save-OOM acceptance,
view32/33.5m/s/200-250 complete interactive visible fresh chunks/s remain
UNPROVEN. M0-M7 and overall migration stay partial/active.

## Reproduction

```powershell
.\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets `
  verifyCausalPreparedSourceMoments verifyCausalSpatialSourceMoments `
  verifySparseSedimentSlabIntegral verifyCausalSedimentStockTrace `
  verifyCausalSedimentStockTraceCrossJvm verifyCausalSpatialJointColumn `
  verifyCausalSpatialStratigraphy --console=plain
```

Code: [kernel](../../src/main/java/com/geolab/worldgen/natural/SparseSedimentSlabIntegrator.java),
[spatial batch](../../src/main/java/com/geolab/worldgen/natural/SparseSpatialSedimentStratigraphy.java),
[joint query](../../src/main/java/com/geolab/worldgen/causal/CausalSpatialJointColumnQuery.java),
[actual-history tests](../../src/test/java/com/geolab/worldgen/causal/CausalPreparedSourceMomentTest.java),
[kernel controls](../../src/test/java/com/geolab/worldgen/natural/SparseSedimentSlabIntegratorTest.java).
No client asset download/game/native launch, JAR rebuild/install/player-save,
launcher/JVM/heap/pool/default, commit/push or desktop-control change.
