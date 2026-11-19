# Whole-Cube Rock Properties And Compiled Footprint Queries

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Date:2026-10-17, Asia/Shanghai. Isolated causal-migration increment; not a
player release, production default change, complete M0-M7 migration or
200-250 complete visible fresh chunks/s acceptance.
Evidence: [CSG-ROCK-CUBE-20261017](../feedback/evidence/CSG-ROCK-CUBE-20261017/README.md).

## Source Admission

`GeologicalCubeMaterialQuery` compiles immutable source layers/intrusions/frame
and their actual thermal reaches. It does not retain `GeologicalHistory`,
declarations, parent meshes, physical solvers or callbacks. Supported model
remains vertical-shear folds plus ordered DIKE_X; unsupported geological
processes are not approximated by a default material.

A query propagates a CLOSED1m cube envelope backwards through the same frame,
younger body membership, contact predicates and surviving-country accommodation.
Mixed source/contact membership returns UNKNOWN before any material is granted.
Reverse-layer membership must cover the entire envelope. Centre material is
read only AFTER envelope admission; corners/centre/dense samples are not an
admission criterion. A real0.1m dike hidden from all corners and the centre
is explicitly refused.

Range addition/subtraction/multiplication expands with `nextDown/nextUp`.
Inverse folds use global amplitude bounds, not an unproven local extremum search.
This deliberately overrejects near folded contacts and closed upper faces;
UNKNOWN does not mean the terrain/source itself is scientifically invalid.
No homogeneous-host fallback is supplied.

Stable facts: unit/origin/lithology, contact alteration and scalar constitutive
properties throughout the admitted cube. Folded structural normals are NOT
constant. The result keeps the full centre material and a separate unnormalized
normal envelope; its optional dominant-axis diagnostic has a128-ULP guard,
NOT a formal floating-point normalization proof or native orientation authority.
`continuousNormalIsConstant`, `occupancyProved` and `publicationAuthorized`
remain false for the source-only result.

## Final Rock And Local Mass

The evolved `RockQuery` owns source and cube programs bound to the SAME immutable
final field and minimum sourced elevation. Its indexed footprint query requires
complete physical coverage. A cube must lie above minimum source Y and below
the minimum final BEDROCK elevation of EVERY original triangle intersecting
the footprint, not below a centre sample or the loose sediment surface.
Original-triangle bounds are conservative; no clipping-weight rounding is used
as a tight extrema proof.

Only then is the source cube admitted. Local bulk is1m3; solid is1-porosity;
mass is(1-porosity)*grainDensity. This continuous local source integral does
NOT close the historical erosion ledger, whose executed model still uses nodal
stratified prisms. `wholeHistoryMassClosureProved=false`; no artificial
correction, mass normalization or historical credit follows from observation.
Rock, wet and shared-manifest queries use the same source/final-bed bindings.

## Bounded Preparation And Reuse

Evolution, freezing, particle audit, sediment snapshot, material snapshot and
cube-source thermal preparation share the existing combined compile allowance.
Cold thermal preparation charges1600 logical work/intrusion, even on a cache
hit:41 searches at37 time samples each fit that stated structural allowance.
It is not a nanosecond/FLOP or production byte accounting model. Cancellation
is checked around preparation; the existing finite thermal-search inner loop
and global thermal-cache monitor have not been redesigned here.

Prepared cube observation stores reaches; it cannot unexpectedly re-enter an
evicted global thermal cache and perform a cold heat search. A test clears the
cache in the isolated JVM and confirms cube observation leaves it empty.
Public point/profile queries retain their earlier thermal path; this increment
does not establish their worst-case wall-time bound after cache eviction.

Direct final-rock queries share one allowance across indexed geometry, candidate
retention, source envelope and result ownership. Candidate limits precede
retention. The new `RockQuery.column` compiles the same conservative footprint
minimum ONCE. A `RockColumn` retains only x/z, scalar bounds, identities and the
immutable cube-source program, not the field/index or clipped polygons. Each
height STILL performs its source/contact membership test and final ownership
admission. Preparation and each height have explicit separate allowances;
batch callers must sum them, not reset a purported single batch budget.

Standalone output wrappers preserve their declared domains. Explicit source
query accessors/shared physical component queries expose physical support,
not an observer capability or world publication lease. Output guards and
surrounding field lookups are not a complete wall-time/byte accounting model.

## Verification

- Source cube suite:1,431,038 checks;3541 random cubes admitted,59 unresolved;
  442625 independent normal-axis samples. Dense original `GeologicalHistory`
  points check material/properties independently, not the compiled reader itself.
