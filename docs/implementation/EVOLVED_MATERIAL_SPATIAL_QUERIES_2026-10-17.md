# Evolved Rock Identity And Spatial Sediment Inventories

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Date:2026-10-17, Asia/Shanghai. Scope: isolated causal migration, NOT a player
release, production executor switch, complete M0-M7 migration or speed acceptance.
Evidence index: [CSG-MATERIAL-QUERY-20261017](../feedback/evidence/CSG-MATERIAL-QUERY-20261017/README.md).

## Executable Material Product

`GeologicalMaterialQueryProgram` owns immutable layers, intrusions and frame;
it does not retain the full `GeologicalHistory`, declaration, audit or solver.
Its restricted shear/fold/DIKE_X model reproduces full material unit, origin,
properties, contact alteration and transported structural normal. Unsupported
faults/metamorphism/unconformities/volcanism still refuse; a property-only
projection is NOT substituted for executable material identity.

`GeologicalContinuousProfile.Source` and shared list/frame ray transport preserve
the existing cut order, profile identity and structural work. The original full
history sampler remains an independent point-material oracle. Narrow/sub-roundoff
contacts still refuse under the existing guard; no new numerical tolerance.

`CausalRockEvolutionCompiler.RockQuery` binds that source to the SAME final
`FrozenField` and admitted minimum source elevation. Points/profiles are clipped
to evolved BEDROCK, not final cover surface. Deposits and removed rock cannot be
queried as intact bedrock; native storage below sourced geology is not invented.
This establishes point/ray identity, NOT homogeneous cube identity or exact3D
rock mass. The evolved solver still uses its declared nodal stratified prisms.

Standalone rock/wet wrappers retain their declared output guards. The explicit
`rockQuery()`/`sedimentQuery()` accessors expose the completed physical support,
which may be larger; they are not observer-window or publication capabilities.
Shared component queries intentionally use that support without boundary replans.

## Spatial Sediment Product

`SparseFinalSedimentQuery` compiles the actual final provenance stocks with their
control areas and shared immutable field. No mesh, parent, transfers, evolution
states or exterior callbacks survive in this product. It owns sediment source
lists only, not a second mobile/export ledger or reconstructed geometry copy.

For each source k and horizontal rectangle R:

```text
W_i(R) = integral_R lambda_i(x,z) dA
V_k(R) = sum_i W_i(R) * S_ik / A_i
M_k(R) = sum_i W_i(R) * M_ik / A_i
```

`lambda_i` are the existing final-field PL nodal bases, A_i is the already
validated control area, and S_ik/M_ik are the actual replayed sediment source
stock/mass. This is an explicit spatial decomposition of the existing scalar
PL inventory, not another erosion/deposition solver or a different packing law.
Whole-support basis integrals reproduce nodal inventories. Disjoint footprints
partition each source independently; no per-query use of whole-parent credit.

`FrozenField.integrateRectangle` obtains basis integrals, geometric sediment
solid and bulk in one indexed triangle traversal. Original triangle polygons
are clipped, not centre-sampled. Complete physical support is required. Raw
source/geometric solid residual is exposed, checked at the executed-model
tolerance and never normalized, corrected or spent as extra material.

The source rock's structure remains provenance ONLY. It does not imply that a
transported loose mixture has aligned bedding, source-rock porosity, intact
rock mechanics, lithification, known grains or a resolved vertical sequence.
`verticalCompositionResolved()` and `publicationAuthorized()` remain false.
The inventory integrates the COMPLETE sediment column; a per-height fraction
cannot be inferred from it without an explicit independently validated model.

## Ownership And Failure

- The existing compilation allowance is shared by parent evolution, particle
  audit, sediment snapshot and material snapshot, in that order. New recipe
  modules name both query versions; program fingerprints include their bindings.
- Sediment queries share one allowance across index visits, candidate retention,
  bounded clipping, nodal/source visits, component aggregation and final output
  ownership. Triangle and component limits are checked before corresponding
  retention. Exhaustion returns no partially executable program/inventory.
- These are logical structural work units, NOT exact FLOPs, nanoseconds or a
  byte-bounded production cache. Material profile callbacks meter the existing
  interval compiler; surrounding field lookups/output guards are not a complete
  wall-time/byte accounting model.
