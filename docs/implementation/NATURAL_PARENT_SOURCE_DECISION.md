# Natural Parent Source Decision

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: implementation decision, not natural-world approval. This document
does not claim that the production COMPLETE tests below have already passed.

## Decision And Immediate Effect

Implement an authoritative, globally addressed **finite-history evaluator**.
For each historical substage, compute drainage from the actual contemporary
surface and discover its complete upstream graph. Read hillslope neighbours
from that same executed history. Observation rectangles never become walls.

This supplies real procedural water/material boundary receipts and can execute
a natural seed without an external real-world survey. The current host is a
valid initial procedural input, not an authority for its future boundary
conditions. A completed result can provide continuous final fluvial geometry
for adjacent ordinary regions. Native blocks/water, landform approval, strict
quotas, and scientific/game acceptance remain separate obligations.

The proposed whole-initial-basin discovery plus conservative bounds is a
useful fast path, **not the only production path**. A boundary neighbour's
future receiver height and deposits also need support; bounding only erosion
inside the initial basin does not prove that the exterior cannot capture it.
Do not ship an adapter whose natural-seed tests only expect BOUNDARY_UNKNOWN.

## Three Different Domains

1. **Account domain B:** a canonical finite set of complete global control
   volumes. Own initial/final inventories only for these volumes. A cut through
   their perimeter uses executed, time-stamped incoming/outgoing receipts;
   it is not a sealed physical boundary.
2. **Dependency domain D:** the complete space-time dependency graph needed
   to evaluate B. Outside nodes may be needed at earlier substages without
   owning a final-state inventory in B. This is a computational halo, not a
   second copy of stocks, rainfall, or a claimed physical divide.
3. **Observation domain O:** a complete triangulated footprint containing the
   requested metre-column envelope. Every vertex is an authoritative executed
   global node. Geometry can be observed without claiming that O owns all B.
   B must contain every observed vertex whose inventory fraction is allocated;
   a dependency-only node cannot silently become an observation-owned stock.

**Choose one orthogonal square-CV topology for the new production path.** Each
global key (i,j) is the centre ((i+.5)s,(j+.5)s) of a full square of area s^2,
with four neighbours, face width s and centre distance s. Never reduce its area
according to the observer rectangle. Use signed integer keys and floor division;
IDs and face orientations are identical at negative coordinates and region
corners. Do not mix these nodes with the legacy corner/centre drainage graph.

The existing corner/centre mesh combines barycentric storage with cotangent
conductance. Keep its existing finite fixtures and validator, but it is not the
new production mesh and its nominal face width is not borrowed as a measured
ice face. A square mesh gives the new river, hillslope and ice interfaces one
consistent area/width/distance convention. It remains a sparse numerical
approximation, not evidence that the processes or constants are calibrated.

Observation triangles join these same global cell centres: split every centre
square along the same globally fixed diagonal into two CCW triangles. Then
the full-lattice triangle/3 allocation at each node sums to s^2. Do not choose
diagonals per observation or casually alternate them: the allocation identity
must be proved for the chosen topology. A native observation needs the adjacent
authoritative centre-node ring to cover its entire requested envelope.

## Minimal Executable Solver Contract

All numerical parameters/ceilings in a new recipe are **unvalidated candidate
values** until separate calibration/acceptance provides evidence. Use a
recipe-fixed sequence of epochs, split substages and times. No requested
rectangle, cache state or machine speed may choose the time step. The current
mesh-wide minimum adaptive CFL changes time steps when support changes and
therefore cannot be reused as the global history clock.

For hillslope/stream stages, compile a clock using the fixed global stencil,
recipe bounds on diffusivity/porosity and a declared discharge applicability
ceiling Qcap. The stream CFL bound follows from
E=K sqrt(Q) drop/L: dt <= cfl * Lmin/(Kmax sqrt(Qcap)); the positive drop cancels.
Check actual discharge and CFL at every required node, including imported
dependencies. Qcap is an applicability limit, **not clipped runoff, an invented
catchment area or permission to discard upstreams**. A violating dependency
makes every dependent output UNKNOWN. Freeze this ceiling and the clock in the
recipe; do not quietly shorten history or loosen them to satisfy a budget.

