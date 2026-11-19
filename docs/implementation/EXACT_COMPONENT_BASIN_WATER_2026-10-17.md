# Exact Component Storage And Conditional Basin Allocation

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: explicit finite-inventory scientific candidate, detached from production
selection/publication. M0-M7 and the complete migration remain PARTIAL/ACTIVE.
Not general transient hydrology, natural exterior closure or gameplay evidence.

## Identity And Inputs

```text
storage executor: exact-lower-star-component-local-face-storage-v1
water model: finite-inventory-determinate-exact-saddle-fill-and-merge-v1
water executor: local-face-component-capacity-deferred-frontier-bisection-v1
```

`SparseExactBasinStorage.compile(domain, forest, limits)` binds the SAME exact
stock-derived roof, original nodes/faces, exact atomic lower-star forest and
original finite per-node retained inventory. Foreign forests refuse. Existing
whole-mesh storage and single-basin model/executors remain unchanged and
independently callable. No saved recipe or default/model registry is changed.

## Component Storage

Each original triangle belongs to the forest region containing its exact
minimum vertex. Connected equal minima already share one atomic plateau owner.
For component b at `birth(b) <= h <= birth(parent(b))`, the triangle's sublevel
polygon cannot span two distinct positive-area lower components: its lower
vertices are connected by triangle edges. Thus its contribution belongs to
exactly one descendant region until that component's parent saddle. Above the
parent saddle this attribution is no longer valid; such a query refuses
`OUTSIDE_COMPONENT_HEAD_REGIME`, rather than extrapolating a child lake.

Compile each face kernel ONCE into its local region, using the existing exact
piecewise-cubic triangle profile. An iterative deterministic preorder gives
every subtree one contiguous range of local groups. Component storage sums that
range; no face kernel is duplicated into every ancestor and no rounded bed,
sampling, fitted hypsometry or whole-domain common water level is substituted.
Empty local groups have zero storage, not fabricated area. Input bit admission
precedes foreign/out-of-regime dispatch. Original8192-bit arithmetic cap remains.

Each exposed edge belongs to its exact lower endpoint's region. Propagate its
first contact upward through the forest; disconnected components do not inherit
each other's exterior contact. These are UNKNOWN edges, not walls/outlets.
Geometric storage may be queried at an exterior head but grants no water rights.

## Conditional Fill-And-Merge

The candidate assumes only relaxation of the finite inherited inventory on a
fixed impermeable PL roof, without additional forcing, sinks, wave overshoot,
groundwater or a claim of natural physical closure. It defines a DISTINCT model
identity. No stock is replayed, scaled by area, normalized or rounded to a voxel.

Bottom-up, for region b with original subtree stock W, compare W with exact
component capacity `V_b(birth(b))`. Child capacities use the SAME roof:

- `W >= V_b(birth(b))`: sufficient inventory can fill all lower branches to the
  shared saddle. Resolve one connected pool, even if an insufficient lower
  saddle split was previously unresolved. Exact equality is one atomic
  connected saddle state; simultaneous three-way events are not pairwise ties.
- `W < V_b(birth(b))`, no local merge stock, no child excess/unresolved split:
  retain the existing disjoint child pools and their potentially unequal heads.
- Otherwise defer `SADDLE_RECEIVER_UNRESOLVED`. A higher fully filled component
  may resolve it; a final unresolved frontier withholds the ENTIRE allocation.
  In particular, insufficient spill/local saddle water does not invent
  sub-saddle receiver fractions, average child heads or force shallow sources.

An interior parent saddle permits exact capacity equality and carries any
excess to its parent. At the first UNKNOWN exterior, equality OR excess refuses
`BOUNDARY_UNKNOWN`. A capacity at/below a positive connected pool's birth also
refuses. This is conditional final-state noncontact, not proof that unspecified
exterior inflows or historical transient fluxes are closed.

Connectivity/capacity selection runs before numerical head inversion. Only
surviving final pools receive bounded exact bisection; discarded children are
not refined. A retained control has a positive underfilled child but exact final
saddle head: zero versus16 requested refinements consume IDENTICAL work, proving
the child solve was not silently performed. Pool endpoints are observations of
ONE implicit root `V_b(h)=W`, never independently spendable stocks.

Supported allocations retain an antichain of disjoint subtree pools. Every
positive original local stock has exactly one final conditional owner; exact
pool stock sum must equal original domain retained inventory. The inherited
scalar reduction residual remains explicit and is not credit. There is no
global debit, water-source spatial partition or native publication authority.

All traversals are iterative, invocation-local and bounded. Basin/face admission
precedes grouped copies; final pool cardinality and all work are bounded.
Cancellation propagates. Late query/build/second-pool/work failures withhold all
result capabilities, pools and ownership maps; no successful prefix escapes.
Completed owners contain immutable profiles/regions/receipts, not domain,
history, forest, solver, callbacks, arithmetic or shared mutable scratch.

