# Dependency-Selected Actual Joint Stages

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Date:2026-10-18. Status:explicit staging model; not saved/world/native
dispatch or completed CSG migration. Existing installed playtest.10 untouched.

## Execution Contract

`CausalJointCapabilityCompiler` uses the existing `PlanningWorkGraph`, with
`MODEL=causal-joint-dependency-selected-stock-products-v1` and
`EXECUTOR=actual-joint-stock-roof-water-capability-graph-v1`. This is not an
opaque node wrapping an always-complete planner, nor a new approval framework.

| Node | Responsibility | Actual provider |
| --- | --- | --- |
| joint-support | L5 | source/profile/exterior assembly and explicit unsolved dependency expansion |
| joint-history | L4 | one geological evolution, transport, deposition and budgeted reconstruction |
| nodal-stocks | L1 | actual per-source chronological stock compilation |
| spatial-stocks | L1 | original joint-support spatial stock compilation |
| conservative-roof | L1 | exact inventory/area/porosity reconstruction |
| hydraulic-domain | L3 | exact same-roof hydraulic domain |
| hydraulic-topology | L3 | actual exact basin forest |
| basin-storage | L2 | original-triangle storage functions |
| finite-water | L2 | finite retained-inventory allocation and detached completed-water owner |

`EVOLVED_SURFACE` requires the first five nodes. The separate
`EVOLVED_SURFACE_AND_FINITE_WATER` product requires all nine. Selecting the
former does NOT disable rainfall, runoff, incision, transport or deposition in
the historical epochs. Historical physical processes still come from the
manifest's explicit evolution plan. Surface-only open volume is unclassified,
not certified dry air. `requireWater()` refuses when water was not selected.

All real providers currently run at `D4_EXACT`; their DAG dependencies provide
the actual order. L1-L7 are responsibilities, not seven serial barriers. This
entry does not yet implement coarse/refine providers for every process.
Regional selection does not activate L6/L7. GLOBAL uses `activateFull` and
refuses unavailable `world-frame`/`macro-coordination`; it cannot silently fall
back to regional execution. Required inactive layers and graph structural
admission fail before exterior callbacks. D0 also checks actual manifest scope
and incompatible simultaneous legacy/conservative final-water selections.

## Identity And Ownership

The new recipe binds the manifest's actual intrinsic inputs, source/exterior
identity, selected product, activation declaration, active stage models/limits
and graph admission. Inactive hydraulic-only limits/modules do not enter the
surface recipe. The exact conservative roof limit remains active for both
products. No old stored selector or default is promoted to this new route.

The completed program keeps the detached exact surface, optional detached
water, history/reconstruction fingerprints, scalar work receipts and graph
trace/counts. It retains no source callback, solver, history result, mesh,
storage function or executable graph. Both `naturalPhysicalClosureProved()`
and `publicationAuthorized()` remain false. This is not a complete intact-rock
query component. The new route also does not yet compose the separate
`CausalJointHydraulicExpansion` retry coordinator.

`CausalJointGeologicalCompiler.prepareSupport` extracts existing assembly for
reuse. Old joint/FORMAT8 and hydraulic-retry paths keep their existing complete
execution and selection. `CausalConservativeWaterCompiler.freezeCompleted`
checks surface/domain/forest/allocation bindings and exact charge sum before
forming its detached owner.

## Shared Budget Defect And Repair

Preparation captured an allowance before later graph dispatch. Calling the
old no-argument `Prepared.execute()` could spend the subsequent dispatch unit
again. The outer charge then refused and omitted already-spent historical
work from the returned total. No partial completed program escaped, but the
budget/accounting contract was incorrect.

`Prepared.execute(maximumAdditionalWork)` now bounds both evolution and
reconstruction/snapshot by the minimum of the original remaining allowance
and the invocation's CURRENT remaining allowance. Zero performs no history;
negative input refuses. The no-argument overload delegates with its original
remaining allowance, preserving existing routes. The graph debits dispatch
before passing remaining work. Every actually consumed stage cost, including
failed stages, is then charged exactly once; owner admission is preflighted.

Negative control restores only the graph's old no-argument call. The dedicated
history-prefix test fails with `joint-history_WORK_EXHAUSTED`, proving it sees
the post-spend accounting failure. With the repair, the same prefix consumes
exactly its allowance and refuses at the history snapshot, with no product.

