# Global History Next Execution Decision

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Date: 2026-10-04. Status: terminal source review; implementation and acceptance
are not performed or claimed here.

## Decision

Take at most two implementation actions next:

1. Finish a demand-minimal v1 executor: obtain a boundary diffusion receipt
   directly, and defer transport discharge until complete actual solid supply
   proves that capacity is needed. Preserve the existing account diagnostics.
   This is an exact physical-output optimization with an explicitly versioned
   narrower dependency contract, not a promise of production containment.
2. If that unchanged production gate still exhausts its allowance, implement
   and scientifically validate a separate v2 candidate with one common routed
   erosion/solid-transport substep, rather than another allocation/cache rewrite.
   Keep the final water-routing operator distinct. This changes split coupling,
   not history duration, spacing, source stocks or the discharge ceiling.

Do not deploy action 2 merely because it is faster or COMPLETE. Its numerical
acceptance is a prerequisite. Neither action approves lakes, ice, marine water,
native blocks or an all-enabled natural world.

## Evidence And Scope

Supplied evidence, not reproduced by this reviewer: seed 440088799599254137,
`NaturalTerrainField`, 512 m spacing, D=.03, K=2e-7, C=.001, Qmin=.001,
runoff=.5 and 10000 years as 50 fixed 200-year steps remain UNKNOWN, with about
49948 nodes, 1999886 completed stage keys, 34861218 logical work and 7.3 seconds.
The frozen allowances are 65536 nodes, 2M stage keys and 40M work. Completed
keys plus in-flight keys explain why the reported completed count can be below
2M at exhaustion (`GlobalNaturalHistory.java:344-348`). Time is not the reported
decisive constraint; a faster hash table alone cannot resolve this failure.

Inspected source snapshot:

- `GlobalNaturalHistory.java:112-125` retains the production clock and limits.
  `ValueStore:310-328` already computes each full logical key once.
- `GlobalNaturalHistory.java:432-449` requests PASS Q1 before actual upstream
  PASS supplies are known. The PASS sum and capacity are at lines 505-513.
- `GlobalNaturalHistory.java:528-540` now validates raw diffusion arithmetic
  before the empty-stock return. The earlier overflow concern is addressed in
  source; this reviewer has not run its regression.
- `GlobalNaturalHistory.java:616-618` still demands both whole current DIFFUSED
  endpoint outputs solely to read one previous-state diffusion face.
- `GlobalNaturalHistory.java:425-428` still unconditionally demands WATER Q2 in
  this reread, although computation at lines 519-523 uses it only for a sink.
  A supplied report mentions a concurrent sink-only change; this document does
  not certify that report as the inspected source. Account `NodeStep` still
  requires actual Q0/Q1/Q2 at lines 603-610 in either case.
- `GlobalNaturalHistoryTest.java:292-303` is a four-cell account request, not a
  complete ordinary-region/adjacent-region/native integration gate.
- `NaturalMetrePlanSource.java:153-193` still calls the legacy natural source and
  compiler, not this global executor, and deliberately returns UNKNOWN.
- `NaturalInitialEnvironment.java:10-19,177-203` is an uncalibrated inherited
  ground proposal with explicitly bare rock and dry initial water. It supplies
  no marine reservoir, connectivity, lake or publication authority. Switching
  the test source to it is not a closure fix or natural-world approval.

Also read `GLOBAL_HISTORY_CLOSURE_OPTIMIZATION_DECISION.md` and
`NATURAL_PARENT_SOURCE_DECISION.md`. Source line numbers describe this reread;
concurrent implementation changes require refreshed references.

## Action 1: Exact Demand-Minimal Execution

### Availability-first PASS

Give PASS an additional dependency phase, retaining iterative evaluation:

```text
phase A: require own CUT and actual ROUTE1 at own/cardinal nodes
phase B: require every actual ROUTE1 upstream PASS
phase C: sum own mobile stock and every upstream outgoing stock, canonically
         validate finite nonnegative available
         if transport is enabled, receiver exists, C != 0 and available > 0:
             require actual complete Q1, check Qcap, compute original capacity
         otherwise: no transport-capacity discharge dependency
finish:  compute moved/deposited using the declared arithmetic
```

