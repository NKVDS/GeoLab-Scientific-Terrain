# Exact source intersections with the selected occupied substrate

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-18. M0-M7 PARTIAL; goal ACTIVE. Explicit selected-owner observer,
not a native mixed-cell implementation or a production world executor.
Installed JAR, defaults, launcher, player saves and JVM settings unchanged.

## Implemented contract

`Program.conservativeJointCellsWithPartitionedRock(x,z,heights,limits,refinement)`
uses execution identity
`joint-selected-stock-roof-intersected-rock-sources-v1`. The historical default,
reference and homogeneous-cut routes retain their execution identities and
source semantics. This is not another historical terrain V2/V3/V4.

The current private graph owner prepares ONE actual demand-source footprint,
binds its finite-water allocation, integrates its sediment and phase geometry,
then partitions the original geological source cube. Each source subbox is
intersected with the SAME footprint's substrate. Whole-cube source fractions
are NOT multiplied by the total substrate volume: source geometry and the
erosional cut can be correlated.

`Footprint.measureSubstrateBoxes` reclips the original exact affine bed-contact
polygons in XZ, carrying their original heights. For each source box it
integrates `clamp(bed-minY,0,maxY-minY)` exactly. It does not sample corners,
refit a bed, use the projected historical surface, or extrapolate beyond the
prepared support. Exact covered area and substrate-in-box bounds are checked.
All box outputs are immutable and returned together or not at all.

`SparseOccupiedRockMeasure` measures the full requested cube independently of
its geological leaves, then the resolved and unresolved source subboxes. Exact
resolved occupied bulk plus exact unknown occupied bulk MUST equal that
independent full-box substrate volume. Each resolved portion uses its own
binary porosity and grain density for solid, pore and mass. Unknown occupied
volume has no invented mass. The selected carrier additionally reconciles
history, footprint identity and the already-observed cell substrate volume.

`allOccupiedSourcesResolved()` means no OCCUPIED substrate source is unknown;
it does not assert that every geological source in the whole original cube
was resolved. An unknown source wholly outside the substrate may contribute
zero occupied volume. Positive occupied thermal/curved/transformed uncertainty
is retained. No tolerance, precision cap or scientific approval was weakened.

Source-depth, refinement depth/leaf, rational-bit, per-cell component and shared
work admission remain explicit. Positive occupied resolved AND unresolved
leaves count toward the selected component cap. Work exhaustion withholds the
whole query batch. Cancellation is checked through geometry, arithmetic and
final ownership. No global cache or mutable solver escapes in the result.

## Authority boundaries

Private `PartitionedIntact` binds the selected program, rock query, source
partition and footprint. Complete occupied-source accounting can discharge
`MIXED_ROCK_SOURCE` / `INTACT_ROCK_UNRESOLVED`, but cannot manufacture a
homogeneous native RockCube. `MIXED_NATIVE_REPRESENTATION` remains when there is
no native whole-cube proof. Sediment/grain/native allocation obligations also
remain. There is no global stock debit, whole-history rock-mass proof, native
quantization, fluid-dynamics conservation or publication authority.

`ScientificNativeChunkFill` still dispatches the old HornPeak/V4 heightfield
bridge. The detached native adapters still refuse heterogeneous cells; they
do not automatically consume this observer. Full migration is NOT complete.

## Independent controls and preserved failures

The synthetic kernel uses bed `y=x` in a unit footprint. Independent
BigDecimal positive-part antiderivatives evaluate each box, including vertical
clipping. Thin bodies use endpoints .125/.25, .2/.3 and .2/nextUp(.2). Their
occupied body volume is `(b^2-a^2)/2`, explicitly different from `(b-a)/2`.
Independent binary-density/porosity arithmetic checks every source's mass.
Adjacent-double positive material is not dropped. Empty substrate and positive
unresolved substrate are distinct controls. Foreign boxes, poisoned oversized
lists, exact/one-short work, cancellation/retry, concurrency and immutable
results are covered.

