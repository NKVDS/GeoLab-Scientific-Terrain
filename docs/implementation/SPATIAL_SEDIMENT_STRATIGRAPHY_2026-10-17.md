# Chronological PL Sediment Wedges

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17. Increment of [CSG migration](CAUSAL_MIGRATION_LEDGER_2026-10-15.md).
Restricted scientific discretization, explicitly selected and QA-only; NOT
production activation, natural-world validation or overall migration acceptance.

## Model And Actual Inputs

`SparseSpatialSedimentStratigraphy` consumes ONE completed geological parent
and its matching surface-first/snapshot-diffusion/coeval nodal strata program.
It cannot reconstruct layers from a homogeneous final inventory or borrow a
different support's history. The original scalar geometry/flux history is not
rerun or changed by this optional compilation.

Model: `chronological-pl-source-areal-sediment-wedges-v1`.
Executor: `original-basis-sparse-event-layer-query-v1`.

Surviving nodal layers are grouped by actual `(epoch, step, transfer kind)`;
the first accepted transfer index establishes chronology. An absent event at a
node has zero thickness. Each event's thickness, each source's solid/area and
mass/area are independently interpolated over the ORIGINAL PL triangles.
Chronological wedges stack above the actual final bedrock. The final packing
is the executed nodal packing; uniform porosity is NOT required. Source rock
structure records provenance, not aligned loose-sediment fabric.

This is a NEW lateral discretization, not an equivalent optimization or proof
that these continuous contacts are natural depositional surfaces. Grain
segregation, armoring, weathering, compaction history, hydraulic feedback and
adaptive contact refinement remain unsupported. Recipe/module identity records
the selection; old nodal-only and legacy entrypoints remain unchanged.

## Query And Ownership Contracts

- `column(x,z)`: canonical original triangle, raw barycentric source weights,
  ordered layer contacts and exposed solid/surface residuals. A negative raw
  basis weight refuses as `NONCONVEX_BASIS`; no clamped mixture/extrapolation.
- `slice(x,z,minY,maxY)`: a vertical slab at ONE point, entirely within sourced
  sediment. Each intersected layer is vertically homogeneous at that point.
  This is NOT a horizontal footprint or cube inventory.
- `inventory(rectangle)`: full vertical extent of each event. Analytic PL basis
  footprint integrals distribute each source's solid and mass. Actual final
  bulk/solid residuals remain exposed; there is no normalization.
- `footprintSlice(rectangle,minY,maxY)`: sediment intersection only. Observer
  law `conservative-full-or-horizontal-contact-sediment-slab-v1` accepts full
  event coverage, proven disjoint events, or partial events whose lower AND
  upper contacts are exactly horizontal at every contributing original node.
  The horizontal case multiplies each affine source integral by a constant
  clipped-height fraction; spatially varying source concentrations are retained.

The old exact-subset observer still refuses general partial clipping. With layer
thickness `H(x,z)` and source areal stock `S(x,z)`, a clipped layer's source
integral is `integral[S/H * clippedHeight]`; its concentration is in general
rational, not affine. Sloping contacts (including constant-thickness slopes),
variable thickness, pinch-out and even one-ULP nonhorizontal contacts refuse
partial clipping as `PARTIAL_HEIGHT_UNRESOLVED`. No horizontalization tolerance,
centre-point slab, corner average, whole-column mixture or full-layer linear
substitute is used. Unsupported support/work/structure limits return no result.
Existing joint/native refusal gates remain unchanged. A successful sediment
intersection does not resolve whole-cube rock/air/water ownership, native
material representation or publication authority.

An additive explicit `certifiedFootprintSlice` observer now integrates general
original-PL slopes, variable thickness, varying source concentration and
pinch-out with per-source outward enclosures under a declared numerical policy.
Exact binary-rational clipping, positive-series remainder bounds, interval
Bernstein scratch and output-width checks replace neither the scientific model
nor the old API. Exhaustion withholds the entire result. See
[derivation, implementation, evidence and performance problems](CERTIFIED_SPATIAL_SEDIMENT_SLABS_2026-10-17.md).
This observer is NOT used by native realization or production defaults.

Completed programs own the shared immutable final field and compact immutable
node/event/source data, not parent/solver/history/source callbacks. Compile and
query structure/work allowances, cancellation, deterministic retry and concurrent
read ownership are tested. These logical limits are NOT production byte bounds,
retained-heap bounds or wall-time guarantees. Point queries now admit each
bounding-box candidate BEFORE its barycentric test, sharing one counter across
the index recursion. The legacy unmetered lookup and canonical ordering stay
unchanged. The old point API accidentally ignored its candidate limit; this
budget defect is corrected, not described as a new physical model.

## Shared Selection And Saved Inputs

`Manifest.spatialStratifiedRecipe` / `prepareSpatialStratified` select the
actual nodal and spatial modules. `finish` compiles spatial strata under the
remaining combined allowance before optional final water; exhaustion returns
no completed program, never a nodal-only fallback. Disabled final water does
not disable historical source/evolution obligations.

Additive archive FORMAT4 has21 exact modules and explicit nodal/spatial limits.
FORMAT2 remains the legacy18-module layout; FORMAT3 remains the19-module nodal
layout. Decode performs no physics. `Inputs.prepare(support,liveExterior)`
dispatches the saved selected compiler; foreign modules/headers, truncation,
trailing bytes and missing live exterior refuse. No executable exterior,
publication evidence or player-world state is serialized.

