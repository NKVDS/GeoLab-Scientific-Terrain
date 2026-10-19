# CSG-JOINT-BATCH-20261017

Evidence for [joint native batch execution](../../../implementation/JOINT_NATIVE_BATCH_EXECUTION_2026-10-17.md).
Raw logs are copied only after terminal exit, then SHA256-compared. Earlier
source epochs do not inherit the final artifact hash. Offline cached artifacts;
no assets downloaded, player package/save/launcher/JVM/heap/pool changes.

## Run History

| Log | Result |
| --- | --- |
| [joint-native-batch-first-20261017.log](joint-native-batch-first-20261017.log) | Initial column-once/fluid-air-range path passes;291806 joint,98519 native checks;exit0/1m41s. Before lazy arrays/uniform writes |
| [joint-batch-uniform-first-20261017.log](joint-batch-uniform-first-20261017.log) | FAILED native test: evolved section68 was incorrectly required to succeed despite unresolved source/contact; source/archive/cross-JVM pass;exit1/46s |
| [joint-batch-uniform-refusal-20261017.log](joint-batch-uniform-refusal-20261017.log) | Correct independent refusal plus evolved AIR positive/concurrency/isolation;291806 joint,122428 archive,24 cross-JVM,180519 native checks;exit0/1m37s |
| [joint-batch-native-final-20261017.log](joint-batch-native-final-20261017.log) | Current-source47-task scientific/native regression;exit0/2m49s;all new/previous checks pass |

| Log | SHA256 |
| --- | --- |
| joint-native-batch-first-20261017.log | e0de950815d0d9c6d5beedb2d2435199cdfc7e7245db544983f913991abf30d2 |
| joint-batch-uniform-first-20261017.log | 1423f7dc599adc544d0c89fb8e0df515b866de935be3bf790127130d56f221a4 |
| joint-batch-uniform-refusal-20261017.log | 9db48d2739bb75222f0069ac1ef759edfe81a3ceb644fbf3a0e4300076622e01 |
| joint-batch-native-final-20261017.log | f00ecd8fee7f1e99abc701bb6cad3243abc26eb25f4f0e4211f24f8a6113c222 |

## Measurement Scope

Each native cost pair realizes the same four sections68/100/101/110, one rock,
one rock/water, one water and one air section. Three warmup pairs, eight measured
pairs with alternating path order. Independent per-cell source preparation and
native writes versus column-once/range/lazy-state/uniform-storage execution.
All states, raw FP accounting and semantic fingerprints must match. Timings
include joint column preparation, preflight and native writes, EXCLUDE upstream
history planning/light/FULL/network/client. Thread allocations are not retained
heap, GC pauses or a save-OOM verdict. Eight pairs in one JVM are finite local
evidence, not a broad performance qualification.

Focused corrected epoch medians:reference15.7766ms versus batch4.72425ms;
thread bytes39,997,744 versus13,713,288;logical work390621 versus178386.
This measures the COMBINED batch implementation, not the isolated contribution
of uniform storage. Do not compare its absolute costs to the earlier JVM as a
causal claim. The final broad epoch below is measured independently.

Broad current-source epoch's independent eight-pair measurement:

| Quantity | Independent per-cell | Batch |
| --- | --- | --- |
| Median elapsed, four sections | 17.3941ms | 4.9829ms |
| Median current-thread allocated bytes | 39928112 | 13500296 |
| Logical work | 390621 | 178386 |

Elapsed median decreases71.35%, allocation66.19%, logical work54.33%.
Batch samples range4.2382..13.0865ms; neither a worst-case wall-time guarantee
nor player frame-tail evidence. Native expansion still allocates13.50MB per
four-section batch and does per-height rock/source work. The old production
cold-halo preparation remains a separate hotspot; no planning or whole-game
speedup is inferred from this fixture.

## Final Regression And Artifact

- Exit0/2m49s/47 Gradle tasks,37 executed/10 up-to-date. Joint291806,
  native joint180519,manifest122428,cross-JVM24,source cubes1431038,evolved
  cubes990732,compiled rock columns60668. Actual wet archive2886 bytes and
  independently supplied live exterior remain necessary; not player-world reopen.
- Existing finite-water native151644,dry chunk12604012,dry storage46183664,
  native threaded light/origin/recount/region-I/O and client-light storage fixtures
  pass. Deliberate corrupt-origin negative errors and WMI/OSHI warnings remain
  in unedited logs; no actual world/renderer started.
- Internal product `build/libs/geolab-0.3.8-playtest.10.jar`:4216798 bytes,
  SHA256 `02f1ec43e9be763f65feeb99f1355500da56ae55f22a85eeb1b5af6f6695601a`.
  Independent readback matches native launch marker;24 joint/nested classes,
  zero QA companion/test payload. INTERNAL .10 metadata, NOT an installed release.
- Separate QA harness `build/qa-harness/geolab-materials-qa-1.jar` SHA256
  `2ecf08cd95ec45cde4c6725713abc1c15c35c9a2489f8cce8e35debd8b73bf29`.
- Legacy cold-halo9929.3768ms versus separate warm-native18.827ms is different
  work, NOT a speedup ratio. No new cold-planner controlled matrix was run.
- All build sessions terminated. No deployment, player-save edits, assets,
  launch/JVM/heap/pool changes, production-default enablement or Git publication.

## Source SHA256

Read during final broad run. No product/test/build source changes during it.

| Repo-relative path | SHA256 |
| --- | --- |
| src/main/java/com/geolab/worldgen/causal/CausalJointColumnQuery.java | 44786b34ec8d8602dd991390dff904c81c23b0cc4e1acd9e943080cf2628c928 |
| src/main/java/com/geolab/worldgen/causal/CausalJointNativeSection.java | 337bd656e0a09b9a619e6309668cedd5161ff5feda611f6c915a48f8cbc740e9 |
| src/test/java/com/geolab/worldgen/causal/CausalJointColumnQueryTest.java | 53be24dd771607db441ed21579cbc3985d507c8a8230db0f527401284fb5e3d7 |
| src/test/java/com/geolab/worldgen/causal/CausalRockManifestArchiveTest.java | 47e692c2d7352c3f007d13b4e91a6fea24462dccb208eee42f687ce7abd0e9ba |
| src/materialsQa/java/com/geolab/qa/materials/CausalJointNativeSectionProbe.java | 7191a3bb5f19a751351d180d9eb84a8232dafa1997a90baefc0ec11a42ffc24f |
| src/main/java/com/geolab/worldgen/causal/CausalRockManifestArchive.java | d841d3c3eb48d224a36bb0c5482fa260aabd4ed50ad1c6fb8c3291d7dfe7d4e4 |
| build.gradle | c154abdf9c875e6766aa471d353c291eca438f3798497d502614696dd305df00 |

## Acceptance Boundary

No production activation, actual ServerLevel/FULL/player-world reopen or renderer
flight test. Native storage/light fixtures are not proof of those gates.
200-250 complete visible fresh chunks/s, view32 sustained elytra/fireworks,
frame tails, long-range updates, retained heap and save-OOM remain unmet/unproven.
M0-M7/overall goal stay partial/active, not complete or blocked.
