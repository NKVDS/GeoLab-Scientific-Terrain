# Exact Common-Scale Source Series

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Scope: causal migration query implementation,not a game release. All M0-M7
remain PARTIAL;goal ACTIVE. No installed package or production world dispatcher
is changed. This is a numerical executor,NOT a new depositional law.

## Algebra And Admission

`SparseSedimentSlabIntegrator.sourceSeries` keeps the original positive
Bernstein recurrence,coefficient traversal and directed FP rounding. For
positive triangle area `A`,maximum thickness `H`,minimum thickness `L>=0`,
define exact rational `alpha=A/H`. Unit-area product and tail integral
endpoints are `P_k` and `T_k`,with the SAME coefficient recurrence as reference.

```text
reference partial sum = alpha * sum(P_k)
reference remainder   = min(A*T_k,A*P_(k+1)/L) when L>0
                      = A*T_k                 when L=0
normalized remainder  = min(H*T_k,(H/L)*P_(k+1)) when L>0
                      = H*T_k                  when L=0
normalized allowance  = original_error / alpha
final endpoints       = alpha * normalized endpoints
```

The candidate performs unit-area exact accumulation and pays area/height
scaling once outside the iteration. It does not round rational partial sums,
remove sources,change terms/depth/error ceilings or substitute mass from solid
density. Positive scaling preserves endpoint ordering and the stopping width
inequality algebraically. Every performed rational/recurrence operation still
consumes the enclosing allowance and cancellation checkpoints.

This is NOT an identical admission protocol:intermediate rational bit sizes,
refusal locations and work charges can differ. New
`inventory-basis-scaled-series-shared-height-marginal-slab-v1` source observer
binds that numerical choice. Original eager/compiled/bounded/shared observers
remain selectable and default Arithmetic constructors remain unscaled. The
original rational-bit refusal diagnostic must still reproduce its refusal.

The completed causal joint query uses new
`joint-selected-stock-roof-scaled-source-rock-cells-v3`;package-private
`queryReference` retains the preceding v2 query including its original identity.
Both consume the same privately constructed physical graph,history,stock roof,
finite-water allocation and actual intact sources. No saved physical graph
identity or FORMAT2-11 encoding is changed. v3 here is a query executor version,
NOT a revival or replacement of historical V2/V3/V4 terrain-generation models.

## Verification And Preserved Failures

Evidence:`../feedback/evidence/CSG-SCALED-SERIES-20261018/`.

- `focused.log`:exit1/47s. New test incorrectly expected a one-term finite-depth
  nonanalytic reference to complete;the REFERENCE refused with
  `INTEGRATION_DEPTH_EXHAUSTED`. Initial frozen inventory retained. Dedicated
  exact insufficient-depth negatives remain for both routes;analytic fallback
  is separately checked with the existing eight-term policy. No physical
  precision or admission ceiling was loosened.
- `focused-final.log`:exit1/18s. New test incorrectly demanded a strict-positive
  lower endpoint from the legacy NONCOMPILED moment observer at subnormal
  thickness. Its existing dyadic widening can include zero. The repaired test
  checks exact unchanged legacy endpoints,explicitly proves its zero lower
  bound,and separately checks the ACTUAL compiled shared observer retains
  positive exact bulk/solid/mass. This is not a candidate-source loss or a
  science-oracle relaxation;both legacy and compiled contracts remain checked.
- `focused-verified.log`:exit0/28s,8 actionable(5 executed,3 up-to-date).
  New kernel301 checks,joint3,327,arithmetic118,997,shared kernel662 pass.
- `integrated.log`:exit0/54s,10 actionable(8 executed,2 up-to-date).
  New kernel301,joint3,732,FORMAT11 archive11,996,cross-JVM writer13/reader15
  pass. Original rational-bit diagnostic still refuses;bounded diagnostic
  completes with reason=NONE. Frozen source/config inventory876 files.
- `broad.log`:exit0/6m53s,100 distinct verifiers plus original diagnostic,
  115 actionable(111 executed,4 up-to-date). Independent final enumeration
  matches all876 source/config paths and hashes;zero drift. Exactly seven
  source/build paths differ from the preceding demand-source epoch. Original
  rational-bit refusal,bounded reason=NONE,three FORMAT10 pre-edit golden
  hashes and historical internal JAR hash are unchanged. See machine-readable
  `verification-summary.json`;no installed-game acceptance follows.