Actual selected-owner tests retain the original wet folded history and add a
SEPARATE dry flat history control. Every source box is compared against a
fresh original footprint preparation plus the preexisting contact-slab
measurement, not merely the new reclip operation. Tests also cover independent
whole-cell closure, history/refinement identities, unsourced depth, insufficient
refinement, cap refusal, reversed demand, concurrency and immutable ownership.

Preserved failed runs are in the evidence directory. Their interpretation:

- Initial expectations incorrectly required both cut and deep cells in the
  original folded history to have resolved heterogeneous occupied sources.
  Actual inverse-fold/history coordinates must be considered; absence cannot
  be attributed solely to erosion. Positive original thermal uncertainty stays.
- Raising the intrusion top by64m violated the existing P1 scientific gate:
  `P1 cannot close roof-cutting or vertically accommodating intrusions`.
  That gate remains unchanged. The extra flat fixture uses exactly the
  declared paleo-surface minus stripping thickness (1600.5m).
- The extra flat WET control refused `ALLOCATION_BOUNDARY_UNKNOWN`. No receiver
  or impermeable wall was fabricated to pass it. Rainfall0 is an explicitly
  different dry control, not an optimization or fallback for the wet history.
- `focused-final.log` records a sandbox-denied Gradle cache lock before any
  verifier ran. `focused-final-approved.log` is the subsequent approved offline
  execution; no client assets were downloaded.

Final focused run: exit0/22s,9 actionable tasks(6 executed,3 up-to-date).
Kernel168, selected joint10,907, selected partition109, conservative phase54
and basin phase444 checks pass. Actual original wet/folded and separate
dry/flat controls respectively compare23 and68 independent source clips.

## Frozen verification epoch

Evidence: `../feedback/evidence/CSG-OCCUPIED-SOURCE-20261018/`.
Preregistered matrix: previous106 migration verifiers plus
`verifySparseOccupiedRockMeasure`;107 DISTINCT names, plus the original
`probeConservativeSourceIntegration`. This is the named migration matrix,
not a claim that every task in the entire repository is included.

Frozen before inventory contains968 paths in total: ALL files under src plus
the three root Gradle/config files. Historical artifact baseline contains the
playtest.10 JAR and three historical FORMAT10 golden archives. Broad/native execution and
after-inventory reconciliation are PENDING at initial document creation.
Final evidence must replace this paragraph before this epoch is called verified.

## Cost scope and unfinished work

Focused final warm samples, four warmups/eight measurements, ONE actual partial
cell, original history precompiled:

- Wet/folded: ns [689500,688300,692500,685400,729700,670800,697200,716700];
  cumulative thread bytes945,816 per query; logical work9746.
- Separate dry/flat: ns [1263300,1166100,1326400,1248300,1208900,1175500,
  1205500,1176000]; cumulative thread bytes2,650,760 (one sample2,651,072);
  logical work27248.

Scope includes footprint preparation, finite-water binding, sediment and phase
queries, source partition and exact occupied intersections. It excludes
upstream history compilation, native writes, light/FULL, transport, rendering,
live retained heap, GC and save/reopen. These are new capabilities with
different source products, NOT an equivalent speedup comparison. Cumulative
thread bytes are not retained heap. Per-cell allocation is a serious remaining
production-cost problem. No complete-chunk rate can be inferred.

Still required: general thermal/curved/accommodation source-correlated closure;
mixed-source/phase native quantization with explicit residuals and durable
attribution; sediment grains/packing/weathering/transient constraints; canonical
world component registry/global debits and spatial water provenance;
whole-history spatial rock mass; natural evolving exterior/inflow/receiver/
leakage closure; complete saved-world dispatch, byte admission and lifecycle;
selected ServerLevel/light/FULL/render/save/reopen and controlled cold/warm,
frame-tail and retained-memory measurements. Invisible ground, stale fireworks,
severe stutter and save OOM are NOT proved fixed. User target200-250 complete
interactive visible fresh chunks/s remains UNMEASURED/UNMET.
