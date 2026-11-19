# Complete Dual Geometry and Executed Finite Inventory

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Date: 2026-10-17, Asia/Shanghai. Status: isolated constructive/physical QA;
NOT production routing, natural hydraulic closure, deployment or M0-M7 acceptance.
Extends [fixed-bed routed discovery](FIXED_BED_NATURAL_ROUTE_CLOSURE_2026-10-17.md).

## Scientific Contract

The discovered square-centre routed graph owns COMPLETE barycentric dual
control volumes. A rectangular primal reconstruction would truncate their
rainfall areas and/or invent unsupported triangles. Its disk/control-area/
cotangent/history checks must not be bypassed to accept this support.

`CausalFixedBedGeometry` instead constructs each selected node's complete dual
cell from the ORIGINAL global square-centre primal triangles. The bed is that
original piecewise-linear (PL) surface, NOT new analytical height evaluations
at subdivision nodes. Corner/centre cells respectively own 16/8 pieces and
`2*s*s/3` / `s*s/3` area. Each CCW piece owns `s*s/24` square metres.

- `VertexKey(xTwelfths,zTwelfths)` represents original corners, centres,
  edge midpoints and triangle centroids exactly on an integer lattice.
  Each derived bed height averages its canonical 1/2/3 real source vertices.
- Every original owner and source node must lie within actual declared
  geological support. Unsupported/extreme coordinates refuse before transform.
- Shared reversed edges, positive exact piece area, edge connectivity, boundary
  in/out degree, outer/hole orientation, signed area and Euler characteristic
  are checked. Holes remain missing support; disconnected/pinched supports
  refuse. No enclosing rectangle or synthetic closure wall is introduced.
- `SparseHistoryReconstruction.fixedDualGeometryField` accepts only the typed
  constructive output and builds the existing indexed bed-only `FrozenField`.
  Sediment/mobile/retained-water densities are ZERO. It is NOT a `Frozen`
  executed-history reconstruction. Existing `freeze` scientific checks remain.

Model/executor: `causal-fixed-bed-barycentric-dual-geometry-v1` /
`integer-twelfths-full-dual-subdivision-v1`.

## Actual History to Water Consumer

`CausalFixedBedRunoffHistory.execute` binds actual geology, forcing, ordered
history, spacing, discovered component and its constructed geometry. Climate
changes require a correctly rebound component, not merely matching heights.

It constructs the actual full-area nodal mesh and all real internal routing
edges, then runs the EXISTING `SparseLandscapeEvolution.evolve`. Its no-flux
historical faces follow all-neighbour routed closure under admitted invariant
bare-bed conditions: active diffusion/erosion/transport cannot change bed,
initial stock is bare, and no water-head feedback is modeled. These are not
physical final-water walls. Changing beds cannot acquire this producer's proof.

Only after COMPLETE execution does it detach the real finite retained volumes
onto the exact ORIGINAL vertices in the subdivision. Unchanged bed bits,
absence of sediment/mobile stock, valid original-node basis, nonnegative
finite inventory, no boundary water imports/exports and ledger parity are
required. No rainfall rate is multiplied into an invented water receipt.

The private-constructor `History` owns immutable geometry, finite vertex stock,
the actual water ledger and source/execution identifiers. It retains no source
program, declaration, mesh, executed result, epoch arrays or solver scratch.
One bounded allowance covers mesh construction, reserved original executor
maximum work, actual execution and detachment. It never rewrites the supplied
plan to fit a budget. UNKNOWN exposes no partial usable history.

Model/executor: `causal-fixed-bed-executed-runoff-inventory-v1` /
`full-dual-route-history-to-original-vertices-v1`.

`SparseFinalHydrology.solveFixedBedInventory` shares the existing lower-star,
triangle-hypsometry, shoreline and finite-ledger solver. It has NO receipt,
hydraulic-boundary or outlet arguments. Every actual exterior ring edge,
including holes, remains unwitnessed. Positive stock beyond its bed-defined
capacity refuses `BOUNDARY_UNKNOWN`; a flat component cannot store positive
water by treating its routed cut as a wall.

