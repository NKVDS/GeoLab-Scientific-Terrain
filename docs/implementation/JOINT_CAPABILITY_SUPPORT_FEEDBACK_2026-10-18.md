# Capability Graph With Whole-History Hydraulic Feedback

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Date:2026-10-18. Explicit opt-in compilation,not world publication.

`CausalJointCapabilityExpansion` now composes the REAL dependency-selected
providers with solver-issued final-water boundary feedback. This closes the
execution-path gap between `CausalJointCapabilityCompiler` and the preceding
straight-line `CausalJointHydraulicExpansion`. It does not establish natural
evolving exterior/source/receiver closure or authorize native output.

## Execution And Identity

- Wet selection executes all9 providers per attempt. An allocation refusal
  carries its actual boundary contact into `SparseBasinBoundaryFeedback.locate`.
  Domain/forest/storage/contact identities are checked there. Only a completed,
  charged diagnostic produces the package-private attempt feedback sidecar.
- Only `ALLOCATION_BOUNDARY_UNKNOWN` with actual reached original-primal edges
  can grow support. `JointHydraulicSupportExpansion` maps those edges to absent
  original squares. It is extracted unchanged from the preceding coordinator;
  both paths now use the SAME mapping,including coordinate/tile/square checks.
- The next attempt recompiles ONE complete history on expanded UNSOLVED support.
  It never concatenates independently evolved patches or erases failed-round
  work. Producer-directed prehistory source expansion remains composable.
- One recipe is fixed before the first attempt. Wet selection declares the
  new model/executor,diagnostic and hydraulic retry cap. Surface selection keeps
  the base capability recipe;inactive hydraulic bounds/retry caps enter neither
  identity nor scientific execution. Surface runs5 providers once and never
  interprets unavailable final-water capability as dry/air approval.
- Scientific and graph limits are per attempt;manifest combined work bounds ALL
  attempts,diagnostics,dispatch,mapping,trace receipts and final ownership. Each
  attempt receives the CURRENT remaining allowance,not a fresh total. Exact and
  one-short diagnostic budgets withhold incomplete reached-edge feedback.
- Final owners retain detached surface/water programs,support IDs,scalar work,
  immutable graph traces/counts;no exterior callback,source,history solver,mesh,
  storage function,diagnostic object or executable graph survives. Unknown
  geological boundaries,missing capabilities,invalid support and exhausted
  budgets refuse without blind growth,normalization or artificial walls.

The single-shot public compiler and FORMAT2-9 dispatch retain their original
selection and identities. `compileAttempt` is package-private;diagnostics are
OFF for existing single-shot calls. No existing archive can silently select
this retry executor. Persisting the explicit retry selection is still pending.

## Verification

Evidence:`../feedback/evidence/CSG-CAPABILITY-RETRY-20261018/`.

- `first.log`:wrapper cache-lock access denied,BEFORE compilation. Retried with
  scoped approval to use existing global Gradle cache;no assets downloaded.
- `focused.log`:exit0/1m7s,13 actionable tasks(11 executed,2 up-to-date). New
  retry2,854,capability5,100,old retry2,762,FORMAT9 archive7,342 plus separate-JVM
  writer9/reader11,FORMAT8 archive4,622 plus writer5/reader9.
- `expanded.log`:retained exit1/20s. Added inactive-hydraulic fixture used an
  INVALID64-bit cap;the type minimum is128. Failure was in fixture construction
  (`surface`),not hidden execution of the inactive module. Only fixture input
  changed to128;production numerical admission/precision unchanged.
- `final.log`:exit0/20s,expanded retry2,864,including exact/one-short diagnostic
  budgets,tiny inactive hydraulic limits and GLOBAL L6/L7 refusal.
- `broad.log`:terminal exit0/6m46s;93 distinct verify tasks plus original source
  diagnostic;106 actionable tasks(102 executed,4 up-to-date). New retry2,864,
  capability5,100,old retry2,762,FORMAT9 archive7,342,FORMAT8 archive4,622 and all
  previous scientific/archive controls pass. Original rational-limit diagnostic
  retained;bounded observer ends reason=NONE under original policy.
- Broad SHA256:
  `8497d871f6cabd0f2615fe321bba6032eb863f78310f2a0e0f1e0a85a3c780ff`.
- 870 selected source/config path/hash pairs independently enumerated before and
  after the broad run,zero path/content drift. Source/test/build stayed frozen
  throughout each live invocation. This is not a Git-clean assertion.

Actual evolving laboratory history requires1->3->4 squares. The original
single-shot graph refuses;new retries complete with exact columns,nodes,pools
and physical program identity equal to a direct same-recipe whole-support run.
The old straight-line coordinator independently agrees on physical nodes/pools.
Positive incision,deposition,partial-height source observations and bound finite
water/source footprint queries survive. Actual per-attempt costs are5,354 /
13,716 /31,383;total50,543 includes failed work and all administrative owners.
Old straight-line total remains50,464 after mapping extraction.

Additional controls cover reordered/renamed tiles and ID collision,combined
geological/hydraulic expansion,unknown exterior,overlap,tile/square caps,
graph admission before exterior calls,missing required history,GLOBAL missing
providers,surface-only5-stage execution,cancellation/retry/concurrency and
recursive detached-owner checks. These are finite prescribed whole-history LAB
boundaries,not discovered natural divides or player-world acceptance.

## Cost And Remaining Gates

Final broad,4warmups/8samples,sequential series,small four-square lab:

| Route | Median wall | Median cumulative current-thread allocated bytes |
| --- | --- | --- |
| Direct final support,one graph attempt |9.95195ms|10,156,608|
| Actual three-attempt expansion |14.7173ms|19,343,608|
| Separate189-node FORMAT8 archive control |184.4061ms|197,083,840|

Geology compilation included;archive control inputs predecoded. Decode/IO,
footprint queries,native/light/FULL/send/client/save/reopen and retained heap
excluded. No randomized paired speedup claim,no pooled cross-epoch comparison,
no chunk/s inference. Retry is additional correctness work,not an optimization.
High allocation remains a production blocker;these new uninstalled paths are
NOT evidence identifying the installed version's stutter or save-OOM cause.

Next implementation obligation:versioned persistence of selected retry policy,
without promotion/downgrade of FORMAT2-9. Remaining overall obligations include
natural evolving exterior/source/receiver closure,cross-domain reconciliation,
global debits/spatial water-source partition,mixed-native quantization/residuals,
whole-history spatial rock mass,grain/weathering/adaptive refinement,complete
saved components/world dispatch,byte/retained-memory/unload lifecycle and actual
ServerLevel/light/FULL/render/save/reopen cold/warm/frame-tail acceptance.

200-250 complete interactive visible fresh chunks/s remains UNMEASURED/UNMET.
Invisible ground,stale flight updates,severe stutter and save OOM are NOT proven
fixed. All M0-M7 PARTIAL;goal ACTIVE,not complete or blocked.

Historical internal JAR read back unchanged:
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.
It does NOT contain this migration. No installed-JAR/default/save/launcher/JVM/
heap/pool/assets/desktop/subagent/commit/push changes. No tolerance,precision,
positive thin stock or unresolved-boundary refusal was relaxed.