For finite nonnegative stock and capacity, `min(0, capacity)=0`; capacity cannot
affect a genuinely empty solid pass. The witness is the complete contemporary
sum, not initial bare rock, local zero soil, local zero rainfall or absent cache
data. A locally empty node may receive material from arbitrarily distant
upstreams. All such PASSs must finish before the zero predicate is evaluated.
Every positive amount, however small, keeps the full capacity/Q1 dependency.

Keep the original sum order, active-capacity arithmetic and invalid retained
operand checks. A zero pass eliminates a dead capacity calculation, so the old
eager executor might have rejected an over-cap/nonfinite Q1 encountered only
there. Do not describe the new validity diagnostics as identical. Version and
state the narrower active-capacity dependency contract explicitly; any Q1 also
required by a physical consumer or account diagnostic must still close and
pass its applicability check. No previously UNKNOWN cached Q1 becomes zero.

Account Q0/Q1/Q2 diagnostics are part of today's `NodeStep` contract. Retain
them as actual evaluated values; do not fill them with zero, Qcap, another
substage's Q or an omitted numeric default. This limits the optimization's
benefit on the account itself, but may remove dead Q1 closures in its halo.
Removing these observations would be a separate API/evidence-contract change,
not an invisible evaluator optimization, and is not recommended in action 1.

### Direct face demand

Complete the previously proposed globally keyed diffusion-face operation. A
single receipt requires the two actual previous endpoint states and, only for
a positive-stock active donor, its outgoing-demand neighbours. Evaluate that
operation directly in the account-face loop. Do not obtain those operands by
first computing both entire current DIFFUSED endpoint states. Share the exact
same face arithmetic and donor limiter with the DIFFUSED update; preserve raw
finiteness, signed zero, positive stock, canonical face identity and debit/
credit reconciliation. Register and charge its real required support.

Sink-only WATER Q2 demand is also algebraically valid for internal state-only
queries: non-sink WATER equals its actual old inventory. However, existing
account diagnostics and actual water face receipts still need Q2. Confirm a
concurrent implementation rather than counting it as a new unmeasured saving.

Run one explicit acceptance round for this change. Separate key/visit counts
for physical demands, account diagnostics and face receipt demands; count zero
and positive supply witnesses. Match an independently traversed complete valid
reference, test outside upstream supply and Qcap violations, and retain the
unchanged real-seed gate. Report actual COMPLETE/UNKNOWN and counters, not just
allocation or wall-time improvement. No containment guarantee follows from
this review: production K/C are nonzero, cutting creates mobile stock, and the
useful fraction of empty PASSs has not been measured.

### File And API Boundary

Action 1 owns only:

- `src/main/java/com/geolab/worldgen/natural/GlobalNaturalHistory.java`:
  extend private `Frame` dependency phases; separate actual upstream PASS
  discovery from optional Q1 expansion in `upstreamDependencies`; update PASS
  computation to consume the same validated availability witness. Add a private
  `Evaluation.evaluateDiffusionFace(int step, FaceKey face)` entry used by the
  account-face loop. It resolves exact previous endpoint states, classifies the
  shared finite raw/stock predicate, expands only an active donor stencil and
  calls the same diffusion arithmetic as the node update. It is not a public
  source port or an observer-supplied boundary. Charge its actual visits and
  support; a helper must not bypass the iterative evaluator or allowance checks.
- `src/test/java/com/geolab/worldgen/natural/GlobalNaturalHistoryTest.java`:
  add available-zero/remote-positive/tiny-positive/invalid-retained-input and
  direct-face/reference cases alongside the unchanged production gate.

Preserve public `Source`, `Recipe`, `Limits`, `evaluate(Collection<NodeKey>,
Limits)`, `Result` and the fully populated `NodeStep` contract. Change the
executor/dependency version intentionally; physical equality is compared across
versions, while receipt/state identity is compared only within one version.
Do not modify legacy sparse solvers, initial terrain/environment, compiler,
native bridge, Gradle entrypoints or glacial/lake files for action 1.

## Action 2: Versioned Routed Fluvial Substep Candidate

