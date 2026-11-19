# Certified Original-PL Sediment Slabs

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17. Increment of [the migration ledger](CAUSAL_MIGRATION_LEDGER_2026-10-15.md)
and [chronological spatial strata](SPATIAL_SEDIMENT_STRATIGRAPHY_2026-10-17.md).
QA-only explicit observer, NOT default activation, native cut-cell resolution,
natural-world calibration or overall migration acceptance.

## Executed Contract

`Program.certifiedFootprintSlice` observes the SAME completed immutable spatial
strata program. It does not rerun erosion, construct a replacement history,
flatten contacts, homogenize sources or change saved scalar geology. Identity:
`exact-clipped-pl-bernstein-source-slab-enclosure-v1`. The old `footprintSlice`
and its conservative exact full/disjoint/horizontal subset remain unchanged.

Inputs are a finite positive rectangle/slab, existing `QueryLimits` and an
explicit `IntegrationPolicy`: total solid/mass interval-width allowances,
maximum subdivision depth, geometric-series terms and rational bit size.
Successful results bind program, observer, coordinates and numerical policy;
each event/source has solid/mass enclosures. Area/bulk also expose outward
enclosures. The global solid/mass widths are checked AFTER public double
conversion against the exact binary values of the requested allowances.
Policy identity belongs to this observation, not an executable saved world.

General original-PL slopes, variable thickness, varying affine source stocks,
zero-thickness nodal events and pinch-out are supported when the requested
enclosures fit the declared allowances. Finite budgets do NOT guarantee a
successful result for every geometry/accuracy request. Unsupported coverage,
structure/work/bit/depth exhaustion, overflow or unrepresentable output
precision withhold the WHOLE result. There is no point estimate, full-stock
substitute or old-observer fallback.

`partialHeightFootprintResolved=true` refers only to the returned sediment
intersection under its declared width. `nativeRepresentationResolved=false`
and `publicationAuthorized=false` remain unconditional. Rock/air/water joint
occupancy, integer source debits, whole-history rock mass, natural depositional
formation and player-world publication are not proved by this observer.

## Geometry And Integral

1. The existing index supplies original triangle identities/nodes with candidate
   admission BEFORE retention and deterministic original ordering. Merely
   intersecting bounding boxes is not evidence of complete coverage.
2. Declared finite binary-double coordinates, nodal bed, surviving event
   thickness and per-source areal solid/mass stocks become EXACT rationals,
   not decimal-rounded surrogates. Lower contacts are exact sums of these
   declared thickness values. This numerical observer does not claim raw-bit
   identity with old rounded contact accumulations.
3. Exact convex clipping intersects each original triangle with the rectangle.
   Exact total area must equal requested rectangle area; no coverage tolerance
   can admit a hole. Accepted parent triangulation remains the topology premise.
4. Intersect with the vertical slab, then partition at lower=minY and
   upper=maxY. Coincident planes and consecutive duplicate vertices are not
   duplicated; zero-area fans receive no error allocation. On each positive
   fan triangle, clipped height `C` is affine and `0 <= C <= H`, where `H` is
   the event's affine thickness. Each source's areal solid `S` and areal mass
   `M` remain independent affine fields on that original support.
5. Bulk is the exact affine integral of `C`. For each source, solid is
   `integral[S*C/H]` and mass is `integral[M*C/H]`. Stock at a zero-H vertex
   must be zero. Full layers, proportional source/thickness fields and constant
   thickness have exact algebraic fast paths; no near-equality tolerance is used.

For a nonconstant positive H, let `h=max_vertex H` and `r=1-H/h`. Away from a
measure-zero zero-H edge/vertex, the finite geometric identity gives

```text
S*C/H = (S*C/h) * sum(k=0..N-1, r^k) + (S*C/H) * r^N
0 <= remainder integral <= integral[S*r^N]             (C <= H)
remainder integral <= integral[S*C*r^N] / min(H)        (if min(H)>0)
```

