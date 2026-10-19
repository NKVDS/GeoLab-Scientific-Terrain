# CSG-JOINT-SOURCE-20261017

Evidence for [joint source/native sections](../../../implementation/JOINT_SOURCE_NATIVE_SECTIONS_2026-10-17.md).
All logs were copied after their process terminated and SHA256-compared with
their original build files. Intermediate runs do not inherit final source hashes.

## Run History

| Log | Result / interpretation |
| --- | --- |
| joint-source-compile-20261017.log | Existing column/sediment/component regression passes before new joint test |
| joint-source-first-20261017.log | FAILED sliced-solid assertion: hardcoded1000..1499 excluded actual approximately1600m roof |
| joint-source-range-20261017.log | Original-triangle bounds fixed; FAILED because actual underwater FP air residue is negative |
| joint-source-raw-diagnostic-20261017.log | Same failure with coordinates/raw Cube: -35/1572/-46, air=-5.551115123125783E-17m3 |
| joint-source-refusal-20261017.log | Explicit numerical refusal covered; FAILED coverage fixture omitted actual pure-air interval |
| joint-source-interval-20261017.log | Correct pure-air coverage;206521 joint/39529 wet/19189 component checks pass;exit0/20s |
| joint-source-archive-20261017.log | Positive nonuniform packing;48674 sediment/122428 archive/24 separate-JVM checks;exit0/28s |
| joint-source-native-first-20261017.log | FAILED harness compile: nonexistent GeologicalFrame.undeformed helper; corrected to existing constructor |
| joint-source-native-constructor-20261017.log | FAILED expected boundary admission: flat finite rain reaches unclosed final exterior; no production relaxation |
| joint-source-native-finite-boundary-20261017.log | Explicit finite QA enclosure plus required no-wall negative;65687 native joint checks, existing native/storage/light fixtures pass;exit0/1m29s |
| joint-source-native-final-20261017.log | Final source, original-history native material oracle, per-lake negative check and absolute cost samples;exit0/3m3s,47 Gradle tasks |

## Raw SHA256

| Log | SHA256 |
| --- | --- |
| [joint-source-compile-20261017.log](joint-source-compile-20261017.log) | 8987675831bcf8c33088b885befcc844c619b5ec95feaab4e0bcd04d9a06c1be |
| [joint-source-first-20261017.log](joint-source-first-20261017.log) | 64f9e815a961ac6a411f3e60d8899f0efb655f7356b06239c65ee6b41c40376c |
| [joint-source-range-20261017.log](joint-source-range-20261017.log) | a9d01cf3a18f29e95108f23f9087e8ae83e49f586638977cf627ba8a2c9782b4 |
| [joint-source-raw-diagnostic-20261017.log](joint-source-raw-diagnostic-20261017.log) | 7f3b3fe02b2022c574147f2284afabfa5ae9cfb07e54fa7c2bd38afcf30ee813 |
| [joint-source-refusal-20261017.log](joint-source-refusal-20261017.log) | 0029e99b2012573dadb5bf0e3d811222a91c37be64a15a4c6fb57bd6201818f2 |
| [joint-source-interval-20261017.log](joint-source-interval-20261017.log) | 782b11ec7b29555977d548d6d0941272d98acacf619abe62007f0a7ea583fb5e |
| [joint-source-archive-20261017.log](joint-source-archive-20261017.log) | 21bc7deb17045bceaf6258c92386d2af9baccdddd784ac69fd3ed9d70e2dfdd6 |
| [joint-source-native-first-20261017.log](joint-source-native-first-20261017.log) | 86b5cd7e3b0bc5609fc8e4a9e2fdb2927783c8242390db8655a723159b4685d3 |
| [joint-source-native-constructor-20261017.log](joint-source-native-constructor-20261017.log) | 1c554e2fb1dbf6df80df8f725d56f418f9f10841eed00318ce912c4529c24ca0 |
| [joint-source-native-finite-boundary-20261017.log](joint-source-native-finite-boundary-20261017.log) | b178826803277ae2dac7a3cc9879318068a90ff4d86deef89f705170e555e0f6 |
| [joint-source-native-final-20261017.log](joint-source-native-final-20261017.log) | 81f4ef86bfc2704fbd293c841b250c3732d99786bbe7fa48f545b7c54fb4c21f |

## Final Evidence And Artifact

- Final47-task source epoch passes:206521 joint,48674 sediment,122428 manifest,
  24 independent-JVM,1431038 source-cube,990732 evolved-cube and60668 column checks.
  Actual2886-byte wet input;writer61584/read16296. Actual per-cell phases/source
  constraints/refusals/work compared, not just product IDs. Executable exterior
  remains independently supplied. No player-world reopen.
- Native joint65707 checks include cost-fixture completeness assertions. Eight
  sections/two palettes, two same-source rock/water sections. Binary NBT/native
  counts/cancellation/budgets/isolation pass. Finite-water native151644 and dry
  storage46183664/light/origin regressions pass. Existing deliberate corrupt
  attachment negative errors and WMI/OSHI warnings remain in unedited logs.
