# Global History Closure Optimization Decision

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Date: 2026-10-04. Status: source review and implementation-ready proposal, not an executed optimization or production COMPLETE result.

## 1. Decision

Implement one narrow optimization: **demand-specialized hillslope face evaluation with exact empty-donor pruning**. Discover the two endpoint states first. Expand the donor's complete outgoing-demand stencil only when the face has nonzero computed raw flux and the contemporary donor sediment stock is strictly positive. Use the same face evaluator for DIFFUSED updates and account-boundary receipts.

Concurrent source edits during this review have already added the five-node first phase and empty-donor expansion. Those changes were not made or tested by this reviewer. Complete the finite-arithmetic guard and minimal account-face demand described below, then verify the optimization as a distinct change; do not mistake its presence in source for a passed production gate.

This removes provably dead diffusion dependencies; it does not seal a basin, approximate a small transfer, or change the 50 x 200-year clock. It is justified independently of Qcap. It can reduce closure growth in bare and sediment-starved terrain, but the inspected evidence does not prove that it will contain the complete production closure within any stated allowance. If the remaining contemporary drainage/history closure exceeds the allowance, the result must remain UNKNOWN.

Do not adopt outside-history interval pruning based only on K*sqrt(Qcap)*dt. Qcap is an applicability limit checked after actual upstream discharge closes, not evidence that an unevaluated outside CUT/FINAL history obeyed that limit.

## 2. Evidence And Files Inspected

The following files were read; line references describe the inspected source snapshot and must be refreshed after concurrent source edits:

- `src/main/java/com/geolab/worldgen/natural/GlobalNaturalHistory.java`
- `src/test/java/com/geolab/worldgen/natural/GlobalNaturalHistoryTest.java`
- `src/main/java/com/geolab/worldgen/natural/InitialDrainageGraph.java`
- `docs/implementation/NATURAL_PARENT_SOURCE_DECISION.md`

Supplied run evidence, not reproduced in this review: seed 440088799599254137, the exact 10000-year history with 50 fixed 200-year steps, approximately 131k global nodes, 7.175M stage keys, 172.6M logical work, maximum explicit-stack depth 372, 122 seconds and about 2 GiB heap; UNKNOWN at a node allowance. Initial basin discovery was COMPLETE. A separately reported 40M-work/2M-stage allowance has not produced production COMPLETE either. The last reread of `GlobalNaturalHistory.java:119` declares 65,536 nodes, 2M stage keys, 262,144 faces, 40M work and 120 seconds. The large supplied run predates that tighter allowance and the concurrent pruning edit; it is not a measurement of the new branch.

No Java file was edited. No compilation, test, production probe, deployment, native realization or Minecraft run was performed for this decision.

## 3. Line-Grounded Diagnosis

### Already memoized, not an exponential recursion tree

`ValueStore` in `GlobalNaturalHistory.java:266-285` stores each `(step,op,node)` once in sparse per-node time slots. `evaluate` at lines 330-349 checks stored values and computes each logical key only once. The current allocation optimization changes storage, not the dependency graph. Sharing identical completed stage keys cannot remove the millions of distinct required keys already observed.

The evaluator uses an explicit stack, not a recursive Java call chain. Depth 372 alone is not evidence of a JVM stack overflow. Approximately 54.8 retained stage keys per sampled node and 24 logical visits per retained key in the supplied incomplete run are useful diagnostics, not a complete complexity profile.

For K unique required keys and E dependency/probe visits, memoization bounds repeated computation by K; traversal remains proportional to E plus bookkeeping. The spatial support itself can keep growing. In a purely local fixed-radius process, the footprint grows with the number of steps, rather than multiplying independently by four at every branch. Here same-step steady discharge/solid transport adds complete upstream graphs whose extent is not bounded by one cell per 200-year step.

### Where unnecessary support enters

In the first inspected snapshot, `dependencies(DIFFUSED)` at lines 355-360 unconditionally requested the full Manhattan-radius-two set whenever diffusion was enabled: 13 prior-state nodes, even if every candidate donor owned zero sediment. This support exists to calculate donor stock limiters, not to create or erode bedrock. In the last reread, those lines request only the centre/cardinal states; the new `diffusionDependencies` at lines 389-399 adds donor neighbours only for non-flat, nonzero-conductance faces with nonzero donor stock. This implements the proposed core specialization, but has not been behaviorally verified by this reviewer.

The first snapshot's `diffusion` read every donor neighbour before applying `stock.sediment()/outgoing`. The current method at lines 464-475 now returns signed zero for zero raw flux or empty stock. However, line 469 returns before `calculated(raw,outgoing)` at line 475. Insert `calculated(raw)` before the early return: an infinite or NaN raw operand must not be laundered into a finite zero merely because the donor is empty. Finite input factors do not guarantee finite intermediate products in the current multiplication order.