COMPLETE here means only CONDITIONAL equilibrium of this exact finite input
inventory on this exact PL bed. Even a lake below the whole cut does not prove
absence of hydraulic input from neighbouring catchments, backwater, leakage,
transient head or whole-world source closure. The returned detail/model limits
explicitly state this exclusion. No native/publication authority is exposed.
Repeated/concurrent solves are deterministic observations of the same account,
not transferable receipts or a world-wide exactly-once account store.

The legacy `solveBound` mesh/plan/execution/frozen binding and receipt-replay
checks remain. Its vertex list still references actual `NodeState` objects via
a package-local read-only bed interface; it does not allocate a new per-node
adapter record. Only the new dual route creates its own bed-only vertices.

## Floating-Point Refusal Found and Corrected

Actual low-rain regression: rainfall `0.0001 m/year`, finite stock
`3.0694400000000006 m3`. The old inversion stalled at adjacent representable
heads `1568.5899253455432` / `1568.5899253455434`. Its local tolerance was
`6.289836065573771E-13 m3` after dividing the allowance among many empty tree
nodes; observed lower-end volume was `3.069439999998651 m3`. Repeating the same
endpoint could never satisfy that local numerical target.

The scientific requested GLOBAL tolerance remains
`relativeTolerance * max(1, totalFiniteInput)`, about `3.06944E-10 m3` here.
Only at arithmetic stagnation does inversion test both adjacent endpoints and
select the smaller residual. It can use this unchanged global allowance, and
the completed full sum of actual stored/exported volumes MUST still pass the
original global conservation gate. No reservoir, source or residual correction
is added. A set of local acceptances cannot bypass the final aggregate check.

Observed final low-rain residual: `1.3495871087343403E-12 m3`. A deliberately
unrepresentable `1E-16` relative request still returns `HEAD_UNRESOLVED`, with
the adjacent heads/nearest volume/local/global limits in its diagnostic.
Finite iteration limits, physical boundary limits and budgets still apply.
Previously successful ordinary cases use the same numerical path; formerly
over-rejected representability cases may now complete within their ORIGINAL
physical tolerance. This is a convergence bug fix, not a new terrain model.

## Verification

`verifyCausalFixedBedGeometry`: **65,724 checks**. Real sourced geology,
141 complete cells, 985 geometric vertices, 1,744 triangles, one boundary ring,
`18,602.666666666668 m2`, 166,500 logical work. Independent original-primal PL
height/area/volume oracles, six-subtriangle water-capacity conservation, true
holes, footprints, negative/non-power-of-two coordinates, ownership, foreign
inputs, budgets and observed internal cancellation all pass.

`verifyCausalFixedBedRunoffHistory`: **93,810 checks**. Same actual component,
two ordered epochs, finite retained stock `306.944 m3`, one positive unwalled
lake. History consumes 21,628 logical work; final finite-water solver 101,867.

- Independent full-control-area rainfall, runoff and ordered duration/multiplier
  integration, original sink placement and zero duplicated field stock.
- Independent sorted-height analytical triangle storage at several rainfall
  amounts, actual shoreline volumes and every piece's wet/dry bed observation.
- Zero rain, flat open bed, actual overflow refusal, foreign forcing/geology/
  lattice/unsigned geometry, each work/structure/head admission and impossible
  global precision. UNKNOWN offers no final lake/partial approval.
- Same-component alternate seeds, repeat/concurrent observation and detached
  immutable deep ownership. Early/middle/late cancellation uses ACTUALLY
  observed 943 history and 75,727 water checkpoints, followed by clean retries.

The first history test had an unjustified `>1000` checkpoint-count assumption;
it was corrected to require distinct observed early/middle/late sites and to
report counts. Physical conditions were not altered. The expanded climate
matrix then exposed the real floating-point defect above; its failure and
diagnostic logs are preserved, not replaced by a larger iteration allowance.

Final same-source offline combined/native run: **exit 0, 3m8s, 35 Gradle
tasks**. Besides the new tests it covers both shared manifest archive modes,
dry declaration/dense program, shared rock component/evolution/water, fixed-bed
wet program, hydrology/scalar/terminal transfer, landscape/chronology,
reconstruction/work/spatial index/parent, architecture/work graph/cancellation
and actual packaged native storage/light/origin/section regressions. Native
storage passes **46,183,664 checks** across 18 chunks and both palettes, with
actual async Anvil close/reopen, heightmaps and high-Y edits. It remains a
detached fixture, not ServerLevel/FULL or world reopen.