- Ordered two-dike/folded/unfolded matrix:988 admitted,260 unresolved; includes
  244 surviving older-body,60 younger-body and4 contact cubes. A thermal
  discontinuity inside a surviving host cube refuses, despite one host origin.
- Evolved cube suite:990732 checks;4096 output footprints,3840 admitted and256
  unresolved at the tested height. Dense original-history source and final-bed
  observations check each admitted cube. Unsourced storage reserve, surface/
  cover, candidate/allowance exhaustion and cancellation/retry remain negative.
- Compiled columns:60668 checks;4096 footprints/28672 tested heights,11877
  admitted,16795 unresolved. Direct original cube admission/reasons and full
  properties/normal envelopes/local mass match; exact/one-short allowances,
  missing support, ownership, cancellation/retry/concurrency and wet/shared
  bindings pass. Geometry preparation never replaces per-height source checks.
- Archive QA format2 adds cube and column versions to its EXACT16-entry table.
  Old format1 and older14/15-entry format2 tables refuse rather than being
  silently reinterpreted. This is isolated QA input versioning, not player-save
  migration. Reference sidecar v4 compares actual admitted/refused cube results,
  local mass/normal envelopes, compiled bounds/work and per-height results, in
  addition to profiles/points/sediment/water. Independent-JVM re-execution still
  needs an explicit live exterior and is NOT a Minecraft world reopen.
- Initial archive and column test compile errors are preserved in separate
  logs: wrong composite-Sample accessor, then Runnable versus Supplier in the
  cancellation helper. Corrections affect tests, not physical tolerances.

## Performance Evidence

Focused paired local benchmark:16 columns x64 heights,4 warmup pairs,8 measured
alternating pairs. Original direct and compiled paths produce the same checksum.
Compiled measurements INCLUDE column preparation, but EXCLUDE source/history
planning, native blocks/light/storage/client and retained-heap measurements.

First focused JVM median wall:2.91895 ->1.1125ms (about61.9% lower).
Median current-thread allocation:8545280 ->2123960 bytes (about75.1% lower).
Logical work:227712 ->24758 (about89.1% fewer units), including the compiled
footprints. All raw pairs, including slower values/JIT allocation transitions,
are retained. This is a finite microbenchmark, not a controlled full-planner
or 200-250 complete visible chunks/s result. Do not convert its query count
to native chunk throughput or compare it to unrelated cold-halo measurements.

Independent final broad JVM medians3.01235 ->1.06635ms (64.60% lower) and
8545280 ->2124216 thread bytes (75.14% lower). These are separate observations,
not pooled with the focused JVM. An external summary-script string-indexing
mistake initially returned zero medians; array capture and exactly8-value
validation corrected that diagnostic without modifying tests/raw logs.

Final scientific/native regression:exit0,4m8s,46 Gradle tasks, including existing
native section/light/storage/origin fixtures and new archive actual-column
references (109824 archive/23 two-JVM checks). Internal product SHA256
`d039ee6a7ffe3896194198ccdfe0b305d48ddd9b38eb70b676ec0c641f163154`
matches the native launch marker;17 selected new cube/column product classes,
zero QA/test payload. Seven logs copied/hash-compared; full source/artifact
identities and warnings are preserved in the evidence index. Internal metadata
remains playtest.10, not a new installed player release.

Final old cold-halo diagnostic11919.0632ms and separate warm-native23.3372ms
include different work; no ratio or cross-epoch speedup claim is valid. The
200-250 complete visible fresh chunks/s and retained-heap/frame/save-OOM gates
are still unmeasured/unaccepted.

## Remaining Gates

M0-M7 remain partial. Full scientific/native realization still needs:

- Whole-history spatial rock withdrawal versus nodal-prism closure, natural
  evolving support and real exterior inflow/receivers/backwater/leakage.
- Vertical sediment composition/grains/weathering/refinement. Whole-column
  source stock is not permission to assign intact-rock bedding or sediment
  mass to arbitrary individual heights.
- One jointly sourced rock/deposit/water/air representation, including mixed
  cells and finite-fluid-tick semantics; no overlay of independently approved
  rock/water layers and no silent deletion/filling of residual volumes.
- Saved executable exterior/activation dispatch, byte-bounded transactional
  component lifecycle and actual ServerLevel/FULL/world reopen/player edits.
- Sustained view32 elytra/fireworks flight, visible fresh throughput, frame
  tails/GC/retained heap, long-range update and save-OOM acceptance.

No assets, installed JAR/player save, launcher/JVM/heap/pool, production
defaults, Git commit/push or desktop control changed. Overall goal remains
active/incomplete, not blocked; these local proofs do not authorize deployment.
