# V4 natural rebuild branch manifest — 2026-10-05

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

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

The subsequent v1 upstream-pruning and immutable-surface revision is included
as `global-natural-square-cv-fluvial-v1-demand-minimal-3`. The physical recipe
and production limits are unchanged. Its [verification record](GLOBAL_HISTORY_REVERSE_ROUTE_OPTIMIZATION_2026-10-05.md)
separates the complete finite-fixture work reduction from the still-failed real
seed gate and the fresh downstream tests. It adds no installed natural JAR.

For a concise account of what works and what is still missing, see
[`CURRENT_STATUS_2026-10-05_ZH.md`](CURRENT_STATUS_2026-10-05_ZH.md).

## Reproduction entry point

From this directory:

```text
.\gradlew.bat --no-daemon compileJava compileTestJava verifyNaturalFoundation verifySeededV4
.\gradlew.bat --no-daemon --continue verifyNaturalProductionHistory
```

The initial wrapper run compiled the main and test sources and passed the old
V4 regression, but failed the event fixture and routed-v2 production history.
The event fixture has since been repaired and compiled/run directly with
Java 25. The v1 and v2 production entry points both still return
`UNKNOWN / WORK_EXHAUSTED` under the unchanged allowances.

The post-edit Gradle rerun did not start because automatic permission review
timed out, including its one retry. The updated full task graph still needs a
Gradle rerun; direct Java fixture results are not a full-build pass. The dated
[`verification record`](NATURAL_SNAPSHOT_VERIFICATION_2026-10-05.md) contains
the actual results and reproduction commands. Earlier ZIP-lock/native-DLL
failures are historical diagnostics, not the current source status.
