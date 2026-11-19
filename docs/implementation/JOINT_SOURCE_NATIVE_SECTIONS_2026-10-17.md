# Joint Source Queries And Detached Native Sections

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17. Increment of [CSG migration](CAUSAL_MIGRATION_LEDGER_2026-10-15.md),
not acceptance of M0-M7 or a production route. Builds reuse cached MC artifacts
offline; installed player JAR, player saves and launch configuration are unchanged.

## Joint Contract

`CausalJointColumnQuery` compiles the SAME private-constructed final-water,
changed-bed rock and final sediment source programs for one complete footprint.
Final-geometry mismatches refuse before footprint work. Phase preparation,
compiled rock footprint and (only when needed) source inventory share one work
allowance. Candidate/component limits precede retention. They are per-stage
structural caps, NOT an aggregate byte or retained-heap budget.

`RockQuery.columnFromPhases` consumes the private phase plan's conservative
original-triangle ROCK interval, avoiding another footprint clipping. Integer
cube-top admission uses floor(minimum original-triangle bed); each height still
executes its whole-cube source/contact test. Pure ROCK occupancy alone never
authorizes one lithology or rock below the declared sourced depth.

Queries expose intact source/material/normal/local solid/mass only for admitted
whole rock cubes. Sediment, mixed rock, grains and mixed native representation
remain separate obligations. Missing final water is unavailable, not an implicit
dry-water certificate. Completed query plans retain immutable clipped geometry,
restricted rock source and local inventory, not solver/parent/exterior callbacks.

## Sediment Knowledge

Accepted transfer replay retains source rock/density and mixed stocks, NOT
vertical deposition layers, grain-size sorting or inherited intact-rock fabric.
No per-height proportional source law was added. Uniform final-node porosity
is an explicit packing capability; differing node porosities withhold that
capability while retaining actual whole-column source integrals.

For nominal cell solid q, whole-column solid S and source stock S_k, constraints
use max(0,S_k-(S-q)) <= q_k <= min(S_k,q), with explicit executed-tolerance/ULP
slack and outward rounding of those arithmetic results. They describe possible
allocations, NOT known allocations or spendable per-cell inventories. Combining
independent ranges does not construct a jointly feasible vertical assignment.
Slack is NOT a formal floating-point enclosure. Source density extrema bound
nominal local mass; a unique nominal mass is available only when all positive
source stocks have the same density. It is not whole-history mass closure.

Raw phase values are never clamped/renormalized. Actual underwater cut cells
include air=-5.551115123125783E-17m3 from FP subtraction. These queries return
`NEGATIVE_RAW_PHASE`, no cell/native authority. Every per-lake volume is checked,
not just their sum. Resolving numerical enclosure remains an open migration
obligation, not evidence that these tiny errors are geological voids.

## Native Boundary

`CausalJointNativeSection` consumes ONE actual shared physical program and
preflights all256 columns/all4096 cells before allocating native storage.
One allowance covers preparation, source tests, state ownership, writes and
result ownership. A state cap precedes retention. Missing/mixed/unsourced rock,
deposits, numerical refusal or any unresolved obligation refuses the ENTIRE
section. No partial section escapes on budget failure or cancellation.

Resolved rock, air and standing water become one fresh `LevelChunkSection`.
The API cannot take existing storage, so it cannot overlay independently
approved rock and water or erase an existing world section. Result ownership
contains native storage, scalar accounting and source/executor identities;
preflight state/query scratch is not retained.

Both existing visual palettes are supported. Dedicated rock availability is
checked, not silently replaced by another rock. Rock block orientation is
explicitly CENTRE-normal axis VISUAL quantization, not preservation of a
continuous structural field or use of the diagnostic normal guard as a formal
proof. Per-phase raw measures and integer block counts/residuals remain distinct.
Rock solid/mass is nominal local whole-cube material mass, not nodal-history
withdrawal closure. Vanilla water states are source fluids, NOT finite-volume
fluid dynamics. No lighting/FULL/publication/world-write authority is granted.

## Evidence

- Joint source queries:206521 checks,4096 footprints,11917 intact-rock results,
  4139 air,488 water,19581 mixed,662 sediment-constraint results and62 negative
  raw-phase refusals. Eight positive mixed-density deposit cells retain a mass
  range rather than an invented unique mass. Unknown results are counted.
- Sliced sediment test now derives height bounds from original triangle bed/
  surface extrema. The failed1000..1499 window missed an approximately1600m
  roof; it was a TEST error. Fully admitted columns close to full-column solid/
  common-density mass. A column containing a refused slice is NOT reported as
  a completely admitted partition.
- Nonuniform-packing evolution compiles positive actual source inventory with
  absent uniform packing;48674 sediment checks. Current causal declarations
  still supply spatially uniform porosity; this is not a new vertical model.
- Archive FORMAT2 requires18 exact module versions. Old16/17-entry tables and
  foreign packing/joint versions refuse. Sidecar v5 compares actual joint phase,
  material, source constraints, obligations, refusals and work, in addition to
  previous profiles/cubes/columns/inventories.122428 archive/24 cross-JVM checks
  pass in the focused epoch; actual wet input2886 bytes, writer50408/read40064.
  Executable exterior remains independently supplied; NOT a world reopen.
- Initial native eight-section/two-palette test passes65687 assertions,
  including two rock/water sections, original full-history material oracle,
  native counters/recount, binary NBT, exact/one-short work, structural caps,
  negative coordinates, unsourced reserve, mutation isolation and cancellation
  during writes. Its finite laboratory wall is explicit through1800m; missing
  final containment stays a required negative test. No natural-divide claim.

Final current-source broad run and absolute section-cost measurements are
recorded in the [raw evidence index](../feedback/evidence/CSG-JOINT-SOURCE-20261017/README.md).
Earlier passing source epochs are not silently assigned the final artifact hash.

Final run:exit0/3m3s/47 Gradle tasks;native joint65707 checks. Internal product
SHA256 `0a65c855b3dbaff50c386c9fd91c6746d4ee9e263388a82877f20474328f130e`
matches the native launch marker;20 joint product/nested classes,zero QA/test
payload. Separate-JVM writer61584/read16296 repeat actual2886-byte inputs.

The absolute native-section baseline is expensive:five-sample medians6.0427ms/
11,855,640 thread bytes (rock),4.0922ms/9,508,704 (rock/water),4.3483ms/9,364,336
(water),3.7597ms/8,829,592 (air). All include joint preparation/native writes,
not history/light/FULL/client. These are absolute costs, NOT a speedup or retained
heap result. They motivate per-chunk column reuse/proven range execution, not
enabling this per-cell baseline in production. Old cold-halo10349.2747ms and
separate warm-native17.9648ms measure different work and are NOT a ratio.

## Remaining Gates

M0-M7 remain partial. Arbitrary mixed-cell/vertical sediment representation,
numerical enclosure, grains/weathering/refinement, whole-history spatial rock
mass and natural evolving exterior/inflow/receiver closure are not solved.
Executable exterior/activation persistence, byte-bounded transactional component
lifecycle, complete joint native chunks/light, actual ServerLevel/FULL and
player-world reopen/edit/render gates remain. The new section path deliberately
performs per-cell source queries; it is not yet an optimized production expander.

200-250 complete VISIBLE fresh chunks/s, sustained view32 elytra/fireworks,
frame-tail/GC/retained-heap, long-range updates and save-OOM acceptance are still
unmet/unproven. Section measurements exclude history planning, light/FULL/network
and client rendering and must NOT be converted into complete chunk throughput.
