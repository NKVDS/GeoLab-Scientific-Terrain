# Layered Rock Provenance Migration

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-16. CSG-RFC-20261015 M3 prerequisite increment. This document records a new constitutive QA path; it does not authorize a production route or alter V4-natural saves.

## Defect Closed

The existing `SparseLandscapeEvolution` solver models a node's sediment stock as `area * bulk * (1 - porosity)`, but its channel incision previously credited bedrock detachment as `(oldRock - newRock) * area`. That quantity is a geometric bulk volume. It was subsequently carried as solid volume without a rock-specific pore fraction, density, unit identity or source interval. This is acceptable only within the old solver's explicitly limited teaching model; it cannot be used as geological material provenance.

The new path separates:

- `SparseRockModel.Profile`: an immutable, finite, contiguous vertical source profile per control node;
- `Segment`: source interval and actual `GeologicalMaterial` properties;
- `Withdrawal`: the executed interval `[afterY,beforeY]`, bulk volume, pore-adjusted solid volume, mass and per-segment particles;
- `SparseRockProvenance`: ordered transfer replay that binds each bedrock-detachment transfer to exactly one withdrawal and checks downstream sediment/mobile/export stocks.

No source callback or mutable profile map is added to a completed native artifact. The profile and provenance fingerprints are included in the geological execution fingerprint. Existing `evolve(mesh, plan)` remains unchanged; `evolveGeological(mesh, plan, model)` is a separate model identity. A legacy continuation checkpoint rejects geological provenance rather than dropping it into the old checkpoint protocol. Existing native realization also refuses this new result until its own interval-aware quantizer exists.

## Accounting Contract

For each withdrawn segment:

```text
bulk = executed vertical depth * control-volume area
solid = bulk * (1 - source-rock porosity)
mass = solid * source-rock grain density
```

The transfer trace must consume every withdrawal exactly once, preserve component identity, refuse foreign or duplicate source components, refuse external solid imports without independent particles, and close solid and mass separately. Transport is a conservative homogeneous component split for the QA replay; it is not mineral sorting or a claim that real flow mixes every source uniformly. The model records rounding as an explicit bound and rejects it if it exceeds the execution tolerance.

This is a constitutive closure for executed cuts. It does not yet solve source-aware weathering rates, fracture-dependent detachment, grain-size-specific hydraulics, density-dependent settling, or cross-region particle ports. Those remain required before a natural coupled erosion/deposition model can replace the current fixed-bed water prototype.

## Evidence

`verifySparseRockProvenance` passes in the current source batch:

```text
SPARSE_ROCK_PROVENANCE_OK checks=11 detached_solid=0.1335086116900003 detached_mass_kg=353.7978209785008 model=sparse-layered-geological-rock-v1 production=false native=false gameplay=false
```

The same batch passes the independent old landscape solver (150 checks), process chronology (131), reconstruction, final hydrology (168), fixed-bed causal water (8,158), and dry causal chain (2,179,173). The positive fixture uses two source nodes and a single mudstone profile; its mass differs materially from the geometric cut, proving that the new accounting path is actually consuming pore/density properties. This is a small finite fixture, not a field calibration or throughput measurement.

Negative obligations are encoded in the implementation or existing tests: foreign mesh/profile, gaps/overlaps, unsupported initial sediment, imported solid without particle evidence, duplicate withdrawals, unsourced detachment, source overdraw, missing transfer, nonfinite mass and legacy checkpoint erasure all stop with an explicit unknown/error. Cancellation is checked during profile construction, withdrawal and provenance replay.

## Migration Boundary

The interval-aware native section compiler now exists as the isolated QA adapter
`StratifiedNativeSectionCompiler`. It accepts a complete 16x16 column set, a
catalog-owned metre-aligned `SparseRockModel.Profile` for every column, and a
binding of execution, rock-model and provenance fingerprints. It emits contiguous
half-open section intervals while retaining source `GeologicalMaterial`, source
segment index, top/base boundary role, dominant structure axis and foliation. It
rejects incomplete or duplicate support, foreign catalog/profile identity,
non-integral strata, out-of-section columns and lost slice boundaries. The
dedicated verification task passes 10 checks, including the two-interval,
boundary, orientation and binding-negative cases.

