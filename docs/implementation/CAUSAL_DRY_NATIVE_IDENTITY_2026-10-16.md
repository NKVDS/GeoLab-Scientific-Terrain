# Detached Native Dry Origin Identity

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-16. Restricted QA migration evidence, not a saved-world executor or
publication certificate. M0-M7 remain partial.

## Contract

- `CausalDryChunkIdentity` stores format/purpose/scope/seed, scientific model,
  planner/native executor, evidence version, tall envelope, recipe/approval/
  history fingerprints, chunk coordinates, palette and realization binding.
  Exact NBT types and key set, bounded scalar strings and lowercase SHA256,
  supported constants, coordinates and realization digest are validated before
  ownership copy. Read/write do not expose the owned tag.
- `geolab:qa_causal_dry_origin` is a registered native chunk attachment. Its
  default throws; unmarked chunks cannot acquire a fabricated origin by getter.
  Only explicit detached QA realization assigns it. Registration activates no
  world-generation route. Native assignment marks the owner dirty.
- Restore preflights schema and an independently supplied live approved program,
  palette, address and envelope before attachment mutation, then uses actual
  native `readAttachmentsFromNBT` and checks presence/equality afterwards.
  NeoForge catches per-attachment serializer exceptions and skips bad data:
  post-load presence checks are mandatory. Existing destination identity is
  refused so a native skip cannot hide behind stale data.
- Origin survives legitimate block edits. It is neither a mutable block-content
  hash nor proof that a saved fingerprint can reconstruct/approve a program.
  `publicationAuthorized=false` throughout.

## Verification

Final offline run `causal-native-identity-final-20261016.log`: exit 0,
`BUILD SUCCESSFUL in 1m 20s`, 19 tasks. Both palettes pass 88 identity checks:
exact schema/types, ownership, native roundtrip, foreign seed/recipe/history/
approval/program/palette/address/envelope, duplicate assignment, absent default,
malformed carrier, preflight atomicity and native corrupt-skip guard. Two
deliberate corrupt native loads log serializer errors; these are negative
controls. Windows OSHI/WMI/Perflib diagnostics remain environmental warnings.

Native asynchronous Anvil flush/close/reopen verifies 18 detached chunks,
46,179,046 checks and 7,157,094 encoded bytes, all 512 sections, heights, loaded
light, high-Y edit and origin preservation. Threaded light passes 166 checks;
synchronous light passes 3,155,008. Packaged client RETURN/FIFO regressions pass
271,922 payload, 1,136 drain, 33 position and 115,221 section checks. Architecture
contracts pass 85; work graph passes 70 across 12 scenarios.

Independent product SHA256:
`215ad16444efa65789b7499b36d876f458771da9a868a2d46a551bd6c20e7ed0`.
Matches both native launch markers. ZIP inspection finds the new product
identity/attachment classes and no QA/test companion classes/config. The
internal build retains `.10` metadata; installed immutable `.10` is unchanged.

Raw first/final logs: [identity evidence](../feedback/evidence/CSG-NATIVE-IDENTITY-20261016/).

## Open Gates And Performance

Actual ServerLevel `copyOf/read`, ChunkHolder/FULL/features, saved recipe
reconstruction, world reopen/player lifecycle and rendered flight remain open.
This probe manually constructs/parses the native serialization record around
real region IO and does not start a world or renderer.

Final legacy cold-halo diagnostic is 8955.7125ms; warm native-only diagnostic
16.5653ms. Different excluded work prevents interpreting their ratio as a
speedup. No production whole-chunk throughput, retained-heap/OOM or frame-tail
acceptance. 200-250 complete visible fresh chunks/s remains unmet/unproven.
No install, client assets, launcher/save edits, heap/pool increase, commit/push.
