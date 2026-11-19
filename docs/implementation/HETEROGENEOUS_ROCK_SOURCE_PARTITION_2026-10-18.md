# Heterogeneous remaining-rock source partition

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-18 implementation epoch. M0-M7 remain PARTIAL. No world dispatch,
installed package, default activation, launcher or player-save changes.

## Connected execution

`CausalJointCapabilityCompiler.Program.requireIntactRock().column(...)
.sourcePartition(y, limits)` consumes the current selected historical material
program and the existing frozen final-rock footprint. `RockColumn` first
requires the entire unit cube to lie above `minimumSourcedY` and below the
conservative minimum final bedrock over the whole footprint. Thus returned
`RockPartition` privately binds whole-cube ROCK occupancy and source partition
to the existing geometry/query fingerprints. Neither the source partition nor
standalone constitutive measure independently authorizes occupancy.

`GeologicalSourcePartition` recursively bisects a unit cube. Every resolved
leaf consumes a closed-box property proof from the same immutable source
program; its material is read at the centre ONLY AFTER envelope admission.
Reverse-age intrusion containment, prior-country accommodation, finite thermal
membership, inherited layers, alteration identity and source-age fabric remain
in the proof. The original `cube` entry keeps its global fold envelope,
logical work, saved identity and conservative refusal policy; shared proof
logic is factored, not replaced with a sampled classifier.

