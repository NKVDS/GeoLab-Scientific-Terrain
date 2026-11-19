# Causal Geological Rock Evolution

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-16 +08:00. CSG-RFC-20261015 M3 prerequisite increment; QA only.
This does not close M3, enable a saved executor, or replace installed playtest.10.

## Executed Chain

```text
approved CausalDryProgram / ordered GeologicalHistory
  -> budgeted roof queries on canonical sparse support
  -> explicit whole-history exterior witnesses
  -> GeologicalContinuousProfile (continuous transported contacts)
  -> SparseRockModel (finite nodal geological prisms)
  -> evolveGeological (accepted incision/transport/deposition trace)
  -> immutable PL reconstruction
  -> SparseRockProvenance (accepted-transfer replay, not another simulation)
  -> immutable QA Program / field + source-particle evidence
```

`CausalRockEvolutionCompiler` is a distinct model/executor/evidence family.
Its recipe binds source dry approval, epoch/approval epoch, output, finite
minimum sourced Y, profile version, forcing, evolution plan, source/segment/
audit limits, combined work and exterior identity. Physical support expands
according to the parent contract, not according to a requested chunk's stock.
Support outside the source program is UNKNOWN; there is no rock fallback.

Completed `Program` retains the final frozen query field, immutable particle
evidence, ledgers, recipe and scalar diagnostics. Recursive ownership tests
exclude declarations, callbacks, history, mesh, numerical state and transfer
scratch. A-B-A and concurrent queries cannot rerun history or mutate stock.

The existing fixed-bed `CausalWetCompiler` remains restrictive. Nonzero bed
erosion/transport is still refused there. Old dense/continuation routes do not
silently acquire this model or discard its geological provenance.

## Geological And Constitutive Scope

The continuous profile transports layer, DIKE_X body and thermal-proxy contacts
before voxel quantization, using the shared backwards ray mechanism. It samples
the full material/orientation reader between contacts, not just lithology or
projected numerical properties. Supported histories have at most 64 layers,
64 DIKE_X intrusions and 32 shear folds. Faults, other intrusion geometries,
regional metamorphism, unconformities and volcanism are explicitly unsupported
by this restricted profile model, even where other project models support them.

The source is discretized as a constant vertical prism at each control node.
This is NOT polygon-integrated continuous 3D geology. PL roof interpolation is
a new declared model; it is not exact sinusoidal geometry between nodes.
Receiver sediment porosity is independently declared (`.35` in the fixture),
not borrowed from the initial surface rock's pores. The existing stream-power
law is driven by explicit homogeneous forcing, not source-aware weathering.

```text
withdrawn bulk  = cut depth intersected with each source interval * nodal area
withdrawn solid = bulk * (1 - source rock porosity)
withdrawn mass  = solid * source grain density
```

Every accepted cut funds source particles. Ordered transfer replay separately
closes sediment/mobile/export solid volume and mass. Independent identities
prevent a foreign executed plan from authorizing a different trace. Imported
solids and initial sediment still need independent provenance; neither is
fabricated by this compiler.

### Numerical Limitation

The per-profile guard is `128*(folds+intrusions+1)*ulp(magnitude)` within a
bounded coordinate/history domain. It is a diagnostic rejection envelope,
NOT a formal interval-arithmetic error certificate or a high-precision proof.
Profiles containing an interval no wider than twice the guard are unresolved.

A real negative fixture has stripping exactly at the dike roof: ordered
forward/inverse FP transforms produce a sub-roundoff sliver at some nodes.
The compiler refuses this case with coordinates/contact bounds; it is NOT
fixed by merging contacts or weakening tolerances. Positive fixtures use a
declared roof 1m above that contact; the cross-rock fixture uses 0.5m. These
are explicit laboratory inputs, not a silent modification of user geometry.
Robust coincident-contact treatment remains open before production admission.

## Work And Ownership

One combined allowance spans initial roof queries, physical support, geological
profile preparation, evolution, reconstruction and particle replay. The new
geological route charges reconstruction's actual structural visits against
that same allowance; it no longer reserves all possible triangle pairs.
Legacy non-geological parents retain their historical reservation. Geological sources
receive a producer work callback; failed work stays charged. Ray splitting,
intermediate cut/ray visits, conservative full-material history traversals,
profile conversion and every withdrawal's segment scan are counted before
execution. Cancellation propagates, rather than becoming physical infeasibility.

