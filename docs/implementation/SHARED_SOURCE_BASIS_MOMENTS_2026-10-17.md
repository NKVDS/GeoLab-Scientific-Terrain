# Certified Positive Basis Moments Across Sediment Sources

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17, Asia/Shanghai. Explicit QA observer, NOT production activation.
Later: [prepared horizontal footprints and sparse active events](PREPARED_SOURCE_FOOTPRINTS_2026-10-17.md)
adds an exact-record batch strategy under a new source/evidence epoch. The
logs/costs/hashes below retain their historical scope.
Parent: [migration register](CAUSAL_MIGRATION_LEDGER_2026-10-15.md).
Input prerequisite: [stock/height separation](SEDIMENT_STOCK_TRACE_2026-10-17.md).

## Contract And Identity

For an original PL triangle/event, let H be layer thickness, C its actual
vertical-slab overlap, and lambda_i the ORIGINAL barycentric coordinates.
For source k, S_k=sum_i(S_ki*lambda_i). By linearity:

```text
I_i      = integral_footprint(lambda_i*C/H dA)
solid_k  = sum_i(S_ki*I_i)
mass_k   = sum_i(M_ki*I_i)
```

All coefficients/bases are nonnegative. The same three certified moments serve
all sources of that geometry. Mass uses independently supplied nodal M_ki, NOT
one inferred sediment density. Geometry remains exact clipped original-PL
wedges, with exact rational bulk. This is neither centre/corner averaging nor
whole-column redistribution. It encloses specified binary nodal model values,
not physical constitutive/PDE error or natural-history plausibility.

New observer `exact-clipped-pl-positive-basis-moment-source-slab-enclosure-v1`
and joint observer `joint-cell-certified-positive-moment-sediment-sources-v1`
are explicit in output fingerprints. `certifiedFootprintSlice[s]Moments` and
`Program.spatialJointCellsMoments` select them; old methods/defaults are unchanged.
No FORMAT5 byte-layout or component physical recipe changed in this increment.
Archive reconstruction compares actual moment observations as well as original
stocks/phase records in separate JVMs, but persists intrinsic inputs, not an
executable observer, exterior or saved Minecraft world.

Groups are insertion-ordered by original triangle/event. Fewer than three
sources use prepared independent integration; larger groups share positive
moments. Complete-thickness fans use exact affine source integrals. These are
preselected mathematical regimes, NOT a fallback after numerical refusal.
Only basis coordinates used by positive solid OR mass coefficients execute.
An unused zero-height nodal basis must not introduce an artificial singularity.
Each source still validates geometry/positive stocks before output.

## Finite Representation And Accuracy

Initial accepted-history controls passed, but adding the SAME three original
positive joined cells to restart snapshots exposed rational denominator growth.
First stack: cross-triangle source aggregation. After reserving source error for
directed conversion, another stack: shared basis fan accumulation, reduced
numerator8858/denominator8859 bits, above the unchanged8192-bit policy.
Failure logs remain evidence; the failing cells were not skipped/replaced.

New `Arithmetic.dyadicEnclosure` outward-projects each partial fan moment BEFORE
addition. For a separate positive widening allowance w, choose binary grid q
such that 2q<=w; floor lower/ceil upper, including signed/subnormal rational
values. Each endpoint shifts less than q, so added interval width is <2q<=w.
Power-of-two denominators prevent coprime-product growth during sums. The
requested grid, exact operations and output still respect the same rational-bit
and charged-work caps; an unrepresentable grid refuses, never enlarges a budget.
This intermediate grid is rational, not restricted to binary64 precision.

Error ownership, per job and channel:

1. Footprint source allowance is policyWidth/(2*max(1,jobCount)); the other
   global half remains for final binary64 enclosure.
2. Half the per-job allowance goes to source integration, half to directed
   dyadic enclosure of its nonexact result before cross-triangle aggregation.
   Exact affine source stocks remain exact.
3. Group basis allowance is the minimum of integrationSolid/sum(S_ki) and
   integrationMass/sum(M_ki), across nonzero sources/channels. With F fans,
   each basis fan receives allowance/(2F) for the certified integral and the
   same amount for directed grid widening. Nonnegative reconstruction thus
   satisfies each source's independent solid AND mass tolerance.
4. Final per-source/channel and whole-footprint width checks still apply.

Bulk/clipping, arrivals, source/material/fabric identities, actual accepted
transfers and all physical laws are unchanged. Numerical intervals may differ;
old/new overlap is a regression check, not an independent mathematical proof.
Exact angular/Dirichlet oracles independently check both source solid and mass.
Full-layer records remain exactly equal to the old observer.

## Verification

- Kernel: eight independent source/mass angular examples at H=x+z pinch-out;
  exact full-layer parity; late foreign geometry refusal. Directed dyadic
  tests cover320 signed intervals over wide binary exponents, endpoint
  containment, separate exact widening, binary denominators, idempotence,
  exact non-dyadic points and a coprime-denominator negative under256-bit cap.
  A larger-budget exact oracle validates the bounded sum independently.
