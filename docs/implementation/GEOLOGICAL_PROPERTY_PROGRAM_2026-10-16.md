# Exact Geological Property Projection

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-16. Equivalent implementation experiment under CSG-RFC-20261015, NOT a new geological model or completion of M0-M7. Working checkout only; installed immutable playtest.10 and player saves are untouched.

## Eliminated Work

`GeologicalEnvironment.at` and `MetreRegionalEnvironment.sampleAtHeight` originally execute full `GeologicalHistory.sample` even when the consumer only needs numerical properties. The full query constructs contact/metamorphic unit identities, alteration text and normal-evidence strings. Those outputs remain mandatory for real rock/section publication, but do not influence the numerical consumer except through the material properties and connected aperture.

`GeologicalPropertyQuery` is an immutable, history-owned scalar query with no spatial cache, region arrays, workers, world handle or publication authority. The original full-material sampler remains an independent oracle. Diagnostic switch: `geolab.planningGeologicalPropertyProgram`; initial default is OFF. Users are not asked to provide JVM parameters.

The existing control-record validation optimization is a separate change: it replaces two temporary validation arrays with scalar predicates, retaining field validation order and exception type/text. `verifyControlValidationParity` passes 151,857 checks. The corrected whole-record volatile escape test reports 11,200,000 allocated bytes per 100,000 constructions; this is retained record construction, NOT zero allocation. Actual `javap -c` readback confirms no validation `newarray` in the Control constructor. The earlier topology cold matrix predates this change; comparing that matrix to a new matrix is not a controlled attribution of the validation gain.

## Equivalence Obligations

1. Reverse intrusion/accommodation traversal, containment, finite-heat contact predicates, volcanic source and host/unconformity lookup remain the same ordered operations. Every original heat predicate still executes. The full sampler can apply the scalar contact rewrite at most once: each susceptible lithology becomes a proxy outside the susceptible set, and every contact uses the same scalar constants. Thus a Boolean contact witness replaces only the unused contact-reference list, not heat/source checks or a physical event.
2. Contact transforms preserve density/porosity, apply the original conductivity/resistance/joint/calibration values, and track lithology for later regional metamorphism. Origin never changes.
3. Regional metamorphism retains epoch/source/space/temperature/pressure/duration applicability. Only an actually applied episode advances origin order and commits its intermediate aperture. A rejected episode must discard that aperture.
4. Normal orientation/evidence is not a scalar dependency: folds rotate normals but leave connected aperture unchanged; faults update aperture by the original damage-band predicate and maximum. Both admitted changes preserve X exactly, the only coordinate read by the aperture predicate. Aperture can therefore use present X and retain event order without creating inverse/forward points for this scalar. Initial country and metamorphic applicability still execute actual epoch geometry. This projection must not be used as an orientation/identity result.
5. The final aperture increase applies the same conductivity cubic, cap, FP evaluation order and calibration suffix. Metamorphic/thermal/weathering properties retain raw bits and calibration strings.
6. Exposure-year forcing, exposure-layer guards and water receipt are retained. The scalar weathering overload shares the existing algebra; independent pre-projection tests retain the original formula. Full material construction/alteration receipts remain available and unchanged.
7. The short projection is bounded to <=32 changes, absolute query XYZ <=30,000,000, fold amplitudes <=30,000,000 and fault throws within that magnitude. Original finite/unit-normal arithmetic cannot overflow within this admission. Extreme/unproved frame inputs fall back to the full sampler, never to a different model. No approximation, sparse interpolation, numerical tolerance, provenance hash input or saved identity changes.

This is removal of unused representation work, NOT removal of geological events or an erosion/water solver. It cannot by itself establish a calibrated positive wet causal executor or shared cross-domain water allocation.

## Verification

Initial `verifyGeologicalPropertyProgram` failed while constructing a compound test history: `structured(..., true, false)` disabled intrusions while retaining their metamorphic source reference. The existing independent inspector refused `Metamorphic source/order mismatch`. The fixture now retains its actual intrusive source. No scientific guard was relaxed; the original failed log is preserved.

Corrected run: `BUILD SUCCESSFUL in 20s`.

- 137,251 direct full-material/projection checks, including all five field modes, two signed seeds, three provinces, intrusion/contact limits, fault plane/damage limits, layer boundaries, nonfinite/extreme inputs and raw property/aperture bits.
- Compound pre/inter/post-metamorphic faults, ineffective and locally inapplicable metamorphism, two ordered metamorphic episodes.
- Four concurrent readers of one immutable query; no shared query scratch/state.
- Existing geological-control projection: 15,251 checks; runoff numerical equivalence: 5,636 checks, 240 effective-weather fixtures.
- First full-region OFF/ON matrix passes 96 checks/nine pairs in 2m 44s: five seed-73 signed/edge regions, three additional seeds covering the remaining seeded geological backgrounds, and one independent non-remediation positive-water route with six lake closures. Complete witnesses, material/lineage, audits, withheld ordering, water/source/receiver receipts, world/common/recipe/selection/approval/event identities compare structurally. This finite matrix is not an all-seed proof or a rendered-client test.

