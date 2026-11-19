# S07 Alternating-Scan Experiment Rejection

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

Status: fixed v32 rejected. No production admission, preset, native world, JAR or deployment. Installed product remains `.39` / v26. Full acceptance remains 0/79 and 0/6.

## Single Fixed Hypothesis

The [v31 ridge](S07-CONSTRAINED-RIDGE-NO-GO-2026-10-31.md) exhausted the unchanged edge-only talus budget. A single explicitly versioned experiment tests scan-direction bias: even sweeps visit canonical edges forward; odd sweeps visit them backward. Every sweep visits every edge exactly once. No double sweep, changed edge set, inventory formula, tolerance, critical slope, maximum256 sweeps, work ceiling or final independent stability check. No additional schedule search is permitted after this fixed experiment.

New factory `SparseTalusRelaxation.alternatingEdges` has fingerprint version `sparse-dry-talus-alternating-edge-v1`. Old constructors choose legacy scheduling and retain legacy fingerprint composition. New scene identity is `v5-s1-experimental-alternating-scan-buffered-ridge-saddle-history-v32`; it is not serialized dispatch. Scan order can change finite-tolerance inventories, transfers and later evolution, so this is not an equivalent optimization of old models.

Geometry and all other inputs are the exact fixed v31 active/control at seed73, 33x33, spacing16m, base1000m, rainfall0.8m/year, duration1000years, outlet32:16. The v30 baseline keeps its original legacy schedule.

## Executed Results

First compilation exposed an ambiguous Java `Process` enum name in the new test; qualifying `SparseLandscapeEvolution.Process` fixed only that compiler error. The first numerical experiment then ran without any parameter or geometry adjustment.

- Core edge-only tests pass unequal area/porosity, exact move replay, nonnegative inventory, solid conservation, unchanged bedrock, finite donor depletion, sub-tolerance veneer preservation, and both low-work and insufficient-sweep trial rollback. Additional assertions observe the second-sweep reverse order versus legacy and the exact single-sweep visit count.
- v32 initial active/control/baseline drainage, actual PL links and prescribed profiles pass exactly as in v31.
- Active returns `UNKNOWN/STEP_EXHAUSTED` in the second epoch: edge(156,220), distance11.313708498984761m, drop7.919602732818781m, donorStock380.79543186101995m3.
- Filled control also returns `UNKNOWN/STEP_EXHAUSTED` in that epoch: edge(83,147), same distance, drop9.453413413774342m, donorStock0.07014719846561093m3.
- Both complete only the first warm epoch; the second dry epoch is recorded incomplete. v30 baseline completes all four epochs. Raw published states have complete drainage and zero retained water, but the failed trial is rolled back: this does not demonstrate settled talus or successful later wet history.
- No final frozen scene, final topology, independent final funded-edge stability, repeat-success determinism, mapped difference or native world was reached. The strict test exits1 with `v32 NO_GO: incomplete raw history`.

## Decision And Regression

The proposed alternating schedule does not solve this fixed production-sized case within existing limits. Stop this hypothesis; retain only explicit opt-in code and strict refusal tests. Do not accept residual slopes, increase budgets, change shapes or continue schedule searches. The result does not prove physical impossibility or diagnose a general solver bug. Further talus work would be a separate bounded numerical-design task, not a prerequisite to expand indefinitely.

Final passing regression: new alternating core test, landscape531, legacy facet111, default S1 scene68598, old v26 finite-source735, v30 both sizes/all4epochs, and production refusal50. Default S1 fingerprint stays `8fe3a45a92f86021e3da706118fe00996f8c6d3bb98a1324f816536bb1685337`. Earlier in this run old v22/v23/v24 also pass2516/2943/3298. No whole check, new native/client or performance claim. Read-only independent source review found no blocking implementation error; it did not run tests.