These are bounds, not quadrature-node agreement. They remain finite at a
pinch-out; no positive minimum H is invented. Positive Bernstein coefficients
multiply by an affine factor using barycentric degree weights. Each degree-d
basis integrates to `area / ((d+1)*(d+2)/2)`; this follows by two nested beta
integrals. The application-specific bound/implementation is derived here, not
claimed as an imported scientific landscape model. Mathematical background:
[finite geometric series](https://ocw.mit.edu/courses/res-18-001-calculus-fall-2023/mitres_18_001_f17_manual_ch10.pdf),
[Euler beta integrals](https://dlmf.nist.gov/5.12).

Final implementation retains exact rational geometry, moments and accumulated
interval endpoints. Positive polynomial coefficients use primitive double
lower/upper arrays with outward rounding at EACH arithmetic operation;
underflow encloses zero/subnormal, overflow refuses. Explicit integer-rational
conversion checks outward public endpoints. The rounding argument uses the
specified Java25 strict floating-point evaluation, not assumed x87 extended
precision: [JLS15.4](https://docs.oracle.com/javase/specs/jls/se25/html/jls-15.html#jls-15.4).

If a series enclosure is too wide, four affine subtriangles share the SAME
remaining error allowance by exact normalized conditioning weights. Poorly
conditioned H receives a larger share; allocations sum exactly. No geological
balance tolerance changes. Logical work checkpoints, hard term/depth/bit
ceilings and early job/candidate/event caps bound the admitted calculation;
these are not measured production byte/retained-heap or wall-time guarantees.

## Evidence And Failure History

[Raw source epochs and captured hashes](../feedback/evidence/CSG-SPATIAL-STRATA-20261017/README.md).

- The first zero-H/nonconstant-concentration analytic fixture correctly refused
  `INTEGRATION_DEPTH_EXHAUSTED`: uniform area-only error splitting starved its
  singular corner, and duplicate clipping vertices created useless fan shares.
  Consecutive duplicates/zero-area shares were removed and adaptive exact error
  allocation added. Precision/depth in the positive fixture were not relaxed.
- Kernel closed forms include rational angular-source pinch integrals `1/36`
  solid and `1/9` mass, independently varying mass, a variable-thickness
  logarithmic rectangle integral, coincident clip planes and subnormal output.
  Six additional mixed angular laws each run at offsets0 and30,000,000 with
  exact rational expected integrals and independent source-density checks.
  All78 kernel checks pass. These are synthetic mathematical fixtures, NOT
  accepted-history generation or natural-world evidence.
- Shared-program checks include actual accepted-history full/disjoint queries
  and three positive partial queries, slope/thickness/pinch/one-ULP synthetic
  partition closure, exact/one-short work, structural caps, early/mid/late
  cancellation/retry, concurrent reads, policy identity and output-width
  refusal. No callbacks/history/solver are added to completed ownership.
- FORMAT4 QA snapshots now include three explicitly invoked certified slab
  outputs, alongside actual4096 point queries, footprint inventories and finite
  water. Separate JVMs reproduce actual output records. Policy remains a QA
  invocation, not saved executable activation, exterior or publication proof.
  FORMAT2/3 and native/world reopen remain separate acceptance requirements.

## Performance Problem

Final pure/detached broad epoch passes exit0/1m20s/47 actionable tasks:78
kernel checks,41,920 spatial checks,4,196 FORMAT4 checks and4 separate-JVM
comparisons, with old index/work, FORMAT2/3, shared rock/water and joint phase/
source-refusal regressions. It does not launch native MC or build a new JAR.

Focused reproduction from `build/v4-fixes`, using existing Java25/Gradle cache:

```powershell
.\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets `
  verifySparseSedimentSlabIntegral verifyCausalSpatialStratigraphy `
  verifyCausalSpatialManifestArchive verifyCausalSpatialManifestArchiveCrossJvm `
  verifySparseHistorySpatialIndex verifySparseHistoryReconstructionWork --console=plain
```

Implementations: [observer](../../src/main/java/com/geolab/worldgen/natural/SparseSpatialSedimentStratigraphy.java),
[integrator](../../src/main/java/com/geolab/worldgen/natural/SparseSedimentSlabIntegrator.java),
[original-triangle access](../../src/main/java/com/geolab/worldgen/natural/SparseHistoryReconstruction.java).
Independent [kernel tests](../../src/test/java/com/geolab/worldgen/natural/SparseSedimentSlabIntegratorTest.java)
are separate from [actual history/shared queries](../../src/test/java/com/geolab/worldgen/causal/CausalSpatialStratigraphyTest.java)
and [input restart/JVM tests](../../src/test/java/com/geolab/worldgen/causal/CausalSpatialManifestArchiveTest.java).

The all-rational polynomial prototype was unsuitable for production: initial
18-check kernel cold fixture group allocated723,277,672 current-thread bytes.
Outward interval polynomial scratch reduced the next diagnostic epoch to
141,279,008 bytes; caching interval factors and exact rational identity fast
paths yielded62,402,216 bytes in the corresponding initial18-check group.
These are DIFFERENT source/JVM epochs, each warmups0/samples1; no controlled
speed ratio or equivalent whole-generator acceleration is established. The
extra60 extended checks are outside that group's cost interval.

Even the reduced allocation is a performance problem, not a reason to put this
observer in every voxel query. Actual-history warm single-footprint costs and
the final broad regression belong to their own terminal evidence epoch; see
the evidence index. Parent/history compilation, native writes, light/FULL,
client mesh/render and retained heap are excluded. No complete-visible fresh
chunk rate can be inferred from these micro-scopes.

The first actual-history single1x1x1 query cost run (three warmups/eight samples)
is67.075..76.7624ms, median70.8888ms;88,730,120..88,884,976 current-thread
bytes, median88,884,904 bytes;361,056 logical work. It excludes upstream
history/strata compilation and all native/light/FULL/client work. This is a
PRODUCTION BLOCKER, not a usable per-voxel runtime. These results require shared
event/triangle clipping and source forms plus column/chunk batching before any
native adoption; preserving a correct but repeatedly recompiled observer is
not an acceptable final architecture. No200-250 visible-chunk/s claim follows.

## Shared Geometry And Atomic Height Batches

Later source epochs retain the unshared clip/decimal arithmetic route as
`certifiedFootprintSliceReference` for same-JAR controls, NOT an exhaustion
fallback. The candidate clips original barycentric basis once per event and
triangle, binds each independent source to those exact immutable fans, and
rejects foreign layer geometry. Large rational operations cross-cancel factors;
small products keep the cheaper direct path. Exact nodal lower/upper extrema
reject vertically disjoint event geometry before clipping. This is conservative
affine range exclusion, not a sampled stock/geometry replacement.

`certifiedFootprintSlices` prepares indexed footprint/event/source jobs once
for 1..1024 ordered `VerticalSlab` requests. `SliceBatchLimits` supplies a slice
cap and ONE total query work allowance. Width policy applies per returned slab,
not to the sum of arbitrarily overlapping requests. Results preserve order,
repetitions, individual observer identities and exact single-query records.
Oversized lists are refused before element reads/copying; a late work,
bit/depth/output-width failure returns no batch, and cancellation propagates.
All scratch is invocation-local; no global cache/completed-owner state is added.
Logical/structural caps are NOT measured byte or retained-heap guarantees.

The candidate also replaces repeated decimal conversion with integer-directed
binary rounding. For positive `n/d`, determine exact `e=floor(log2(n/d))`, use
`scale=max(e-52,-1074)`, and integer-divide by that exact binary ULP. Remainder
decides floor/ceiling; negative endpoints reverse the magnitude direction.
Significands have at most 53 significant bits (or the exact carry power of two),
so `Math.scalb` converts them exactly. Subnormals use the same integer lattice;
infinite endpoints refuse. Random rational inputs, exact floats, halfway and
near-halfway cases, signed zero, subnormal and finite extrema compare raw bits
with the decimal reference AND verify that the adjacent float fails the
requested bound. This changes numerical execution, not the observer law.

Final source epoch: `spatial-slab-batch-broad-final-20261017.log`, exit0,
1m21s,47 actionable tasks. Total kernel9,463 / spatial42,137 / FORMAT4 4,196 /
cross-JVM4 checks pass. Cross-JVM expected results now include actual ordered
four-slab batch records at three locations; saved policy activation/exterior
and player-world reopen are NOT implied. FORMAT2/3, original index1,250,735,
reconstruction-work11,743,250, shared rock/water, provenance, joint refusals and
dry/wet regressions also pass. No native Minecraft launcher or JAR build ran.

Same-JAR, four warmup pairs/eight alternating measured pairs, actual accepted
history; all candidate/reference records equal:

| Scope | Reference median | Candidate median | Allocated thread bytes, median |
| --- | --- | --- | --- |
| One1x1x1 partial query: unshared/reference arithmetic vs shared/compact/binary |69.7541ms|26.84685ms|88,677,784 ->25,878,536 |
| Eight adjacent heights: independent optimized singles vs atomic batch |74.9464ms|69.4064ms|49,261,392 ->43,734,160 |

Single-query local median time/allocation reduce about61.5%/70.8% against the
same-JAR unshared control; this combines geometry AND arithmetic changes, not
an isolated effect of binary rounding. Eight-height batching adds only about
7.4% median time /11.2% allocation reduction in this load. Exact logical work
is361,373 ->146,369 for single controls and292,615 ->265,410 for eight heights.
These are one workload/JVM, not a universal bound, retained-memory reduction
or cold-world/client speedup. Earlier source epochs must not be pooled.

**Production blocker persists:**26.85ms/~25.88MB for one partial footprint and
69.41ms/~43.73MB for eight heights remain unsuitable for per-voxel native use.
The partial observer must not be wired into a voxel loop just because batching
passes. Next numerical work must amortize subdivision/moments across sources
and column/chunk demands, with certified total error and source debit/residual
accounting; new enclosures cannot be labelled bitwise equivalent without proof.
Actual upstream planning/native/light/FULL/client work is excluded. The
200-250 complete interactive visible fresh-chunk/s target remains unmeasured.
See the evidence index for six distinct new logs and current-source hashes.

## Remaining Migration

The next increment now [joins actual source enclosures to joint cells](SPATIAL_JOINT_SOURCE_QUERIES_2026-10-17.md),
explicitly retaining phase/source geometry residuals and native allocation
obligations. It also documents the new positive-stock/sub-ULP absolute-height
projection blocker; no complete-native or general multiepoch acceptance follows.

The continuous per-source partial-volume query is now implemented under
explicit certified numerical allowances. Joint material selection must still
consume these enclosures conservatively, resolve mixed native cells and keep
quantization/residual debits explicit; no existing source refusal is disabled.
Natural evolving cross-domain inputs/receivers, physical grains/weathering/
refinement, executable saved activation and production byte-bounded lifecycle
remain open. M0-M7/overall migration remain partial. Actual ServerLevel/FULL,
player-world reopen/rendering, sustained view32 flight,200-250 complete visible
fresh chunks/s, frame-tail/long-range updates and save-OOM are unmet/unproven.
No installed JAR, player save, client assets, launcher/JVM/heap/pool or
production default is changed by this increment.
