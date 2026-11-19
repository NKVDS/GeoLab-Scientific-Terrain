# Fixed-Bed Full-Dual Routed Support Closure

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17. QA-only migration increment. This is a constructive support
discovery implementation for an admitted fixed-bed discrete model, not a
certificate for arbitrary evolving terrain, continuous drainage, lakes or MC.
M0-M7 remain partial. No installed package or saved production route changed.

## Why the Rectangular Parent Cannot Supply This Proof

`NaturalSparseParentPlan` constructs complete triangles inside a rectangular
work envelope. Its boundary corner control volumes contain only the included
triangle thirds. This is a consistent prescribed finite laboratory domain,
but is not the complete control area of the corresponding global lattice node.
An initial favourable exterior slope or a matching witness string cannot close
the omitted area, its rain, its upstream routing or its subsequent material
history. Existing laboratory tests are not reclassified as natural closure.

The new `CausalFixedBedCatchments` therefore does NOT wrap that rectangle with
`BoundaryWitness.divide`. It discovers whole routed node components first,
retaining their full dual control volumes. A separate conservative geometry/
reconstruction adapter is still required before these supports can enter the
existing triangle/water/native publication chain. Disabling the reconstruction
area/conductance checks would be incorrect.

## Admitted Model and Constructive Proof

Model: `causal-fixed-bed-full-dual-catchments-v1`.
Executor: `bounded-bidirectional-route-closure-v1`.

- Source is an actual compiled `CausalDryProgram`, not an arbitrary surface or
  boundary callback. Its geological roof supplies every selected and fringe
  node. Missing declared geological support returns UNKNOWN, never a wall.
- Bare initial bed; no sediment/mobile stock, imported material/water or
  water-head feedback. For each selected epoch, active diffusion requires
  `D=0`; active stream erosion/transport requires `K=C=0`. Dormant coefficients
  do not activate dependencies or cause irrelevant refusal. These are sufficient
  admission conditions, not a claim that all other fixed-bed cases are invalid.
- Under those conditions every actual admitted operator preserves nodal bed
  elevation throughout the ordered history. Geological prehistory is frozen;
  this producer does not execute additional uplift, intrusion or deformation.
- Neighbours are the four global corner-centre edges, not metre-grid D8.
  Routing uses the existing internal-face distance `s/sqrt(2)`, strict positive
  greatest computed slope, and stable node-name ties. Equal-height neighbours
  do not invent a flat escape. This is the admitted discrete routing model,
  not proof of a continuous watershed or a flat-water hydraulic solution.
- For every selected node, include its real receiver and every adjacent node
  whose real receiver is the selected node. Each exterior candidate's receiver
  is itself evaluated using all four actual neighbours, including fringe
  samples. Repeat until the queue is empty.

At successful termination no directed routing edge crosses the selected cut
in either direction. Every finite upstream path ending in the component is
included by reverse closure; every downstream path stays in the component.
Strict descent prohibits cycles. The finite component has one terminal sink;
different terminal sinks remain independent components even when search
envelopes overlap. Multiple seeds in one component deduplicate its actual
nodes and rainfall area. An unbounded or too-large dependency is UNKNOWN at
the declared work/sample/member limit, not a finite-radius approximation.

For lattice spacing `s`, a complete corner owns eight triangle thirds,
`A_corner=2*s*s/3`; a centre owns four, `A_centre=s*s/3`. A routed cut is between
full control volumes. Its nodes are NOT clipped to the player's observation
window or the BFS sample envelope. Returned components contain real selected
nodes, receiver relations, complete cut faces and unit-multiplier rainfall/
runoff rates. They contain no independently spendable water receipt.

## Identity, Reuse and Ownership

The geometry source binds actual geology/seed/history identity, ordered
evolution plan, lattice spacing and the new model/executor. Component topology
binds that source, canonical member set, sink and all cut relations. Observation
seeds, seed order, duplicate observations, work counts and discovery budgets do
not determine physical identity. Climate/constitutive inputs remain bound to
the distinct physical-rate identity, including dormant inputs conservatively.

`recomputeRunoff` reads the frozen actual routes and full areas. It performs
three metered node passes plus one forcing preflight, without another source
evaluation, exterior query or upstream search. Descending elevation/name
accumulation remains canonical. Sorting, map operations, copying and hashing
still cost CPU/memory; the visit count is not an elapsed-time complexity claim.
Actual historical maximum rainfall multiplier and process activation survive
in the detached component, so reuse cannot bypass nonfinite forcing admission
or activate an unproved bed-changing operator. This is rate recomputation,
not a second credit of historical rain or a lake fill.

Completed ownership retains only detached immutable values/lists. It does
not retain geology, declarations, history objects, source/exterior callbacks,
search caches or a solver. Every search has a single allowance across source
evaluation, fringe/closure and freezing, plus separate bounded member/sample
admission. Oversized seed lists refuse before iteration/copy. Cancellation
propagates; UNKNOWN returns no partial component. These structural bounds are
not a production byte reservation, retained-heap or save-OOM acceptance.

## Verification

`verifyCausalFixedBedCatchments` uses a real sourced geological declaration,
including its intrusion/stripping and two prescribed folds. The actual folded
roof produces a nontrivial component: 141 full control volumes, 68 routed cut
faces, 221 sampled selected/fringe nodes, 5,255 logical discovery visits.

