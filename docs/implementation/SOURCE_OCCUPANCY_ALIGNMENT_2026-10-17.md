# Exact Local Source Occupancy Alignment

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17, Asia/Shanghai. Explicit detached QA, not production activation.
[Predecessor](COMPILED_SOURCE_COLUMNS_2026-10-17.md).
[Logs and final source hashes](../feedback/evidence/CSG-SOURCE-OCCUPANCY-ALIGNMENT-20261017/README.md).

## Construction And Authority

`certifiedFootprintSlicesAlignedGeometry` and
`exactSpatialJointCellsAlignedSources` independently measure local sediment
occupancy mismatch; old APIs retain their behavior. Current alignment API
requires one integer unit XZ footprint. The observer/executor has a distinct
identity; scientific recipes and archive formats remain unchanged.

Both geometries use the original triangle mesh and common exact bed `B`.
Phase top `P` is the executed binary64 surface; source top `S` is the exact
chronological sum `B + sum(layer.bulkMetres)`. Positive, contiguous layers
make their union exactly `[B,S]`. Source bed equality is checked at every
original node, before empty-slab shortcuts. Full source/material/zero-height
validation remains required; positive stock cannot disappear in a zero-height
layer. Coverage must equal exactly one square metre.

For each clipped horizontal triangle, split on the affine sign of `P-S`.
On a patch with `P>=S`, integrate `clamp(P-L,0,U-L)-clamp(S-L,0,U-L)`;
on the opposite patch reverse the order. The existing exact rational
positive-contact kernel computes both integrals over original contacts.
The resulting nonnegative `phaseOnlyM3` and `sourceOnlyM3` are independent
directional volumes, not the absolute value of a signed whole-cell sum.

Their difference MUST equal the separately computed phase/source bulk residual.
Only BOTH exactly zero discharge `SEDIMENT_PHASE_GEOMETRY_ALIGNMENT` for this
clipped cell. A zero signed residual alone is insufficient. For the continuous
piecewise-affine geometry this proves equality of the volumetric occupancy
sets, with the usual zero-volume contact-boundary convention. It does not
license a different source history, grain distribution, stock spending,
physical closure, native allocation, quantization, publication or activation.

No normalized heights, clamping of mismatch, tolerance enlargement, tiny-layer
deletion, whole-column stock replacement or centre/corner averaging is used.
Remote slabs use only proved original-node extrema. Ordered patches are
invocation-local immutable scratch. Compilation, original reads, clipping,
integration and output share the existing budget and cancellation checkpoints;
late refusal exposes no successful prefix, including reused observations.

## Evidence

Final offline broad run: exit0,2m3s,61 tasks. New85 contact-kernel checks and
2,918 joint-alignment checks pass, alongside previous compiled-source,
phase/contact, shared-moment, stock, archive, work/index and graph controls.
FORMAT5/4/3/2 cross-JVM reconstruction passes. No native client/server probe.

- Independent analytic square and simplex controls, translated coordinates,
  clipped Y and horizontal support, subnormal/ULP-scale contact crossings.
- Synthetic signed-zero counterexample: each directional difference is1/16,
  symmetric difference1/8. Alignment correctly refused; no accepted-history
  or native authority claimed for synthetic controls.
- Complete source records remain unchanged for flat/sloped/pinch/tiny,
  reversed/repeated and empty queries. One-ULP bed perturbation retains rounded
  top displacement while an interior slab can independently prove alignment.
- Caps before oversized reads, exact/one-short work, early/mid/late cancel,
  deterministic retry, concurrency, immutable/no-owner output,128-bit late
  failure after successful/reused empty prefix, empty material conflict,
  mismatched source bed and zero-height positive source negatives.

Original three-epoch mixed-density history, six positive cells (XYZ):

| Cell | Local Occupancy |
| --- | --- |
| `(-46,1576,-48)` | mismatch |
| `(-46,1577,-48)` | mismatch |
| `(-45,1575,-48)` | aligned |
| `(-45,1576,-48)` | mismatch |
| `(-45,1577,-48)` | mismatch |
| `(-33,1572,-48)` | aligned, mixed-density |

FORMAT5 independent-JVM snapshots reconstruct these actual six queries and
compare phases, source receipts, rational residuals, directional differences,
model IDs and obligations. Exactly2 aligned/4 mismatch cases are required;
the archive stores inputs, not executable certificates.202 positive source
layers survive, including the absolute-Y-unrepresentable positive layer.

Legacy-negative cell `(-35,1572,-46)` has phaseOnly=0 and sourceOnly
`54119787970081306219110307371238245913688267591 / 54071864348393576021284095244686706470704946019166198452715520`
m3, approximately1.0008863e-15. This remains a mismatch, not numerical noise
silently admitted for native allocation.

## Cost And Open Gates

Final SAME JVM,4 warmup/8 alternating pairs, four-cell joint including
compilation, complete sources and alignment. Median compiled-reference
3.3529ms versus aligned3.83875ms; current-thread bytes5,429,288 versus5,730,416;
logical work29,705 versus31,163. The proof adds about14.5% time/5.5% allocation
on THIS workload; it is NOT a speed optimization. Retained heap unmeasured.
Do not compare different epochs or multiply unrelated local speedups.

Distinct-source integration remains expensive; next optimization must reduce
its real arithmetic/allocation without relaxing enclosures. Nonzero local
displacement still needs an explicitly accounted representation, not a broad
zero-signed exception. Natural evolving cross-domain closure, mixed native
source debits/quantization/residuals, grains/weathering/refinement, saved
executable activation, byte lifecycle and actual ServerLevel/FULL/render/
reopen/long-flight/save-OOM/view32/33.5m/s/200-250 complete interactive visible
fresh chunks/s remain unproved. M0-M7 and overall migration remain partial.

Internal playtest.10 JAR unchanged:
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.
No rebuild/deploy/assets/game/player-save/launcher/JVM/heap/pool/production-
default/commit/push/desktop changes. Persistent goal remains ACTIVE.
