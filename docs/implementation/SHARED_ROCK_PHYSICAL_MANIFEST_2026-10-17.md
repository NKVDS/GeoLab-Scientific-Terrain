# Shared geological physical manifest and detached component observations

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

P0/P1/P2/P3 infrastructure increment; M0-M7 remain partial. This is a new QA
model, not replacement of legacy recipes, a natural-closure discovery algorithm
or a registered world executor.

## Implemented pipeline

`CausalRockComponentCompiler` declares:

- MODEL `causal-shared-geological-component-v1`
- EXECUTOR `causal-component-query-compiler-v1`
- EVIDENCE `causal-supported-component-closure-v1`

```text
Manifest (all shared physical inputs, no request/view coordinates)
  + explicit exterior producer identity
  -> shared physical ResolvedRecipe
  + seed support request
  -> actual geological profiles / evolution / supported parent reconstruction
  -> independent source-particle audit
  -> optional finite final standing water on the same changed bed
  -> immutable Program (shared recipe + actual parent/field/particle/water identity)
  -> rectangular observations / point and 256-column chunk queries
```

The manifest binds the approved analytical geology, seed, model, epoch/approval
epoch, minimum sourced depth, forcing/packing, exact evolution plan and physical
integration policy, parent/segment/particle/water/combined limits, and exterior
producer. A support rectangle is a **request to close physical dependencies**,
not a sampled natural-divide certificate or final world publication domain.
`NaturalSparseParentPlan` still expands or refuses unsupported boundaries.

All support requests under one manifest share the actual `Identity` and source
fingerprint. Each executed parent retains its separate domain/history/frozen
identity. Distinct seed requests that resolve to the same supported physical
domain produce the exact same parent and completed program; a request rectangle
is no longer hidden inside the scientific recipe hash.

This removes a concrete obstacle to the terminal-transfer protocol: its two
parents can now come from the real geological compiler with a common physical
manifest, rather than requiring manually relabelled contexts. Their actual
final interfaces/datum/receiver/backwater obligations are not waived.

## Implementation boundaries

- Existing `CausalRockEvolutionCompiler.prepare` still constructs the old
  per-output recipe and original identity. Its source/profile/evolution code
  was extracted into `prepareParent`, not duplicated or numerically replaced.
  Package-owned `prepareShared` is used only by the new manifest constructor.
- A completed program owns the immutable final PL field, particle evidence,
  solid/history-water ledgers, optional final-water result, recipe/parent
  fingerprints and scalar diagnostics. It retains no geological declaration,
  history, source callback, parent, mesh, execution or preparation scratch.
- All observers reference that same completed program. Point interpolation,
  water lookup and requested-column creation do not invoke planning or consume
  another physical inventory. Bounds are half-open; observations cannot widen
  their component by requesting a foreign chunk. The parent builder's verified
  support is rectangular, so four corner checks establish rectangular view
  containment. This rule is not generalized to arbitrary polygon supports.
- `Optional.empty()` final-water limits mean that final static-water capability
  is **unavailable**. Its solver/module/work is skipped, water queries return
  unavailable rather than fabricated zero water, and supplied final-water
  evidence is refused rather than silently ignored. Historical runoff/erosion
  and source-particle obligations remain. This is process-level QA activation,
  not a new in-game option or completed saved-world activation migration.
- One combined allowance covers actual parent work, particle audit and optional
  final-water work. Oversized final-boundary inventories are not copied/read;
  failures/cancellation expose no partial Program. Read-only concurrent views
  add no worker, global cache or mutable solver state.

## Verification

Initial targeted run, `causal-rock-component-initial-20261017.log`: exit 0,
23s, 18,551 assertions. Final current-source combined run,
`causal-rock-component-final-20261017.log`: exit 0, 49s / 17 Gradle tasks.
Both logs are archived under
`../feedback/evidence/CSG-SHARED-COMPONENT-20261017/`.

