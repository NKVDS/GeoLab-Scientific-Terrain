# Certified Original-Contact Phase Geometry

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17, Asia/Shanghai. Explicit detached observer, NOT a production route.
Parent: [migration register](CAUSAL_MIGRATION_LEDGER_2026-10-15.md).
Previous: [raw joint phases](JOINT_PHASE_CUT_CELLS_2026-10-17.md),
[prepared source footprints](PREPARED_SOURCE_FOOTPRINTS_2026-10-17.md).

## Blocker And Scope

The legacy raw phase observer can produce negative air at otherwise admitted
contacts through floating-point subtraction. Its tolerance is an admission
test, not an error enclosure; downstream joint queries correctly refuse such
cells. Silently clamping, normalizing, adding stock, or changing its tolerance
would not establish a physical partition or lawful native source allocation.

`SparseCertifiedPhaseColumnPlan.compile(water,x,z,limits)` instead selects
`original-binary-pl-exact-phase-cut-cells-v1`. This is a NEW numerical observer,
not a bit-identical optimization of the raw observer or a new landscape law.
Legacy/default phase, joint, source, archive and native entry points remain
unchanged. There is no fallback after an old observer refuses.

The authoritative inputs are ORIGINAL indexed FrozenField triangle nodes:
binary XZ, binary executed bed Y, independently retained binary bulk thickness,
and the binary rounded `bedY + bulkThickness` contact used by final hydrology.
The Result contributes its accepted per-triangle lake ID and finite binary head.
Neither rounded footprint polygons nor point samples become exact authority.
Head finding, wet-triangle membership and whole-water balance remain those of
the existing finite-water solver; exact local integration is NOT a proof of
their mathematical exactness, natural exterior closure or transient hydraulics.

## Exact Partition

The existing indexed traversal admits candidates BEFORE retention and returns
unclipped nodal geometry. Rational binary conversion and XZ clipping carry
original barycentric coordinates. The exact sum of clipped triangle areas must
be ONE. Complete support relies ALSO on the verified FrozenField topology; a
unit area sum alone is not an arbitrary triangle-soup overlap proof.

For one clipped original triangle P, exact affine contacts b,s and cube [y,y+1]:

```text
B(P,h,l,u) = integral_P clamp(h-l, 0, u-l) dA
           = integral_P (h-l)+ dA - integral_P (h-u)+ dA
rock      = B(P,b,y,y+1)
cover     = B(P,s,y,y+1)
sediment  = cover - rock
u         = min(y+1, accepted_finite_head)
water     = u>y ? area(P)*(u-y) - B(P,s,y,u) : 0
air       = 1 - sum(rock) - sum(sediment) - sum(water_by_lake)
```

No stochastic quadrature, centre/corner height approximation or averaged
material is involved. Constant/pure cases use conservative ORIGINAL nodal
extrema. General cases integrate clipped affine polygons exactly over rational
triangle fans. The algebraic partition is checked for exact equality and every
physical phase for nonnegativity and unit bounds BEFORE output. Air is the
complement of disjoint exactly integrated phases, not a normalized FP remainder.
Separate accepted lake IDs remain separate; only EXACT volume ONE, and one lake
for water, can produce a full-phase label. This label grants no block authority.

Output retains each exact numerator/denominator plus directed binary-double
endpoints. Endpoint rounding may widen a representation; it does not change the
exact fraction or authorize tolerances/stock changes.

## Contact Projection Is Not Stock

Do NOT replace the hydrological surface by exact `bed + bulk` without versioning
the coupled model. Its rounded binary contact is a different affine field.
The observer explicitly keeps:

```text
r_i = rational(surface_i) - rational(bed_i) - rational(stored_bulk_i)
signed_residual = integral PL(r_i) dA
absolute_bound  = integral PL(abs(r_i)) dA >= integral abs(PL(r_i)) dA
```

The absolute bound is a triangle-inequality upper bound, NOT the exact integral
of absolute displacement. Signed cancellation is insufficient evidence of
alignment. Both are complete-footprint contact diagnostics, NOT per-cell source
debits or a bound on unrelated layer-replay/porosity/source integration errors.
`sourceStockAlignmentProved()` remains FALSE even when both are zero.

Positive unprojectable stock is not discarded: flat1600m controls retain a
negative residual for bulk=ULP/8 and positive residual for bulk=3*ULP/4.
A stronger opposing-sign fixture gives signed residual EXACTLY ZERO while
the absolute bound is ULP/3. Thus checking only a total residual would falsely
accept local disagreement. No ULP-sized layer widening or stock top-up occurs.

## Execution And Ownership

- A private immutable Plan owns exact clipped contact fields, extrema, bounded
  candidate metadata and fingerprints, not the solver/history/FrozenField/water
  owner. Existing fingerprint conventions distinguish water/final geometry/XZ.