Internal JAR: `build/libs/geolab-0.3.8-playtest.10.jar`, SHA256
`3ac11d3db8ced496383abcb284581930d7f0259958fd1aa2e67d4b2b1fcc5bf5`.
Independent ZIP readback finds all 16 geometry and seven runoff-history
product/nested classes, no QA/test companion payload; hash matches the native
launch marker. This still has `.10` metadata and is NOT the installed immutable
playtest.10. No deployment or graphical runtime claim.

All eight raw logs were copied and SHA256-compared with their originals,
including the failed checkpoint assumption, real low-head failure, diagnostic,
corrected rounds and final native log. Known OSHI/WMI/Perflib diagnostics are
nonfatal; corrupt origin-deserialization refusals are intentional negative
cases. No registry/system repair was attempted.
All invoked Gradle sessions reached terminal exit status. An optional system
process census via `Get-CimInstance Win32_Process` returned `拒绝访问` and was
not used to claim absence of unrelated Java processes. No elevated census was
needed to establish the completed command/test results.
Raw evidence location: [CSG-DUAL-WATER-20261017](../feedback/evidence/CSG-DUAL-WATER-20261017/).

## Source Identity

| Source | SHA256 |
| --- | --- |
| `CausalFixedBedCatchments.java` | `43bd440e0009ac46fc0ee85f94bfecf4d38cce5d8c7dcf97fc876af79eaf1f8b` |
| `CausalFixedBedGeometry.java` | `edf321093c30112b6dcc3269984d8fc101f0481539a4e6961034a3f5cbfb8542` |
| `CausalFixedBedRunoffHistory.java` | `a2363628c47ed0d9ece8551825f6ec6bc39249be37b198f5bfaf86b8bea6032b` |
| `SparseHistoryReconstruction.java` | `5aba5bcfdcaacecd1cb7cf20c686be35f879f93dd3973b8ee916d6cb12c5eafc` |
| `SparseFinalHydrology.java` | `3c4a9fcedab7bc1df459be078b34e8a813d4dd687b2d4bf89aea60a75e25fb34` |
| `SparseLandscapeEvolution.java` | `bb863c757fdcfedc5e43e8795a5e3efcd132f8d61b0a105cf4fec77d7648a72d` |
| `CausalFixedBedGeometryTest.java` | `7ff4e9869278f93f089474699066d27950bf8fa7d9da1bf59cad2a6a182c99f5` |
| `CausalFixedBedRunoffHistoryTest.java` | `a0b2d401340d161cc076ab876a1861e47370617f752eae5ba6e9695349319d79` |

Older documents' hashes remain historical receipts, not current source hashes.

## Remaining Migration and Performance

This removes the full-dual geometry/finite-inventory consumer gap. It does NOT
close natural evolving history, coupled overlapping components, exterior
hydraulic supply/spill receivers, grain/weathering/refinement, saved executable
boundary/activation dispatch, bounded transactional world ownership, wet native
realization, ServerLevel/FULL/world reopen or client acceptance. M0-M7 remain
partial; the goal must not be marked complete on this fixture's success.

The constructive subdivision has real cost: 1,744 triangles for 141 original
control nodes. Logical-work counts are not elapsed speedups and cannot be
converted into whole MC chunks/s. The numerical fix avoids futile repeated
endpoint probes, but no production cold-planner speedup has been measured.
The 200-250 complete interactive VISIBLE fresh chunks/s target, sustained
33.5-block/s flight with view distance32, frame tails, retained heap and save
OOM acceptance remain unproven/unmet. This run's legacy cold-halo diagnostic
is **8,730.0835ms**, versus a distinct warm native observation of 16.1877ms
excluding halo preparation. These are different stages, not a speedup pair.
Cross-run noise versus older 9,190.0282ms does not establish an improvement
caused by this change. Existing cold legacy planning remains the bottleneck.

All runs use cached MC/NeoForge artifacts and offline Gradle with
`-x createMinecraftArtifacts -x downloadAssets`. No client assets, installed
JAR, player save, launcher/JVM/heap/pool, commit or push changed.