The new regional observer shrinks inverse-fold Y bounds with the requested
X/Z range. It uses the original expression's FP operation order, outward
arithmetic and a sine Lipschitz enclosure (`|sin(a)-sin(b)| <= |a-b|`), with
both centre/query sine errors covered by `2*ulp(1)`. The cap includes an ulp
outside +/-1 rather than silently assuming exact transcendental output.
[Java25 Math.sin contract](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Math.html#sin(double))
specifies <=1ulp; this does NOT upgrade the existing diagnostic normal
normalization envelope to a formal FP proof or add unsupported geological
processes.

Containment/layer/thermal predicates suggest a split axis; hints cannot admit
material. In particular a thermal X front directs X subdivision rather than
repeated unrelated Y/Z cuts. Unsupported processes still fail the original
compiled-history gate. There is no automatic fallback into this observer from
the native writer or old whole-cube query.

## Exact volume and accounting

Half-open binary leaves partition the requested cubic metre; all resolved
leaves satisfy the stronger CLOSED-box proof, including their faces. A
boundary-touching leaf can therefore remain unresolved even when its boundary
plane has zero Lebesgue volume. We do not erase its positive bounding volume
or declare a tolerance-based complete result.

Each depth-d leaf has exact volume `1/2^d`. At maximum depth <=24, all split
endpoints are exactly representable throughout the admitted finite source
coordinate range. Integer leaf weights reconcile to precisely one cubic
metre. Every unresolved leaf retains box, exact bulk and reason. A body thinner
than the subdivision resolution remains in positive unresolved bulk rather
than disappearing. This is a conservative partial-source integral, NOT yet
exact interface clipping or mixed-native quantization.

`SparsePartitionedRockMeasure` uses the existing bounded rational engine and
exact binary input porosity/density. For each resolved source leaf it retains
bulk, solid, pore and mass, and verifies exact `solid+pore=bulk`. Resolved plus
unresolved bulk is exactly one. No source/pore/solid/mass is invented for the
unresolved portion, and host/contact/body identities are never merged just
because they share an origin or density.

One total allowance covers proof visits, splits, leaf retention and immutable
result ownership. Depth/leaf caps bound recursion and retained leaf count;
these are NOT complete byte-admission or retained-heap proofs. Work or leaf
exhaustion exposes no partial partition. Cancellation propagates and clean
retry reconstructs the same immutable result. Result objects retain no source
program, parent field, solver, closure callbacks or mutable scratch.

## Evidence And Current Limits

Evidence: `../feedback/evidence/CSG-SOURCE-PARTITION-20261018/`.
Initial successful focused epoch (`focused-all-sources.log`, before the final
additional sub-resolution/overlap/precision tests): exit0,26s,10 tasks,
7 executed/3 up-to-date. New geological26,118 and current selected91 checks;
existing cube1,431,038/material74,210/final-rock-cube990,732/column60,668 pass.

The selected fixture preserves the known folded/cooling/supply history and
contains a0.125m dike, mudstone and a hornfels contact. Original whole-cell
native source query still refuses; the new explicit observer retains all
three identities. Independent full-history observations, exact BigDecimal
volume/density/porosity oracles, budgets, cancellation/retry and concurrency
are tested. Additional final tests cover pairwise non-overlap, request support,
positive sub-resolution intrusion remainder and rational-bit refusal.

Non-dyadic0.1m body: certified body0.09999847412109375m3 with total positive
unresolved1.9073486328125e-6m3 at depth20, not an exact0.1m source claim.

Initial selected cost:8 samples after4 warmups, one heterogeneous whole-rock
cube, partition plus exact constitutive arithmetic, precompiled source/column:
ns `[660200,921000,844200,584200,581000,608800,722100,611900]`;
cumulative thread bytes roughly789,152,partition work4765. This is an ADDED
capability, not a speedup against the old refusing path. It excludes upstream
history/footprint planning, native writing, lighting/FULL, rendering, player
flight, retained heap, GC and save/reopen. Per-cell allocation remains a serious
production concern. Do not multiply this local observation into chunk rates.

Final frozen epoch:105 registered verifiers match105 actually executed names;
original source diagnostic also ran,exit0/7m23s,120 actionable tasks,
117 executed/3 up-to-date. Geological partition1,116,819 and current selected91
checks pass including the additional sub-resolution/overlap/precision cases.
Original `RATIONAL_BITS_EXHAUSTED` refusal and original-policy bounded
`reason=NONE work=2654591` remain. Native bootstrap exit0/1m22s,10 tasks,
4 executed/6 up-to-date;selected168,050 and historical joint180,519 checks pass.
These native tests still REFUSE mixed-source cells; they do not prove mixed
native installation or selected world/render/save/reopen.

ALL965 source/config paths AND hashes match before/after broad+native runs;
historical internal playtest.10 JAR and three FORMAT10 goldens unchanged from
the previous epoch and through this epoch. `verification-summary.json` records
reconciliation and log/product hashes. Tested INTERNAL product,NOT installed:
`build/libs/geolab-0.3.8-csg-partition-20261018.jar`,SHA256
`f3a0ae687561cb03f1c4d7981b455e3d8bf33642ec8cb42227c07688dca3895d`.

Final selected cost:median0.6475ms/789,152 cumulative thread bytes for the same
ONE heterogeneous cube,partition+constitutive arithmetic,partition work4765.
Raw samples and exclusions retained in `cost-summary.json`. No speedup claim
against a refusing path;no complete-chunk or retained-heap acceptance.

Preserved failures:initial test syntax; thermal test incorrectly outside the
body's Y/Z interior; selected fixture accidentally substituted flat/changed
history and hit legitimate unresolved allocation boundary; undirected thermal
subdivision exhausted4096 leaves; new two-material fixture expectation omitted
the real hornfels contact. Original science predicates were not relaxed.
An artifact inventory command also incorrectly assumed `src/test/resources`;
the actual previous-epoch artifact paths were reread and rehashed against all
four historical baselines with zero drift. Source freeze was already saved.

Remaining:exact interface clipping/residual closure, partial occupied substrate
intersection, mixed native allocation, global stock ownership/debits,
whole-history spatial mass, natural exterior hydraulic closure, world dispatch
and complete selected ServerLevel/light/FULL/render/save/reopen. User target
200-250 complete visible fresh chunks/s remains UNMEASURED and NOT achieved.
