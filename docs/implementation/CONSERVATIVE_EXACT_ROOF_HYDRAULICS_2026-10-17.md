# Conservative Exact-Roof Hydraulic Inputs

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17, Asia/Shanghai. Continuation of the
[shared exact-contact footprint](CONSERVATIVE_CONTACT_FOOTPRINT_2026-10-17.md).
This increment provides bound inventory, exact storage and a lower-star merge
forest; it does NOT yet solve finite lake allocation, activate a saved world,
or replace the installed playtest. [Frozen evidence](../feedback/evidence/CSG-EXACT-ROOF-HYDRAULICS-20261017/README.md).

## Why Old Hydrology Cannot Be Rebound

`SparseFinalHydrology.Solver` orders rounded binary64 final surface heights,
builds its lower-star topology using those heights, and evaluates/inverts
triangle storage on that same old rounded roof. Its result privately retains
the old `FrozenField`. Replacing only the geometry fingerprint would NOT
recompute basin connectivity, saddle ordering, storage or exterior activation.
Small contact displacement is not an equivalence proof, especially near ties.
The old solver and all historical declarations remain executable unchanged.

The conservative sediment program now retains its originating execution
fingerprint, derived from the already bound immutable stock owner. Its
existing reconstruction identity remains unchanged: this is additional input
provenance, not a change to the stock, porosity, support or contact law.

## Actual Input Binding

`Program.prepareHydraulicDomain(history, limits)` accepts only the same COMPLETE
executed history. It copies every original node's exact position and retained
finite runoff once, using the conservative inventory-derived exact roof. No
whole-column source inventory substitutes for partial material integration.
No rain replay, area multiplication, imported water receipt or old lake
allocation is used. A different accepted history is refused before ownership.

```text
executor = conservative-exact-roof-retained-inventory-storage-v1
retained_exact = sum(exact(original_node.retainedRunoffCubicMetres))
inherited_ledger = exact(history.waterBalance.retainedRunoffCubicMetres)
inherited_reduction_residual = retained_exact - inherited_ledger
```

The inherited scalar reduction residual is explicit, not normalized away or
credited as extra water. Actual finite laboratory history:85 nodes/144 original
faces,83 roofs different from the old rounded surface, exact retained stock
`194555503902405421/35184372088832 m3` (about5529.6), inherited residual
`13/35184372088832 m3` (about3.69482e-13). This tiny residual is NOT evidence of
the gameplay stall or invisible ground cause.

Original face edges are counted. Nonmanifold incidence is refused; each of
the24 exposed original edges remains a boundary gap. Its activation contact
is `min(exact_roof(a), exact_roof(b))`. The historical laboratory divide is NOT
silently promoted to a new wall, outlet, imported head or natural divide.

## Exact Storage And Separate Observers

`Domain.storageAt(exactRationalHead, maximumWork)` evaluates

```text
V(h) = sum_original_faces integral_face(max(h - exact_roof(x,z), 0) dA)
```

It clips the same original affine contacts using exact rationals, preserving
nonbinary heads, translated geometry, tangencies and positive sub-binary64
contact depths. This is hypothetical whole-mesh storage, NOT an assertion that
disconnected basins equilibrate or an unsupported exterior retains that head.

`Footprint.measureContactSlabs` is a distinct
`inventory-basis-geometric-contacts-only-slab-v1` observer. It returns exact
substrate/sediment/open/total geometry, but explicitly says
`sourceInventoryIntegrated=false`. It runs NO source moment integration and
grants no source-stock, air/water, debit or publication receipt.

The first domain test tried to compare storage with a full-support partial
source query. That source query refused `RATIONAL_BITS_EXHAUSTED` under the
unchanged8192-bit cap. The failure is preserved and the refusal remains an
explicit regression control. Pure geometric comparisons now call the
geometric-only observer; they do NOT repair the failed source query or widen
its bit/work/error/depth/term policy. Existing per-source queries remain in the
full regression matrix.

## Atomic Exact Lower-Star Forest

`Domain.prepareTopology(limits)` selects
`exact-roof-atomic-plateau-lower-star-forest-v1`. For each EXACT equal-height
batch it captures all lower component identities BEFORE union, then activates
all same-height vertices/edges together. Components with no lower predecessor
birth one minimum; a single predecessor continues; multiple distinct lower
components create one merge. Disconnected equal-height plateaus stay separate.

