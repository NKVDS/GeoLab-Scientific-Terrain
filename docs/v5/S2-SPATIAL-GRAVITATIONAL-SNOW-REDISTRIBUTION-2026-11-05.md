# S2 spatial gravitational snow redistribution

> **S2 阶段档案（2026-11-13 对齐说明）**：本文为 S2 演进切片，凡与 **[V5 总纲](README.md)** 冲突之处，均以总纲为准。

`S2SpatialGravitationalSnowRedistribution` is a narrow, pure-model increment for
integrated bedrock-slope capacity redistribution on an uncalibrated alpine bare-rock
prototype. Its parameters are explicit but uncalibrated. It has no snow-layer
stability calculation, avalanche dynamics or physically resolved real path, and is
not runout modelling or warning. It does not
modify Minecraft terrain, predict glaciers or valley origins, or track compaction,
density evolution, wind-blown snow, entrainment or layer age.

## Explicit scenario inputs

Every plan supplies an original `S2SpatialSeasonalSnowIceHistory.Plan` and all four
scenario parameters; there are no defaults:

- minimum trigger slope in degrees;
- holding water-equivalent depth at that trigger;
- minimum holding water-equivalent depth;
- holding-depth exponential decay per degree;
- a total execution budget.

No parameter is imported from SnowSlide or another regional study. No real region,
terrain or climate is calibrated. Evidence strings identify declared artificial
inputs; they do not authenticate observations.

The API itself does not test elevation, bare-rock cover or whether the climate is
alpine. This research direction supplies only an explicit scenario: the operator
cannot certify its input area as real alpine bare rock, and snowfall and melt are
caller-supplied forcing rather than energy-balance predictions.

The selected cells must form a complete regular rectangle at least 3 by 3 and no
larger than 256 cells. Coordinate, seed, density, cell size and climate contracts
remain those of the spatial seasonal ledger. That ledger is evaluated once for
seed-bound centres and climate forcing. Its snowfall, rain and requested melt are
used; its melt and closing inventories are not reused.

## Fixed bed and capacity rule

Production always samples `S2InheritedRelief` at each cell centre and all eight
neighbour centres. Neighbours outside the selected rectangle are real samples of
the same seeded continuous field. A package-private test seam accepts a synthetic
height source and explicit identity; it does not alter the production constructor,
and its identity and samples are fingerprinted.

For every strictly lower neighbour:

```text
drop = donor bed - neighbour bed
distance = cell size * hypot(dx, dz)
slope = atan2(drop, distance)
weight = drop / distance
```

The cell slope is its steepest descending direction. At or below the supplied
trigger, no snow moves. Above it, holding depth is:

```text
minimumDepth
  + (depthAtTrigger - minimumDepth)
  * exp(-decayPerDegree * (slopeDegrees - triggerSlopeDegrees))
```

Capacity is that water-equivalent depth times cell area. This rule neither fills
depressions nor invents flat outlets.

## Ordered interval accounting

For each epoch the generator starts from the original snow/ice inventories or the
previous epoch's independently computed closure. It adds the complete direct
snowfall, then visits cells from highest bed to lowest. A cell first receives snow
sent by already visited higher cells, and only its excess above capacity moves.
All lower neighbours share excess in proportion to positive gradient. Routes are
ordered by neighbour z then x; the last route absorbs floating remainder. This
allows continuous multi-cell descent within the fixed operator split.

An inside route creates an ordered `GRAVITATIONAL_RELOCATION`; it is deliberately
not labelled as an avalanche. A lower sampled neighbour
outside the selected analysis rectangle creates `BOUNDARY_OUTPUT`; that is an
explicit selected-domain boundary account, not a world outlet, valley mouth or
evidence of a real path. A depression or flat cell with
no lower neighbour retains its stock. The generator never creates snowfall or
boundary input.

After redistribution, the same requested melt is applied first to snow and then,
using the supplied density ratio, to ice. The generated ordered event list is passed
to `S2SpatialSnowSourceHistory`, which recomputes all stocks and water balances from
the original plan. The generator independently compares every final per-cell,
per-epoch snow and ice state through its own recurrence before accepting that result.

## Audit and execution boundary

A complete result exposes immutable cell bed/slope/capacity records, generated
events, source-ledger receipts, the complete final snow-source history, actual work
and a SHA-256 fingerprint. The fingerprint binds seed/climate identity, bed source
identity and samples, grid, every explicit parameter and budget, ordered events,
evidence, final source ledger and actual work.

Work counts centre/neighbour geometry sampling, epoch snowfall, capacity visits,
generated routes, melt recurrence and all operations reported by the final source
ledger. Climate evaluation keeps its own existing cell-epoch bound. Bad grids,
parameters, geometry, closure or source results reject atomically; budget and
cancellation also expose no partial geometry or events and remain retryable.

Focused verifier registration:

```text
python tools/verify_s2_model.py --only S2SpatialGravitationalSnowRedistributionTest
```

The prepared test uses test-only U/V valley and closed-basin fields to cover
convergence, multi-cell transfer, depression retention, explicit analysis-boundary
output, event stage/order, multi-epoch continuity, melt and seed/density changes,
parameter-sensitive fingerprints, invalid grids/parameters, finite budgets,
cancellation, atomic failure, immutability and retry. It passed 203 checks through
the focused pure-Java verifier. The existing snow source ledger test also passed 268
checks after adding the gravitational-transfer event kind. These are model-only
checks, not real terrain tests. No Gradle, Minecraft or world-generation test ran.

## References and source boundary

The following studies support treating gravity-driven redistribution on steep
alpine slopes as a process that can be investigated with spatial snow models.
They do not validate this implementation, and its equations are not a term-by-term
reproduction of any of their models:

- Bernhardt, M. and Schulz, K. (2010), *SnowSlide: A simple routine for
  calculating gravitational snow transport*,
  https://doi.org/10.1029/2010GL043086.
- Gruber, S. (2007), *A mass-conserving fast algorithm to parameterize
  gravitational transport and deposition using digital elevation models*,
  https://doi.org/10.1029/2006WR004868.
- Quéno, L. et al. (2024), *Snow redistribution in an intermediate-complexity
  snow hydrology modelling framework*,
  https://doi.org/10.5194/tc-18-3533-2024.

In Bernhardt and Schulz (2010), the `25 degree` trigger and `5 cm SWE` minimum
holding depth belong to the manually calibrated Watzmann application; they are not
transferable constants for another mountain or for this operator. Wind-driven snow
redistribution is a separate process and is not calculated here. Redistribution
can affect simulated glacier mass balance, but that possible influence neither
demonstrates that a glacier exists nor establishes glacier or valley genesis.