The current account-face loop at lines 547-552 still evaluates both endpoints' complete DIFFUSED states merely to make the inputs of a single boundary diffusion face available. The face itself uses previous-stage geometry, not either endpoint's newly DIFFUSED state. This forces support unrelated to that face receipt even after the empty-donor specialization.

### Where real support cannot be removed

ROUTE0/1/2 at lines 362-369 inspect contemporary neighbour geometry. Q0/1/2 and PASS expand actual reverse predecessors at lines 344-386. Each such route probe can demand another node's entire prior geometry/history. CUT uses Q0 and DIFFUSED geometry at lines 430-440; deposited material changes FINAL geometry at lines 442-454; final routing and sink-water accounting use that geometry at lines 455-459.

Consequently an initial basin can acquire or lose receivers after cutting, diffusion or deposition. `InitialDrainageGraph.java:18-26` and `52-54` expressly deny whole-history zero-flux authority. Its basin search at lines 277-305 certifies initial receivers and initial exterior probes only. Its tie-breaking rule at lines 250-254 uses string identifiers, whereas GlobalNaturalHistory at lines 415-417 uses numeric NodeKey order; initial routes must therefore not be blindly installed even before historical geometry changes.

`naturalSource` at `GlobalNaturalHistory.java:243-246` supplies initially bare, zero-sediment rock. This is a real source fact, not a rectangle boundary. However, stream cuts create mobile material and PASS deposits it. Initial zero sediment is not a certificate for later epochs.

## 4. Exact Face Identity And Proof

Retain the current arithmetic order and physical operator. For an oriented face a->b, with contemporary previous-stage surface s, harmonic diffusivity D and donor d:

```text
raw = D(a,b) * (s(a)-s(b)) * dt * (1-porosity(d))
outgoing(d) = sum over four cardinal neighbours e:
                D(d,e) * max(s(d)-s(e),0) * dt * (1-porosity(d))
F(a,b) = raw * (outgoing(d)>0 ? min(1,S(d)/outgoing(d)) : 1)
```

All stored states used here have nonnegative actual solid stock S. The exact pruning predicates are:

1. `raw == 0`: the face transfer is exactly zero under the existing finite arithmetic. This includes a truly flat face, zero conductance and a zero already produced by the existing arithmetic; it is not a new small-transfer threshold.
2. `raw != 0 && S(d) == 0`: the outgoing-demand sum includes this face's positive donor demand. Hence outgoing is positive and the common limiter is zero. Return `raw * 0.0`, preserving its signed zero, without asking for the other donor-neighbour states.
3. Otherwise request every donor neighbour and compute the unchanged denominator/limiter. No positive stock or tiny nonzero flux is pruned.

The empty-stock witness must be the exact committed INITIAL/FINAL state at `previous(t,d)`, using the current step's global address and time. It includes all earlier imported, deposited and diffused material. It cannot be an initial-host estimate, a stock from a different substage, an observation fraction, an epsilon test, an absent cache entry or a failed history evaluation.

For every fully valid reference history, these branches give the identical signed face flux and therefore identical DIFFUSED stocks. Shared face evaluation supplies exactly the same debit and credit, so the solid ledger remains unchanged. Induction over the fixed step/substage DAG then preserves CUT, routing, discharge, deposition, stored water, account histories and nonzero receipts, provided all non-diffusion computations remain unchanged.

This is an exact optimization of the declared discrete operator, not proof of continuum accuracy, physical calibration, hydrological completeness, lake behavior or native material publication.

### Invalid-input scope

Retain validation of both endpoint inputs, their required previous-stage states, conductance, porosity, raw arithmetic and actual contemporary stocks before minting a zero witness. UNKNOWN in any retained operand stays UNKNOWN. Active-donor stencils still require complete source/state/parameter support and finite outgoing arithmetic.

A structurally eliminated donor-ring value is no longer a physical dependency of a certified zero face. An eager reference may previously have failed while inspecting such a dead operand; this proposal does not claim identical UNKNOWN diagnostics for malformed data in removed dead branches. Version and document that narrower dependency contract explicitly. Do not silently cache a previously UNKNOWN endpoint as a zero witness or suppress an invalid operand that remains on any active path.

## 5. Implementation Plan

Add a typed memoized face operation addressed by `(parent,recipe,step,canonicalFace)`, and optionally a shared `(step,donor)` outgoing-demand operation. These are evaluation responsibilities, not a new physical substep or source port.