If action 1 still fails, change the declared split integrator deliberately,
not its counters. Implement a new executor/recipe/stage identity, for example
`global-natural-square-cv-fluvial-shared-route-v2`, beside the v1 reference:

```text
G_t       = DIFFUSED_t from actual FINAL_(t-1)
R_t       = actual strict-descent routes and slopes on G_t
Q_t       = actual local runoff plus all complete R_t upstream runoff
CUT_t     = existing finite-stock detachment/entrainment on G_t, R_t, Q_t
PASS_t    = existing finite-stock capacity transport along that same R_t,
            using Q_t and the pre-update R_t slope, with all upstream PASSs
FINAL_t   = CUT_t ground/stocks plus actual PASS_t deposits
RW_t/QW_t = independently recomputed routing/runoff on FINAL_t
WATER_t   = prior water plus actual final-stage sink/store/export accounting
```

Recompute R_t at every fixed 200-year step from the new ground, never from the
initial basin. Keep the same total duration, source, spacing, K/D/C/Qmin,
rainfall, stocks and Qcap. Keep current donor-limited diffusion. Preserve the
full same-step upstream graph, actual external dependencies and strict numeric
tie order. This is not one-cell-per-200-year transport or a rectangular wall.
No flow, solid or water may be clipped to fit a support budget.