This compiler is deliberately a **QA-only pre-native adapter**: it does not own
Minecraft `LevelChunkSection` mutation, palette registration, light propagation,
FULL status, serialization, save/reopen, or client publication. No production
registry or saved executor calls it, and no throughput claim follows from its
linear 256-column fixture. Eight-rock rendering, PBR/anisotropy assets and the
Minecraft section/light/FULL/save integration remain separate gates. A production
adapter must additionally prove palette/state identity, cross-section continuity,
native lighting and save/reopen parity before this result can affect a playable
world.

No performance claim follows from this work. The new model currently adds provenance work and is not comparable to the old path's measured planner timings. The 200–250 complete visible fresh chunks/s objective remains unmet and unmeasured; no JVM flags, heap/pool increase, install or save edit was used.

## Detached Native Storage Increment

`StratifiedNativeSectionStatePlan` now maps the compiler's intervals under
actual FML registries. It preserves source intervals and records resolved
state identities in a separate immutable plan. Its initial standalone
JavaExec failed at FML initialization before assertions; moving the probe to
the existing isolated materials harness passes 1,548 checks over 512 columns.
This is not a custom replacement for Minecraft bootstrap.

`StratifiedNativeRockSection` consumes a complete rock-only section. It checks
native bounds/section identity with long arithmetic, local coordinates,
unique 256-column support and contiguous full-height rock intervals before
native allocation. It explicitly chooses the existing vanilla proxy or
dedicated eight-rock resolver, refuses empty/fluid/random-ticking states and
writes a fresh exclusively owned `LevelChunkSection` through normal native
`setBlockState`. Missing substrate is rejected; it cannot infer cover/air/water.
Cancellation is scoped across validation, mapping and native writing, and
cannot expose a partially written result. No global cache or live chunk is
mutated. There is no new bulk-fill performance claim.

The isolated native fixture verifies two sections at negative X/Z, all eight
rock types and 12 registered states (including schist/gneiss X/Y/Z axes),
against an independent voxel/axis oracle. One central source interval spans
`[-2,2)` to test continuity at Y=0. Occupancy/fluid/ticking counters survive
recount; both palettes survive actual binary NBT encode/read/decode without
state loss. Fresh calls own distinct native sections; mutation of one does
not affect another. Partial coverage, duplicates, inconsistent Y identity
and overflowing horizontal identity are refused. Six cancellation allowances
exercise intermediate work, followed by a successful clean-scope realization.

```text
STRATIFIED_NATIVE_ROCK_SECTION_OK checks=37163 sections=2 rocks=8 states=12
negative_coordinates=true binary_nbt=true detached_ownership=true cancellation=true
production=false light=false full=false save_reopen=false client_rendered=false
```

Combined verification: `build/stratified-rock-native-20261016.log`, exit 0,
`BUILD SUCCESSFUL in 1m 59s`. The same source passes the state projection,
section compiler, rock provenance, fixed-bed wet/dry, architecture/work-graph,
cancellation/options/palette and existing native storage/sky-light probes.
Independent product SHA256 matches the materials launch marker:
`c9050656cae87710ef21826f69307d2b88b074006dc76a2735362ffaabf9c3e2`.
Isolated QA companion/test classes are absent from the product JAR; the
natural adapter classes are bundled but have no production callers.

Limits: this positive is a synthetic layered-rock fixture. Public compiler
records and binding fingerprints do not confer scientific approval authority.
The mutable native section is valid at return, with subsequent edits owned by
its caller; the immutable plan is not a certificate for arbitrary later edits.
Palette NBT roundtrip does not persist scientific provenance or world executor
identity. Existing sky-light tests are regressions for the current engine,
not light/FULL admission for the new detached adapter. Natural coupled mass
closure, cover/water integration, native chunk installation, player edits,
save/reopen, renderer visibility and frame/throughput tests remain open.
Directional resources are checked by the existing dedicated palette probe;
this increment does not establish rendered appearance, PBR or optical anisotropy.

The next native integration gate must bind actual accepted execution output
to complete solid/cover/water/air support before installation, then validate
heightmaps/light/FULL/save identities independently. It must never use this
rock-only fixture to authorize empty space or bypass unresolved scientific
obligations. No default route, installation or player save was changed.

Same-artifact client-class regression passed separately in 19s:
`build/stratified-rock-client-hooks-20261016.log`, native RETURN/FIFO payload
271,922 assertions, drain 1,136, native storage 115,221 and position state 33.
The product SHA matches both isolated launch markers; no graphical world was
started. Three raw logs, including the initial successful FML state-projection
run, are archived in
[CSG-ROCK-NATIVE-20261016](../feedback/evidence/CSG-ROCK-NATIVE-20261016/).
