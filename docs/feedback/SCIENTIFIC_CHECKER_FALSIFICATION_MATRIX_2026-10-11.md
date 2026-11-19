# Scientific checker: independent falsification matrix

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Scope: undeployed `0.3.8-playtest.9` source in `build/v4-fixes`. SOL supplied a read-only follow-up design; parent corrected the evidence boundaries and added a fixed seasonal characterization fixture. This is not a representative acceptance/rejection-rate survey, a production science correction or a client acceptance.

## Result taxonomy

- `PASS`: supported, satisfied result or correctly declared optional absence; never implies complete mountain genesis/ecology.
- `UNSUPPORTED_UNKNOWN`: missing provider, insufficient supported cross-section, absent final witness or missing water-surface boundary. Required UNKNOWN prevents completion/publication and rolls back; it is not natural impossibility.
- `CONTRACT_REJECT`: an explicitly required target is inapplicable or fails after final composition. This is an obligation failure, not necessarily a physical-law violation.
- `PHYSICAL_REJECT`: demonstrated material/water/phase contradiction against independent input facts.
- `EVIDENCE_BINDING_REJECT`: stale geometry, lineage, witness or receipt. Construction may reject before the final classifier is reached.

Current exceptions do not encode all these categories. Classify fixtures by explicit inputs/reasons, not by `IllegalArgumentException` alone. Do not silently weaken fail-closed gates to manufacture PASS.

## Minimal five groups

| Priority / group | Current entry and independent oracle | Evidence and limits |
|---|---|---|
| P0 obligations | `ExtensionCompiler.compile/execute`; same required/optional instance, remove climate provider vs explicit `NotApplicable`. Required missing evidence cannot publish; unchanged original snapshot on failure. | Missing provider is UNKNOWN; explicit required nonapplicability is a contract failure. Existing `NaturalExtensionContractTest` E04 already distinguishes these inputs. Reuse it; exception class alone is not a physical oracle. |
| P0 snow forcing | Geological recipe present, 5x5 controls including halo, 3x3 flat mineral bed=900. Ground altitude=1924, sea temperature=-5C, lapse=0, precipitation=1e-8 m/s, snowSupply=1, slope=0, retention=.6. | Hand oracle per column: source=.15552 m3; floor(.15552*.6/.03125)=2 layers; snow=.0625; export=.062208; reserve=.030812. Compare these constants directly with `CryosphereMaterial.allocate`; do not use its return as the sole cover oracle. Current cover adds 15C, yielding +10C/0 layers/export=.15552, inconsistent with the declared prior-cold-season interpretation. No independent prior/current seasonal forcing is exposed, so a residual-snow ablation interpretation is unproved. |
| P0 final composition | Existing tiny uplift then erosion fixtures: `finalRequiredTargetRollback`, `finalOptionalTargetKeepsConsumedEffects`, `finalVariantDetectionAndFailurePolicy`. | Required final target failure rolls back the whole transaction; optional failure removes the success label but preserves effects consumed downstream. Required variant failure also rolls back. Do not rerun whole mountains to prove these local contract properties. |
| P1 hydraulic support | Bounds/Grid `(0,-12,17,25)`, nongeological host/material, explicit D4 center route x=0..16, bed=100-.01x, walls +3, Parameters(.04,0,8,.2,1,6). | Independent Manning rectangular oracle: width1, depth.5, A=.5/P=2/R=.25, Q=.4960628287400624. Expect NORMAL, width1/depth.5 +/-1e-9, q closure. A subblock water surface need not produce a visible full water block. For 15m-wide bed, walls +/-8, depth.5: A=7.5/P=16/Q=11.314328725847226. halfWidth6 must return unsupported unconfined support; halfWidth8 is the positive support control, not a production parameter change. |
| P1 phase and evidence binding | `NativeMetreColumnSource.Column`, `SpatialMetrePlanCompiler.Geometry`, `NaturalFinalGeometryClassifier.observe`, final RegionalChecks with fresh material/water fingerprints. | Snow+liquid at the same column must reject construction; existing seasonal test covers this. Stale witness bound to new geometry/lineage rejects at `Geometry` construction. Fresh recapture lacking canonical final landform evidence yields UNKNOWN where required; ordinary dry host need not carry a special feature. Missing required drainage/closure is UNKNOWN. Select phase checks only when water/material is observed. |

## Solver and morphology boundaries

`DownhillMetreRoute.survey` on a constant bed with positive discharge cannot supply the current strictly descending route. Equal bed slope does not imply zero water-surface/energy slope. Classify the solver limitation as UNKNOWN, not a physical rejection. `Supply/Parameters/compileRouted` has no tailwater water-level boundary; lake receiver credit is not a backwater equation. A legitimate numeric backwater fixture requires a solver/API extension, not fabricated input injection.

The native family classifier reads stages plus changed/wet/deposited/relief measures. These do not independently certify U-shaped transverse geometry, tongue longitudinal profiles or complete mountain history. An artificial append of GLACIAL/FLUVIAL stages is not executed history. A final native morphology-erasure counterexample must retain legitimate batch receipts, source/receiver closure and bindings; the present test seam does not yet provide this cheaply. This is an unresolved evidence/fixture gap, not a proved reachable leak.

Fixed fixture sizes: 9 snow columns, at most 425 bed columns / 17 river sections, about 35 extension columns. SOL did not run them or measure CPU. Parent runtime outcomes are recorded below; existing selected 14 transfers cannot estimate population false rejection/acceptance rates.

## Execution record

Parent focused invocations completed:

- `verifySeasonalSurfaceCover`: 55 checks passed; printed `cold_layers=2 current_cover_layers=0 cold_season_semantics_consistent=false production_recipe_changed=false`. The fixed nine-column fixture characterizes the current mismatch while preserving the v2 recipe; passing regression is not PASS for cold-season semantics.
- `verifyNaturalExtensionContract`: E01-E12, 136 assertions passed, including existing missing-provider/nonapplicability and final required/optional/variant rollback cases. No population rate follows.
- `verifyNativeMetreFluvialBatch`: 5,833 assertions passed, including both fixed rectangular depth/width/discharge oracles, broad support rejection and flat-route strict-downhill rejection by exact reason. `backwater_tested=false`. The first invocation failed before solving because parent reused the old fixture's 2,673-column material witness on a 425-column support. Corrected the new oracle's witness to 425/425, then the complete invocation passed; this was a fixture error caught by the production evidence gate, not a solver defect.
- Natural-field 602,070 raw-bit checks and both cancellation checks passed separately for the performance candidate. They do not calibrate scientific acceptance.

Existing snow/liquid constructor rejection ran as part of seasonal regression. No new native stale-witness/morphology-erasure fixture or population survey ran. Flat-route compiler rejection was exercised; the separate `DownhillMetreRoute.survey` design above was not newly invoked. Backwater remains unavailable without a legitimate boundary-input API. Tests change no production formula, default physical support or versioned historical recipe.

Production correction order: scoped REQUIRED/OPTIONAL/DISABLED obligations and final checks; explicitly version snow accumulation/current ablation semantics; then supported hydraulics and stronger observed morphology evidence. Preserve conditional L1-L7 activation and scientific dependency closure. No requirement that every mountain contain every landform or every ecological layer.
