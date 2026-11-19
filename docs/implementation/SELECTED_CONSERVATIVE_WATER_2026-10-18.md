# Selected Conservative Stock-Roof Water Execution

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: explicit QA component dispatch and FORMAT7 reconstruction implemented;
M0-M7 remain PARTIAL. This is not production activation or migration completion.

## Executable Selection

`CausalRockComponentCompiler.CONSERVATIVE_WATER_MODEL` selects
`causal-shared-primal-conservative-stock-water-component-v1`. Unlike FORMAT6's
separately invoked observers, `Inputs.primalConservativeWater -> Inputs.prepare
-> preparePrimalConservativeWater -> finish` now executes all selected stages:

1. Saved geological declaration -> actual primal-routing geological history.
2. Executed nodal stock trace -> original-PL spatial stock support.
3. `SparseConservativeSedimentStratigraphy`: exact inventory/porosity contacts.
4. `SparseConservativeHydraulicDomain`: the SAME exact roof and actual retained
   nodal inventory, preserving inherited reduction residuals and exterior gaps.
5. `SparseExactHydraulicTopology`: atomic plateaus/lower-star forest.
6. `SparseExactBasinStorage`: exact component-local capacity profiles.
7. `SparseConservativeBasinWater`: conditional finite fill/merge and correlated
   head brackets; unresolved saddle receivers/exterior still refuse.
8. Detached immutable query owner: source/domain/forest/allocation and stage
   charges; capacity profiles, parent, mesh, executed solver/history and
   exterior callback are NOT retained by the selected-water owner.

`CausalConservativeWaterCompiler` orchestrates the existing scientific kernels;
it neither invents another approximation nor changes physical formulas. The
component has a new model/recipe identity because the selected final geometry
and required water law differ from legacy point geometry. Source identity,
capacity/forest binding, actual inventories and observer refinement policy are
not substituted by a digest-only approval.

The five kernels and final owner snapshot share the REMAINING component work
allowance after historical rock/spatial compilation. Every stage is capped by
both its persisted own limit and remaining total; failed work remains charged.
The final owner charges six logical snapshot units. No budget reset, partial
program, automatic fallback, omitted thin layer or changed precision/tolerance.

`Program.conservativeWater()` exposes the selected immutable owner, including
same-roof `source().prepareFootprint -> bindFootprint` observations. Component
geometry identity binds this exact roof. Legacy point/chunk and sediment point
samplers explicitly refuse this model rather than return the old projected
surface or silently omit water. Legacy source-partition dispatch also refuses.
Historical spatial/stock audit access remains available as explicitly named
diagnostics, not the selected geometry. No mixed-native representation exists.

## Archive Compatibility

FORMAT7 requires the new component identity and all eight coordinator/kernel
version strings. It requires primal routing + nodal/spatial stock prerequisites,
and persists all nineteen limit fields for sediment/domain/topology/storage/
allocation, including rational-bit caps and water-head refinement count. It
cannot coexist with `SparseFinalHydrology`'s distinct legacy final-water law.

All old constructor overloads explicitly select NO conservative water; FORMAT2-6
tables, bytes and dispatch stay unchanged. FORMAT2-5 original golden hashes
remain locked. The pre-change FORMAT6 disk artifact is additionally locked:
`45ef3661d8ef33ffc5dad090346fe99e2604563d9c35e0c40342337b1c397b31`.
Relabeling headers cannot select or downgrade another law. Every truncation,
foreign module/header byte, negative selected limit and trailing byte refuses.

Decode does not compile geology, call exterior or solve water. Actual rebuilding
requires a support request and live exterior. A FORMAT7 file is saved intrinsic
QA input, NOT an executable natural exterior, persisted complete solved world,
world registry activation, player save reopen or publication certificate.

## Verification

`verifyCausalSelectedConservativeWater`: 84,528 checks in final dedicated run.
Actual three-epoch/189-node history yields two positive pools and positive partial
sediment-source observations at both original face footprints. A separately
assembled invocation of the five existing kernels matches all contacts/nodal
roof/forest/pool/head/owner records and fingerprints. This is orchestration
parity; independent mathematical/physical controls remain in the existing
conservative geometry, storage, topology and multi-basin tests.

Exact/one-short combined work controls include completed-owner admission; five
separately exhausted stage limits survive encoding and refuse at the correct
stage. UNKNOWN live exterior remains incomplete. Mid-execution cancellation at
four checkpoint fractions, clean retry, four concurrent finishes and reflection
traversal of completed water ownership pass. Old water-law coexistence and old
geometry fallbacks are negative controls, not available compatibility shims.

`verifyCausalSelectedConservativeWaterCrossJvm`: separate writer/reader JVMs,
6/9 checks; compares actual rebuilt scientific records and both partial-source
observations, not just archive bytes. Final dedicated run exit0/55s, including
FORMAT6 4,312 checks, its separate-JVM controls, and FORMAT2-6 byte compatibility.
Initial dedicated run exit0/1m7s preceded the final snapshot/limit hardening.

Full frozen-source regression:exit0/7m2s,84 distinct verify tasks plus the existing
source integration diagnostic;95 actionable tasks(91 executed,4 up-to-date).
All790 main/test/build/internal-JAR SHA256 records match before/after. Expected
original bit-cap diagnostic refusal remains, followed by bounded observer
completion; no bit cap relaxed. Internal JAR is unchanged and does NOT contain
the new source. No launch/render/save acceptance follows from these QA tasks.
Raw evidence and hashes are recorded in the
[evidence index](../feedback/evidence/CSG-SELECTED-WATER-20261018/README.md).

## Performance And Rejected Cache Candidate

Final dedicated selected-chain benchmark: four warmups/eight samples, same JVM;
saved inputs predecoded, geological compilation and actual history/rock/spatial/
five water stages/completed-owner fingerprints INCLUDED. Median181.43145ms and
198,199,944 cumulative current-thread bytes; observed174.076-189.1804ms. No
partial-source footprint integration, natural closure, native writing/light/FULL,
send/render/save/reopen or retained heap measurement. This is still expensive.
It has no paired end-to-end old-law comparator and is NOT a speedup claim.
Do not compare it causally with earlier216-217MB samples that included different
source-footprint observations or pool results from different JVM/source epochs.

Separately, invocation-local rock identity reuse passes12,672 equivalence,
budget/cancellation/concurrency/ownership checks. Actual history needs198 source
hashes but touches194 different material OBJECTS; only four hashes can be reused.
JIT phase movement and tiny allocation savings do not establish useful stable
acceleration. `evolveGeological` therefore defaults to the independent uncached
path; the candidate is retained only behind an explicit package-level QA switch.
No equality-based merging of spatially oriented rocks or source identities.
The original failed empty-process fixture and corrected runs remain archived;
only the invalid test was corrected, not scientific admission.

## Unclosed Gates

Natural evolving support/exterior/receiver closure; ambiguous saddle inflow,
losses/transients; canonical global debits and spatial water-source allocation;
whole-history spatial rock mass and mixed-native residuals; grain/weathering/
refinement; complete saved physical components/world dispatch; production byte
admission/unload/retained lifecycle; ServerLevel/light/FULL/render/reopen and
cold/warm tail/flight acceptance remain pending. All M0-M7 stay PARTIAL.

View32/firework33.5m/s/200-250 complete interactive visible fresh chunks/s is NOT
achieved or measured. Invisible spawn ground, long-flight stale updates, severe
stutter and save-OOM have no new gameplay acceptance. No installed JAR, player
save, launcher/JVM/heap/pool, production default, assets, desktop, Git history or
remote publication changed in this step; no new subagents were launched.
