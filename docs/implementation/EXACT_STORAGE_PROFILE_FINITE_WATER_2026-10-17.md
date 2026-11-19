# Exact Storage Profiles And Conditional Finite Water

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17, Asia/Shanghai. Continuation of
[exact-roof hydraulic inputs](CONSERVATIVE_EXACT_ROOF_HYDRAULICS_2026-10-17.md).
[Frozen source/log evidence](../feedback/evidence/CSG-EXACT-STORAGE-FINITE-WATER-20261017/README.md).
This is still explicitly selected detached work, not a new production default.

## Exact Hypsometry, Not Curve Fitting

`Domain.prepareStorageProfile(maximumWork)` compiles the original exact nodal
roof and original triangle area into an immutable numeric profile with distinct
executor `exact-original-roof-piecewise-cubic-storage-v1`. For a face of areaA,
sorted exact heightsa<=b<=c and meanm=(a+b+c)/3:

```text
h <= a:             V(h) = 0
a < h <= b, a < b:  V(h) = A*(h-a)^3 / (3*(b-a)*(c-a))
b < h < c, b < c:   V(h) = A*(h-m) + A*(c-h)^3 / (3*(c-a)*(c-b))
h >= c:             V(h) = A*(h-m)
```

Repeated heights dispatch to the mathematically valid branch without epsilon,
coalescing, sampled heads or approximate coefficients. Face area, mean and
coefficients are exact rationals from ALL original inputs. Positive subnormal
depths remain positive. Original contact clipping remains independently
executable and is not replaced or relabeled. Profile outputs have a distinct
observer identity and grant no spatial phase/source/stock/native authority.

The real85-node/144-face history compares profiles with original exact polygon
clipping at all85 nodal rational heads plus10 empty/partial/full heads, with
exact volume equality. Separate mathematical controls cover translated XZ and
absolute elevations, all analytic branches, repeated height permutations,
nonbinary heads, positive subnormal water, and original-input bit admission
before dry dispatch. A legal profile can still refuse bit/work exhaustion;
there is no automatic old/approximate fallback or policy widening.

## One Finite Basin, An Implicit Exact Head

The scientific model is separately identified as
`single-exact-basin-finite-inventory-algebraic-equilibrium-v1`, executor
`bound-exact-profile-strict-exterior-gap-bisection-v1`.
`SparseConservativeSingleBasinWater.solve(domain,forest,profile,limits)`:

1. Binds all three privately constructed owners to the SAME exact domain.
2. Requires exactly one lower-star basin/root and positive original retained
   inventory. Multiple minima/merge allocation is explicitly unresolved, not
   converted into one artificial global pool.
3. Finds the earliest exact exposed-edge activation head. No unknown edge is
   converted into a wall, drain, imported head or external water receipt.
4. Requires V(minimum roof)=0 and V(first exterior head)>original stock.
   Touching or exceeding the unknown exterior refuses for reconciliation.
5. Defines the unique physical head implicitly by V(h)=original exact stock,
   then optionally bisects with exact rational storage comparisons.

For a positive target, storage is strictly increasing above the minimum roof.
One lower-star basin means connected sublevels; thus this conditional finite
equilibrium has a unique head below the first unknown exterior. It does NOT
prove that external inflow is zero or close natural evolving hydraulics.

The pool owns the implicit algebraic solution, the original exact water
inventory, an observer-identified bracket and the immutable numeric profile.
It does not own a rounded replacement level or debit the volumes evaluated at
bracket endpoints. Refinement changes the observation bracket, NOT the model,
equilibrium identity, stock or science tolerance. `rationalHeadProved` is true
only when an exact equality resolves a rational root; false does not itself
prove irrationality. No head-width tolerance is silently widened.

Actual finite laboratory stock is
`194555503902405421/35184372088832 m3`. After16 exact refinements:

```text
lower = 443721371583645957493311302598321297 / 281249413170636506153081089556480
upper = 221860718392631229730224670751883157 / 140624706585318253076540544778240
approximate display: [1577.6792796877278, 1577.6795115161813] m
```

