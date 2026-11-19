# S2 spatial snow source history

> **S2 阶段档案（2026-11-13 对齐说明）**：本文为 S2 演进切片，凡与 **[V5 总纲](README.md)** 冲突之处，均以总纲为准。

`S2SpatialSnowSourceHistory` is a pure, explicit accounting step. No real region
has been selected and none of its snowfall, wind or avalanche scenarios is
calibrated. It does not demonstrate glacier presence on bare alpine rock,
generate ancient glacial valleys, infer valley origins or modify Minecraft terrain.

## Inputs and approximate operator order

The input contains an original `S2SpatialSeasonalSnowIceHistory.Plan`, ordered
events, and an operation cap. The existing spatial seasonal evaluator runs once
to validate seed-bound, non-overlapping supports, shared epochs and climate.
Only temperature, precipitation, snowfall, rain and requested melt are used from
its steps; its computed melt and closing snow/ice stocks are not reused.
The new history starts with the original declared snow and ice stocks.

Each interval uses the following prescribed operator split, an approximation
rather than a resolved within-season process simulation:

1. Add the whole interval's direct snowfall to each cell.
2. Execute supplied events in caller order.
3. Apply the prescribed melt request to current snow, then existing ice.
4. Store closing stocks for the next interval.

Events must be in chronological epoch order, with one permitted stage:
`AFTER_SNOWFALL_BEFORE_MELT`. Within an epoch order is meaningful, is included
in the fingerprint, and permits material received by an earlier event to supply
a later event. This is aggregate snow-source accounting, not transferred-layer
age/provenance tracing; it does not attach to `S2SpatialSnowLayerHistory`.

## Sources and endpoints

Direct snowfall comes from the climate snow fraction, never a caller event.
`WIND_RELOCATION`, `AVALANCHE_RELOCATION` and `GRAVITATIONAL_RELOCATION` prescribe
positive finite snow water-equivalent cubic metres between two different selected
cells. They record declared transfers; they do not predict wind, avalanche onset,
or physical transfer paths. `BOUNDARY_INPUT` and
`BOUNDARY_OUTPUT` require respectively an explicit domain boundary donor or
receiver. The boundary is a tagged endpoint, not a virtual grid cell; its stock
placeholders in event receipts are zero and do not claim an external inventory.

Unknown cells/epochs, duplicate event ids, invalid endpoint combinations, invalid
stages, nonfinite volumes or overdrawing a donor reject the entire result.
No clipping or implicit boundary loss is allowed. Events retain their evidence
strings as declarations, not authenticated observations.

## Conservation and receipts

Each cell and interval closes both snow and physical ice accounts. For snow:

```text
initial + direct snowfall + internal input + boundary input
  = final + melted snow + internal output + boundary output
```

Ice melt is capped by available physical ice. The ice/water density ratio converts
physical melted ice volume into liquid water. Rain and melt are separate liquid
outflow accounts, not actual routed runoff. The complete water-equivalent budget
includes snow, ice converted by this ratio, precipitation, transfers and liquid.
Global receipts check that internal inputs equal internal outputs and cancel
these transfers from the domain budget. Floating residuals use the existing
seasonal relative/ULP tolerance, without silently correcting stocks.

Results expose immutable per-cell histories, ordered event receipts, epoch totals,
`climateSpatialFingerprint`, operation count and a SHA-256 output fingerprint.
The fingerprint binds the baseline seed/support/climate identity, event order,
evidence, budget and outputs using structured binary encoding.

## Bounded execution and verification

The climate evaluator retains its own cell/epoch bound. Additional work counts
two cell visits per epoch plus one per event, with at most 1,048,576 operations
and 262,144 events. All input/output sizes are bounded. Cancellation is polled
during validation, transitions and fingerprint encoding. Rejection, budget
exhaustion and cancellation return empty lists, no fingerprints and zero exposed
operations; a fresh evaluation can be retried.

Focused command (no Gradle or Minecraft run):

```text
python tools/verify_s2_model.py --only S2SpatialSnowSourceHistoryTest
```

The focused test covers paired wind/avalanche transfers, explicit imports/exports,
newly received supply, transport-dependent snow/ice melt, multi-epoch continuity,
rain/melt accounts, cell/global conservation, ordering and fingerprint changes,
bad endpoints/volume/identity, overdrafts, overflow, budgets, cancellation, retry
and immutable snapshots. Test execution status is recorded in the progress log.