## Controls And Evidence

`verifySparseExactBasinWater`:485 checks. Independent exact rational polygon
clipping/integration and original-graph sublevel flooding, not production cubic
profiles, control every queried component. Unequal separate heads, one-sided
excess with sufficient total, exact two/three-way saddle equality, nested lower
ambiguity resolved by sufficient higher stock, two sub-ULP-distinct saddles,
disconnected supports, coordinate30000000/reversed input, positive subnormal
stock, ambiguous insufficient split refusal, boundary equality/excess/low-edge
refusal, foreign input, exact/one-short budgets, late pool limit, cancellation
and concurrent scratch are covered.

`verifyCausalExactBasinWater`:4266 checks on the SAME actual85-node/144-face
finite history, with inherited original retained stock and reduction residual.
Independent component geometry, original per-stock ownership and exact
single-basin predecessor head-endpoint/stock parity pass. Actual fixture has
ONE basin: this is NOT accepted natural multi-basin history or spatial water
source closure. New identities are distinct; no old receipts are rebound.

First eager candidate run: exit0/51s,9 actionable tasks,249 mathematical checks;
intermediate deferred candidate exit0/37s,6 tasks,391 mathematical checks. These
historical source epochs are not pooled with final evidence. One later test
failed because its synthetic fixture lowered a boundary node but hardcoded
the exposed edge contact to3m. Corrected fixture derives the true exact endpoint
minimum, matching normal domain compilation. Failure retained; product formulas,
caps, budgets and rejection rules were NOT relaxed.

Corrected final-source dedicated run: exit0/20s,6 actionable tasks (3 executed,
3 up-to-date),485 mathematical/4266 actual-history checks. Full frozen-source
matrix exit0/5m20s/85 actionable tasks (81 executed,4 up-to-date), including76
verify tasks and the original diagnostic. All eight frozen source/build hashes
and internal JAR reread unchanged. Logs/hashes: [evidence index](../feedback/evidence/CSG-EXACT-BASIN-WATER-20261017/README.md).

## Performance And Next Gates

Same-JVM alternating4 warmups/8 samples, actual SINGLE basin, finite inputs
precompiled. The preparation cost includes exact triangle profiles; solves
include16 head refinements. Cumulative current-thread allocation is NOT retained
heap. Dedicated-run medians:

| Scope | Time | Thread-allocated bytes |
| --- | --- | --- |
| component storage preparation | 3.34165ms | 1802288 |
| original single-basin solve | 37.26925ms | 6656560 |
| new forest solve | 39.51630ms | 6674716 |
| samplewise new preparation + solve | 42.79340ms | 8477004 |

New solve is ~6.03% SLOWER on this finite fixture; this candidate is capability
migration, NOT a demonstrated single-basin speedup. Multiple queries still
allocate MB and subtree capacity work can repeat along deep ancestors. Deferred
frontier inversion demonstrably removes discarded child refinement, but no
general speedup, production byte lifecycle, GC/frame tails or complete visible
fresh chunks/s can be inferred. Broad-run and dedicated samples stay separate.

Immediate spatial integration boundary found in current source:
`SparseConservativeSedimentStratigraphy.Program.collect` knows original triangle
IDs, but its private prepared `Contacts` retains only bed/roof fields. The old
single-pool observer deliberately uses one head over all contacts. A multi-pool
adapter MUST preserve each contact's original face identity, bind it through
the SAME forest to the final allocation frontier, and integrate the appropriate
pool's shared head on that face. Absent/foreign face ownership must refuse,
not mean dry air. Dry unoccupied regions may only be classified from a complete
bound allocation. This adapter and its own numerical identity are NOT yet
implemented; reusing the existing global-head observer would be incorrect.

2026-10-18 follow-up: the missing original-face identity/adapter is now an
explicit tested candidate, not an implicit change to the old global-head route.
See [face-bound phase/source join](FACE_BOUND_BASIN_PHASE_2026-10-18.md) for
current evidence and remaining natural/production/publication limitations.

Still required: actual multi-basin accepted natural history; explicit insufficient
saddle receiver/flow allocation, losses/transients and evolving source/receiver
closure; unknown exterior expansion/reconciliation; spatial water/source/air
partition on the same faces, canonical debit ownership, mixed native allocation
and residuals; grain/weathering/adaptive refinement; selected persistence/world
dispatch; bounded retained-memory lifecycle; ServerLevel/light/FULL/render/reopen,
long-flight update and save-OOM acceptance. View32/firework33.5m/s/200-250 COMPLETE
interactive visible fresh chunks/s remains unmeasured/unachieved. No invisible
ground/stutter/save-OOM fix proved. No JAR rebuild/deploy, assets, saves, launcher,
JVM/heap/pool/default changes, desktop control, new subagents, commit or push.