- Independent analytical geological heights and dense all-neighbour routing
  enumerate the whole test domain and trace each node's sink. Exact member,
  receiver and cut comparisons check both omitted upstream and extra nodes.
- Independent adjacent-triangle-third integration checks full areas; stable
  runoff accumulation checks every node, not just a terminal identity string.
- The existing `SparseLandscapeEvolution` executes two ordered epochs on the
  actual discovered full dual graph. Rainfall and retained finite runoff close;
  every bed bit remains unchanged; no laboratory wall or invented export is
  used to select the routed component. Its QA mesh still has no final hydraulic
  or native publication authority.
- Different interior seeds, reversed/duplicate seeds, concurrent discovery,
  overlapping closure and a distinct neighbouring catchment test canonical
  components. Larger work admission does not reinterpret their identity.
- Five rainfall rates and another runoff fraction compare reused rates against
  full independent discovery, including exact node values and physical IDs.
  The 141-node fixture uses 424 rate visits versus 5,255 discovery visits.
  This is a logical-work comparison, NOT a measured generation speedup.
- Active/inactive process masks, retained extreme historical multiplier, flat
  and dry cases, nonfinite forcing, missing source borders, extreme coordinates,
  oversized seeds, each budget, immutable ownership and observed early/middle/
  late cancellation exercise refusal and clean retry.

The first run failed test compilation: the test used `exportedCubicMetres`
instead of the actual `WaterBalance.outletExportCubicMetres` accessor. Only
the test call was corrected; no physical condition was relaxed. Corrected
initial discovery: exit 0, 18s, 12,046 checks. The subsequent combined archive/
dry/rock/water/contracts/cancellation run passed exit 0, 1m3s / 17 tasks, with
12,073 catchment checks before the final selective-process additions.

Raw logs are retained under
[`CSG-FIXED-CATCHMENTS-20261017`](../feedback/evidence/CSG-FIXED-CATCHMENTS-20261017/).
Final current-source combined run: **exit 0, 2m29s / 31 Gradle tasks**.
The new catchment test passes **12,079 checks**, including the final selective
activation/multiplier and deep-ownership checks. The suite also passes shared
manifest 20,073, its two-process rebuild 17, dry archive 203,083, dry dense
2,179,173, shared rock 18,555, rock evolution 4,127, changed-bed water 5,132,
fixed-bed water 8,594, terminal transfer 120, hydrology 168, scalar 119,164,
landscape 150, chronology 131, metered reconstruction 11,743,250, actual parent
2,897, architecture 85, work graph 70 and cancellation. Native storage passes
46,183,664 checks plus its actual section/light/origin regressions. These native
fixtures remain detached; `ServerLevel`, FULL and actual world reopen are not
thereby accepted. OSHI/WMI/counter warnings are nonfatal environment diagnostics;
corrupt attachment refusals are intentional negative cases, not fixed by
changing registry or system configuration.

Source SHA256:

| Source | SHA256 |
| --- | --- |
| `CausalFixedBedCatchments.java` | `b3aa2baba56b28fd0f7ad0e0bbc25258c8e3581b3dd04743afa688648d2ddf0b` |
| `CausalFixedBedCatchmentsTest.java` | `67c9895de2a6649037a63e49e472417422c5c9e19f59bb34e4e10490c6037266` |

Internal JAR SHA256, independently read and matching the final native launch
marker: `0181e1e82aee3c9eb5181f01308f7177503ef0b6a236d4bfb77c4f4b988f9492`.
All 12 new product/nested classes are present; no QA/test companion payload is
bundled. This artifact still has `.10` metadata and is NOT the immutable
installed playtest.10. It has not been deployed or graphically tested.
All four archived raw logs were copied and SHA256-compared with their originals.

## Remaining Gates and Performance

This closes **fixed-bed routed support discovery**, not all natural historical
boundaries. Evolving erosion/deposition/diffusion can change the routes and
requires a different coupled closure. Groundwater/leakage, transient hydraulic
head, flat-water connectivity, overbank/terminal spill and backwater may cross
this routed cut; none is silently certified by the static graph proof.

Next dependencies: conservative dual-volume geometry/reconstruction and actual
finite-water receiving geometry, then coupled changing-bed support discovery/
merge; saved component/activation dispatch and bounded transactional world
ownership remain separate gates. Existing legacy/laboratory executors were not
rewired to consume these components. No FULL/world-reopen/rendered-flight,
frame-tail, retained-heap or OOM acceptance was performed by these pure tests.

The one-shot discovery timing (44.1916ms in the final run) is a stage/JIT
diagnostic only. This code has not accelerated the production default cold
planner. The final native harness's legacy cold-halo observation is
**9,190.0282ms**; its distinct warm native sample is 16.6889ms and excludes
preparation. They are neither this stage's baseline nor a controlled regression
comparison with earlier runs. Do not divide these times or convert
the rate-work reduction into MC chunks/s. The target of 200-250 complete
visible fresh chunks/s remains unmet/unproven, as do first-world and sustained
flight acceptance. No asset download, installed-JAR replacement, save edit,
launcher/JVM/heap/pool change, commit or push occurred in this increment.
