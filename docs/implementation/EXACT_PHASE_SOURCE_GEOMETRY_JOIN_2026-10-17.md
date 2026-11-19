# Exact Phase / Source Geometry Join

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17. Explicit detached QA executor, not production activation.
Predecessors: [original-contact phases](CERTIFIED_PHASE_CONTACTS_2026-10-17.md),
[prepared source footprints](PREPARED_SOURCE_FOOTPRINTS_2026-10-17.md),
[stock/projection separation](SEDIMENT_STOCK_TRACE_2026-10-17.md).

## Model And Trust Boundary

`CausalRockComponentCompiler.Program.exactSpatialJointCells` selects
`exact-original-phase-and-source-bulk-cell-join-v1` explicitly. No existing
recipe, archive format, default query, native writer or saved dispatch changes.
Only a private-constructed completed component supplies the phase/source/rock
owners; caller-created numeric receipts are not admitted as geological credit.

The phase observer integrates original binary nodal bed and the hydrological
rounded nodal surface. The source observer reconstructs chronological layer
contacts from exact sums of executed binary bed/layer thickness values. These
are distinct geometric models even when their double outputs appear equal.
Neither is silently substituted for the other.

New `certifiedFootprintSlicesPreparedGeometry` retains exact rational geometric
bulk for every positive event and the whole requested slab, before conversion
to directed binary64 endpoints. Its inner prepared-moment observer, source
IDs/materials, zero-contribution metadata, solid and independently integrated
mass enclosures stay unchanged. `exact-bulk-positive-moment-source-slab-receipts-v1`
identifies the additional receipt; the existing enclosed-source observer ID
remains stable. Exact geometry does not make source solid/mass intervals exact.

For each requested cell C:

```text
Vs(C) = sum(event exact source-geometric bulk in C)
Vp(C) = exact phase sediment bulk in C
R(C)  = Vp(C) - Vs(C), exact signed rational
slack = max(executedRelativeTolerance * max(1, Vp.upper, Vs.upper),
            64 * ulp(max(1, Vp.upper, Vs.upper)))
```

The entire directed enclosure of R must lie within +/-slack; otherwise the
whole batch refuses `SEDIMENT_PHASE_GEOMETRY_MISMATCH`. This is admission of a
numerical observation, NOT a proof of pointwise agreement or authorization to
spend stock. The executed tolerance, bit/width/depth/term limits and total
allowance are not enlarged.

`exactCellBulkAgreement()` reports ONLY R=0. Equal signed integrals can conceal
opposing local displacement, so positive sediment still requires pointwise
source/phase geometry alignment, including when R=0. Grains, native source
allocation, mixed representation and unresolved/mixed rock obligations remain.
No stock debit, local sediment fabric, integer quantization, residual disposal,
source history closure or native publication authority is manufactured.

## Atomic Bounded Execution

One total work allowance covers request admission, exact phase footprint/cells,
prepared source geometry/integration/receipts, exact residual arithmetic,
component caps, optional whole-rock source query and final immutable output.
Count caps precede caller-list reads/copies. Scratch is invocation-local;
cancellation propagates instead of being converted to success/UNKNOWN. Late
source precision, component, arithmetic or output failure returns no prefix.

Exact whole-rock cells reuse a conservative original-node bed minimum computed
only for admitted positive-area triangles. This is not centre/corner sampling
and does not claim mixed-rock source resolution. Geological whole-cube source
property checks still execute. Output retains no completed solver, field,
water result or history owner. Logical work/structural bounds do NOT establish
the still-open production byte/lifecycle bound.

## Actual Scientific Counterexamples

The same accepted-history sample x=-35,y=1572,z=-46 remains rejected by the old
raw joint route with `CELL_NEGATIVE_RAW_PHASE`. The explicit exact query has
air=0/1 without clamping raw phases, and phase/source bulk residual:

```text
-54119787970081306219110307371238245913688267591
 / 54071864348393576021284095244686706470704946019166198452715520 m3
directed enclosure [-1.000886294975497e-15, -1.0008862949754969e-15] m3
```

This residual is NOT the previous contact diagnostic
`-315/288230376151711744 m3`: the source stack uses exact chronological layer
sums, not just the final scalar nodal bulk. Do not apply the contact projection
bound to every possible source-stack discrepancy without a separate proof.

In the original three-epoch stock fixture, x=-45,y=1575,z=-48 and
x=-33,y=1572,z=-48 have exactly zero integrated bulk residual. The latter has
multiple positive source densities in the cell. Neither zero is evidence of
pointwise layer agreement, grain sorting or native allocation. Four repeated
requests retain `SPATIAL_WORK_EXHAUSTED` under the original 4,000,000 allowance.
No easier one-epoch fixture or larger budget replaces these controls.

## Verification And Open Gates

Focused task: `verifyCausalExactSpatialJointColumn`. Independent rational
arithmetic checks signed residuals, canonical values and directed endpoints;
exact per-layer sums close to exact total bulk. Flat/sloped/variable-thickness/
pinch/one-ULP fixtures preserve all old enclosed source records. Actual-history,
late failures, exact/one-short budgets, cancellation/retry, immutable output,
ownership and concurrent scratch controls are separate from synthetic math.

Final-source regression evidence and measured costs are recorded with archived
logs and source hashes in
[the evidence manifest](../feedback/evidence/CSG-EXACT-SOURCE-JOIN-20261017/README.md).
Earlier phase/source evidence manifests describe their own historical source
epochs; their hashes are not rewritten to match this increment.

M0-M7 remain partial. Natural evolving boundary/inflow/receiver closure,
pointwise source alignment, practical certified execution, mixed native source
allocation/debits/quantization/residuals, grains/weathering/refinement, saved
activation and production byte lifecycle remain open. Actual ServerLevel/FULL,
render/reopen/long-flight updates/save-OOM and view32 at ~33.5m/s with 200-250
complete interactive visible fresh chunks/s are UNPROVED. The internal
playtest.10 artifact predates this work and is not rebuilt/deployed here.

## Performance Boundary

Final-source same-JVM 4 warmups / 8 samples, heights [2000,1572,1572,1000] at
x=-35,z=-46: median 4.6087ms, 9,537,360 allocated thread bytes, logical work
51,021 per four-cell request. Includes phase compilation, prepared source
geometry/integration, receipts and output; upstream history is precompiled.
The repeated height is part of this correctness workload, not a throughput
benchmark. There is no successful raw same-sample comparator: raw refuses the
negative phase. Therefore NO relative speedup claim is supported.

This is excessive cost for independent per-native-voxel execution. Allocated
thread bytes are not retained heap, peak memory or GC/frame-tail evidence.
Native storage/light/FULL/send/client/render/flight/save are excluded. Do not
reciprocate a local four-cell timing into complete visible chunks/s. Next
performance work must compile/reuse proven geometry and bound demand scratch;
it must not replace partial-volume sources with whole-column averages or
silently remove the exact fallback/positive tiny layers.