- XZ geometry and affine contacts compile ONCE per Plan. A contact-only kernel
  applies the positive-part identity; it does not create source/mass moment fans
  or reconstruct barycentric fields for each requested Y. The old prepared layer
  bulk compiler remains the independent vertical-decomposition test reference.
- `measureCubes` checks demand count before any list copy, preserves caller
  order/duplicates, and uses ONE total work allowance for input, all exact cuts,
  rational operations, directed conversion and output ownership.
- Candidate/count/work/rational-bit limits and internal cancellation checkpoints
  cover preparation and queries. Late work/bit/cancel failure exposes NO earlier
  successful air or mixed-cell prefix. A clean retry has no retained spending.
- This is count/work bounded detached scratch, NOT established byte-bounded
  production ownership, scheduling, eviction or chunk publication/FULL authority.

## Evidence

Task `verifySparseCertifiedPhaseColumnPlan` covers independent closed-form exact
flat and bowl integrals at -32/0/1600m, dry and finite heads, all four phases,
odd slopes3/7 (non-dyadic cut denominators), multiple actual accepted lakes,
directed endpoints, native-envelope edges, signed/absolute projection controls,
caps-before-copy, exact/one-short whole allowances, early/middle/late cancellation,
late64-bit denominator exhaustion, retry, concurrency and no retained solver.
138 translated/signed-elevation kernel cases compare the new positive-part
contact identity against the pre-existing split-layer exact bulk compiler.
These prescribed fixtures do NOT establish natural history or source closure.

The existing actual-history `CausalSpatialJointColumnQueryTest` ALSO retains its
legacy-negative counterexample and queries the same accepted water via the new
observer, without substituting a simpler successful fixture:

```text
x=-35, y=1572, z=-46
new exact air = 0/1, directed interval [0,0]
signed contact residual = -315/288230376151711744 m3
absolute projection bound = 315/288230376151711744 m3
                         = 1.0928757898653885e-15 m3
old CELL_NEGATIVE_RAW_PHASE refusal still required
```

The legacy refusal is NOT reclassified as a successful joint/native cell. This
proves a valid exact phase partition at that actual input; full per-cell stock
alignment, provenance, grain identity and native quantization remain separate.

Raw logs, command scope, final source hashes and validation status:
[evidence register](../feedback/evidence/CSG-CERTIFIED-PHASE-20261017/README.md).
Final broad source passed exit0/1m49s/55 tasks:51,367 exact-phase,73,153 old-phase,
138 contact-kernel differential cases; source moments, stock, actual legacy
joint negatives, FORMAT5/4/3/2 cross-JVM and original scientific gates retained.

## Performance And Remaining Migration

Final-source same-JVM4 warmup/8 alternating pairs, eight integer heights of a
1x1 inclined finite-water footprint at1600m, both Plans PRECOMPILED:

| Local query | Median ms | Median allocated thread bytes | Logical work |
| --- | ---: | ---: | ---: |
| Legacy raw floating-point phases | 0.13805 | 24,200 | 598 |
| New exact original-contact phases | 0.52095 | 1,494,832 | 5,922 |

Exact is ~3.77x slower and ~61.77x more allocating in THIS workload. It adds a
stronger numerical proof, not a production speedup. The early generic-layer
implementation allocated3,409,688 bytes/work13,471 for that demand in a DIFFERENT
source epoch; contact-only specialization removes unnecessary object/work
families, but those historical timings are not same-JVM paired speedup evidence.

The query excludes Plan preparation, upstream planning, source integration,
native storage/light/FULL, transfer/client rendering, retained heap/GC, frame
tails and save/reopen. Neither reciprocal timing nor combined prior local gains
is a complete-visible-chunk throughput result. Do NOT enable this as one exact
query per native voxel. A certified filtered/compiled-run strategy with exact
ambiguous-contact handling still needs proof and implementation before runtime
selection. No unproved fast FP filter was added in this increment.

Next: join exact per-cell phase volumes with independently conserved source
stock geometry, retain bounded signed residuals, then implement legal mixed-cell
source allocation/solid AND mass debit/quantization/residual accounts. Do not
resolve those obligations just because negative FP air is now explainable.
Natural evolving cross-domain closure, grains/weathering/refinement, saved
executable activation and byte-bounded runtime lifecycle remain open. Actual
ServerLevel/FULL/render/reopen/long-flight/save-OOM and view32/33.5m/s/200-250
complete interactive visible fresh chunks/s remain unproved. M0-M7 and the
overall migration goal remain partial/active.

Internal playtest.10 JAR SHA256 remains
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.
No JAR rebuild/deployment, game/native launch, assets download, player-save,
launcher/JVM/heap/pool/default activation, commit/push or desktop changes.
