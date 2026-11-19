# S15 Drainage-Constrained Profile Experiment

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

Status: v30 numeric feasibility only. Not admitted for serialized generation, world presets or native-world use. No installation or old model mutation. Full acceptance remains 0/79 and 0/6.

## Construction

The expanded-domain failure in [v29](S07-BUFFERED-DOMAIN-BASELINE-2026-10-31.md) is caused by the v22 inherited lowering fading downstream faster than its host descends. v30 first adds back that exact v22 lowering at each v26 node, retaining v26's other inherited geometry, transport, materials and boundary quantities. This host is not simply v21: the existing hanging-mouth geometry and its original construction scale remain.

The host must drain through the original graph. For each non-outlet node u, choose the actual host's steepest strictly downhill face/routing neighbor v, tie-breaking by node ID. With original host drop d and requested v22 lowering l, constrain a single global amplitude s by:

```text
s <= 1
s <= 0.5 * d / (l(u) - l(v))    whenever l(u) > l(v)
new_drop(u,v) = d - s * (l(u) - l(v)) >= 0.5 * d > 0
```

This is a one-pass construction bound on initial inherited relief, not a new erosion law, hydrology model, post-evolution fill, or calibrated natural profile. It preserves at least one downhill graph witness per non-outlet node without changing topology or adding outlets. The new mesh is then independently checked for full drainage. Meaningful-amplitude gates were fixed before the first run: s >= 0.25 and sampled peak lowering >= 0.25 m; otherwise reject rather than make the feature negligible.

New explicit identity: `v5-s1-experimental-drainage-constrained-main-profile-history-v30`. Existing v17--v29 formulas/outputs remain unchanged. v30 uses the same four-stage v26 plan, finite dry-failure source layer, regolith and talus.

## First Freshly Compiled Run

Fixed seed73, spacing16 m, base1000 m, rainfall0.8 m/year, duration1000 years, east-centre outlet; no retry, budget change or tuning.

| Domain | Scale | Sampled peak lowering m | Initial and all 4 epoch endpoints | Max retained water m3 | Solid residual m3 | Water residual m3 |
| --- | --- | --- | --- | --- | --- | --- |
| 17 x 17, 256 m | 0.6369368513675833 | 0.6035012335703965 | Complete drainage | 0 | -8.265033102361485e-11 | -7.078051567077637e-8 |
| 33 x 33, 512 m | 0.4621776787267238 | 0.43791593882720664 | Complete drainage | 0 | 1.8053469830192626e-10 | -2.8312206268310547e-7 |

The original 33 x 33 v26 `29:16` sink remains the negative control. Both sizes pass all witness half-drop, bounded subtractive geometry, unchanged-input and epoch checks. `verifyV5S1DrainageConstrainedMainProfile` passed with fresh `compileJava` and `compileTestJava`; the same invocation's production admission test passed 42 checks. Final source rerun passed this experiment, production admission46 and default S1 scene68598; default fingerprint remains `8fe3a45a92f86021e3da706118fe00996f8c6d3bb98a1324f816536bb1685337`. Independent old v22/v23/v24/v26 tests also pass2516/2943/3298/735.

Read-only independent review agrees that the bound preserves a downhill path on the finite graph and does not intercept old model dispatch. It did not independently run the tests. Current amplitude evidence establishes a non-negligible longitudinal perturbation only: each individual basin/sill pair and its continuous PL support have not been independently certified. It is not a verified complete multi-basin rock-sill chain.

## Scope

This closes the reproduced initial-profile drainage defect for these two prescribed cases. It does not prove all seeds or legal requests, continuous sub-grid drainage, natural valley formation, visible native blocks, archive/native default-scene support, or client performance. A separate identity is required for any ridge combination; the frozen v29 must not silently inherit this new host. No candidate is deployed from these numeric results.