Local warm cost: 20,000 queries, both routes warmed, six measured rounds in OFF/ON/ON/OFF/OFF/ON order; equal checksum `8ed6b51bd8b62d2a`. Median full 8.2825ms / 27,715,880 allocated bytes; projected 7.2444ms / 14,588,472 bytes. Approximate local time reduction 12.5%, allocation reduction 47.4%. Small, single-history warm observation; not cold planning, retained heap, GC tails, rendering or playable throughput. No performance threshold is asserted from timing noise.

The subsequent X-invariant aperture/contact-list revision passes 137,315 direct checks (including extreme-frame fallback), the same 15,251 control and 5,636 runoff checks, dry P1 2,179,173, architecture 85, work graph 70/12 scenarios, Control 151,857; combined run 29s. Local paired medians in this separate run are 7.0321 -> 6.2571ms and 27,717,560 -> 10,108,472 allocated bytes (about 63.5% fewer bytes). Do not mix timings between these warmed runs. The final cold matrix below uses the revised implementation and a single weather validation on BOTH full and scalar paths; exploratory matrix `csg-property-20261016-1930` predates that revision and must not be pooled with it.

## Controlled Cold Result

Batch `csg-property-final-20261016`: six sequential fresh JVMs, OFF/ON/ON/OFF/OFF/ON, seed 73, remediation, compiled topology ON in both arms, same existing 4G test budget/workers/JFR profile and one source epoch. Timing includes preparation, approval compilation and 81 requested snapshots. No other performance experiment ran concurrently. Control-constructor scalar validation is present in both arms.

| Run | Scalar | Prepare ms | Approval ms | 81 Snapshots ms | Total ms |
| --- | --- | ---: | ---: | ---: | ---: |
| 1 | OFF | 9938.149 | 263.332 | 185.572 | 10387.053 |
| 2 | ON | 8464.966 | 254.761 | 220.116 | 8939.844 |
| 3 | ON | 9120.927 | 236.597 | 239.142 | 9596.666 |
| 4 | OFF | 9625.972 | 562.812 | 185.687 | 10374.470 |
| 5 | OFF | 10447.094 | 277.246 | 205.064 | 10929.404 |
| 6 | ON | 9305.957 | 253.089 | 237.095 | 9796.141 |

All outputs: checksum `c1f37fd15b0c1efc`, recipe `f0d17f7e014584cd3c812f4692e1a9d98f09e149c62fc517a840985625d9d4c2`, approval `3aed5f9d3555fc45c2153c030c6cc0462f241b9fb781f6d000e2b796e33b789b`. Median total 10387.053 -> 9596.666ms: 790.387ms / 7.61% less. Median preparation 9938.149 -> 9120.927ms: 8.22% less. This is a small single-seed three-per-arm observation, not a confidence-bound/generalized gain and not the RFC's major-speedup gate.

Important adverse observation: median 81-snapshot stage 185.687 -> 237.095ms, +27.69% / 51.408ms. Causes such as less full-material JIT warmup or allocation migration are hypotheses, NOT established by stage durations. Do not hide this regression behind total time. It is not evidence of a live frame stall, but it blocks a claim that every generation stage improved. The new path remains diagnostic OFF pending stronger phase/lifecycle/tail evidence. Cold scientific preparation is still roughly nine seconds and the 200-250 visible-chunks/s target is not met or measured.

Six raw JFR files for this revision remain in `build/planning-csg-property-final-20261016-*.jfr`; log `build/geological-property-final-20261016.log`. The revised publication/native suite completed in 4m 2s: nine pairs/96 checks/six positive closures and all native RETURN/FIFO/storage/position fixtures pass. Readback matched native probe SHA256 `a2096eb0278ea00f802387a1864ac509f35136f91191a9b4f41d1772739ba185`. This artifact predates the follow-up height projection below and is NOT the latest-source package after that edit. No QA companion classes/config bundled; no real mesh/world/save acceptance.

Offline profiler contrast (one full run 1 versus projected run 3, NOT an aggregate confidence estimate): 2,103 versus 1,756 execution samples, 3 versus 1 truncated. Allocation sample weights total 22,981,266,880 versus 14,901,537,040 bytes; these are statistical allocation weights, NOT retained heap or an exact census. Full run includes ~1.450GB of sampled sites whose visible stack reaches weathering Receipt text; projected run has no sampled site matching that exact visible-stack selector, not proof that all receipts/strings disappeared. GCPhasePause category sums 288.0741ms versus 266.7698ms; this one pair does not establish reduced live frame tails or historical OOM causality. Projected query still has a large Point allocation site in `requireExposureEnvelope` -> `presentPaleoSurfaceY` -> `presentY` (~585MB sampled weight). This observation motivated the following exact scalar height projection, rather than a new heap/cache budget.