The scientific rationale is a common explicit landscape-evolution coupling:
route/accumulate on the start-of-fluvial-step geometry, then evolve rock and
sediment over that step. Landlab's official
[SPACE guide](https://landlab.csdms.io/tutorials/landscape_evolution/space/SPACE_user_guide_and_examples.html)
and [ErosionDeposition guide](https://landlab.csdms.io/tutorials/landscape_evolution/erosion_deposition/erosion_deposition_component.html)
document that ordering. They establish a defensible integration pattern, not
the correctness/calibration of GeoLab's different capacity formula, global
support, parameters, 200-year step, lake handling or v2 acceptance. Do not copy
their finite-grid boundary conditions or claim to have implemented SPACE.

The concrete dependency change is removal of ROUTE1/Q1 as separate *post-cut*
physical stages. Today's post-cut route probe needs neighbour CUTs; those CUTs
each demand complete pre-cut discharge, and a different post-cut basin can
therefore introduce additional pre-cut basin closures. V2's CUT and PASS share
one verified R_t/Q_t DAG. This removes that nested coupling rather than merely
packing its records. Final-water routing remains a genuine second nonlocal
dependency and may still exhaust the production allowance. No predicted node
count or production success is available from this review.

The cost is explicit coupling lag: cutting/deposition during a step can change
the appropriate solid receiver before the next step. V2 intentionally does not
recompute the solid route within that same substep. Its results are not exact
v1 values. Rename/version the history schema to record the one fluvial route/Q
and separate final-water route/Q; do not label R_t/Q_t as actual post-cut
ROUTE1/Q1 observations. Version all receipts, cache keys and manifests.

Acceptance must precede selection as the production executor:

- Use independent complete-closure references for v1 and v2 at equal source,
  spacing and duration. Include near-saddle cutting, deposition receiver
  switches, concentrated upstream supply, tiny positive material, long rivers,
  sinks and actual Qcap violations. All stocks and signed receipts must close.
- Predeclare scientific tolerances, then run complete 10000-year 200/100/50-year
  comparisons for final elevation/solid, multiscale slope, receiver/basin event
  timing/topology and ledger/detector outcomes. Stability bounds alone do not
  establish accuracy. If 200 years fails, reject this candidate for the frozen
  production recipe; do not enlarge the step, waive tolerances or alter spacing.
- Run the supplied real seed with 50 x 200 years and the unchanged allowances;
  then require ordinary full-region and adjacent-region account/observation
  requests, including negative coordinates and corners. Four cells COMPLETE
  is only an intermediate gate. Reversed/combined/cold/warm/evicted/concurrent
  requests must agree on shared final state and executed receipts.
- Report the actual new stage definitions, required keys/support/work and
  comparison to v1. A truly removed physical operator need not have an executed
  v2 key; equivalent work cannot be hidden by fused records, cache hits, slab
  resets or renamed counters. A still over-budget closure remains UNKNOWN.

### File And API Boundary

Action 2 owns new files:

- `src/main/java/com/geolab/worldgen/natural/GlobalRoutedFluvialHistory.java`:
  the candidate executor with its own `VERSION`, immutable fixed-clock recipe,
  result/history/receipt identities and cumulative work manifest. Reuse the
  existing global `NodeKey`/`FaceKey`, initial-fact `Source` and allowance types
  where they already fit; do not reinterpret v1 stage-specific results.
- `src/test/java/com/geolab/worldgen/natural/GlobalRoutedFluvialHistoryTest.java`:
  independently traversed v2 reference, coupling/convergence cases and the
  frozen-clock real-source and adjacent-account gates.

The constructor accepts an existing `NaturalSparseParentPlan.Identity`,
`GlobalNaturalHistory.Source` and the candidate's own fixed physical recipe.
Expose `evaluate(Collection<GlobalNaturalHistory.NodeKey>,
GlobalNaturalHistory.Limits)` returning the candidate's own immutable `Result`.
Its history record must explicitly distinguish `fluvialReceiver`/
`fluvialDischarge` from `finalWaterReceiver`/`finalWaterDischarge`; no field may
pretend to be a measured post-cut v1 Q1. Include actual fixed steps, local
process amounts, before/after states, face receipts, per-step/total balances,
status/reason and cumulative required-work manifest. UNKNOWN returns no partial
physical stocks/receipts. Bind source, fixed recipe, version and global stage
addresses in all result/cache identities.

Keep `GlobalNaturalHistory` and its existing tests as v1 references. Do not
select v2 in the production entry or add a silent v1-to-v2 fallback in this
implementation task. Root/integration owns subsequent accepted-parent adapters
in `NaturalSparseParentPlan`, `NaturalMetrePlanSource` and
`SharedNaturalRegionCompiler`, coverage/native reconciliation, and the frozen
Gradle test entrypoints. Neither candidate task owns a glacier/lake/initial
environment rewrite or a budget/spacing/clock adjustment.

## Why Slabs, Shared Caches And Blocks Are Not The Primary Fix

Canonical time slabs can order traversal and evict completed values once all
consumers are proved finished. They reduce peak retained storage, not the union
of required historical keys. Backward geometry support and same-step upstream
passes still need the same mathematical closure. Keep a cumulative logical
manifest across slab transitions; reloading/eviction cannot renew allowances.

A shared cache can reuse exact version/recipe/source/global-node/time/stage
keys across adjacent requests. It helps repeated physical computation and
load-order consistency. The existing per-evaluation store already removes
identical recomputation inside a cold query. A warm query must still account
for its required logical support under the same allowance. Do not cache partial
UNKNOWN physical output or wait recursively on same-layer shared locks.

Block execution can amortize source access, improve layout and process a
closed upstream DAG in canonical order. It may actually evaluate extra nodes
when it eagerly fills blocks. A block edge is not a divide, and a scheduling
order from the initial graph is not whole-history route authority. Demonstrate
identical demanded support before calling it an exact improvement; fusion or
stage aliases alone cannot turn the current cumulative 2M-key failure into a
scientifically complete history.

## Delivery Boundary And Refusals

After an accepted source finishes full ordinary/adjacent requests, integration
must route `NaturalMetrePlanSource`/`SharedNaturalRegionCompiler` through that
executed parent and its canonical observation coverage/subaccounts, as already
specified by `NATURAL_PARENT_SOURCE_DECISION.md`. Preserve the legacy fixture
path. Do not infer that a standalone global-history test changed the actual
natural-world entry point. Exact native column/material/water reconciliation,
final detectors, quotas, glacial/debris continuation, melt-fed water, marine
connectivity and lake storage/spill histories remain required for full delivery.

Refuse initial-basin walls, assumed outside Q<=Qcap, made-up zero stock or zero
face witnesses, rainfall/solid truncation, host-only fallback, shortened
history, larger steps, spacing selected to make the gate pass and allowance
increases as the primary remedy. An independently justified later scientific
resolution study is distinct from changing 512 m to force this test to pass.

This reviewer edited only this new decision document. No Java changes, test,
build, runtime, native realization, deployment, commit or delegation was made.