The candidate 10000-year fluvial history retains its fixed **200-year clock,
50 steps**, with D=.03 m^2/year, K=2e-7 in the declared stream-power units,
C=.001 and Qmin=.001 m^3/second. These are not calibrated values. At spacing
512 m, Qcap=10000 m^3/second and cfl=.2, the channel bound is 5.12e6 years;
the equal-porosity, four-face diffusion bound is about 4.37e5 years. Unequal
porosity requires its actual declared ratio bound. A 10000-year single step
can satisfy those stability bounds without being a sufficiently accurate
history. They do not bound accumulated sink deposition, basin filling,
receiver/threshold changes, stage coupling or first-order splitting error.
Small local K does not bound upstream stock concentrated into one sink.

Do not change this clock to one 10000-year step to fit an execution budget.
Any later clock change needs a complete-closure temporal-convergence study
with 200/100/50-year runs over the same total duration and physical recipe.
Predeclare acceptable final elevation/material, multiscale slope, routing,
basin-topology, ledger and detector differences; include near-saddle and
deposition-driven receiver-change cases, not only a frozen-route smooth slope.
The 200-year baseline itself remains an accuracy candidate until those tests
pass. New glacier/melt stages require their own applicable accuracy evidence.
[Landlab's time-step guide](https://landlab.csdms.io/user_guide/time_steps.html)
also calls for comparing global steps against solution changes; its
[stream-power component documentation](https://landlab.csdms.io/generated/api/landlab.components.stream_power.stream_power.html)
warns that transient accuracy remains step-dependent even for its more robust
implicit method. Stability is not a substitute for this acceptance.

Implement the following pure, memoized substages for each fixed time step:

```text
PREVIOUS(n,t)      <- FINAL(n,t-1)
DIFFUSED(n,t)      <- PREVIOUS at n, neighbours, donor neighbours
ROUTE0(n,t)        <- steepest strict descent on DIFFUSED neighbour geometry
Q0(n,t)           <- local actual rainfall/runoff + all ROUTE0 upstream Q0
CUT(n,t)          <- DIFFUSED(n,t), Q0(n,t), actual bedrock/sediment stock
ROUTE1(n,t)        <- steepest strict descent on CUT neighbour geometry
Q1(n,t)           <- local actual rainfall/runoff + all ROUTE1 upstream Q1
SOLID_PASS(n,t)   <- own detached/entrained stock + all ROUTE1 upstream passes
FINAL(n,t)        <- CUT plus deposited remainder after actual capacity
ROUTE2/Q2(n,t)    <- final deposited geometry and complete upstream runoff
WATER(n,t)        <- previous stored water + actual final sink/export receipts
```

The donor limiter in the present hillslope method needs a neighbour's total
outgoing demand, so its discrete dependence is two rings, not one. Current
river discharge and sediment delivery traverse the entire upstream DAG in a
step; a fixed 48 m margin or one-ring river halo is unsound. Updating directions
and accumulating the full upstream graph is also the structure used by
[Landlab FlowAccumulator](https://landlab.csdms.io/generated/api/landlab.components.flow_accum.flow_accumulator.html).
Do not copy its perimeter-cell convention into global GeoLab cells.

Discover reverse predecessors by checking all global neighbours against the
actual receiver at the named substage. Use deterministic iterative stacks and
strict descending elevation order; no recursive Java stack proportional to
river length. Geometry dependencies precede the current routing substage.
Same-substage Q/pass dependencies follow its strict descent DAG. Missing,
cyclic, non-finite or over-budget dependency closure is UNKNOWN, never a sink.

This is exact evaluation of the declared **finite discrete split model** when
the dependency closure completes, not an exact solution of continuous river,
soil diffusion or ice PDEs. Steady discharge ignores water travel times and
feedback from lake storage; that approximation must remain explicit. Do not
replace it by one-cell-per-geomorphic-step transport to obtain a cheap halo.

Initial-basin discovery can seed/cache upstream orders. Reuse them only after
whole-history certification or after verifying the receiver at each executed
substage. It must not suppress drainage changes caused by deposition or ice.

## Executed Receipts And Stage Continuation

Each face has one signed transfer record keyed by global sorted endpoints,
recipe, process version, epoch, fixed step and substage. The sender's debit and
receiver's credit reference the **same executed record**. A neighbour result
is not a fresh boundary stock or a second rainfall producer.

For account domain B, require per-epoch and whole-history identities:

- Initial sediment + actual bedrock detachment + solid imports equals final
  sediment/mobile/debris + solid exports. Record initial/final remaining
  finite sources; entrainment and internal movement are not new production.
- Rain + actual water/ice-equivalent imports + initial stored water equals
  non-runoff/evaporation where implemented, exports and final accounted stores.
- Hillslope face exchange is included, even across a drainage divide. Ice and
  its debris have separate face records; river ports cannot stand in for them.
- A zero stock or zero diffusivity is valid only when explicitly produced by
  the global physical recipe/history, never assigned because a node happens
  to be on B's perimeter. Later supply, soil or ice invalidates a zero-flux
  proof unless the new stage derives it again.

`ParentStagePlan` must declare executor/version, capabilities, prior stage,
inputs, forcing, clock, support dependency rules, read/write sets, applicability
limits and work allowance. It inherits actual geometry, inventories and source
remainders. Glacier/melt/debris stages cannot re-mine bedrock, resupply spent
stocks, or reuse a fluvial divide certificate. Runoff after ice consumes actual
accounted melt and recomputes drainage from its new ground/deposit geometry.

The first executable version may provide fluvial stages and reject unsupported
ice stage compilation. It must not call an all-enabled world complete on that
basis. Coordinate with the existing landscape/glacier continuation author for
their stage adapter; no changes to their owned solver files are needed to
implement the new global fluvial evaluator.

## Reconstruction And Native Stock Bridge

Do **not** weaken `SparseHistoryReconstruction.validateAreas` for its existing
full-mesh freeze path. That path still requires its disjoint triangles to match
the supplied full solver area and existing complete-mesh topology assertions.
An irregular set of full global control volumes is not that triangle disk.

Add a separate `freezeObservation` path with `ObservationCoverage` evidence:

- Prove all triangles are canonical, non-overlapping, correctly oriented and
  cover the complete requested envelope. Any requested vertex/column lacking
  final-history authority is rejected; no initial-host patching.
- Account-domain topology may be irregular/contain holes. Observation envelope
  coverage must still be complete and hole-free. Validate each explicitly;
  do not erase both checks because they are different domains.
- For each global node, allocate the observed lumped area
  Aobs(n)=sum(area(triangle)/3) over the observation triangles. Require
  0 <= Aobs <= Aglobal, matching global addresses and stage fingerprints.
  Unobserved area Aglobal-Aobs and its inventory remain explicitly owned by
  the parent. Additional dependency-only nodes own no new inventory in B.
- Distinguish the covering triangle footprint O from the requested native
  rectangle R. The full-triangle formula above accounts O, not automatically
  R. For R use A_R(n)=sum(integral of nodal barycentric basis over triangle
  intersect R); obtain those integrals by clipping and integrating each linear
  basis over the clipped polygon. Each one-metre column uses the same exact
  footprint rule, with translated local coordinates for area arithmetic.
  Column weights must sum back to R weights and area; retain O minus R stocks.
  Fix R and its weights for initial/final states and every historical step.
  Integrate solid and bulk separately when nodal porosities differ; one average
  porosity cannot be applied to all parent solid accounts.
- Record before/after observed and unobserved subaccounts. For a transfer
  u->v, observed debit is alpha(u)*V and credit alpha(v)*V, with
  alpha=Aobs/Aglobal; their difference is a named complementary-subaccount
  exchange. Multiplying the aggregate parent ledger by one area ratio is
  invalid. Both subaccounts must sum back to the authoritative parent ledger.
  With R allocation, use alpha=A_R/Aglobal throughout. For an internal B face,
  signed observed-to-complement exchange is (alpha(u)-alpha(v))*V; negative
  values are reverse exchange, not absolute-valued loss. Across B, import is
  weighted at the in-B receiver and export at the in-B sender, with separate
  external receipts. An observed vertex cannot lie outside the owned B set.

This allocation is part of the declared nodal/lumped discretization, not a
claim that arbitrary partial dual-cell physical integrals are exact. Fine
geometry integration and native metre-column allocation must use consistent
triangle/column weights and name the remaining discretization error.

`NativeRealization` continues to require a complete rectangular metre envelope,
material-body authority and water support. Supply it a validated observation
subaccount, not the whole irregular parent's mass. Preserve allocated but
unobserved stocks and signed integer/voxel residuals; never discard them to
match a visible rectangle. Native realization cannot approve until its column
allocation, solid/bulk conversion and block rounding reconcile with those
subaccounts. Source COMPLETE alone does not remove that gate.

## File Ownership And APIs

Assign the new source implementation to one Sol with this exclusive boundary:

```java
// New GlobalNaturalMesh.java (square-CV only in the new path)
NodeKey; FaceKey; TriangleKey;
GlobalCell cell(NodeKey key); // fixed area, explicit neighbours and geometry

// New NaturalParentStagePlan.java
record StageSpec(id, executorVersion, priorStage, clock, capabilities,
                 forcing, parameterBounds, dependencyRules) {}

// New GlobalSparseHistory.java (or the new executor author's agreed name)
StageState evaluate(NodeKey node, StageTime time, EvaluationContext context);
ExecutedFaceTransfer transfer(FaceKey face, StageTime time);
// context owns one deterministic logical dependency/work manifest and budget

// New ExecutableNaturalParentSource.java
ExecutedParent compile(Identity identity, Set<NodeKey> accountDomain,
                       ObservationRequest observation, NaturalParentStagePlan plan,
                       LogicalLimits limits);
// COMPLETE requires the entire requested history, accounts and observation

// New NaturalObservationCoverage.java
ObservationCoverage validate(ExecutedParent parent, ObservationRequest request);
ObservationSubaccounts allocate(ExecutedParent parent, ObservationCoverage coverage);
```

Include corresponding new tests in the same ownership. Record types above are
API responsibilities; use existing local identity/unit/ledger types where they
already fit. No no-op executor or zero-valued missing-fact implementation.

Root/integration owner changes only these existing interfaces after agreement:

- `NaturalSparseParentPlan`: add the executed-parent entry point, leaving its
  existing fixed-port finite-support fixtures intact. Existing `Source.boundary`
  cannot express a changing exterior history and must not be repurposed as one.
- `SparseHistoryReconstruction`: add the separately validated observation
  freeze/coverage path; preserve the legacy full-mesh validator and index work.
- `NaturalMetrePlanSource`/`SharedNaturalRegionCompiler`: consume the executed
  parent and its coverage/subaccounts; final classification remains after
  final geometry/hydrology/native checks.
- Native bridge owner: reconcile the observation allocation with the required
  complete metre envelope and actual body inventories. Do not let a synthetic
  or partial native stock witness stand in for this integration.

Do not edit `SparseLandscapeEvolution.java` or `SparseGlacialHistory.java` in
the source assignment; their continuation author owns them. New global
fluvial kernels may follow their formulas but have a new version and must be
checked against an independently traversed finite-domain reference using the
same fixed clock. Kernel extraction can follow later with explicit ownership.

## Boundedness, Identity And Required Production Tests

Bound unique space-time/substage keys, global nodes/faces, upstream stack depth,
steps and total logical visits before/through execution. Count the required
logical work even when a value is cached; eviction cannot renew allowances.
Keep a compact canonical manifest, one computation per value, no same-layer
lock waits, and no unbounded global synchronization or mutable receipt cache.
Do not allocate a metre rectangle until the sparse history is COMPLETE.

State identity uses seed, global parent/node/face address, executor/random
version, consumed parameters and historical stage. Full recipe identity
isolates cache/publication; unrelated modules do not resample host streams.
An observation name, load order or negative-coordinate truncation is not a salt.

Before calling this a production source, execute all of the following:

1. Seed `440088799599254137` on the actual `NaturalTerrainField`, production
   defaults and actual history duration: at least one ordinary full-region
   account/observation and its adjacent region return COMPLETE. Include
   `(-1025,-513)` and region edge/corner observations. No supplied fixture
   boundary, shortened history, zero-erosion substitute or host-only fallback.
2. Reverse load order, one combined request, separate requests, cold/warm and
   eviction/concurrent runs give identical shared node/column/face receipts.
   Use the same logical budget; report the real work/memory/elapsed results.
3. Compare against a larger fixed-clock reference whose tested interior has
   proved complete dependency closure; perturb initial states outside that
   closure and show no change, and perturb an actual upstream source inside it
   and show the accounted response. Include receiver changes and deposition.
4. Positive material/rainfall is real executed stock; signed cut receipts
   balance, observed/unobserved inventories reconcile, and no counter reset,
   node-area duplication, stale-stage receipt or unknown-vertex sample passes.
5. Complete the native metre envelope from that same production parent. Test
   fractional sediment, body identity, ice/debris continuation, melt-fed water,
   cross-region lakes and downstream invalidation separately. A source-only
   COMPLETE is not evidence that this full bridge or all eight modules passed.

If the first production test exceeds the frozen allowance, profile/cache the
actual repeated work and use scientifically checked sparse resolution or
certified whole-basin pruning. Do not return a partial host, clip the upstream
graph or use larger steps that violate the declared physical/numerical domain.

## Substantial Coverage Gap: Coasts And Lakes

Current host controls are 600..3500 m **above** sea level with residual at most
1.5 m. Therefore the host has no terrain below the Y=-1024 sea level and cannot
initially supply any ocean/coast. Completing drainage does not fix that.
Introduce a separately versioned initial regional environment with procedural
marine basins, uplift/rock structure and connected marine water authority;
jointly arrange compatible environments before local processes. This enriches
initial physical conditions; it does not reduce world height or rescale terrain,
and it must not carve a coast template merely because a coast option is enabled.

The minimal marine initial-condition proposal is a separately versioned,
globally continuous signed elevation province field shared by all modules.
Combine inherited uplift/subsidence, shallow-marine and lowland provinces with
the existing mountain/material environment using continuous controls, not by
uniformly lowering the present mountain host or applying a coast template.
Candidate marine altitudes -400..-50 m relative to sea and lowlands -10..300 m
are bounded illustrative priors, not calibrated geology. Their correlation
length and mixtures need independent checks; isolated iid low sites are not a
continental/coastal model. This first version is a declared inherited initial
environment, not a simulation or proof of tectonic history.

Marine water needs a recipe-owned reservoir identity and explicit initial
inventory, integrated from the same bathymetry and Y=-1024 datum. Only a
sub-sea component with supported connectivity to that declared marine
reservoir is marine. Low terrain enclosed inland is not automatically filled
by the sea; incomplete connectivity support is UNKNOWN. Maintain signed
boundary/river exchanges and re-evaluate support after geometry/deposits change.
The [USGS hydrologic-connectivity study](https://www.usgs.gov/publications/evaluation-airborne-lidar-elevation-surfaces-propagation-coastal-inundation-importance)
documents why an elevation threshold alone is not a connectivity model.

Under the approved natural Y=-1500 lower envelope and sea Y=-1024, maximum
natural sea depth is 476 m. The minimal proposal can support shallow sea and
shoreline environments, not kilometre-deep abyssal basins at 1:1. Do not alter
the approved envelope or disguise deep ocean by vertical rescaling. Static
marine occupancy does not establish waves, tidal currents, beaches, cliffs,
estuaries or deltas; those require their own physical drivers, stocks and final
detectors. Never apply dry steepest-bed fluvial erosion beneath a marine water
surface and describe it as a supported ocean process.

Current sink runoff is an accounted water inventory, not a lake level. The
final basin executor must derive capacity/hypsometry, spill connectivity and
storage/release from actual final geometry, then account snowmelt, rain and any
supported marine exchanges. A ten-thousand-year store cannot be silently drawn
as a permanent lake without those histories. Complete surface/water witnesses,
native stocks, geometry/family detectors, DEM calibration, quotas and real
client performance are still required before final natural-world delivery.