## Follow-Up: Pure Height Projection

`GeologicalFrame.projectedPresentY` performs the same ordered additions as full `present(Point, order).y`. Fold/fault leave X/Z unchanged, so no intermediate Point is needed for this consumer. It validates initial XYZ and every resulting Y, including no-op faults adding +0; signed-zero and overflow behavior are part of equivalence. Unknown future changes fall back to the full point path. This method is used only by the same diagnostic property-program route's exposure-envelope check; ordinary point/material/orientation consumers retain their full transforms.

An initial compile rejected reuse of the same Java pattern-binding name across an OR expression in the conservative-frame guard. Distinct names fix the syntax; the failed compilation log is preserved and contains no executed science/performance result. The corrected suite passes in 43s: 168,995 projection checks, including 10,000 32-event height fixtures with independent original algebra/raw-bit comparisons, extreme/signed-zero/nonfinite/overflow matrices, plus dry P1 2,179,173, control projection 15,251 and runoff 5,636 checks. Raw logs: `build/geological-property-height-20261016.log` (compile failure), `build/geological-property-height-20261016-r2.log` (success). This does not imply that a warm history-property cost measurement includes the exposure-envelope path.

Fresh-JVM batch `csg-property-height-20261016`, same controls and OFF/ON order, reports:

| Run | Scalar + Height | Prepare ms | Approval ms | 81 Snapshots ms | Total ms |
| --- | --- | ---: | ---: | ---: | ---: |
| 1 | OFF | 10549.443 | 258.223 | 203.739 | 11011.406 |
| 2 | ON | 9835.894 | 252.205 | 240.462 | 10328.562 |
| 3 | ON | 9084.967 | 249.846 | 236.031 | 9570.844 |
| 4 | OFF | 10131.217 | 573.185 | 202.318 | 10906.720 |
| 5 | OFF | 10148.821 | 245.919 | 204.369 | 10599.109 |
| 6 | ON | 9598.794 | 556.689 | 231.492 | 10386.975 |

All checksums/recipe/approval identities remain those printed above. Latest-source medians: total 10906.720 -> 10328.562ms (~5.30% less); preparation 10148.821 -> 9598.794ms (~5.42% less); snapshots 203.739 -> 236.031ms (~15.85% MORE). Three observations per arm and one seed do not support claiming a stable generalized gain. Source-to-source absolute times vary; do not pool the matrices or infer that the height change caused the difference between their percentages. The earlier 7.61% is not the latest-source result. Neither matrix meets the RFC major-speedup gate. No default enablement or installed-package replacement.

The latest nine-pair publication/native regression completed successfully in 4m 9s (process exit 0): 96 checks/nine OFF-ON pairs/six positive closures; native payload 271,922, drain 1,136, section-storage 115,221 and position-state 33 assertions. Independently read product SHA256 `907925b788f7f1950b1ca4b05f4e3723fba8c32ac0a66bf12374c010cbb17c4f` matches the packaged native probe marker. Product contains no isolated `com/geolab/qa/clienthooks` companion, companion mixin config or the new test classes. Existing opt-in runtime probes are product code, not that companion. These are allocated/transformed native fixtures with `live_world=false`, not mesh/render/flight/save-reopen acceptance.

Raw logs (including rejected fixtures and failed compilation) and selected profiler tables/scope are archived under `docs/feedback/evidence/CSG-PROPERTY-20261016/`. The `final` and `height` source epochs remain separate; JFR recordings are retained in build/. Installed immutable `.10` remains SHA256 `8cb9c55b0df82b9b788b2650fc85e9caa301d1165a84f8b9cc1f9a304457e540`; no deployment or player-save change.

Raw logs: `build/geological-property-program-20261016.log` (initial rejected fixture), `build/geological-property-program-20261016-r2.log` (corrected oracle/cost), `build/control-validation-parity-20261016.log`, `build/control-validation-native-20261016.log`. The corrected control/native run passes all packaged native RETURN/FIFO/storage/position fixtures in 22s; `live_world=false`. Its artifact hash `507000f55ed2d673b08e14d0ec5b03bbdd7fb8c45ed1f9ae8ec48f0692a637ca` predates the new property program and must NOT be described as the current-source package.

## Gates Still Open

Do not default-enable or claim a major speedup until full publication parity and controlled whole-planner results have been inspected. The final target is still 200-250 complete interactive visible fresh chunks/s at 32-chunk view and 33.5 blocks/s, with long-flight stability and save/reopen; this experiment has no live-client evidence. Scientific wet closure, coupled bed-change refinement, canonical ports/receivers, saved experimental executor and real native lifecycle remain separate migration obligations.