```text
evaluateDiffusionFace(t,face):
  read and validate both endpoint inputs
  require the two exact previous-stage endpoint states
  calculate the same surface drop, donor and raw flux
  require finite raw and nonnegative donor stock
  if raw == 0: record exact-zero witness; return raw
  if donor stock == 0: record empty-donor witness; return raw*0.0
  require previous-stage states at all four donor neighbours
  calculate outgoing in the existing canonical neighbour order
  return the existing limited signed flux
```

For DIFFUSED, replace unconditional two-ring expansion by two phases:

1. Obtain its own previous state and the endpoint states needed by its four faces. With the conservative first implementation, this is the five-node centre/cardinal set.
2. Classify each face with the exact predicates above. Add remaining donor neighbours only for active faces, then complete their common stock limiters and update sediment in the current canonical face order.

The iterative evaluator now supports late diffusion dependency expansion alongside Q/PASS at lines 344-345. Preserve that separation rather than using recursive Java calls or treating a missing operand as zero. Multiple active faces with the same donor must share the same outgoing-demand value and common limiter.

Change the hillslope branch of the account-face loop to demand the typed face operation directly. Do not evaluate both complete current DIFFUSED endpoints solely for one face receipt. A boundary face remains globally addressed and contemporary; no recipient rectangle supplies a state or boundary condition.

Always register the required global face/endpoint identities and charge the branch tests, retained logical visits and witness work. Count cached retained work under the same logical manifest policy; a warm cache or another request cannot renew a budget. A skipped mathematical dead branch need not be charged as a computed 13-node stencil, but that changed demand graph needs a versioned manifest. Preserve the transactional UNKNOWN behavior at lines 571-578: no partial stocks, histories or transfers escape.

Zero witnesses bind the executor version, recipe/fixed step, face, previous endpoint state identities, exact donor stock and the parameters/raw arithmetic used. They authorize that face at that time only. Re-evaluate after any incoming material, process/recipe change or continuation; do not turn one zero witness into a permanent historical wall.

Keep this optimization's acceptance evidence separate from Sol's concurrent allocation rewrite; report which change reduces allocations and which reduces required nodes. Do not add global clock changes, channel physics changes or a general continuation refactor. Update executor/dependency versioning deliberately. Across versions compare physical numeric values and normalized face/time receipts; within the new version preserve shared receipt IDs and request-order invariance.

## 6. Expected Benefit And Remaining Lower Bound

For a DIFFUSED node whose four faces have empty donors or zero raw flux, prior-state support falls from 13 nodes to five. For a single account-boundary face, minimal support is its two endpoint states plus the active donor's other three neighbours, not two complete 13-node DIFFUSED stencils. Positive-stock faces retain the complete original support; worst-case spatial closure is unchanged.

Production begins bare, so the exact zero branch is applicable to initial sediment flux. Later benefit depends on where actual deposition has created sediment. No claim is made about the proportion of zero branches at step 49, heap reduction, runtime reduction or production completion without measurement.

This optimization does not shorten complete upstream Q/PASS traversals, freeze receivers or guarantee a finite basin footprint for an arbitrary source. Even an improved allocation layout plus this pruning may still exceed the node/work/time budget. Raise no success claim until the actual unchanged-clock seed and adjacent-region requests finish with COMPLETE and reconcile their accounts.

## 7. Why Other Proposed Shortcuts Are Not Approved

**Exact stage-DAG reuse:** continue memoizing identical full key identities. Cross-time or cross-ROUTE0/1/2 aliases require exact geometry, receiver, forcing, stock and dependency equality, not a claim that erosion is small. Same receiver alone is insufficient: changed slope changes erosion/capacity, and unchanged local geometry does not establish unchanged upstream discharge. Initial graph orders may guide scheduling only after actual receivers are rechecked, as the parent source decision at lines 144-146 requires.

**Zero process/input specialization:** absence of local rainfall does not imply zero discharge; absence of local sediment does not imply zero incoming stream solid. Zero stream erodibility stops local detachment but not deposits from upstream. `streamErosion=false` does not eliminate rainfall/routing/water accounts. A later implementation may specialize an algebraically dead demand, but it must separately prove every effect being removed. The present proposal removes only an unnecessary diffusion donor denominator.

**Qcap-based outside intervals:** Q at `GlobalNaturalHistory.java:422-427` is first accumulated from all actual contemporary upstreams and then checked against the ceiling. Using the ceiling to bound an unevaluated external CUT/FINAL state reverses this implication. If an outside Q exceeds the ceiling, the code would return UNKNOWN; it cannot be assumed to have a valid bounded cut so that its possible receiver capture can be dismissed. Small K also does not bound concentrated deposition: capacity uses Q, slope and dt at lines 446-449, and sediment supply comes from the entire upstream graph.

