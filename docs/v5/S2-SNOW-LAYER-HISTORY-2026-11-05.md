# S2 Seasonal Snow Layer History

> **S2 阶段档案（2026-11-13 对齐说明）**：本文为 S2 演进切片，凡与 **[V5 总纲](README.md)** 冲突之处，均以总纲为准。

`S2SnowLayerHistory` adds cohort provenance to the existing seasonal snow and ice
water ledger without changing its climate arithmetic or the legacy reach-climate
coupling. The ledger is evaluated first; this layer history consumes its reported
snowfall and snow-melt quantities and must reconcile with every interval.

Each non-zero interval snowfall becomes a distinct layer identified by its input
interval ID and evidence string. The caller-declared initial snow stock is kept as
one separate cohort with unknown origin and age; the model does not fabricate a
past accumulation date. Under the existing ledger's interval ordering, new snow is
placed on top before that interval's melt. Melt is allocated from the newest layer
toward older layers. Per-interval receipts identify which layers supplied the
reported snow melt, and the final cohort table retains fully melted layers as well
as surviving layers.

For a layer still present after an interval marked `ablationSeasonEnd`, the model
increments a count of marked boundaries survived. WMO's glacier-observation guide
defines accumulation and ablation seasons by seasonal mass extrema and notes
summer-accumulation, year-round-ablation and multiple-season cases; accordingly,
the marker is caller-provided rather than inferred from a calendar or assumed to
mean summer. This count is a property of the caller-provided sequence, not a
duration, annual age, compaction estimate or proof of firn. The `epochId` names an
input interval; an interval is not guaranteed to be one meteorological season.

The seasonal snow ledger remains the authority for precipitation partition, total
snow melt, ice melt and water closure. The layer ledger rejects inconsistent layer
allocations, and its own fingerprint binds the source ledger, budget, cohort
provenance, interval melt receipts and final stocks. Work is bounded by at most
1,048,576 layer operations; cancellation, invalid input or budget exhaustion returns
an empty atomic result.

Scientific boundary: glacier mass-balance observations distinguish snow remaining
at the end of winter from total snowfall, and summer balance includes melting of
both snow and ice. That supports tracking surviving snow separately from ice, but
does not justify converting surviving snow directly into firn or ice. See the
[World Glacier Monitoring Service overview](https://wgms.ch/glacier_mass_balance/)
and the [WMO Guide to Instruments and Methods of Observation, Volume II (2024)](https://wgms.ch/downloads/WMO-8-vII-2024_en.pdf).

Limits: no snow densification, wind redistribution, snow accumulation footprint,
meltwater percolation, refreezing, avalanche redistribution, calibrated local
climate, glacier-presence test, valley transport, erosion or terrain writing is
added. This increment is not yet seed-bound per-cell output and does not alter
Minecraft terrain. It is a bounded history primitive for a later spatial adapter.

Focused verification command:
`python tools/verify_s2_model.py --only S2SnowLayerHistoryTest`.
The final focused run passed **143 checks** using the repository's pure-model verifier,
which compiles the listed S2 sources in a fresh class directory and runs this one
test main. Its receipt is `work/s2-model/run-lyhr7e7r/results.json`. No Gradle,
Minecraft or world-generation run was performed. Gradle task: `verifyS2SnowLayerHistory`.
