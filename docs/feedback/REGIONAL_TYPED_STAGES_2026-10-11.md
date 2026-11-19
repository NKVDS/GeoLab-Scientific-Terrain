# Regional typed-stage extraction: equivalence checkpoint

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Recorded 2026-10-11, development tree `build/v4-fixes`, source version `0.3.8-playtest.9`. Execution evidence, not client acceptance. Existing installed playtest predates this extraction; the later local binding-candidate build includes it and was not deployed.

`RegionalLakePlanSource.diagnose` now composes `prepareParent -> settleDomains -> compileParentWater -> composeFinalDomains -> freezeRegional`, with private typed `ParentInputs`, `SettledDomains`, `ParentWater`, `FinalDomains`. Lists/maps are frozen at boundaries. Audit iteration retains sorted `TreeMap` order; `Map.copyOf(audits)` would not establish reduction-order equivalence.

No changed admission, formula, candidate ordering, ordered domain waits, lake-prefix rebudget/conflict reruns, final rebudget, positive parent transfers, final composition/checks, freeze identity, cancellation or trace names. Pool=4, queue=32; memo=24 MiB/scope, 96 MiB/global.

## Executed evidence

`probeTerrainRemediationPublication -PintegerMemo=true -PterrainRemediationRun=stages-after-20261011` compiled successfully. `tools/verify-terrain-remediation-receipts.py` compared `build/terrain-remediation-stages-before-20261011.json` and `build/terrain-remediation-stages-after-20261011.json`; all serialized non-timing facts equal: profile/world fingerprint, selected audits, composition, withheld reasons including order, lake closures, geometries and client/acceptance flags.

Seed73/region(0,0): 8 candidates, 0 accepted lakes; memo peak=71,194,112 bytes, scopes released. Prepare/total ms: before=7815.6613/8018.0405, after=7286.0673/7488.6645. Single pair is not causal acceleration evidence. The positive-lake fixture below provides separate closure coverage; seed73 alone cannot prove nonempty-lake equivalence.

Completed together: `verifyRegionalLakeContracts verifyRegionalTerrainAdmission verifyRegionalPreparationCancellation verifyPlanningCancellation verifyPlanningWorkGraph verifyArchitectureContracts`, with `--no-daemon --no-configuration-cache`.

- Lake contracts: 15,584 checks; actual seed=440088799599254137, 4 lakes, 20 water columns/33 blocks, 1,351 rain columns, 7,086 shared-boundary transfers; disabled combinations included.
- Admission: 24 assertions. Regional/default-source cancellation: reader isolation/retry/no publication. Planning cancellation: stop/isolation/next work.
- Work graph: 70 checks/12 scenarios; architecture: 85 assertions. `git diff --check` passed.

## Remaining architectural proof

`RegionalRecipeCompiler` still wraps the exact compiler as one opaque `regional-plan` node. These private stages are not demand closure or narrow publication. Full-region publication barrier remains.

`RegionalParentDrainage.rebudget` includes the entire sorted lake-receipt fingerprint list in parent identity. A locally disjoint interval cannot be assumed independent: ancestry/identity can change beyond modified intervals, while restored downstream intervals can recover original ancestry/discharge. Before reducing joins, prove source/rain ownership, ordered conflict settlement, receipts/identities, rebudget, positive transfers/receivers, physical support/halos and final composition/approval closure. Do not publish the first completed domain or waive checks.

Next exact-cost candidate: eliminate repeatedly allocated lineage/geology Optional chains during material binding by caching the frozen patch's geological fingerprint. Keep support/dry-fingerprint/geology comparisons and generic/foreign/stale behavior. Measure complete fresh-target wait with same-JAR OFF/ON controls; JFR allocation sample weights alone establish neither exact bytes nor elapsed-time ROI.

That candidate's four same-JAR controls are now complete: [COLD_MATERIAL_BINDING_2026-10-11.md](COLD_MATERIAL_BINDING_2026-10-11.md). Point-estimate wait reduction=0.272935%, below run variation; default remains OFF. No narrow-publication proof follows from those controls.