Interval pruning is permissible only with a separately verified certificate that covers all alternative exterior routes, actual discharge applicability, cut/deposit/diffusion states and all fixed substages over the claimed interval. Strict route exclusions must include every competitor and the deterministic tie rule; near ties remain unresolved. The certificate must not require the very unclosed history it purports to bypass, or assume Q<=Qcap without independent proof. No such usable certificate was present in the four inspected files. Until one exists, evaluate the actual dependency or return UNKNOWN.

## 8. Required Tests Before Accepting The Optimization

Extend `GlobalNaturalHistoryTest`, retaining its independent fixed-clock materialized reference at lines 85-130 and its actual seed at lines 166-177. The existing reference tests three years, not production closure; its manufactured outer zero-rain/zero-soil plateau is not a production boundary certificate.

| Test | Required assertion |
| --- | --- |
| Bare first stage | All physically initialized zero-sediment faces produce exact zero, with fewer second-ring requests than the eager implementation. Nonzero rainfall and cuts still execute; no source rectangle is sealed. |
| Empty donor, wet receiver | Downhill empty donor cannot send solid even when its receiver contains sediment. No denominator-ring state is requested solely for this zero face. |
| Active donor limiter | Four outgoing demands compete for one positive stock, including unequal porosity/diffusivity. Shared face fluxes and donor total are bitwise equal to the eager valid reference in canonical arithmetic order. |
| Zero becomes positive | An initially dry donor receives a nonzero deposit, including a very small positive stock, and subsequently requests its complete demand stencil. No retained initial-zero witness suppresses later transport. |
| Signed zero and small flux | Preserve existing zero signs and nonzero sub-threshold transfers; introduce no epsilon floor. Check final stocks and nonzero receipt volumes as well as balances. |
| Zero/positive conductance and flat faces | Match original harmonic conductance, exact flat flux and valid arithmetic. Invalid required input or nonfinite raw remains UNKNOWN. |
| Empty-stock arithmetic overflow | For example D=1e305, h=512, porosity=0, dt=1e-302 years and a 2000 m drop: dt is below the declared diffusion bound of approximately 1.31e-301 years, but the current `D*drop` intermediate overflows before multiplication by dt. With empty donor stock the result must still be NONFINITE_OR_UNBALANCED, not signed zero. This is a generic numerical-validation fixture, not a realistic production parameter set. |
| Boundary receipt demand | Query one crossing face without forcing both current DIFFUSED endpoint outputs. Its executed signed receipt equals that obtained inside a complete account history. |
| Missing support | Missing endpoint/previous history or an active donor-ring input produces UNKNOWN with empty physical output. A removed dead ring cannot be used as an endpoint-zero substitute. |
| Contemporary upstream and overflow | Perturb a real outside upstream source and force Q>Qcap; dependent results remain applicability UNKNOWN. Deposition-driven receiver capture is retained. This change must not reuse an initial basin wall or a Qcap interval. |
| Request/cache replay | Separate/combined adjacent accounts, reversed input order, negative coordinates, cold/warm/evicted/concurrent cases agree in numeric node/face results and normalized receipts. Logical allowances are not reset by a witness/cache hit. |
| Reference and unchanged production clock | Match the independent finite-reference interior, then run the real seed at 50 x 200 years under frozen reported limits. Publish exact status, nodes, stage keys, zero/active face counts, logical work, time and heap; UNKNOWN is a failure of the production gate, not success of the optimization. |

Instrumentation must distinguish zero faces skipped, active faces evaluated, unique required nodes/keys and cache hits. Fewer allocations without fewer required nodes is an allocation improvement, not demonstrated closure containment. Tests proposed here were not executed in this review.

## 9. Refusal Conditions

Refuse any zero-face certificate if either endpoint history is UNKNOWN, its required contemporary state/input witness is missing/stale, or required arithmetic/support is invalid. Refuse empty-donor pruning whenever donor stock is positive; an independently proven finite `raw == 0` may still prune such a face. With nonzero raw and positive donor stock, require the full outgoing-demand stencil or return UNKNOWN. Preserve UNKNOWN at any exhausted allowance.

Refuse claims of historical closure from an initial basin, Qcap-only outside bounds, locally dry rain/soil, unchanged local receiver, warm caches, tiny transfers, a shortened history, a larger step, an account rectangle boundary, or host terrain substituted for UNKNOWN.

The approved implementation scope is exact removal of dead diffusion dependencies. Whole-production closure containment, scientific convergence/calibration, coast/lake/ice support, native stocks and natural-world publication remain separate and unproved.
