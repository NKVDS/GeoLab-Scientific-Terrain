# V4 natural rebuild branch manifest — 2026-10-05

This document is the scope boundary for the pushed development snapshot.

## Identity

- Git branch: `codex/v4-natural-rebuild-20261005`
- Base snapshot: `fcd6d82` (`docs: hand off V4 to local testing and pause development`)
- Natural model: `v4-natural-1m-v1`
- Fixed reference seed: `440088799599254137`
- Coordinate contract: one block is one metre; the tall-world contract remains `Y=-2048..6143`, with sea level `Y=-1024`.

The old `seeded-world/v4` route and the pre-stabilisation playtest JAR are
legacy references only. They are not used as a fallback for the natural model,
and their runtime results must not be attributed to this branch.

## Included implementation

The snapshot includes the main source and test work needed to continue the
rebuild, rather than documentation alone:

- the versioned module/variant/fact/process/effect extension contracts;
- sparse global host and historical process models for erosion, transport,
  deposition, fluvial routing, glacial history and final hydrology;
- material and source-inventory accounting, support/halo checks and refusal
  paths for incomplete evidence;
- metre plan, native-column, chunk-column snapshot, cache and cancellation
  integration seams;
- natural profile and world-identity plumbing, selected-module persistence,
  and the existing V4 source/runtime changes;
- contract, fixture, determinism, negative-coordinate and synthetic snapshot
  performance tests;
- implementation, handoff, QA and limitation documents under `docs/`.

Generated build output, `.tmp-recon`, local Gradle state and the old installed
JAR are intentionally outside the commit. The source tree is the authoritative
artifact for this branch.

## Evidence boundary

The branch records the evidence that exists and the gates that remain open. In
particular, it does not claim that the natural world is already publishable:

- the fixed production seed still needs a completed global-history run under
  the unchanged work limits;
- the continuous-history-to-native-column/material/block/water bridge still
  needs implementation and production verification;
- all enabled landform families need final geometric and historical witnesses;
- the event system's 3:2 normal/special value is a soft target that must be
  measured on complete accepted regions, not fabricated by labels;
- independent DEM calibration and real Minecraft server/client performance
  (including view distances 8/12/32, save/reopen and JFR) remain separate gates.

The authoritative checklist is
[`OPEN_GATES_2026-10-05.md`](OPEN_GATES_2026-10-05.md). A test or fixture result
is only cited for the scope it actually covers.

## Reproduction entry point

From this directory:

```text
.\gradlew.bat --no-daemon compileJava compileTestJava verifyNaturalFoundation verifySeededV4
.\gradlew.bat --no-daemon verifyGlobalNaturalHistoryFixtures verifyGlobalNaturalHistoryProduction
```

The handoff records that the first current verification attempt was blocked by
the shared Gradle ZIP lock and the local fallback by `native-platform.dll`.
Those commands must be rerun from a clean source freeze before any result is
called a branch acceptance result.
