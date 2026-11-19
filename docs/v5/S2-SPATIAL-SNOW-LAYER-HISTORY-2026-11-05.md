# S2 Spatial Snow Layer History

> **S2 阶段档案（2026-11-13 对齐说明）**：本文为 S2 演进切片，凡与 **[V5 总纲](README.md)** 冲突之处，均以总纲为准。

`S2SpatialSnowLayerHistory` attaches the existing snow-cohort chronology to each
caller-selected cell of the seed-bound spatial seasonal snow/ice ledger. It first
evaluates that spatial ledger once, preserving its midpoint bed samples, canonical
coordinate order, exact per-cell ledger fingerprints and epoch water totals.
Layer tracing consumes those completed ledgers without repeating climate arithmetic.

Each cell retains its coordinate, centre, bed elevation, planimetric area, original
seasonal ledger and snow-layer history. Initial snow remains one undated cohort;
each nonzero interval snowfall becomes a new cohort. Melting consumes newer snow
before older snow, and explicit ablation-season-end markers count surviving layers.
The meaning and scientific limits of those receipts remain those of
[S2SnowLayerHistory](S2-SNOW-LAYER-HISTORY-2026-11-05.md).

The adapter accepts a global layer-work budget of 1 through 1,048,576 operations.
It counts actual layer creation, melt, reconciliation, boundary and final-receipt
visits across all cells, rather than granting each cell a separate full budget.
An empty-snow cell can complete with zero layer operations, including after an
earlier cell exactly exhausts the budget. Any underlying ledger refusal, later
layer-work exhaustion, invalid input or cancellation discards all partial cell
reports and returns empty lists and no fingerprints. The result's operation count
is zero for refusals and is the actual total for successful evaluation.

The fingerprint binds the original spatial ledger, global budget, actual work and
canonical ordered layer receipts. Reordering caller cells leaves it unchanged;
changing the seed, forcing, evidence, season markers or global budget changes the
appropriate identity. The existing single-cell snow-layer public result shape and
fingerprint format are unchanged.

Scientific limits: selected square cells are prescribed scenario supports, not
inferred snow-retention extent or glacier area. No D8 contributing area is used to
infer snowfall area. Midpoint elevations do not describe complete cell relief.
Snow remains water equivalent, with no densification, firn/ice conversion, wind or
avalanche redistribution, percolation, refreezing, calibrated climate, glacier
presence inference, valley transport, erosion or Minecraft terrain writing.

Focused verification command:
`python tools/verify_s2_model.py --only S2SpatialSnowLayerHistoryTest`.
Gradle task: `verifyS2SpatialSnowLayerHistory`.
The spatial adapter passed **161 checks** at `work/s2-model/run-_6a4hm0h/results.json`.
After the shared-interface refactor, the existing single-cell layer test passed **143
checks** at `work/s2-model/run-c5v3djdh/results.json`, and the original seed-bound
spatial seasonal ledger passed **465 checks** at
`work/s2-model/run-hg5ydwkd/results.json`. Each focused command compiled the listed S2
sources and ran only one Java test main. No Gradle, Minecraft or world-generation test
was run.
