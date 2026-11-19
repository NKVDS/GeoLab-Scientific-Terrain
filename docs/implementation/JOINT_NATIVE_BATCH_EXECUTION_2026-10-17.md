# Joint Native Batch Execution

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17. Increment of [CSG migration](CAUSAL_MIGRATION_LEDGER_2026-10-15.md),
following the [per-cell correctness baseline](JOINT_SOURCE_NATIVE_SECTIONS_2026-10-17.md).
This is an isolated demand-expansion implementation, NOT production activation
or acceptance of M0-M7. Installed player package and saves remain unchanged.

## Execution Contract

- `realizeBatch` admits1..512 distinct section coordinates inside the existing
  native envelope. It copies request coordinates, prepares each of256 joint
  columns ONCE, and checks all requested sections before any native allocation.
  The caller cannot provide existing storage. Results are immutable lists of
  fresh, exclusively caller-owned mutable sections, not live-world sections.
- One logical allowance spans request/preflight ownership, shared preparation,
  per-height rock tests, phase ranges, state arrays, native writes and result
  ownership. All writes/results are reserved before the first native allocation.
  A late unknown, state cap, budget refusal or cancellation exposes NO prefix.
  This allowance is NOT a byte budget, retained-heap bound or wall-clock limit.
- Pure fluid/air runs derive ONLY from existing conservative original-triangle
  phase intervals. Their raw per-cube volumes are constant in the original
  reader. The first cube is still measured and checked for negative phase/per-
  lake values. No sampled heights, renormalization, tolerance-based admission,
  geological-range extrapolation or vertical sediment allocation is introduced.
- Raw phase sums retain the reference's column/Y addition order, including one
  FP addition per height; multiplying volume by run length would not preserve
  the same accounting. Rock still executes source/contact admission per height.
- Preflight retains one state until a second distinct state occurs. Only then
  is a4096-state array allocated under allowance. After complete preflight,
  uniform native storage uses the existing singleton palette fill/recount;
  mixed sections retain ordinary native per-cell writes. Pure source WATER is
  supported, not passed through the dry-only uniform writer's fluid rejection.
  Native counts, fluid/source state, NBT and later mutation remain checked.

## Identity And Science

The additive range API exposes `original-triangle-pure-fluid-air-range-v1`;
the batch implementation exposes
`joint-column-reuse-fluid-air-ranges-uniform-storage-v2`.
`Realization.executionRecipe()` distinguishes implementation paths. Equivalent
source/result fingerprints intentionally remain identical to the independent
per-cell executor; they are not content hashes after caller edits.

No physical model or saved input semantics changed. The FORMAT2 archive keeps
its exact18-module table; range/native results are not serialized as executable
saved authority. The QA-only sidecar advances to
`materials-sediment-cubes-columns-joint-ranges-v6/no-authority`, comparing actual
range endpoints, material, raw first-cube values, work, refusal and execution
recipe across independently rebuilt JVMs, in addition to joint cell constraints.
It does NOT persist an executable exterior or reopen a player world.

Mixed cut cells, unsourced/ambiguous intact rock, vertical sediment/grains and
negative raw FP phases still refuse. Centre-normal axis mapping remains visual
quantization; source water remains vanilla water, not a conserved fluid solver.
No science condition was weakened to obtain batch coverage.

## Verification And Cost

Focused source/range suite:291806 checks; archive122428; separate JVM24.
Native joint probe:180519 checks, both palettes, every state/raw accounting/
fingerprint compared to the independent per-cell path, binary NBT, exact/one-
short allowance, late refusal, cancellation/retry, mutable-request isolation and
concurrent fresh storage. Evolved-bed positive AIR sections and negative contact/
source sections are both checked. The first expanded test wrongly required a
cross-contact rock section to succeed; its failure is retained, and the test now
requires matching independent refusal. The scientific condition is unchanged.

Final broad regression, raw logs, paired timings and artifact hashes are tracked
in the [evidence index](../feedback/evidence/CSG-JOINT-BATCH-20261017/README.md).
No source epoch is assigned another run's measurements or artifact hash.

Final broad run passes exit0/2m49s/47 Gradle tasks. Same-run paired four-section
medians17.3941 ->4.9829ms and39928112 ->13500296 current-thread bytes
(71.35% less elapsed median,66.19% less allocation). Batch samples range
4.2382..13.0865ms; logical work390621 ->178386. Planning/light/FULL/client and
retained heap are excluded. The remaining13.50MB/batch is still expensive.
Product SHA256 `02f1ec43e9be763f65feeb99f1355500da56ae55f22a85eeb1b5af6f6695601a`
matches the native launch marker, zero QA companion/test payload. Four terminal
logs are archived/hash-compared. All launched build sessions finished.

## Remaining Work

Batching removes repeated column preparation and many fluid/air cell objects;
it does NOT remove historical planning, per-height rock source/property objects
or column-wide sediment work irrelevant to some requested heights. Allocation
remains substantial. Do not enable this as a full-height production expander.

M0-M7 remain partial: numerical enclosure/mixed-cell representation, vertical
sediment/grains/weathering/refinement, natural evolving support/exterior/inflow/
receiver closure, executable saved activation, byte-bounded transactional world
lifecycle, complete joint chunks/light, actual ServerLevel/FULL/player-world
reopen/client-render acceptance all remain.200-250 complete visible fresh
chunks/s, sustained view32 flight, frame tails, long-range updates and save-OOM
are unmet/unproven. Local section rates must not be converted into that target.