## Verification Evidence

[Raw logs, source epochs and hashes](../feedback/evidence/CSG-SPATIAL-STRATA-20261017/README.md).

Focused expanded run: exit0/1m7s/8 tasks;40,693 spatial assertions,4,196 FORMAT4
assertions and4 separate-JVM comparisons. Independent oracles use original
triangle barycentric arithmetic and clipped-polygon shoelace centroids, not
production basis/inventory helpers. Interior/vertex/shared-edge points,
nonuniform packing, empty deposits, source/event identity, complete-support and
36-partition solid/mass/bulk closure are exercised. Whole-column homogeneous
negative controls differ by up to6.896010320423841E-5 solid-metres.

Cross-JVM checks compare actual4096 point columns/slabs, per-source footprint
inventories and finite water, not only identifiers. FORMAT2/3 regressions also
pass in the focused archive epoch. This is NOT actual ServerLevel/FULL,
player-world reopen or rendering evidence.

Two initial failures are retained: a test invented broad positive deposition
coverage; corrected to require actual positive observations. A wet positive's
three rainfall epochs reached the unclosed final exterior; the original is now
an explicit negative and a DIFFERENT declared rainfall(.25) is the positive.
The closure gate/tolerance was NOT weakened to admit the original experiment.

Candidate-cap focused run: exit0/1m/9 tasks;41,242 spatial assertions,1,250,735
spatial-index checks and11,743,250 reconstruction-work checks.65 of144 original
triangle interior probes examine multiple bounding-box candidates. Exact and
one-short candidate budgets, early callback refusal and shared slice admission
pass; unbounded/metered basis records remain identical. FORMAT4 actual-result
cross-JVM reconstruction also passes. Corrected-source full regression passes
exit0/4m9s/57 tasks, including native water151,644, dry storage46,183,664 and
threaded-light166 checks. The earlier57-task/5m6s broad pass is a separate epoch.
The capped-final source epoch's internal product SHA256
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`
matches the native launch marker;4,298,098 bytes,19 spatial classes and zero
QA/test leaks across330 nonproduct class prefixes. It is NOT deployed.

Partial-height focused epoch: `verifyCausalSpatialStratigraphy` passes
exit0/24s/5 actionable tasks,41,821 spatial checks; combined compilation work
51,987. Actual accepted-history fixtures exercise full/disjoint queries,
conservative partial refusal, exact/one-short work limits, structural caps,
cancellation/retry and concurrent immutable reads. Separate synthetic fixtures
use reflection to construct private programs with analytically known horizontal
contacts and varying affine source concentrations: independent rectangle
integrals, six-slab bulk/solid/mass closure and sloping/thinning/pinch-out/one-ULP
negative controls pass. Marker explicitly states `synthetic_kernel=true`,
`accepted_history=false`, `native=false`; it is mathematical-kernel evidence,
not accepted geological history or natural depositional validation. This epoch
compiled production/test classes and ran the focused task only; archive,
cross-JVM and broad/native regressions above belong to earlier epochs. No new
JAR was built, deployed or installed for these source changes.

## Performance And Remaining Gates

Later shared-geometry/atomic-height-batch source and integer-directed endpoint
rounding pass the broader47-task pure/detached regression (1m21s):9,463 kernel,
42,137 spatial,4,196 FORMAT4 and4 cross-JVM comparisons including actual batches.
Same-JAR single-query reference/candidate median69.7541 ->26.84685ms and
88,677,784 ->25,878,536 allocated thread bytes. Eight optimized singles vs batch:
74.9464 ->69.4064ms /49,261,392 ->43,734,160 bytes. Still a PRODUCTION BLOCKER,
not a per-voxel runtime or complete-visible chunk-rate measurement. No native
launch/JAR rebuild/install. [Contracts, controls and remaining cost](CERTIFIED_SPATIAL_SEDIMENT_SLABS_2026-10-17.md#shared-geometry-and-atomic-height-batches).

Expanded focused spatial-only compile: three warmups/eight samples,
0.4937..0.6779ms, median0.54765ms; median1,909,576 current-thread allocated
bytes. Excludes parent/nodal compilation, native/light/FULL/client and retained
heap. No equivalent-model speedup or complete-visible chunk rate is measured.
The additional ~1.91MB allocation is a cost, not a performance success claim.
Final corrected broad epoch spatial-only median0.429ms/1,909,576 thread bytes;
existing nodal compile14.5135ms/16,267,260 thread bytes and detached four-section
batch5.44585ms/13,481,000 thread bytes. These measure different scopes, not
composable throughput or cross-epoch speed ratios. See the evidence index.

Production-cost partial-height integration and joint mixed-cell representation,
grain/weathering/refinement, natural evolving support/exterior input/receiver
closure, saved executable activation, byte-bounded transactional lifecycle and
actual FULL/world-reopen/client-flight acceptance remain. M0-M7 stay partial.
200-250 complete interactive VISIBLE fresh chunks/s and frame-tail/save-OOM
acceptance remain unmet/unproven. No installed package/player save/assets,
launcher/JVM/heap/pool/defaults, commit/push or desktop control changed.