Every original node is assigned once to the basin region introduced at its
activation, and every face is owned by its minimum-height original vertex's
region. Face-connected tied minima share the same atomic component. Local
retained stocks are summed exactly ONCE, not replicated into all ancestors.
Positive stock in a merge region remains `unresolvedSaddleInventory`; no child
pool is chosen arbitrarily. A merge forest is not a lake allocation or an
exterior hydraulic closure proof.

Independent test flood-fills the ORIGINAL mesh graph at EVERY distinct exact
critical height and checks a bijection with the forest's active ancestor
components. The actual85-node fixture has one basin/root; it is not evidence
of an actual multi-basin allocation solve. Separate synthetic controls cover
multiple minima, a connected saddle plateau, disconnected plateaus, node/face
permutations and `1+2^-60` versus1:rounding these two contacts to double would
create the WRONG merge identity (`merge/b` instead of `merge/d`).

## Bounded Ownership

Node/face/basin/work/bit caps, checkpoints and immutable private constructors
bound the new operations. Compilation, topology and query results are atomic;
exact-work and one-short/late-refusal/cancel/retry/concurrent-query controls
cover successful-prefix leakage. Completed graphs retain only immutable
nodes/faces/contact polygons/basin receipts, no physical parent, evolution
history, old hydrology, mutable solver, arithmetic callback or global cache.

These structural caps do NOT establish production byte admission, retained
heap limits, unload correctness, cross-component canonical stock spending or
publication authority. Domain preparation and queries have separate explicit
work allowances. End-to-end callers must account for BOTH and for upstream
preparation; no global generation budget is declared closed here.

## Validation And Performance

Frozen-source broad run exited0 in2m52s:73 Gradle tasks,70 executed/3 up-to-date.
New controls:10259 actual domain/ownership/budget checks,222 closed-form storage
checks,73 synthetic topology controls plus independent per-critical-height
flood connectivity in the actual history. Existing51505 shared-footprint,
16667 reconstruction,143795 stock audit and35593 source-partition controls,
old water/phase/source models, FORMAT5/4/3/2 cross-JVM rebuilds and the previous
matrix pass. Cross-JVM saved selection remains the OLD route:the new hydraulic
domain/forest is NOT yet a saved selected executor or a reopened player world.

Same-JVM4 warmups/8 measured samples, the85-node/144-face support:

| Operation | Median ms | Median thread bytes | Logical work |
|---|---:|---:|---:|
| Prepare domain |1.76230|1,370,312|25022|
| One positive cut-contact storage at head1575 |3.11290|1,180,528|9474|
| Prepare exact lower-star forest |0.82165|266,780|7145|
| Sample-wise sum of all three |5.81385|2,817,620|41641|

Do not sum medians to derive the paired total. Each query's work is distinct:
the above-all-roofs correctness query at head10000 consumes11584, not9474.
The raw arrays and medians are preserved in the evidence manifest. This is
absolute local cost, NOT a paired old/new hydrology speedup and NOT chunks/s.
Upstream geology/history/stock reconstruction, source integration, repeated
root inversion, exterior expansion, native assembly, lighting, FULL/client
render, retained heap and frame tails are excluded. Timing fluctuates markedly
between runs; do not pool development epochs. About1.18MB temporary allocation
for one storage call and the still-many-MB material queries are performance
blockers. Root solving must avoid repeatedly clipping all faces per iteration;
an independently checked exact piecewise-cubic storage profile is a candidate,
not implemented or measured in this evidence epoch.

## Remaining Work

Finite inventory still needs exact-roof water-level inversion, simultaneous
saddle allocation and fresh exterior reconciliation/expansion. Algebraic water
heads or certified enclosures must not spend interval endpoints as exact water
stocks. Source integration also remains impractical and some legal partial
demands exceed the unchanged bit cap. Grain/weathering/refinement, selected
model/executor persistence and actual world dispatch, canonical debits,
mixed-native allocation/quantization/residuals and production byte lifecycle
remain open.

No ServerLevel/FULL/client render/reopen/long-flight/update/save-OOM acceptance
or view32/sustained33.5m/s/200-250 complete interactive visible fresh chunks/s
measurement was performed. M0-M7/full migration remain PARTIAL; goal ACTIVE.
Internal JAR is unchanged at
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.
