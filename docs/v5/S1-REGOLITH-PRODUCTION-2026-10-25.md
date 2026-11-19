# S1 Regolith Production Assumptions

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

This records the engineering assumptions referenced by
`V5S1SceneGenerator.regolith`. The original 2026-10-25 note added no behavior.
The 2026-10-26 implementation adds explicit bounded omission below, not
calibration evidence. Part 1 remains 0/79, with 0/6 supporting deliverables.

## Implemented Relationship

`SparseRegolithProduction` uses `P = P0 * exp(-H / Hstar)`, where P is compact
bedrock loss in metres/year and H is porous bulk sediment cover in metres.
For a production substep of duration t, with initial cover H and porosity phi,
the compact bedrock loss is integrated as:

```text
S = (1 - phi) * Hstar
loss = S * log(1 + (P0 * t / S) * exp(-H / Hstar))
bulk_cover_gain = loss / (1 - phi)
```

The implementation evaluates the logarithm in a numerically stable form.
This conserves solid volume under its no-solute-loss assumption. It does not
establish that a real alpine slope follows this law or these parameter values.
Transport and erosion are separate operations in the coupled evolution.

## Current S1 Values

| Quantity | Value | Status |
|---|---:|---|
| Granite bare-rock production P0 | 0.00005 m/year | Uncalibrated engineering scenario |
| Sandstone bare-rock production P0 | 0.0001 m/year | Uncalibrated engineering scenario |
| Cover decay depth Hstar | 0.5 m | Uncalibrated engineering scenario |
| Sediment porosity phi | 0.35 | Declared mesh assumption |
| Sediment diffusivity | 0.03 m2/year | Separate, uncalibrated transport parameter |
| Maximum omitted covered production | 1e-12 m/year | Explicit fingerprinted S1 approximation |

The lithology labels do not make these measured material rates. The inherited
bands affect both erosion parameters and native bedrock projection; they are
not a reconstructed regional geology map.

## Explicit Covered-Rate Omission (2026-10-26)

S1 skips a production substep when its initial covered instantaneous rate is
at or below 1e-12 m/year. No rock is cut and no sediment is credited. With at
most 2000 production years, nodewise omitted source depth is at most 2e-9 m,
not a bound on nonlinear final terrain or trajectory error. The allowance is
fingerprinted. The original three-argument constructor remains strict with
zero allowance, its old fingerprint, and positive subresolution rejection.

S1 now applies terminal dry debris adjustment after rainfall history. Its
phase separation, explicit gravity boundaries and unproven physical
applicability are in [the gravity note](S1-TALUS-RELAXATION-2026-10-26.md).

## Limits and Acceptance

This production operator does not model frost cracking, rockfall, glacier
erosion, chemical dissolution or evolving porosity. Sediment diffusion cannot
serve as evidence for those processes. The playable outer terrain remains a
separate provisional analytic continuation, not a result of this operator.

Relevant implementation: `SparseRegolithProduction`, `V5S1Lithology` and
`V5S1SceneGenerator` under `src/main/java/com/geolab/worldgen/`.
Scientific acceptance still requires an authoritative basis for the chosen
process and parameters, applicable field constraints and positive/negative
comparisons. Current engineering checks and visual feedback do not supply
that calibration. See [the implementation record](S1-IMPLEMENTATION-2026-10-24.md)
and [the feedback investigation](PLAYABLE-FEEDBACK-2026-10-25.md).
