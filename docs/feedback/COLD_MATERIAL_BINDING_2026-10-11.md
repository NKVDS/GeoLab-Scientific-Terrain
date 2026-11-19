# Cold material binding: exact candidate, negligible measured ROI

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Recorded 2026-10-11, development source `build/v4-fixes`, `0.3.8-playtest.9`. Decision: retain `geolab.planningMaterialBindingFingerprint=false` by default. No deployment or client acceptance. Target 200-250 visible fresh chunks/s remains unmet.

## Candidate and invariants

`StagedMetrePatch` captures the geological fingerprint from its lineage's frozen environment once. `SpatialMetreMaterialLedger.binds` can compare that field instead of constructing the `lineage().flatMap(...).map(...).orElse(null)` chain on every mineral/final-surface query. The environment already captures its final geological source in `freezeContinuous`; changing the original provider later does not mutate this source. `withLineage` constructs a new patch and captures its own source.

Both paths preserve null rejection, support equality, dry witness identity and geological identity equality. No object-reference shortcut, relaxed acceptance, modified formula, floating-point reduction, receipt or saved recipe. Geological and generic witnesses retain their distinct eligibility. Pool4/queue32 and memo24MiB-per-scope/96MiB-global unchanged.

This targets a previously observed JFR allocation-sampling hotspot, not a demonstrated critical-path bottleneck. Historical Optional allocation weights are sampling estimates, not exact byte counts. No new before/after allocation profile was analyzed this round; the trials establish full-wait behavior, not compiler escape-analysis behavior.

## Validation

- `verifyStagedMaterialBinding` completed separately OFF and ON: 329 checks each; nongeological/all geological modes, cold/warm, equivalent reconstructed patches, null/generic/foreign/stale/moved-support cases, explicit cut rebind, mutable original provider, raw-bit mineral/final seasonal surfaces.
- ON invocation also completed `verifySeasonalSurfaceCover` (55), `verifyMaterialPhysicalCoupling` (7), `verifyGeologicalSamplingEquivalence` (4,332), `verifyPlanningCancellation`, `verifyRegionalPreparationCancellation`, and `jar`. The snow fixture characterizes a known forcing inconsistency; a passing implementation regression does not certify cold-season semantics.
- Four sequential same-JAR fresh-world engine trials completed with failure=null, 128 fresh targets and 128 send-ready targets each. Seed73, target origin(56,24), 16x8 targets, native world fill/dedicated rocks/remediation/integer memo/host pruning ON; exposure/river memo/numeric runoff/parallel rivers/geological numeric controls OFF; JFR and planning trace ON.
- QA records the actual runtime `material_binding_fingerprint_selected`, not merely requested Gradle arguments. `tools/summarize-material-binding.ps1` validates switches, target sets, identity, staged JAR SHA, contents and saved-payload verification, then archives the four result JSONs.
- Every target's semantic block+height hashes, canonical block+four-heightmap hashes, and sampled-light hashes/counts matched OFF A. Saved world/planning identities matched. Target MCA payload validation after server stop passed. These canonical snapshots precede stop; this is not a reopened-client test or exhaustive light equivalence proof.

Product SHA256 for all four trials and current local `build/libs/geolab-0.3.8-playtest.9.jar`:

`a0706a31b501637d3102c0076e9e52ad6e93afc416bab3c554fd44538b1e8926`

## Full-wait result

| Order / run suffix | Binding cache | Target wait ms | 128 / wait, targets/s | Server tick p95 / max ms |
| --- | --- | ---: | ---: | ---: |
| off-20261011-a | OFF | 19109.5811 | 6.69821 | 1.3723 / 70.1862 |
| on-20261011-a | ON | 19110.3354 | 6.69795 | 1.2475 / 96.0221 |
| on-20261011-b | ON | 17660.7771 | 7.24770 | 1.3556 / 76.2057 |
| off-20261011-b | OFF | 17762.1674 | 7.20633 | 2.2057 / 136.3246 |

Run prefix is `perf-binding-`. OFF mean=18435.87425ms, pooled=6.94298509/s. ON mean=18385.55625ms, pooled=6.96198680/s. Point-estimate wait reduction=0.272935%; throughput multiplier=1.00273682. Within-mode wait ranges are 1347.4137ms (OFF) and 1449.5583ms (ON), versus mean difference=50.318ms. Both later trials were faster, consistent with uncontrolled run-order/environment effects. Two trials per mode provide neither a confidence interval nor proof of equivalence of speed. No meaningful full-wait gain established; keep OFF.

These are cold target wait rates including real engine dependency work and ready-to-send completion. They are not warm fill rates, steady-state client visibility, full radius32 coverage, elytra flight or first-world startup acceptance. Do not substitute these results for a universal theoretical generator rate. Server tick percentiles do not demonstrate client frame smoothness. OFF A's watchdog sampled `SavedWorldReopenProof.snapshot` after target timing ended; this is expensive QA evidence collection, not proof of a production flight stall at that stack.

All trials exited successfully. ON A/B and OFF B Gradle logs are archived in the evidence directory; OFF A was retrieved from the running console session and has no separately captured Gradle log there. Its structured result and trial-local game log remain available. Do not imply that all four stdout logs were archived.

## Next architectural priority

Do not spend further rounds establishing tiny Optional-query savings before tackling the broader cold-work boundary. Typed extraction now exposes `prepareParent -> settleDomains -> compileParentWater -> composeFinalDomains -> freezeRegional`, but `RegionalRecipeCompiler` still models one opaque `regional-plan`; full-region publication remains.

First derive demand closure using existing ordered settlement semantics: source/rain ownership, support and halos, lake-prefix conflict/rebudget dependencies, full sorted lake-receipt ancestry, positive-transfer receivers, final material/water composition and approval. `RegionalParentDrainage.rebudget` embeds the full sorted receipt list; spatially disjoint effects alone do not prove independent identity. Characterize a multi-domain case with nonempty lakes/flows before permitting narrow publication. Only then execute independent closed work units or avoid unrelated scans. Do not remove a join, change traversal order, publish the first completed domain or drop scientific checks as a performance fix.

Scientific correction is a separate recipe-versioned track: scoped REQUIRED/OPTIONAL/DISABLED outcomes, independently defined seasonal accumulation/ablation, broader hydraulics where supported, and observed final morphology evidence. Stronger checks cannot invent an absent tectonic/ecological producer. See the [SOL audit](SCIENTIFIC_CHECKER_AUDIT_2026-10-11_SOL.md), [parent review](SCIENTIFIC_CHECKER_REVIEW_2026-10-11.md), and [executed falsification matrix](SCIENTIFIC_CHECKER_FALSIFICATION_MATRIX_2026-10-11.md).

Structured evidence: [summary.json](evidence/MATERIAL-BINDING-20261011/summary.json). Prior stage extraction: [REGIONAL_TYPED_STAGES_2026-10-11.md](REGIONAL_TYPED_STAGES_2026-10-11.md).
