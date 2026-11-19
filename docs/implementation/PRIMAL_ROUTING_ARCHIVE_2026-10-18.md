# Explicit Primal Routing Manifest Reconstruction

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: implemented input archive/explicit QA dispatch; full migration M0-M7
remains PARTIAL. No world activation, natural closure or gameplay acceptance.

Subsequent step: [FORMAT7 selected conservative water](SELECTED_CONSERVATIVE_WATER_2026-10-18.md)
persists and executes the later water pipeline. FORMAT6 below remains unchanged
and does NOT implicitly activate that new model.

## Persisted Selection

`CausalRockManifestArchive.PRIMAL_STOCK_FORMAT=6` binds
`causal-shared-primal-routing-stock-wedges-component-v1` AND
`primal-triangle-edge-stream-routing-v1` in its required module table.
`Inputs.surfaceRouting` is an explicit enum, not a global toggle or inference
from today's defaults. `Inputs.primalSpatialStock` selects it; `Inputs.prepare`
dispatches to `preparePrimalSpatialStock` after recompiling saved geology.
Primal routing requires the selected nodal/spatial stock laws and their actual
saved limits. Existing constructor overloads explicitly select legacy routing.

FORMAT2/3/4/5 retain original tables, byte layout and executor dispatch; FORMAT5
never acquires primal edges. No enum ordinal is persisted. Changing only the
format number cannot upgrade/downgrade the required model/module table.
Foreign module bytes, truncations and trailing data refuse. `recompileGeology`
still refuses legacy-only access to selected source models. Required-stage
exhaustion cannot choose another law, discard layers or expose partial output.

Decoding stores neither a prepared program, observer result, support request,
exterior callback nor authority. Reconstruction requires an explicit request
and live exterior; UNKNOWN exterior still refuses. Conservative two-pool water
and source observers below are separately invoked QA computations, NOT saved
conservative-water selection. Natural evolving boundary/receiver closure and
saved activation of later observers remain open.

## Evidence

Before changing production archive code, the existing writer encoded identical
fixtures for FORMAT2-5. Their SHA256 values were captured, then locked into the
new compatibility test. Post-change writer bytes match all four baselines;
decoded old inputs actually build meshes without primal edges/new recipe module.

`verifyCausalPrimalManifestArchive`:4311 checks. Actual disk inputs reconstruct
the same three-epoch history, primal edges, nodal states/transfers/epoch states/
balances, retained stocks, selected terrain observations, both finite pools/head
brackets and positive partial source observations in each. This is reconstruction
equality, not independent scientific truth of every sampled field; existing
independent multi-basin oracles remain the scientific control.

`verifyCausalPrimalManifestArchiveCrossJvm` uses different JVMs (dedicated run
writer8680/reader32788) and compares actual rebuilt records, not only saved
digests or a decoded object. It supplies an explicit finite LAB exterior;
no player-world reopen is claimed.

Corrected dedicated run:exit0/34s/8 actionable tasks (5 executed,3 up-to-date),
including4265 existing multi-basin checks and5 writer/8 reader checks. Initial
sandbox wrapper-lock denial preceded compilation. First authorized trial failed
test compilation: source receipt accessed at wrong level. Second failed an
expected-code assertion: stock law returns STOCK_TRACE_WORK_EXHAUSTED, not the
absolute-height law's STRATIGRAPHY_WORK_EXHAUSTED. Only test APIs/expectations
corrected; no physical rule, tolerance or budget relaxed. Raw failures retained.

Frozen-source full matrix:exit0/6m23s,81 distinct verification tasks plus
diagnostic,91 actionable tasks (87 executed,4 up-to-date). Nine source/build
hashes and unchanged internal JAR checked after completion. Expected original
bit-cap refusal is a preserved diagnostic control, not a Gradle failure.
Broad-JVM performance samples are not pooled with dedicated samples.
See [raw evidence/hashes](../feedback/evidence/CSG-PRIMAL-ARCHIVE-20261018/README.md).

## Performance And Remaining Work

This is persistence correctness, not acceleration. The unchanged actual-history
benchmark in the dedicated archive run has samplewise total median194.2368ms/
216960560 cumulative current-thread bytes. Four warmups/eight samples; geology
precompiled. Actual component history, conservative reconstruction/domain/forest/
storage/two-pool solve and two partial-source footprints included. Different-JVM
samples are not pooled with prior197.988ms/216710424-byte measurements. No
successful same-input legacy comparator or speedup ratio exists.

Excluded: natural boundary closure, all chunk queries/native blocks, light/FULL/
send/client/render/save/reopen and retained heap. Heavy source integration,
history/evidence allocations and repeated forest preparation remain blockers.
No complete interactive visible fresh-chunk throughput measured; view32/
firework33.5m/s/200-250 chunks/s is NOT achieved. Invisible ground, stalls/stale
long-flight updates and save-OOM have no new gameplay acceptance.

M0 advances routing selection/FORMAT6 reconstruction, not a complete saved
physical component or world route. Natural source/receiver/exterior closure,
global debits/spatial water sources, mixed-native residuals/whole-history rock
mass, grain/weathering/refinement, production bytes/unload/retained lifecycle
and ServerLevel/light/FULL/render/reopen remain pending. No installed JAR,
player save, launcher/JVM/heap/pool/default/assets changed; no desktop control,
new subagent, commit or push.