The final new test has **18,555 assertions** and exercises real positive sourced
incision, particle mass/solid closure, changed-bed water and the actual parent:

- Exact old/new terrain columns at all 4,096 requested metre centres; exact
  final head/bed values; identical solid, history-water, particle and final-water
  quantity ledgers. Model/recipe identities intentionally remain distinct.
- Independent polygon-reference integral over actual final triangles closes
  retained finite water at 7,372.8m3. This supplements existing sorted-height
  and source-particle oracles; it is not a transient river calibration.
- A-B-A, broad/narrow/renamed observers, twelve concurrent reads, full verified
  parent-halo observations, foreign/outside/nonfinite requests, immutable chunk
  results and deep ownership traversal (including Optional contents).
- Same manifest/different actual supports preserve shared source/identity but
  distinct executed parents. Rebuilding after another support is deterministic.
  `(-48,-48,64,64)` and `(-47,-47,63,63)` seed requests resolving to the same
  physical parent produce identical parent and completed program fingerprints.
- Epoch/exterior changes remain identity-sensitive; optional final-water
  activation skips only that stage. Necessary historical physics remain equal.
- Unknown exterior, unreadable oversized boundary list, small/one-below combined
  allowances, early preparation cancellation, late finish cancellation and retry.

The same final run also passes old sourced evolution (4,127), changed-bed water
(5,132), fixed-bed water (8,594), terminal transfer (120), final hydrology (168),
scalar/reference/input ownership (119,164), reconstruction metering (11,743,250),
actual sparse parent (2,897), architecture (85), work graph (70), dry dense oracle
(2,179,173) and cancellation. Total reported assertions: 14,081,335 plus the
cancellation task. No fresh native/renderer/ServerLevel/world-lifecycle run is
claimed. Cached dependencies only: `--offline -x createMinecraftArtifacts
-x downloadAssets`; no assets were downloaded.

Final source SHA256, not installed-package hashes:

| Source | SHA256 |
| --- | --- |
| `CausalRockComponentCompiler.java` | `5ee1916db9e9b8b7a2958cba1074b218f9cc76c7d4aa89ab35acc7364337f410` |
| `CausalRockEvolutionCompiler.java` | `9eedee691dd704cf8766c7c8f036d12d3c7c0570c0b25c99f510c20561f078d2` |
| `CausalRockComponentTest.java` | `6b8d3709afc47e38c9a7a7bfdf986491a8331e21c6ce8ac5db6fc7082f68c05e` |

## Not Yet Proven

This is **shared physical-manifest identity**, not general canonical natural
component discovery. Arbitrary seed requests may still resolve to overlapping
closures; those must not be independently published or have rainfall summed.
Only the proven terminal-transfer protocol may combine its admitted disjoint
adjacent final domains. Whole-history exterior/diffusion/sediment closure and
natural divide/receiver/leakage producers remain unresolved.

There is no bridge-level single-flight/component store or demand scheduler
using this model yet. Reusing one completed Program avoids observer replanning;
calling `prepare` independently per request still performs actual work. The old
query programs also already supported repeated reads. No claim of an automatic
planning/whole-world speedup follows from this new API or its work counters.
Kernel timing excludes complete native generation/light/FULL/client/retained
heap. 200-250 complete visible fresh chunks/s, sustained flight/frame tails and
save-OOM acceptance remain unproven.

Weathering/grain/transient/refinement, general cross-domain particle/water
closure, interval-aware wet native materialization, saved recipe reconstruction,
actual FULL/FEATURES/ServerLevel/reopen/player edits and rendered acceptance
remain required. No installed JAR, player save, launcher/JVM settings, thread
pool/heap increase, commit or push changed in this increment.

Related: [migration register](CAUSAL_MIGRATION_LEDGER_2026-10-15.md),
[terminal transfer](FINAL_WATER_TERMINAL_TRANSFER_2026-10-17.md),
[architecture gates](../design/CAUSAL_SCIENTIFIC_GENERATION_ARCHITECTURE_2026-10-15.md).
