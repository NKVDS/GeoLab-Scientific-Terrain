# Finite Water Footprints And Detached Native Layer

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17. Continuation of [joint finite-water support](JOINT_FIXED_BED_WATER_SUPPORT_2026-10-17.md).
Status: isolated conservative occupancy prerequisite; NOT a complete wet terrain
executor, natural whole-history closure, production activation or speed acceptance.

## Ownership And Geometry

`FrozenField.surfaceFootprint(x,z,work)` queries the existing immutable triangle
index, sorts actual candidates canonically, clips each original PL triangle to
the complete 1m x1m rectangle and checks covered area within1e-9 of1m2. Returned
polygons, final-surface values and source-triangle maximum are immutable. Missing
physical area refuses; neither extrapolation nor rectangle-as-boundary is used.
The maximum includes actual final sediment thickness, not the initial rock roof.

`SparseFinalHydrology.Result.footprint` intersects those polygons with each
assigned lake's actual head and integrates positive depth over the clipped area.
The immutable per-lake map is spatial volume in m3, not centre-sampled depth,
rainfall proxy, discharge or a new copy of the whole lake inventory. Result and
final-geometry fingerprints bind every observation. A complete footprint can
contain dry patches or multiple distinct lakes; equal head does not merge lakes.

`SparseFinalWaterVoxelPlan` has a private-constructor completed Plan. One allowance
covers index visits, sorting estimate, clipping, volume, quantization and completed
ownership. Column/voxel/coordinate limits reject without a partial Plan; actual
cancellation propagates. Logical work is not a retained-byte or elapsed-time bound.
The Plan retains only local immutable observations/intervals/accounting/identities,
not Result/FrozenField/parent/mesh/history/solver scratch.

## Conservative Quantization

For a footprint whose every positive-area patch belongs to ONE actual lake/head:

```text
low  = ceil(max final-surface vertex over all intersected ORIGINAL triangles)
high = floor(actual uniform lake head)
admit complete unit cubes [low,high), only if low < high
local remainder = actual clipped continuous volume - admitted full unit cubes
```

The original affine-triangle maximum bounds every point of its clipped part.
Using it avoids treating rounded clipped vertex heights, mean bed or a centre
ray as proof that a full cube lies above the entire bed. It is intentionally
looser than the maximum over the actual clipped polygon. Mixed/dry footprints
cannot mint a uniform prism. No level inflation, envelope clipping, negative
remainder correction, finite-stock top-up or deposit trimming is performed.

Coordinate-disjoint requests partition one physical observation. Repeated or
overlapping requests are duplicate views, NOT consumable stock accounts; they
must not be summed as disjoint ownership. `Program.waterIntents(chunkX,chunkZ)`
checks the declared rock-output domain and uses the SAME retained changed-bed
final-water Result. The physical Program itself remains unquantized and unchanged.

This is NOT the final playable water model. In the actual incised/deposited
64x64 output,6774.174931371678m3 is observed, but only1920 unit cubes are admitted;
4854.174931371681m3 remains explicitly unrepresented (~71.66%). The complete
physical support stores7372.8000000145175m3; output and support are not conflated.
The conservative source-triangle bound can leave vertical gaps above the bed.
No claim is made that these separate water intervals sit on a valid quantized
solid floor. Publishing them alone could produce floating or moving water.

## Native Boundary

`SparseFinalWaterNativeLayer.realize` accepts only that compiler-owned Plan with
an aligned complete16x16 footprint,256 correctly ordered absolute coordinates
and identical final-water/geometry bindings. Section bounds use long arithmetic
before admission to the fixed native tall envelope. It accepts NO existing
section, so cannot overwrite rock, deposits, player edits or foreign features.

The executor allocates a fresh LevelChunkSection, writes the actual registered
vanilla WATER source state via normal native setters/acquire/release, checks
air/fluid counts and returns caller-exclusive detached storage. Cancellation is
polled during actual writes and before return; no partial Realization escapes.
Section slicing does not create another water account. The wrapper retains no
physical program/field/Plan. Native state mutability is caller-owned, not a new
immutable scientific certificate.

Vanilla source fluid amount8 is an engine state, NOT a finite-volume fluid
simulation. No ticks, hydraulic feedback or post-tick mass closure were tested.
`publicationAuthorized`, `nativeSolidCompatibilityProved` and
`fluidDynamicsVolumeConserved` remain false on both intent and realization.
Existing dry/material-only `SparseNativeRealization` checks were not bypassed.

## Direct Evidence

- `verifySparseFinalWaterVoxelPlan`:186 checks. Exact analytical2x2 bowl, four
  disjoint metre requests, shallow shoreline with dry centre/positive integrated
  water, dry/UNKNOWN/missing-support refusal, equal-head DIFFERENT lakes inside
  one metre footprint, immutable ownership, canonical repeat/concurrency,
  observed early/middle/late cancellation and exact measured work-boundary test.