- No stock is mutated by observation. Cancellation propagates, and retry,
  A-B-A and concurrent observations reproduce the same source inventories.

## Verification

- Material snapshot:74,210 checks; three seeds, folded/unfolded models,72k random
  full-identity point comparisons, contact/body boundaries, full continuous
  Profile record/work parity, budgets, cancellation, concurrency and refusals.
- Evolved rock:43,538 checks,4096 final-bed profiles,480 deposited columns,
  31 positively removed nodes. Original full history is the dense identity
  oracle, not the new source sampler calling itself.
- Spatial sediment:48,669 checks;4096 metre columns and16 chunk footprints
  partition51 source components,16.188049182826642m3 solid and
  42898.330334490616kg over the64x64 output. Whole-support closure also matches
  the actual particle ledger; bulk preserves existing final-field packing.
- Independent oracle clips source solid/mass DENSITY polygons on original
  triangles, without production basis integration. Includes fractional
  rectangles, full support, density checks, empty/no-rain sediment, exact/one-short
  compile/query budgets, candidate/component limits, foreign sources, partial
  support, cancellation/retry/concurrency and no exterior replanning.
- Archive references now consume actual evolved rock profiles/points and raw
  source sediment inventories, not only terrain/water samples or module hashes.
  Two JVMs still require an explicit live exterior; disk inputs do not establish
  natural closure or real Minecraft world reopen.
- Shared QA manifest format2 now records the version-table count and all new
  material/evolved-rock/sediment module versions. Format1 is explicitly rejected,
  not reinterpreted under new query capabilities/work costs. This isolated input
  protocol change does not alter the legacy player-save executor or migrate any
  player world. The QA reference sidecar has its own explicit v2 marker.
- First broad attempt failed at a test-only boundary counter: a new explicit
  low-budget historical compilation preceded a read-only assertion with an old
  baseline. Counters were separated; source logic/tolerances were not weakened.
  The failed log is preserved separately from passing source epochs.

Final current-source run:exit0,2m50s,43 Gradle tasks. Manifest60413 checks and
separate-JVM21 checks pass, including actual material and sediment references.
Existing native finite-water151644 and dry storage46183664 checks remain
positive. Internal product SHA256
`aa7c2effd7fe82eff21d554245624186184293b42154ade9cd241d319a1f2dd5`
matches the native launch marker;17 selected new query classes, no QA/test
payload. Six raw logs are copied/hash-compared in the linked evidence index.
Historical query/geometry logs retain their original source identities.

## Performance And Remaining Migration

The mechanism avoids rerunning source history, particle transfer replay or
hydrology for these observations, and reuses the accepted triangle index. It
also ADDS admitted compilation/retained source facts. No same-source complete
cold-planner speedup, retained heap, frame-tail or player-flight benefit has been
measured for this increment. Local geometric interval timings from earlier
work exclude preparation/native/client and cannot become a full chunk rate.
Final existing cold-halo8936.5259ms and separate warm-native19.3579ms are not
comparable included work and cannot be divided. The fixture's new snapshot
work is charged inside37100 rock compilation units, not outside its allowance.

200-250 complete VISIBLE fresh chunks/s, view32 sustained33.5blocks/s flight,
long-range update integrity and save-OOM acceptance remain unmet/unproven.

Next obligations are actual per-cube continuous material/spatial mass,
source-aware weathering/grains and vertical deposit mechanics, then a JOINT
rock/deposit/water/air discrete representation with explicit approximation
residuals and supported mixed cells. Vanilla whole cubes cannot simultaneously
encode four fractions. A preserved ledger alone does not certify native output
or post-tick water behavior. Do not overlay independent rock/water sections.

Also open: natural changing-bed whole-history and exterior input/receiver/
backwater/leakage closure, saved executable activation/exterior dispatch,
byte-bounded single-flight transactional world lifecycle, true ServerLevel/FULL,
world reopen/player edits and complete rendered throughput/tail/memory tests.
M0-M7 remain partial and the overall goal remains active/incomplete, not blocked.

No installed JAR/player save, client assets, launcher/JVM/heap/pool, production
registry/defaults, Git commit/push or desktop control was changed.
