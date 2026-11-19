# Spatial seasonal snow and ice ledger

> **S2 阶段档案（2026-11-13 对齐说明）**：本文为 S2 演进切片，凡与 **[V5 总纲](README.md)** 冲突之处，均以总纲为准。

`S2SpatialSeasonalSnowIceHistory` evaluates caller-selected scenario cells using
`S2SeasonalSnowIceHistory`. Every cell has explicit initial snow water-equivalent
volume, physical ice volume, evidence and ordered artificial forcing. Snow is
retained across seasons and melted before ice; no snow-to-firn/ice conversion,
snow transport, glacier mask, valley genesis, erosion or terrain writing is added.

For one plan, equal-sized global half-open supports are
`[gx*s,(gx+1)*s) x [gz*s,(gz+1)*s)`, each with area `s*s`. Unique coordinate
keys establish disjointness only within that plan. Different plans and cell
sizes may overlap and must not be summed as disjoint supports. These supports
are never inferred from drainage, D8 contributing area, ridges, altitude or lows;
contributing area is never used as snowfall area.

The seed constructs `S2InheritedRelief`; each cell samples its actual model bed
at its midpoint. The lower ledger source identity binds the relief model version
and seed, while its support identity binds cell size and coordinates. The caller
must prescribe each seasonal surface at or above that midpoint sample. Neither
stock nor elevation determines occupancy, thickness or ice. A midpoint is not a
cell minimum/maximum, real bedrock evidence or paleo-climate calibration.

Epoch IDs, order, durations and ablation-season-end markers must match across
cells; surfaces and forcing may differ. Coordinate-sorted immutable results
include each full seasonal history and epoch totals of snow water equivalent,
ice, precipitation, snowfall, rain, snow/ice melt and remaining stocks. Snow,
ice, precipitation partition and total water balances are checked before receipt.
SHA-256 binds geometry, seed, densities, lower-ledger input/output receipts and
global outputs; sufficient work-budget changes do not alter the physical receipt.

Limits: 256 cells, 1024 epochs per cell, 262144 cell-epoch visits, finite support
corners within +/-30000000 metres. Cancellation and thread interruption return
atomic empty failures; no partial history escapes. Input snapshots are copied.

Focused verification command:
`python tools/verify_s2_model.py --only S2SpatialSeasonalSnowIceHistoryTest`.
Gradle task: `verifyS2SpatialSeasonalSnowIceHistory`.
The fixed-seed test passed **465 assertions**, recorded at
`work/s2-model/run-xomrlrt4/results.json`. Besides cell arithmetic, midpoint
sampling, chronology, conservation, deterministic retries, immutability, bounds,
budgets and cancellation, 64 explicitly selected seed-73 cells show the declared
temperature lapse changes hypothetical snow retention by elevation. This is
numerical verification only; no Minecraft, Gradle suite or calibrated climate
was tested.