- Actual accepted histories:25 distinct positive neighboring footprints;
  three positive THREE-epoch mixed-density joint cells in four footprints;
  two raw-negative phase refusals preserved. Two old rational-bit and one old
  work refusal succeed through the new preselected observer. Original-success/
  candidate-refusal is now an assertion failure, not an allowed/skipped case.
- Same three ORIGINAL positive FORMAT5 snapshot cells that exposed the
  regression now execute moment queries and compare actual source/phase/
  residual/obligation records. Separate JVMs rebuild them with a live finite
  laboratory exterior. No easy-cell replacement or natural-boundary claim.
- Ordered/repeated/overlapping batches match independent moment singles;
  total exact/one-short allowances, candidate/event/source caps, cancellation/
  clean retry and concurrent queries preserve atomic all-or-nothing results.
  No mutable cross-query cache or partially successful result is published.

Final broad source passes exit0/1m41s/52 actionable tasks:48,980 moment,
11,454 kernel,4,887 stock,5,011 original join,42,138 spatial,4,204 FORMAT4
checks; FORMAT5/4/3/2 cross-JVM, original index1,250,735/work11,743,250 and
shared dry/wet/provenance/graph regressions. The [raw evidence index](../feedback/evidence/CSG-SOURCE-MOMENTS-20261017/README.md)
preserves eleven logs, including failures, with captured source identities.
No native client/ServerLevel/FULL test, JAR rebuild or installation ran.

## Performance And Remaining Blockers

Final broad-source epoch; same JVM,4 warmup/8 alternating measured pairs,
same original PL source function, same requested error policy. These are
different numerical observer identities, not bitwise-identical intervals.

| Scope | Reference median | Moments median | Local reduction |
| --- | --- | --- | --- |
| One1x1x1 partial source query |34.7479ms;25,952,192 thread bytes|6.5146ms;8,761,752 bytes|81.25% time;66.24% allocation |
| Eight contiguous1m slabs, same1x1 footprint |68.7334ms;44,002,120 bytes|15.85675ms;21,820,352 bytes|76.93% time;50.41% allocation |

Single logical work146,369->47,542; batch265,410->192,535. The batch still
repeats per-slab geometry work; this is NOT a measured chunk-plan/native
pipeline gain. Earlier logs have different source/JVM epochs and are NOT pooled.
The old selected stock branch and reference observer remain independently
executable. Query fixture x=-32,z=-32,y=0x1.8852bdf1c47cfp10; batch starts3m
lower. Eight-height values include all requested ordered slabs, not only the
one positive cell. Timed scope excludes upstream history compilation, native
allocation/blocks, light/FULL/network/client, retained heap, GC/frame tails and
save. No visible complete-fresh chunk/s rate follows from these numbers.

Allocation remains a production blocker: ~8.76MB per source query and ~21.82MB
per eight-slab batch cannot be multiplied across every native voxel. Next
realization needs geometry/demand reuse and bounded source debit/allocation,
not a default switch or a relaxed scientific test. Mixed native cells still
have unresolved grains/fabric/quantization and residual obligations; faster
source integration grants no publication authority. Natural evolving cross-
domain closure, weathering/refinement, saved executable activation/world
dispatch and byte-bounded production lifecycle remain unfinished. Actual
ServerLevel/FULL/render/long-range updates/reopen/flight/save-OOM acceptance and
view32/33.5m/s/200-250 complete interactive visible fresh chunks/s are UNPROVEN.
M0-M7 and the overall goal remain partial/active.

## Reproduction And Source

```powershell
.\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets `
  verifyCausalSpatialSourceMoments verifyCausalSedimentStockTrace `
  verifyCausalSedimentStockTraceCrossJvm verifySparseSedimentSlabIntegral `
  verifyCausalSpatialJointColumn verifyCausalSpatialStratigraphy --console=plain
```

Code: [kernel](../../src/main/java/com/geolab/worldgen/natural/SparseSedimentSlabIntegrator.java),
[spatial observer](../../src/main/java/com/geolab/worldgen/natural/SparseSpatialSedimentStratigraphy.java),
[joint observer](../../src/main/java/com/geolab/worldgen/causal/CausalSpatialJointColumnQuery.java),
[component](../../src/main/java/com/geolab/worldgen/causal/CausalRockComponentCompiler.java),
[mathematical tests](../../src/test/java/com/geolab/worldgen/natural/SparseSedimentSlabIntegratorTest.java),
[actual-history tests](../../src/test/java/com/geolab/worldgen/causal/CausalSpatialSourceMomentTest.java),
[restart tests](../../src/test/java/com/geolab/worldgen/causal/CausalSedimentStockTraceTest.java).

No asset download, player-save, installed-JAR, launcher/JVM/heap/pool/default,
commit/push or desktop-control change. Temporary diagnostic stack printing
was removed before final verification.
