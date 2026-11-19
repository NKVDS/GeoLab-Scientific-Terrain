# S1 Dry Debris Gravity Adjustment

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

Date: 2026-10-26. Implemented, uncalibrated engineering prototype only.
Part 1 remains 0/79, supporting 0/6; this is not release acceptance.

## Executed Generation

Model `v5-s1-gravity-reworked-regolith-history-v7` executes the existing
warm-rainfall interval (regolith production, linear sediment diffusion and
stream erosion/transport), then `terminal-dry-debris-adjustment` with rainfall
multiplier zero and dry gravity relaxation. The terminal duration of one year
is an event label, not a measured runout timescale. Snow and native blocks
use the resulting frozen terrain.

`SparseTalusRelaxation`, version `sparse-dry-talus-relaxation-v1`, binds the
exact mesh and explicit parameters. Selecting the process without its model
is rejected. Legacy checkpoints reject its constitutive identity rather than
silently discard it. Finite mode is preserved. The playable exterior remains
provisional analytic continuation v2, not an output of this process. Old v6
identities are refused without save migration.

## Local Transfer And Accounting

For an edge joining control volumes a and b:

```text
solid_area_i = area_i * (1 - porosity_i)                 [m2]
surface_i = bedrock_i + sediment_solid_i / solid_area_i [m]
excess = abs(surface_a - surface_b) - critical_slope * edge_length [m]
V = min(donor_solid, excess / (1/solid_area_a + 1/solid_area_b)) [m3]
```

Only an unstable higher node with sediment can donate. The same solid volume
leaves the donor and enters the receiver; different areas and porosities are
retained. This does not cut rock, invent stock, cross the exterior, or model
momentum. Canonical mesh edges then routing-only primal edges determine
execution order, not an order-independent continuum solution.

S1 uses critical rise/run 0.7, excess-drop and bulk-veneer tolerance 1e-7 m,
and at most 256 sweeps. These are uncalibrated scenario inputs, not measured
material friction. Sub-tolerance veneers remain in inventory, not deleted. A
final pass checks graph stability. Sweep/work exhaustion or unrepresentable
transfers returns UNKNOWN and discards the failed trial and its transfers.
Gravity is explicitly closed at every exterior port, including the fluvial
outlet. This separate assumption is not inferred from hydraulic conditions;
its physical suitability is unproven. Fluvial export is separately booked.

Each move is TALUS; the existing hillslope-transferred summary remains linear
diffusion only. C1 independently reconstructs node sediment/mobile/rock-loss
accounts from all transfer kinds and checks final primal edges. Summed edge
transfer counts repeated passage, not unique supplied material.

## Explicit Production Omission

S1 declares maximum omitted instantaneous covered production of 1e-12 m/year.
A source at or below it is omitted for that substep without cutting rock or
crediting stock. Over at most 2000 production years, the nodewise omitted
source-term depth is at most 2e-9 m. This is not a nonlinear final-geometry or
trajectory error bound. The allowance is fingerprinted; the legacy constructor
remains strict with zero allowance and unchanged fingerprints.

## Negative Result And Limits

Simultaneous rain/gravity produced retained runoff in a 9 by 11, 8 m, seed-75
development request, which the existing C1 unsupported-lake guard rejected.
Water was not deleted and the guard was not relaxed. This diagnostic was
observed but its raw terminal output was not archived; it is not retained
acceptance evidence. The terminal dry phase is a phase-splitting approximation,
not a solution of wet debris/lake coupling or the full Part 1 history.

An edge-slope bound does not bound all piecewise-linear triangle gradients.
Mesh anisotropy, fixed material-independent slope, sequential sweeps and closed
boundaries need independent assessment. No grain sorting, boulder trajectory,
rockfall source scar, runout dynamics, frost cracking or integrated alpine
glacier history is implemented here. Deposits retain the gravel proxy. Cone/
skirt morphology and diversity have no scientific or visual acceptance.

External retrieval supplied no readable authoritative source in this batch.
No literature, field dataset or physical calibration is claimed verified.
Algebraic conservation and tests do not establish real alpine applicability.

## Evidence

The default scenario has 1324 moves, 15886.348380152243 m3 summed edge
transfer and 86 nodes with changed one-metre surfaces against the executed
rain-only prefix. Native fresh and independent-JVM reopen tests inspect the
changed block ranges at these 86 integer-coordinate columns in both modes.
They load additional chunks beyond the standard 7/8 finite and 9/10 playable
full-height samples. They prove block projection/persistence, not rendering,
FPS, long-flight OOM elimination or calibration.

See the [evidence index](../feedback/evidence/V5-TALUS-20261026/README.md),
[regolith assumptions](S1-REGOLITH-PRODUCTION-2026-10-25.md),
[implementation section 35](S1-IMPLEMENTATION-2026-10-24.md) and
[acceptance ledger](PART1-IMPLEMENTATION-LEDGER.md).
