# Cold exposed-permeability memo: negative controlled result

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Recorded 2026-10-11 in the undeployed `build/v4-fixes` development tree, version `0.3.8-playtest.9`. Decision: retain diagnostic implementation default OFF. Repeated exact scalar K projection is real work, but this scoped memo did not reduce complete fresh-target latency. No scientific-model correction or player acceptance is claimed.

## Candidate and preserved contracts

`MaterialRunoff` can reuse the completed exposed geological permeability projection at integer x/z and exact raw-bit mineral Y. Admission is restricted to the actual immutable GeologicalEnvironment and identical environment reference. A changed Y replaces the cell. Sediment conductivity bypasses the rock memo; climate still uses final surface Y, with unchanged warm-season gate and arithmetic order. Unknown/foreign/outside/budget-denied queries execute the original path. Hits retain `sample(x,z)` support checks and cancellation.

Storage shares the existing PlanningIntegerFieldMemo scope/global accounting: 24 MiB/scope, 96 MiB/global, pool4/queue32 unchanged. The added dense tile stores result/Y bits and presence. There is no extra retention budget, altered acceptance, source funding, hydrological identity, candidate order or narrow-publication behavior.

## Same-JAR OFF/ON/ON/OFF

MC26.2 / NeoForge26.2.0.76 / Java25 / Xmx6G. Four independent sequential servers: seed73, 128 fresh targets at chunk (56,24), 16x8. Native/world-native/dedicated/remediation/integer memo/host pruning/planning trace/JFR evidence ON. Exposure memo/river memo/numeric runoff/parallel rivers/geological numeric controls/material binding OFF. Only permeability memo differs. All staged product hashes:

`d10ce401f8b2a3701b6b56e20e6fe6bbabd2005dc9caf0f04f93dfc1c8e8f21c`

| Trial | Elapsed ms | Ready targets/s | Tick P95 ms | Tick max ms |
|---|---:|---:|---:|---:|
| OFF A | 18062.3257 | 7.08657 | 2.5291 | 155.0854 |
| ON A | 19463.1553 | 6.57653 | 1.3976 | 106.3776 |
| ON B | 20459.2713 | 6.25633 | 1.4175 | 81.6051 |
| OFF B | 19210.7791 | 6.66293 | 1.9271 | 82.6178 |

OFF mean=18636.5524ms, pooled=6.868223 targets/s. ON mean=19961.2133ms, pooled=6.412436 targets/s: **7.1079% longer wait**, throughput multiplier=0.933638. Two trials/group do not establish a general regression distribution; they establish no measured acceleration under these controls. Tick percentiles alone do not certify player smoothness.

Each ON trial records 4,204,155 hits / 10,485,608 misses / 0 permeability fallbacks over 40 logged domain preparations; OFF counters are zero. Hit count is not saved time. ON peak scope=23,379,840 bytes, shared peaks=87,199,232 / 88,266,240; OFF scope=19,111,808, shared peaks=71,391,104 / 71,194,112. No logged integer-field cap fallback. All remain within fixed budgets. These are accounting weights, not measured total JVM heap; domain logs print before scope close and do not by themselves prove release.

All four trials: failure=null, 128 fresh/128 ready, saved target payloads verified after stop. Symmetric target keys, semantic hashes, canonical block/four-heightmap hashes, sampled-light hashes/counts and saved recipe/planning identities match. Canonical snapshots are taken before stop; MCA verification after stop does not establish a reopened-client test. Evidence hashing can produce QA watchdog stalls after target timing; those stacks are not proof of production-flight stalls.

## Executed regressions

Earlier targeted invocation passed `verifyPlanningPermeabilityMemo verifyRunoffNumericEquivalence verifyPlanningIntegerFieldMemo verifyPlanningIntegerFieldMemoCompact verifyPlanningCancellation jar`; numeric equivalence has 5,636 checks including 240 effective-weather fixtures, integer memo 596,604, compact 144,790. An additional ON invocation covered material/runoff physical coupling, seasonal characterization and actual default-source preparation cancellation/reader isolation/retry/no publication. Seasonal characterization retains the separately reviewed forcing inconsistency; passing it is not scientific acceptance.

Final invocation:

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyPlanningPermeabilityMemo verifyRegionalGeologicalCoupling -PpermeabilityMemo=true
```

Passed: permeability=4,733 checks, now including four actual geological source-funded sediment fixtures whose conductivity/runoff bypass an already-warm rock cell; coupling=48 checks /8 plans /23 deposits /6 positive lakes. The coupling fixture also retains explicit withheld cross-publication receiver and source-event reasons. This covers a nonempty geological lake path, not OFF/ON equality of every coupling receipt. Scope tests check release; no actual client ran.

`tools/summarize-permeability-memo.ps1` verifies switch selection, same product, identities, hashes, saved payloads and memo counters/budgets, then writes [summary.json](evidence/PERMEABILITY-MEMO-20261011/summary.json). Exact trial results and logs, including final regressions, are retained in that directory. All four servers and the regression process exited successfully. No build was deployed.

## Next high-ROI boundary

Exact K memo, numeric runoff, exposure/river memo, parallel rivers, geological numeric projection and material-binding controls have not earned default enablement. Keep the separately accepted integer/parent reuse and host support pruning. Do not sum percentages across experiments or advertise this candidate as an improvement.

The remaining structural candidate is demand closure across the full eight-domain publication barrier. Typed stages already exist, but `RegionalRecipeCompiler` still presents one opaque regional-plan node. Before any narrower publication, represent source/rain ownership, ordered lake-prefix settlement/reruns, complete receipt-set rebudget identity, positive transfers/receivers, support/halos and final composed geometry/material/water/approval. Spatial disjointness is insufficient. Prove equivalence against full-region production for positive lakes, adjacent boundaries, negative coordinates and cancellation before timing it. No speedup is yet established for this architecture; 200-250 fully visible fresh chunks/s, first-world client startup and sustained radius32 flight remain unverified/unmet.