Segment/cut ownership exhaustion is `PARENT_WORK_EXHAUSTED`, not invalid
geology. Unsupported history/numerics and insufficient source depth remain
UNKNOWN without a reconstructed partial field. Logical visit accounting is
not a FLOP model, byte-accurate heap reservation or wall-clock guarantee;
bounded cooling primitives/hash construction still have nonuniform cost.

## Evidence

`verifyGeologicalContinuousProfile`: **461,639** checks. Independent dense full
point-reader comparisons cover fractional heights, shear folds, dike edges,
thermal end masks, diagnostic contact offsets, complete support, immutable
output, deterministic work/identity, structural allowance and cancellation.

`verifyCausalRockEvolution`: **4,125** checks:

- Positive 85-node / 144-triangle, 96m x 96m physical laboratory support.
  Actual roof/source input, positive incision/deposition, independent cut
  integration, receiver pore separation, solid/mass closure and no invented
  export or initial sediment.
- Base bulk cut `16.862551232111088 m3`; sourced solid
  `16.18804918282665 m3`; sourced mass `42898.33033449063 kg`.
- Cross-rock forcing cuts `0.7453352331740462 m` through a 0.5m mudstone roof
  into nonporous granite. Independent piecewise integration gives
  `3224.923644045517 m3` solid / `8546047.656720612 kg`; using one surface pore
  fraction would fail this oracle. The initial 1m-roof test did not cross
  (maximum cut `0.7529735582113517 m`) and was corrected as a test-input error.
- Unknown exterior, combined work one unit below completion, audit ownership,
  segment cap, foreign plan, synthetic insufficient source depth, refusal of
  legacy checkpoint erasure, fixed-bed restriction, query bounds, cancellation,
  deterministic/concurrent queries and recursive completed-owner checks.
- A historical profile test initially sampled above the folded paleo roof;
  the support was corrected and a separate unsupported-roof negative retained.
  P1 also correctly refused a proposed test input that stripped through the
  dike roof; the positive fixture instead keeps that roof covered.

The first complete numerical regression batch passed in 38s, exit 0:
`build/causal-rock-evolution-combined-20261016.log` (4,118 checks before adding
the 7 cross-layer/shallow-source assertions). The extended focused test passes
in 10s. The later combined numerical tasks also passed before interruption of
the native harness; interruption does not count as native/light/storage success.

Current evidence index (final changed-bed water extension below):

- `build/causal-continuous-profile.log`
- `build/causal-rock-evolution-combined-20261016.log`
- `build/causal-rock-evolution-layered-20261016.log`
- `build/causal-rock-integration-final-20261016.log` (interrupted native tail)
- `build/causal-rock-native-resumed-20261016.log` (native rerun; status below)

## Performance And Remaining Migration

The last combined numerical run reports first measured fixture construction +
preparation/audit `442.2003 ms`, then 9 repeated prepare/finish runs with warm
median `12.4745 ms`, maximum `14.4286 ms`, and `26239` logical work units.
This tiny prescribed laboratory model excludes final water, native assembly,
light, features, FULL, persistence, client consumption and GPU rendering.
No baseline of equivalent scientific coverage was measured. No whole-generator
speedup, retained-heap/OOM improvement or chunks/s follows from these numbers.
The legacy cold planner is still about 9-10s in prior evidence; it is NOT a
same-model comparator for this experiment.

M0-M7 remain open. Required next work includes source-aware weathering/rate
calibration, natural whole-history exterior/receiver closure, changed-bed
transient hydraulics and natural water/cover closure, cross-domain particle ports, uncertainty
refinement, scientific identity persistence, real holder/FULL/feature admission,
world reopen/player edits, client rendering/flight and controlled full-load
performance. **200-250 complete visible fresh chunks/s is unmet/unproven.**
No production caller, default route, installed artifact, player save, launcher,
heap/pool setting, client asset download, commit or push was changed.

### Native Rock-Only Rerun