Kernel controls compare FULL canonical endpoint integers,not merely double
overlap:96 seeded random rational-area fixtures,large/small area scales,exact
and just-below stopping-width boundaries,translated clipping,zero-height
pinches,independent solid/mass angular oracles,analytic fallback,subnormals,
bits/depth refusals,own exact/one-short work,cancellation/retry and concurrency.

Actual three-epoch finite-LAB graph controls compare three neighboring
footprints,all19 requested heights,reverse/repeated/empty-source demands,every
source identity and physical receipt field,stock/pool correlations and phase
geometry. The candidate identity/observer hash are the only normalized fields
for exact receipt equality. Actual joint queries also compare every intact
source property,normal envelope,mass,coordinates,resolution and unresolved
obligation;comparison never relies on object identity or hashes alone.

## Performance And Remaining Gates

Integrated same-JVM alternating4warmup/8measured pairs,history precompiled:

| Scope | Reference median | Scaled median | Reference/scaled cumulative thread allocation |
| --- | --- | --- | --- |
|Positive-source footprint/bind/integrate|27.20055ms|20.85465ms|21,935,448 /15,810,824 bytes|
|Same four-cell query INCLUDING actual intact source|27.30995ms|20.685ms|21,943,568 /15,818,680 bytes|

These are the integrated focused run,NOT a full-matrix result. Source work
442,546->408,682;complete query442,778->408,914. Empty-source work remains4,788
and allocation457,744 bytes for both paths:there is no scale-factor work to
avoid. No broad acceleration claim follows from its noisy timing difference.

Final full-matrix same-JVM paired medians:

| Scope | Reference median | Scaled median | Reference/scaled cumulative thread allocation |
| --- | --- | --- | --- |
|Positive-source footprint/bind/integrate|27.9363ms|21.54595ms|21,934,104 /15,809,508 bytes|
|Same four-cell query INCLUDING actual intact source|26.4458ms|20.4126ms|21,943,304 /15,818,680 bytes|
|Empty-source footprint/bind/integrate|0.47865ms|0.49525ms|457,360 /457,360 bytes|

Full positive query is22.813% less time/27.911% less allocation in this series.
Empty-source timing is3.47% worse,with identical work/allocation;no general
gain is established for this route. Standalone new joint median20.15595ms/
15,828,664 bytes is NOT a paired comparison. FORMAT11 direct/retry rebuilds
remain8.08595/14.0275ms and9,939,984/19,174,984 bytes. Separate189-node FORMAT8
rebuild181.3406ms/196,664,972 bytes remains a major unresolved cost.

The positive query shows about23% less time/about28% less allocation locally,but
still allocates roughly16MB for FOUR requested cells. Allocated bytes are
cumulative current-thread allocations,NOT retained heap or native/off-thread
memory. The four-cell/source pipeline excludes upstream history/geology
compilation;archive rebuilding includes its own documented compilation.
Neither covers native sections,lighting,FULL,network,mesh,client frames,
save/reopen or retained memory. This is
NOT chunks/s and cannot be extrapolated to256 columns or the200-250 complete
interactive visible fresh chunks/s target. The target remains UNMEASURED/UNMET.

Natural source/exterior/receiver closure,mixed-source native quantization and
global debits,whole-history spatial rock mass,grain/weathering/refinement,
complete saved world dispatch,byte/lifecycle admission and real game/client/
save/reopen remain open. Invisible ground,stale flight updates,stutter and save
OOM are NOT proven fixed. No installed JAR/default/save/launcher/JVM/heap/pool/
assets/desktop/agent/commit/push change or package delivery.

The next performance candidate is invocation-local reuse of a product integral
already computed for the previous iteration's positive-height tail bound.
Currently it is recomputed at the next iteration's start. This is NOT yet
implemented or accepted;preserve coefficient order and independently compare
complete endpoints/work refusals before adoption. This candidate does not
replace the remaining physical/native/world migration gates above.