- Two-bowl fixture uses four unit-area triangles per pool with rim pairs10/2,
  2/2,2/10,10/10: below the saddle `V=h^3*(1/60+1/12+1/60+1/300)` per pool.
  At h=1.5, actual two independent pools occupy parts of one shifted footprint;
  no fictitious uniform prism is emitted. This is laboratory topology evidence.
- Vertical datum tests:-1500,-32,1600,3990. Natural input envelope[-1500,4000]
  is distinct from native storage[-2048,6144). Below-natural geology and a rim
  exceeding4000 refuse; construction reserve does not authorize natural input.
- `verifyCausalRockWater`:13577 checks including the new16-chunk partition.
  Independent original-final-node polygon/rectangle/head clipping agrees with
  all requested water. Positive incision/deposition and particle solid/mass
  closure remain real. Nine subcell samples per admitted water column also
  check the final surface/head, in addition to the conservative analytic bound.
  A-B-A/concurrent/refused/cancelled observations do not mutate shared stock.
- `verifyCausalFixedBedSupport`:102621 checks. Three rainfall cases each add18
  real complete metre footprints near distinct lake foci. An independent
  original full-dual polygon/rectangle/head oracle checks per-lake attribution
  and volume without laboratory hydraulic walls. These54 fully supported
  footprints include positive water but are finite fixtures, NOT exhaustive boundary/subcell coverage or
  proof of absent exterior hydraulic inputs.
- `FINAL_WATER_NATIVE_LAYER_OK`:151644 assertions. Actual20.5m finite historical
  rain over256m2 supplies5248m3;5120 source cubes and128m3 explicit remainder.
  Native sections at base-32 and1600 have counts0,4096,1024,0. Dense block/fluid
  states, source amount8, counts/recount, binary NBT codec roundtrip, fresh
  mutable ownership, invalid alignment/dimensions, overflow/envelope refusal,
  measured early/middle/late cancellation and clean retry pass.
- Dedicated Gradle gate `verifySparseFinalWaterNativeLayer` runs the existing
  isolated FML materials harness. Its mandatory marker is checked against the
  current product launch marker; a successful dry probe alone is insufficient.

The first fixture failed on a mismatched historical boundary contract ID before
water/native execution. The later two-bowl test initially omitted the2/2 rim
triangle contribution; it was corrected analytically, not by altering the
solver. An attempted native-minimum geological input was correctly rejected by
the stricter natural envelope; tests now assert that rejection. The initial
voxel test also constructed an invalid Bounds before reaching the compiler.
Failed and corrected logs are retained, not silently replaced.

Final same-source broad regression passes exit0,2m58s/37 Gradle tasks, including
both declaration archives, dry/rock/wet programs, fixed-bed discovery/geometry/
history/support, provenance, hydrology/scalar/transfer, reconstruction/work/
index, old native realization, contracts/work graph/cancellation and the FML
native suite. Existing dry native storage46183664 checks and all light/origin
gates pass; they do not become wet/FULL/world-reopen evidence.

Ten original logs were copied and independently hash-compared, including all
failed fixtures. Independent current JAR hash matches the native launch marker:
`3ff6b6b3d938c714cb31233ede1f647d9ca640672299c720e4b8d4715227a3da`.
ZIP readback finds12 water-intent/native product/nested classes, no QA/test
payload. [Evidence, commands and source hashes](../feedback/evidence/CSG-WATER-VOXEL-20261017/README.md).

## Remaining Gates And Performance

Next wet-native prerequisite is joint solid/material/water quantization on the
same changed bed, including particle-derived deposits, per-lake subcell residual,
vertical support and a stated geometric/mass approximation policy. Do NOT overlay
this water-only layer onto a separately quantized dry chunk. Complete coupled
natural support, upstream hydraulic inputs/receivers/leakage, grain/weathering/
transient feedback/refinement, executable boundary/activation persistence,
byte-bounded component ownership/transactions/world dispatch and all actual
ServerLevel/FULL/player edits/world reopen/client gates remain pending.

No controlled current-model elapsed-speedup or retained-heap benchmark was run.
Local footprint clipping/digests and normal native water writes add real work;
there is no basis to claim a production improvement from this prerequisite.
The reused harness's final broad run records old cold-halo noise
generation8603.1484ms and separate warm-native observation15.1252ms. They exclude
different work and are NOT a ratio, controlled cross-run improvement or visible
throughput. The production cold planner is still expensive. The200-250 complete
VISIBLE fresh chunks/s,32-view sustained elytra flight, frame tails, long-range
updates and save-OOM requirements remain unmet/unproven. M0-M7 remain partial.

Offline Gradle uses only cached MC26.2/NeoForge26.2.0.76/Java25 and the existing
test configuration. No client assets, installed JAR, player save, launcher/JVM/
heap/pool settings, commit/push or desktop control changed. The internal JAR
still has historical `.10` metadata; it is NOT a new deployed playtest version.