The interrupted process handle was gone and no Java process remained; its log
ended after detached full-height chunk assembly. The native-only offline rerun
completed successfully in 1m9s, exit 0, using the existing FML harness. It passes
native light 3,155,008 checks; threaded light 166 assertions plus 1,966,080
compared values; actual asynchronous Anvil storage 46,179,026 checks. Storage
still explicitly excludes ServerLevel copy/read, scientific identity persistence,
FULL, real world reopen and client rendering. Its product SHA256 is
`25eeae4d0d7530e888cbf1fad26b07b7877729e94e5042e022d31bd4fa09b206`.
Product content inspection confirms the new compilers are present and QA
companion/test classes absent. This metadata still says `.10`; it is NOT the
installed immutable `.10`. Later source changes require their own build marker.

## Changed-Bed Final-Water Extension

`CausalRockWaterCompiler` adds a distinct versioned QA model:

```text
one geological parent evolution + source-particle audit
  -> final finite water on that exact frozen eroded/deposited PL field
  -> immutable joint terrain/water observations
```

Final hydrology receives only the executed retained-water inventory plus
separately evidenced additional finite receipts. It does not replay rainfall,
borrow an initial-bed lake or infer infinite containment from historical
NO_FLUX faces. Final boundary evidence binds the actual parent and final
geometry. Budget remaining after the particle audit, not a fresh allowance,
limits final topology/storage solving. Oversized receipt/support lists are
checked before copying. The joint program shares one immutable final field;
it retains no parent execution, initial field, callback or preparation owner.

`verifyCausalRockWater`: **5,120** checks, exit 0 in 18s:

- 85-node/144-triangle positive incision/deposition with positive standing water.
- Independent final node-height reconstruction from bedrock plus actual solid
  sediment / receiver packing, followed by a sorted-height cubic integral
  independent of the solver's clipped-polygon integration.
- Finite final storage `7372.8000000145175 m3` vs supplied retained input
  `7372.8 m3`; particle solid/mass closure unchanged. Total logical work 35,811.
- Old initial-geometry containment, repeated source account, missing finite
  containment under large supply, exhausted combined budgets, oversized input,
  cancellation and query overflow are refused.
- Exact shared-field terrain/water bits, deterministic/reordered/concurrent
  queries, A-B-A and recursive no-scratch/single-final-field ownership checks.

This is a **sequential** historical proxy followed by quasi-static standing
water, NOT final water feeding back into prior erosion, transient river
hydraulics, sediment sorting, seepage, weathering, natural exterior closure,
native quantization or world admission. M3 remains partial. The old fixed-bed
compiler is unchanged and continues to reject erosion parameters.

First full-fixture time `256.3726 ms` is a diagnostic including class/JIT
effects, not a representative cold-world latency or throughput benchmark.
Final same-source numerical/native/client-class regression passes in
`build/causal-rock-water-final-20261016.log`: exit 0, **2m4s**, 34 tasks.
It includes continuous profiles 461,639; sourced evolution 4,125; final water
5,120; old dry 2,179,173; fixed-bed water 8,158; reconstructed spatial oracle
1,250,735; landscape/chronology/parent/hydrology/identity/cancellation tests;
detached native light and async region storage; and packaged client-class
RETURN/FIFO payload 271,922, drain 1,136, section storage 115,221 and high-Y
position state 33 assertions. Client fixtures open no graphical game/world and
do not establish rendered appearance, flight throughput or frame recovery.

Final product SHA256 independently read and matched against BOTH launch markers:
`feadcc956f0f4d2b2876629e9762b630a42e98d7ce2112ab50fa89a55b4b57a4`.
The three new source/evolution/water compilers are included; QA companions and
test classes are absent. The installed immutable `.10` remains untouched.
Seven raw logs, including the interrupted tail explicitly identified above,
are archived in
[CSG-ROCK-EVOLUTION-20261016](../feedback/evidence/CSG-ROCK-EVOLUTION-20261016/).

### Current Performance Evidence And Next Risk

Same-product numerical diagnostics: first rock/water fixture `288.9243 ms`;
rock-only warm prepare/audit median `12.7938 ms`, maximum `14.3809 ms` (9 runs).
These are small laboratory diagnostics, not world throughput measurements.