- Internal product `build/libs/geolab-0.3.8-playtest.10.jar` SHA256
  `0a65c855b3dbaff50c386c9fd91c6746d4ee9e263388a82877f20474328f130e`,
  4206977 bytes,20 new joint query/native/nested classes,zero QA/test payload.
  Separately read hash matches packaged native-launch marker. INTERNAL .10
  metadata only; NOT a new installed player release.
- Separate QA harness `build/qa-harness/geolab-materials-qa-1.jar` SHA256
  `7ee81da68555e26cad32a3ca11ea5634d352e740d4c5b4299ef57bd3a55d44ab`.

## Performance Problems

Absolute local measurements:two warmups/five samples for each section, joint
column preparation and native writes INCLUDED. History planning, native light,
FULL/network/client rendering and retained heap are EXCLUDED. All20 samples
are retained in the final log. These are not a controlled speedup comparison.

| Section Y | Content | Median ms | Median current-thread allocated bytes |
| --- | --- | --- | --- |
| 68 | Whole rock | 6.0427 | 11855640 |
| 100 | Rock/water | 4.0922 | 9508704 |
| 101 | Whole water | 4.3483 | 9364336 |
| 110 | Whole air | 3.7597 | 8829592 |

This per-cell source/preflight baseline is EXPENSIVE, including air sections.
It must not be enabled as a production full-height expander. Next optimization
needs shared per-chunk column preparation and proven whole-range execution,
without losing material/phase/constraint checks or hiding mixed cells. Thread
allocation is not retained heap or a save-OOM verdict. No proven frame benefit.

Legacy cold-halo10349.2747ms versus separate warm-native17.9648ms include
different work, NOT a speedup ratio.200-250 complete VISIBLE fresh chunks/s,
view32 sustained elytra/fireworks and frame/long-range/save-OOM gates remain
unmeasured/unaccepted. Overall M0-M7 goal remains active/incomplete, not blocked.

## Final Source SHA256

Read during final run; no code/build inputs changed before completion.

| Repo-relative path | SHA256 |
| --- | --- |
| build.gradle | c154abdf9c875e6766aa471d353c291eca438f3798497d502614696dd305df00 |
| src/main/java/com/geolab/worldgen/causal/CausalJointColumnQuery.java | 16aeaf886ab6c2e1278ddbaf9d64a15b27cbd0f811bf3c9c65d358155cb3263e |
| src/main/java/com/geolab/worldgen/causal/CausalJointNativeSection.java | 78ea21ebbf652c812c33f92d796030dc250e697f8507a3040e3ad70ba297560a |
| src/main/java/com/geolab/worldgen/causal/CausalRockEvolutionCompiler.java | 2261854f80f26cecb41a069cdd2be56a58dae45824aab4ad1d7197c2b47a4a93 |
| src/main/java/com/geolab/worldgen/causal/CausalRockWaterCompiler.java | 6153907c905efa12f8275a2372892d9ae375b21e0937c18e89936fed3b0f893f |
| src/main/java/com/geolab/worldgen/causal/CausalRockComponentCompiler.java | 5af652ed546fee3eb12b299f5c14cdec162e9fdb4f345560e1fc058071505e7b |
| src/main/java/com/geolab/worldgen/causal/CausalRockManifestArchive.java | d841d3c3eb48d224a36bb0c5482fa260aabd4ed50ad1c6fb8c3291d7dfe7d4e4 |
| src/main/java/com/geolab/worldgen/natural/SparseFinalSedimentQuery.java | b88b4f3dca854ce1f2726bbe467423b04d39df40967e45fe874c487b414fea1d |
| src/test/java/com/geolab/worldgen/causal/CausalJointColumnQueryTest.java | 55e60531ae4c4961b3cf4c91d06c854102cee76d74bcdf61ad95ecce5429eeba |
| src/test/java/com/geolab/worldgen/causal/CausalFinalSedimentQueryTest.java | 20483c8953b9e6fc7595b57259bb67c0ce36701aa0262a775e4d5f251eefe780 |
| src/test/java/com/geolab/worldgen/causal/CausalRockManifestArchiveTest.java | 2bd1e92eb689b686e83a4f9b4fee6037085cb9eb4b98e48e538bed0007b5d890 |
| src/materialsQa/java/com/geolab/qa/materials/CausalJointNativeSectionProbe.java | 49ce4ab165bb4d23b642507f4fb06f539a7ed1e34c586f9b9f826973793bb4c3 |
| src/materialsQa/java/com/geolab/qa/materials/MinecraftSectionStorageProbe.java | cc4feabd1750673da64acab07b19847c3ea6157623ecf8e31bd49d42c0aa46d4 |

No assets, installed JAR/player save, launcher/JVM/heap/pool, production default,
Git commit/push or desktop control changed. All invoked build handles terminated.
Final readback validates24 source/raw-log hashes and90 local links across four
documents; `git diff --check` passes. No Java/javaw process remains from these runs.
