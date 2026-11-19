# Same-Bed Joint Phase Cut Cells

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17. Model `final-pl-joint-phase-cut-cells-v1`.
Status: completed isolated physical-occupancy prerequisite, NOT completed M5,
native wet terrain, production activation or overall migration acceptance.
Predecessor: [finite-water intents/native layer](FINITE_WATER_VOXEL_NATIVE_LAYER_2026-10-17.md).

Later explicit [exact original-contact observer](CERTIFIED_PHASE_CONTACTS_2026-10-17.md)
proves a nonnegative partition for an actual legacy-negative case and retains
signed/absolute contact projection diagnostics. It does NOT replace this raw
observer, resolve source/native obligations or establish production performance.

## Physical Contract

`SparseFinalPhaseColumnPlan.compile(Result,x,z,Limits)` requires COMPLETE final
hydrology. The same retained final FrozenField supplies clipped original-triangle
bedrock and final surface, while the Result supplies actual triangle/lake/head
assignment. No independent dry roof, centre-height replacement or lake-wide
inventory credit is permitted. Result/final-geometry/local coordinates bind the
private-constructor immutable Plan. Water UNKNOWN is not interpreted as dry.

For each positive-area clipped polygon P and integer cube elevation y:

```text
B(P,h,y) = integral_P clamp(h(x,z)-y,0,1) dA
rock    = B(P,bedrock,y)
sediment= B(P,surface,y) - B(P,bedrock,y)
water   = integral_(P intersect surface<=actual_head)
          [clamp(actual_head-y,0,1)-clamp(surface-y,0,1)] dA
air     = covered_area - rock - sediment - water
```

Integration uses actual affine triangle fragments clipped at y/y+1/head, not
point tests or quadrature sampling. Each lake retains a separate per-cube volume
entry. Raw floating-point results are retained; no normalization, negative-volume
clamp, sediment trimming, lake inflation or finite-stock top-up occurs. Admission
checks use absolute1e-9 geometry/volume tolerance, not interval arithmetic proof.
Column water integrates `head-surface` relative to head rather than subtracting
two large absolute-height integrals. Complete-column rock is geometric bulk from
native MIN_Y, not a claim of geological provenance below minimum sourced depth.

Column accounting retains sediment bulk and independently integrated solid
inventory. A cube reports bulk occupancy, NOT per-cube sediment solid, pores,
grain sizes, density or mass. Rock bulk can contain rock pores. No pore-water
stock is invented; standing water is external to the final sediment surface.
Mobile/export particles remain in their existing separate physical ledgers and
are not silently converted into terrain. Geometry does not resolve their fate.

Original-triangle extrema, not rounded clipped heights, prove full phases.
Mixed cells remain mixed, even when the centre lies inside water or sediment.
Equal heads belonging to two actual lakes do not make one uniform water phase.
Natural input[-1500,4000] and native storage[-2048,6144) remain distinct.

## Compiled Pure Intervals

One column compiles at most four disjoint conservative half-open ranges:

```text
ROCK:     [native_min, floor(min original bed))
SEDIMENT: [ceil(max original bed), floor(min original surface))
WATER:    [ceil(max original surface), floor(common actual head))
          only if EVERY patch belongs to the SAME lake/head
AIR:      [ceil(max(original surface,actual heads)), native_max_exclusive)
```

Empty ranges are absent. This is a bounded run program, not8192 retained cube
objects. Pure queries use preintegrated polygon area; mixed/boundary queries
still execute original polygon clipping. A package-local clipped reference is
retained for verification, not a runtime option or replacement scientific model.
For the controlled fixtures every output Cube is record-equal, including raw
floating-point volumes/maps/phase labels, to the reference across full height.

These ranges prove occupancy only. A ROCK range does not prove one lithology or
orientation through all8192 metres. Native layer filling cannot use it to erase
geological contacts, sediment structure, water provenance or player edits.

## Ownership And Chunk Admission

- Plan retains only local immutable clipped geometry, heads, interval metadata,
  physical accounting and identity strings; no hydrology Result, FrozenField,
  Mesh, executed history, mutable solver or work counter escapes.
- One column allowance includes indexed candidate traversal/sorting, clipping,
  integration, pure-interval compilation and ownership. Candidate admission
  happens BEFORE adding a candidate to retained scratch, including tangencies.
- `compileChunk` returns a private-constructor immutable256-column ChunkPlan.
  One candidate/work allowance covers ALL256 columns, child work and final
  ownership; each child receives only the remaining allowance. Failure in the
  last column or final copy yields no partial chunk. Logical allowances do NOT
  establish retained-byte, allocation-rate or elapsed-time bounds.
- `CausalRockWaterCompiler.Program.phaseColumn/phaseChunk` additionally check
  declared output, distinct from physical parent support. The existing output
  point guards are outside the geometric work count. Queries are duplicate
  observations, not debits from a mutable whole-lake/material stock account.
- Cancellation propagates before/during/after actual work. Completed queries
  share no mutable spending/cancellation state. Retrying returns identical data.
- `publicationAuthorized`, `nativeBlockQuantizationPerformed` and
  `grainOrMaterialIdentityResolved` remain false. No native storage is accepted
  or mutated by this compiler.

