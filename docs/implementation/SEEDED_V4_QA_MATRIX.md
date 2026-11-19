# Seeded V4 QA Matrix

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

This runbook is for regression and evidence collection only. It does not
change generation rules or declare the world model scientifically calibrated.

## Entry points

Run from the `build/v4-fixes` checkout:

```powershell
.\gradlew.bat test verifySeededV4
.\gradlew.bat verifyNaturalFoundation
.\gradlew.bat benchmarkChunkSnapshotSynthetic
```

The first command runs the regular test task plus the production seeded-plan
source regression. `test` already depends on `verifyNaturalFoundation`, so
running both test and verifyNaturalFoundation is partly redundant. The
foundation gate covers the extension API, global natural host model,
generation options, chunk snapshots/cache, and the synthetic native fill
contract. The standalone benchmark is intentionally excluded from acceptance.

Run the evidence collector for deterministic multi-seed plan-source tests and
the synthetic snapshot benchmark:

```powershell
.\tools\qa-seeded-v4-matrix.ps1
```

Add isolated ordinary-product server fresh/reopen runs for each seed:

```powershell
.\tools\qa-seeded-v4-matrix.ps1 -IncludePackagedRuntime
```

Add process-wide JFR recordings to those runs:

```powershell
.\tools\qa-seeded-v4-matrix.ps1 -IncludePackagedRuntime -CaptureJfr
```

Use a smaller explicit seed set for a quick run:

```powershell
.\tools\qa-seeded-v4-matrix.ps1 -Seeds 440088799599254137,41 -IncludePackagedRuntime
```

Every invocation creates a unique `build/qa-evidence/seeded-v4/<run-id>`
folder. It records Gradle logs and a JSON summary; runtime trial worlds and
JFR files stay under the unique `build/seeded-v4-runtime/<trial-id>` path.
The underlying runtime init script refuses to overwrite an existing trial,
checks the staged ordinary JAR hash, and requires the same seed/options and
candidate for reopen.

## Coverage and evidence limits

| Concern | Existing automated coverage | Evidence still required |
| --- | --- | --- |
| Multiple seeds | `SeededV4PlanSourceTest` prepares seeds 41 and 42; the matrix runtime defaults also include the reported seed `440088799599254137`. | Only packaged-runtime mode proves actual server chunks for the additional seeds. |
| Region boundaries and negative coordinates | `NaturalTerrainModelTest` verifies global field identity, adjacent region samples/gradients, and negative region addressing. | This is a pure model check unless packaged runtime is run. |
| Region/candidate order | `SpatialMetrePlanCompilerTest` reverses candidate enumeration and requires the same selection digest; `ChunkColumnSnapshotTest` checks concurrent single-flight snapshot sharing. | There is no runtime probe option to permute actual forced-chunk request order yet. Do not report region-load-order acceptance from these tests. |
| Chunk correctness | `ChunkColumnSnapshotTest` checks the 8192-height density checksum, occupancy intervals, water/material fixture values, negative coordinates, cache isolation, and revocation. | Packaged runtime validates a fixed set of actual chunks, lighting, block/fluid digests, and fresh/reopen receipts. |
| Performance | `benchmarkChunkSnapshotSynthetic` compares equivalent checksums for per-Y and snapshot paths, with allocation deltas. | It is a synthetic microbenchmark, not JMH, full chunk throughput, player/client performance, or view-distance 8/12/32 acceptance. Server JFR is process-wide and must be interpreted with log correlation. |
| Save/reopen determinism | The packaged runtime probe compares provenance receipts across fresh and reopen using the same trial identity. | This does not show compatibility with old worlds; the target is new worlds only. |

Do not compare fresh and reopen elapsed values as a controlled benchmark:
fresh does noise fill, whereas reopen reads saved chunks and performs receipt
validation. Do not compare different seeds as a controlled timing pair unless
machine state, server options, candidate hash, warmup, and request set are
controlled. Preserve failed logs; a nonzero script exit writes `FAILED.txt`
and does not delete the partial trial evidence.
