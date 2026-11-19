# Primal Stream Routes Versus Cotangent Diffusion Faces

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: explicit QA scientific-model extension, not a production default,
natural exterior closure, persistence implementation or gameplay acceptance.
M0-M7/full migration remain PARTIAL; goal ACTIVE.

Subsequent migration: [explicit FORMAT6 reconstruction](PRIMAL_ROUTING_ARCHIVE_2026-10-18.md)
now persists this routing selection and rebuilds it across JVMs. Archive absence
below describes this original routing milestone, not the later archive state.
Complete saved physical components/world activation remain unimplemented.

## Reproduced Blocker

Extending the existing geological/three-epoch stock-trace declaration to an
output request `Bounds(-48,-48,192,64)` executes a real finite laboratory history
on189 nodes/336 original triangles. The original exact final roof has two
minimum regions and one merge region. Old finite allocation refuses
`SADDLE_RECEIVER_UNRESOLVED` (work25402). This is a VALID refusal: the merge's
local retained water cannot be allocated below its saddle without receivers.
Do not replace it with equal shares or a global horizontal waterline.

The localized retained stocks include merge-owned water at original coordinates
`(-32,32)`, `(160,-32)`, `(32,-32)`, `(96,32)`, collectively about256m3, in addition
to the two true minima. Source history retains water at discrete graph sinks;
these positions are not all minima on the original triangle-edge graph.

Cause in `NaturalSparseParentPlan.build` / `SparseLandscapeEvolution.flow`:

1. Square-centre triangles have positive cotangent diffusion conductance on
   corner-centre edges; corner-corner edges have zero conductance.
2. The historical mesh omits zero-conductance diffusion faces, correctly for
   that diffusion discretization.
3. Stream descent also uses ONLY those diffusion faces. A node can have no
   lower diagonal neighbour while possessing a lower cardinal triangle
   neighbour. It becomes an artificial graph sink, accumulating history water.
4. Exact final hydraulics uses original triangle adjacency, not that reduced
   diffusion graph. The history and hydraulic topology disagree. The downstream
   refusal exposes this mismatch rather than causing it.

This is evidence against treating the old retained inventory's node positions
as already resolved final physical receivers. It is not evidence that every
unknown saddle can be resolved by changing adjacency.

## Explicit New Route

```text
scientific model: causal-shared-primal-routing-stock-wedges-component-v1
routing module:  primal-triangle-edge-stream-routing-v1
entry point:     CausalRockComponentCompiler.preparePrimalSpatialStock
parent route:    NaturalSparseParentPlan.compileGeologicalPrimalRouting
```

`Mesh.routingOnlyEdges` describes additional GEOMETRIC descent opportunities,
without a fabricated diffusion face width. It is immutable/canonically ordered;
unknown endpoints, duplicate pairs and inconsistent distances refuse. Existing
eight-argument Mesh constructors select an empty list and retain original mesh
fingerprint arithmetic; legacy methods never silently enable new routing.

Stream descent includes all original corner-centre plus cardinal triangle edges.
Positive-slope selection and stable node/port tie-breaking remain explicit.
Diffusion/CFL continue to use ONLY original positive cotangent faces, retaining
their exact conductances and calculation order. No positive diffusion width is
invented for a zero-cotangent edge. This is a different discrete stream model,
NOT an algebraically equivalent optimization and NOT full continuous hydraulic
or geomorphic science. Historical erosion/deposition, sources and water shares
may change; model/module/mesh/program identities distinguish them.

For nx*nz square cells, combined diffusion+routing edge cardinality is exactly
`6*nx*nz+nx+nz`. New parent execution admits it BEFORE source reads/mesh arrays;
solver admits combined count before topology arrays. Reconstruction independently
requires each additional edge to belong to the original triangulation and the
union to cover every triangle edge. Legacy conductance checks remain unchanged.

Shared-recipe validation requires the actual new model AND routing module.
Old models cannot smuggle in this module; the new model cannot omit it. Source
stock tracing, conservative roof and source receipt logic remain unchanged, but
consume this newly executed history. No archive format/world selector added;
FORMAT2-5 retain their old dispatch. Saving the new selection remains a gate.

## Verification And Scope