The controlled six-precompiled-dry-chunk assembler comparison (4 warm-up pairs,
8 alternating measured pairs) reports median `88.0076 -> 54.5453 ms` (38.02%
lower); measured thread allocation `101067616 -> 3814816 bytes` (96.23% lower;
one direct trial allocates 752 additional bytes). These exclude science
compilation, light, FULL, persistence and client consumption, and cannot
establish retained heap or OOM recovery.

The existing legacy cold-halo native-engine fixture still measures
`9580.2349 ms` before the prepared-halo stage. Its warm native comparison is
not a same-state cold speedup and must not be divided into the cold value.
The current production scientific-planning bottleneck is not removed by this
small QA model. No 200-250 visible-complete-chunks/s result exists.

The subsequent metered reconstruction increment removes the quadratic
reservation only from the new geological route. See the structural-work
evidence below. It is NOT measured as a fix for the legacy cold-halo latency.
Natural boundary and physics/publication gates remain outstanding; M0-M7
are not accepted.

## Metered Reconstruction Increment

`sparse-reconstruction-structural-work-v1` charges history/node preparation,
canonical geometry, AABB tree construction/search and narrow checks,
topology/connectivity/boundary, area/conductance validation, frozen indexes
and field integration. Each charged callback is cancellation-scoped and
uses the parent's existing combined allowance. No callback is retained in
the frozen output. Failed/exhausted reconstruction returns no partial field.
Legacy `freeze` preserves its no-op meter and saved recipe identities;
only the new causal recipe declares this metering module. Physical predicates,
tie/order/FP arithmetic and field/ledger fingerprints remain unchanged.

| Grid cells per side | Triangles | Actual reconstruction work | Old reserve |
| --- | --- | --- | --- |
| 4 | 64 | 9,278 | 4,720 |
| 18 | 1,296 | 356,330 | 891,592 |
| 32 | 4,096 | 1,314,741 | 8,551,440 |

The 2,113-node geological parent consumes 1,376,572 combined units and
completes under a 2,753,144 allowance, less than the old freeze reserve alone.
This scale/accounting fixture uses explicit closed laboratory walls and
zero erosion coefficients; positive sourced erosion remains covered by the
independent causal rock/water tests. Smaller geometry can cost MORE under
the fuller accounting. Counts are structural visits, not FLOPs, bytes or a
wall-clock guarantee; hash/string/tree primitives have nonuniform cost.

`verifySparseHistoryReconstructionWork`: 11,743,250 checks, including exact
frozen/field/ledger/sample parity, permutation determinism, exact and insufficient
budgets, early/mid/late cancellation and clean retry, immutable ownership,
overlap/hole/disconnection and independently executed area/conductance failures.
One-below combined parent allowance returns WORK_EXHAUSTED with null
reconstruction. No scientific tolerance was relaxed.

Same-source numerical/legacy/native/client-class suite passed, exit 0,
4m31s / 34 tasks: `build/metered-reconstruction-final-20261016.log`.
Rock/water tests now have 4,127/5,122 checks and charge 36,736/46,308 units;
the earlier counts above are historical source epochs. Metered-increment product SHA256:
`978da3f1428c9584670b523be2e64e7a11aaa7418a28f00125b9ad6760c8e031`,
independently matching both materials and client launch markers. New compilers
are packaged; QA companion/test classes are absent. This internal `.10`
artifact does not replace the installed immutable `.10`.

Evidence establishes reduced conservative budget rejection for larger NEW
geological supports, not runtime speedup or improvement in the production
cold planner. No FULL/ServerLevel/world-render/flight acceptance follows.
The 200-250 complete visible fresh chunks/s goal remains unmet/unproven.

The subsequent [exact scalar final-water increment](FINAL_WATER_SCALAR_VOLUME_2026-10-16.md)
passes 119,124 bitwise/reference checks and same-source native/client-class
regressions. Its tiny controlled complete-water-solve fixture takes 22.95%
less time and allocates 37.32% fewer thread bytes; this is not whole-generator
throughput or retained heap. Raw metering and scalar logs are archived with
that evidence. Its artifact hash supersedes the metered-increment hash above.