## Direct Verification

- `verifySparseFinalPhaseColumnPlan`:73,153 checks in the current focused run.
  Flat sediment/water partial caps; porosity-solid/bulk separation; dry and full
  water; every cube through full native height at datums-1500,-32,1600,3990;
  analytical sloped bowl with sediment0/.125/1.5 and three water levels at three
  datums; distinct equal-head lakes in one footprint; independent existing-field
  and hydrology-footprint integrals; exact budgets, early/middle/late cancellation,
  immutable/deep ownership and concurrent queries.
- Independent quarter-bowl oracle uses `bed=4*max(u,v)` on[0,1]^2 and positive
  depth integral `V(h)=0` below0, `h^3/48` below4, `h-8/3` above4. Cube cuts
  are differences of this analytic primitive, not production clipping replay.
- `verifyCausalRockWater`:39,212 checks in the focused run. Positive sourced
  incision/deposition remains present. All4096 output footprints independently
  close rock/sediment/solid/air;64 columns are sliced through all nontrivial
  elevations, yielding725 mixed cubes. Joint water6774.174931371696m3 agrees
  with independent original-final-node geometry integration; sediment bulk is
  24.904691050494318m3. These are output-local, not whole-parent inventories.
- All16 chunk views equal separate-column identities; water/sediment partition
  exactly within stated FP checks. Exact combined candidate/work budgets,
  last-column refusal, final-copy shortfall, cancellation/retry and immutable
  ownership pass. Existing water-only intent and particle ledgers remain intact.
- Focused run `build/joint-phase-chunk-admission-20261017.log`:exit0,32s.
  Final `build/joint-phase-native-broad-20261017.log`:exit0,2m48s,38 Gradle
  tasks. Both declaration archives, dry/rock/component/wet programs, provenance,
  same-bed support/history/geometry/catchments, old physical/history/index/work,
  cancellation, contracts and native section/light/origin/storage suites pass.
  Native water151644 and dry storage46183664 assertions remain positive.
- The first new test run failed at compile time: wrong `Column` accessor/area
  argument and Runnable passed where cancellation requires Supplier. Corrected
  test calls; numerical logic/scientific admission was not relaxed. Failed log
  remains in the evidence set.

## Performance Scope

Focused same-JVM comparison: four compiled columns,32768 cube queries/round,
three warmup pairs, six measured pairs with alternating order, identical raw-bit
checksums. Full-plan compilation is outside timing; neither mode writes blocks.
See raw `JOINT_PHASE_COLUMN_COST` in the archived logs, not cross-epoch averages.

`joint-phase-chunk-admission` medians: clipped reference8.7379ms versus compiled
intervals1.26335ms; current-thread allocated bytes25,209,800 versus14,206,952.
This supports a local query improvement only. It is NOT200-250 complete visible
fresh chunks/s, actual client FPS, retained heap, GC-tail, save/reopen or OOM
evidence. Both modes already hold the same accepted physical program. Added
preparation/identity work and production scheduling remain unmeasured.

The final broad run independently repeats checksum parity and local timings;
its query medians8.6232ms versus1.2145ms and thread bytes25,209,800 versus
14,206,952 are a separate JVM observation, not a pooled statistical estimate.
The existing cold-halo noise diagnostic8623.3332ms and separate warm-native
17.4465ms include different work. Do NOT divide them or infer a cross-run
speedup against earlier8603.1484ms diagnostics. Cold shared preparation, complete
publication, frame tails and retained memory remain the critical unaccepted work.

Internal product SHA256
`ccb42a32ce0597936ee6df9d698b978807f15b59d0881ff76e80047ab30e28b8`
matches the native launch marker. Product contains16 phase product/nested
classes and zero QA/test payload; separate harness SHA256 is
`5d3eae27e6f1b94628e6ff1412156fc0ca9eb8ebadb410c8742fa427350c31d1`.
This internal playtest.10 artifact is NOT a new installed player release.

## Remaining Migration Gates

1. Retain/reconstruct actual sourced rock intervals for the EVOLVED bed and bind
   native eight-rock/orientation mapping without confusing occupancy with mass
   or homogeneous lithology. Current nodal stratified prisms are not an exact
   continuous3D geological volume integration.
2. Resolve spatial deposit composition, grain/packing/mechanical proxy and its
   mass provenance. Existing whole-node particles do not by themselves describe
   every mixed cube or authorize treating loose deposits as intact source rock.
3. Select and independently validate a joint discrete representation for mixed
   rock/sediment/water/air cells, with explicit approximation/residual inventory
   and vertical support. Vanilla whole cubes cannot simultaneously encode four
   physical volume fractions. Keeping the continuous ledger is necessary but
   not sufficient to certify native realization or post-tick water conservation.
4. Complete natural evolving-boundary/process closure, saved exterior/activation
   execution, production byte-bounded lifecycle, ServerLevel/FULL/world reopen,
   player modifications and sustained rendered-flight/tails/save-memory gates.

No installed JAR, player save, launcher/JVM/heap/pool, Git commit or remote state
was changed. M0-M7 remain partial; the overall active goal is NOT completed.

Evidence index: [CSG-PHASE-20261017](../feedback/evidence/CSG-PHASE-20261017/README.md).