An initial test incorrectly equated execution fingerprints across different
work limits. `SparseLandscapeEvolution.Plan.fingerprint()` intentionally
includes its limits. The test was corrected to compare exact physical node,
transfer, epoch, source withdrawal and balance records instead; production
identity inputs were NOT removed. Same-recipe/same-budget straight-line chain
comparison continues to require exact fingerprints, nodes and pool records.

## Verified Focused Evidence

Evidence directory:`../feedback/evidence/CSG-CAPABILITY-GRAPH-20261018/`.

- `first.log`:expected retained failed assertion concerning budget-bound
  fingerprints; production/test Java compiled. No successful suite claim.
- `expanded.log`:exit0/58s; capability5,096, graph70, old joint79,333,
  hydraulic retry2,762, FORMAT8 archive4,621, separate-JVM writer5/reader9.
- `final.log`:exit0/59s,12 actionable tasks(9 executed,3 up-to-date);
  capability5,100, original joint-support4,125 and the preceding controls.
- `negative-captured-allowance.log`:expected exit1/28s at the specifically
  targeted spent-history accounting assertion. The defect was restored only
  for this run and the repair reinstated before subsequent verification.

The actual evolving four-square fixture retains positive incision AND sourced
deposition. Surface/water histories have equal exact conservative column
records. Surface succeeds with all hydraulic budgets set to1; the water
selection fails in the actual domain stage. Independent topology/storage/
allocation and support/nodal/spatial/roof caps refuse at their own stage.
Exact/one-short/intermediate shared caps, disabled required layers,
unimplemented GLOBAL duties, cancellation/retry/concurrency, immutable detached
ownership and a same-recipe straight-line scientific chain are covered.

- `broad.log`:terminal exit0/8m20s;90 distinct verify tasks plus the original
  source-integration diagnostic,102 actionable tasks(98 executed,1 from cache,
  3 up-to-date). Capability5,100 and all preceding original scientific/archive
  controls pass on restored source. Original `RATIONAL_BITS_EXHAUSTED` trace is
  retained; the bounded observer completes with reason=NONE, same policy/bits.
- `sources-before.json`/`sources-after.json`:866 path/hash pairs match,zero
  drift. Scope:main/test Java,JSON,TOML,properties plus build/settings Gradle and
  gradle.properties;not a Git-clean assertion or a hash of every binary asset.
  Broad-log SHA256:
  `e8d82ed2fd4b90e4f627bafa242131585d9cabc6bc698a585d97992207f3a6d1`.
- Historical internal JAR separately read back unchanged:
  `9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.
  It does not include this migration and is not a new playtest delivery.

## Performance And Remaining Acceptance

The small fixture uses11,658 logical work units for surface and31,380 for
surface+finite-water. These are DIFFERENT selected products, not equal-workload
speedup evidence, wall-clock throughput or proof water can be omitted from a
normal playable world. Full water/native publication still needs the selected
water capability. No complete-visible chunks/s is inferred from graph counts.

Final broad small four-square laboratory:direct complete support median
8.3968ms/10,156,872 cumulative thread bytes;three-attempt whole-history feedback
14.50965ms/19,327,808 bytes. Separate189-node FORMAT8 rebuild JVM median
178.52655ms/196,466,648 bytes,geology compile included. Four warmups/eight
samples,independent sequential series,not a randomized speedup experiment.
Archive decode/IO,footprints,native/light/FULL/send/client/save/reopen and
retained heap excluded. These existing controls measure neither the new
capability graph's full wall-clock cost nor complete chunks/s. They continue
to expose high allocation,not an OOM root-cause proof. Full lifecycle byte admission,
scientific natural evolving boundary/source/receiver closure, cross-domain
reconciliation, global stock debits/spatial water sources, mixed-native
quantization/residuals, grain/weathering/adaptive refinement, complete saved
components/world dispatch and ServerLevel/light/FULL/client/save/reopen remain
open. Severe stutter, invisible ground, stale flight updates and save OOM are
not proven fixed.200-250 complete interactive visible fresh chunks/s remains
unproved/unmet. All M0-M7 remain PARTIAL; overall goal ACTIVE.

No installed-JAR/default/save/launcher/JVM/heap/pool/assets/desktop/subagent/
commit/push changes. No scientific tolerance, precision, positive thin stock or
unknown-exterior refusal is relaxed.