Both endpoints are independently evaluated by ORIGINAL exact polygon clipping
and enclose the ACTUAL inventory; the upper endpoint is strictly below every
unknown exterior edge. Approximate decimals above are display only, never
solver inputs. Separate privately constructed mathematical bowls satisfy
V(h)=4*h^3/3:stock1/6 resolves exact head1/2; stock1/3 encloses the known
irrational root; stock4/3 (boundary equality) and2 (excess) refuse. Foreign
owners and multiple minima/merge-region water refuse. These mathematical
controls are NOT additional accepted natural histories.

## Resource And Authority Boundaries

Compilation, queries and solving are bounded/cancellable/atomic. Shared solve
work includes every profile query and exact bisection operation; late one-short
failures return no pool. Input profile compilation and upstream geology/history/
stock/domain/topology preparation have separate budgets and must also be
charged by any future combined caller. No complete generation budget is claimed.

The profile retains immutable numeric face descriptors only, no parent/domain,
execution history, solver, mutable arithmetic or callback. A completed pool
retains that profile and immutable scalar identities/brackets, not parent or
scratch. Repeated/concurrent queries have invocation-local scratch. Structural
caps do NOT establish production byte admission, retained heap, eviction or
world-unload correctness.

The pool proves ONLY conditional finite equilibration for this single basin.
Natural closure, per-cell spatial water/source partition, global stock debit,
mixed-native quantization/residual handling and publication flags stay false.
No existing manifest/world route silently selects this model. Old saved
routes and original hydrology remain executable; new model persistence/world
dispatch/reopen are still pending.

## Validation And Cost

Frozen broad run:exit0/2m34s,76 Gradle tasks(73 executed/3 up-to-date).
New2019 analytic profile controls,8710 actual profile/pool/ownership controls,
10 mathematical finite-water controls and the entire preceding73-task matrix
pass. The old source-bit refusal remains in that matrix; neither this
optimization nor geometric-only queries repair the failed source receipt.
FORMAT5/4/3/2 saved rebuilds still select OLD models, not this new finite pool.

Same JVM,4 warmups/8 alternating measured pairs, eight distinct positive heads:

| Scope | Median ms | Median thread bytes | Work |
|---|---:|---:|---:|
| Original exact clipping,8 queries |18.52075|8,070,112|64617|
| Prepare profile |3.09870|1,786,048|17550|
| Prepared profile,8 queries |10.47770|1,864,976|15598|
| Sample-wise profile preparation+8 queries |13.60120|3,651,024|33148|
| Actual finite solve,16 refinements,precompiled inputs |35.90295|6,657,320|50751|

The paired total includes profile preparation sample by sample, not by summing
medians:about26.56% less local time/54.76% less thread allocation versus eight
original clipping queries. These are repeated whole-support STORAGE queries,
NOT material integration, old/new full hydrology solves or complete chunks/s.
Domain/geology/history/sediment reconstruction, topology, exterior expansion,
native assembly, light/FULL/client/frame tails and retained heap are excluded.
The finite solve remains expensive despite the profile; its exact rational
midpoints are costlier than the integer-head benchmark. Do not substitute the
integer-query average for actual solve cost or invert it into world throughput.

Practical speed is still blocked:~6.66MB temporary allocation for this one
16-refinement pool and many-MB partial material queries, before the missing
production stages. No claim of view32/33.5m/s/200-250 complete interactive visible
fresh chunks/s, gameplay stutter or invisible-ground repair is made.

## Next Gates

The next geometric step must bind phase/source footprints to this SAME stock
roof and implicit pool, preserving correlation between water and complementary
air volumes. Endpoint bounds cannot become exact spendable water stocks.
Multiple basins, simultaneous saddle allocation, external hydraulic receipts/
expansion and natural evolving closure remain unimplemented here. Practical
partial material integration, grains/weathering/refinement, canonical debits,
mixed-native realization, production byte lifecycle and actual gameplay
acceptance/200-250 complete interactive visible fresh chunks/s remain open.
M0-M7/full migration PARTIAL; goal ACTIVE. No client assets, player files,
installed mod, launcher, JVM/heap/pool/default or desktop changes were made.