`verifyCausalMultiBasinHistory` retains the original rejection as a regression
control and executes the new strong-incision, multiple-substep history. Its
exact final forest has3 regions/2 positive pools; allocation work139437. Original
graph sublevel flooding plus independent rational polygon integrals enclose each
pool's original stock and agree with face-bound endpoint observations.

Independent source-by-source terminal tracing constructs adjacency directly from
original triangles, not solver routing arrays. It verifies actual accepted
single-step epochs in a SEPARATE lower-erodibility control. The original strong
case is retained unchanged: its intermediate substeps are NOT certified by
pretending final epoch state describes each substep. Positive partial sediment
integrals from BOTH actual pools match same-footprint source receipts; no
whole-column substitute. Exact/one-short late batch budgets, cancellation and
concurrent allocation scratch are checked.

Positive-diffusion control uses nonuniform actual sediment, not disabled
diffusion: old/new nodes, transfers, solid and water balances match bit for bit.
The mesh identities still differ. Combined cap before source and a genuine
UNKNOWN exterior test prevent the new adjacency from manufacturing natural
boundary evidence or falling back to laboratory walls.

Corrected dedicated production candidate: exit0/48s/8 actionable tasks
(6 executed,2 up-to-date),4263 new checks plus old evolution/reconstruction/stock
controls. Two additional final negative controls were then added; frozen-source
matrix completed exit0/6m13s:79 distinct verification tasks plus diagnostic,
88 actionable tasks (85 executed,3 up-to-date),4265 new checks. All seven frozen
source/build hashes and unchanged internal JAR were verified at completion.
The diagnostic's original bit-cap refusal is an expected negative control.
Broad-JVM timing samples are separate from the dedicated measurements below.
Evidence/index:
[CSG-PRIMAL-ROUTING](../feedback/evidence/CSG-PRIMAL-ROUTING-20261018/README.md).

Failed trials are retained: original topology refusal; test compilation errors
(package-private triangle helper, missing double fraction conversion, wrong
ledger accessor); invalid one-step assumption on the strong adaptive history.
Only test APIs/oracle scope were corrected for those last two failures; no
scientific tolerance or production solver budget relaxed.

## Performance: Still A Blocker

Dedicated SAME JVM,4 warmups/8 samples. Geology is precompiled; stage0 DOES
execute the three-epoch history/component, and stage1 DOES reconstruct exact
conservative sources/roof and solve both pools. Stage2 prepares/queries two1x1
footprints with two partial source-bearing slabs each. Medians:

| Scope | ms | Cumulative current-thread bytes |
| --- | --- | --- |
| Component preparation/finish | 45.02285 | 143044176 |
| Conservative roof/domain/forest/storage/allocation | 141.08580 | 55615696 |
| Two prepared partial source footprint queries | 10.96420 | 18050640 |
| Samplewise total | 197.98800 | 216710424 |

The total is the median of each sample's TOTAL, not the sum of stage medians.
~216.71MB is cumulative allocation, NOT retained heap. Old model has no successful
allocation for this SAME input; no speedup ratio exists. These costs exclude
geology compilation, natural exterior closure, all chunk columns, native blocks,
light/FULL/client/send/save/reopen. Do not divide footprint/region area by these
times to advertise complete chunks/s. New graph has more descent edges and
changes science; there is no free-performance claim. Existing exact integration
and history/evidence allocations remain serious hotspots.

## Remaining Gates

Actual multi-basin finite laboratory history is now exercised, not only injected
private mathematical domains. This does NOT solve changing-bed natural support,
external hydraulic inputs, insufficient-saddle receivers, losses/transients,
canonical global debits/water sources, native mixed cells/residual policies,
grain/weathering/refinement, saved selection/world dispatch, byte admission/
unload/retained lifecycle or actual ServerLevel/light/FULL/render/reopen tests.
The repeated per-footprint forest walk is still present and unoptimized.

No JAR rebuilt/installed, player saves/launcher/JVM/heap/pool/default/assets
changed, desktop operated, new agents spawned, commit or push performed.
Invisible ground/stutters/stale long-flight updates/save-OOM remain unproved.
View32/firework33.5m/s/200-250 complete interactive visible fresh chunks/s remains
unmeasured/unachieved. Full goal cannot close on this evidence.
