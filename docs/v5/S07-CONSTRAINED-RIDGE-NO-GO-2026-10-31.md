# S07 Constrained-Baseline Ridge Rejection

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

Status: fixed v31 rejected. No new preset, serialized dispatch, native world, JAR or installation. Installed product remains `.39` / v26. Full acceptance remains 0/79 and 0/6.

## Prescribed Change

The exact [v29](S07-BUFFERED-DOMAIN-BASELINE-2026-10-31.md) ridge shape, support and gates are unchanged. Only the baseline is the new [v30 drainage-constrained longitudinal profile](S15-DRAINAGE-CONSTRAINED-PROFILE-2026-10-31.md). Identity: `v5-s1-experimental-constrained-buffered-ridge-saddle-history-v31`. Seed73, 33 x 33, 16 m, base1000 m, rainfall0.8 m/year, duration1000 years, outlet32:16. Existing material parameters, four-stage plan, finite failure layer and all budgets unchanged.

## Results

Fresh compilation and the first fixed run establish:

- Baseline, active and filled-saddle control all drain in their initial meshes. Non-geometry physical inputs match.
- Actual initial incident-triangle links: active peaks `7:24` and `11:24` each `[1,0]`, saddle `9:24` `[2,2]`; control saddle `[1,1]`; baseline all three `[1,1]`. The prescribed along-ridge and cross-ridge profile gates pass.
- Active evolution then returns `UNKNOWN / STEP_EXHAUSTED` during `terminal-dry-debris-adjustment`. The scene API refuses to freeze or map an incomplete result.
- A diagnostic-only follow-up obtains all three raw histories without changing geometry, physics or gates. Both ridge cases fail in the same second stage; v30 completes all four stages.

| Run | State | Recorded epochs | Failure detail | Solid residual m3 | Water residual m3 |
| --- | --- | --- | --- | --- | --- |
| Active saddle | UNKNOWN / STEP_EXHAUSTED | 1 complete + 1 incomplete | Talus sweep budget exhausted, Link(a=91,b=92,distance=11.313708498984761), drop=-7.9195974337849515 m, donorStock=445.4647481066122 m3 | -1.7189449863508344e-10 | -2.8312206268310547e-7 |
| Filled control | UNKNOWN / STEP_EXHAUSTED | 1 complete + 1 incomplete | Link(a=83,b=84,distance=11.313708498984761), drop=-7.919644660271981 m, donorStock=288.8317470460508 m3 | -1.6825651982799172e-10 | -2.8312206268310547e-7 |
| v30 baseline | COMPLETE | 4 complete | None | 1.8053469830192626e-10 | -2.8312206268310547e-7 |

For the active failure, index91 is `10:20:centre`, index92 is `10:21`. Existing edge-only talus uses critical slope0.7, tolerance1e-7 m and maximum256 sweeps. Its final independent stability pass still finds funded excess slope, so the trial is rejected. No evidence yet distinguishes slow convergence from another numerical limitation; do not call this a proven solver defect or physically impossible ridge.

The raw current states and recorded epoch endpoints have complete drainage and zero retained water, but **the failed dry trial is rolled back**. Those values do not establish successful talus settlement or wet evolution after that stage. Final ridge topology, final continuous/mapped differences, native blocks and saved-world behavior were not reached.

## Decision And Regression

Keep the fixed failing test as an explicit opt-in experiment; do not enlarge sweep/work budgets, change rainfall/outlets, accept a partial state or weaken stability checks. v29 remains frozen and independently rejected at its older baseline gate. No old model IDs or defaults are rewritten.

Independent regression after the diagnostic source edits passed: production admission46, v22 main profile2516, v23 hanging valley2943, v24 fill3298, v26 finite-source fill735; Gradle exit0. The explicit v31 diagnostic exits1 as intended with `v31 NO_GO: incomplete raw history`. No whole `check`, client, native or performance claim is made.
