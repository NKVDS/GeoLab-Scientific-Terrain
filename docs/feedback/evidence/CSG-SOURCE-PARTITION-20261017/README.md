# Contiguous Source Partition Evidence

2026-10-17. Offline detached QA, not production activation.
[Contracts, exact balances, fused execution, costs and remaining gates](../../../implementation/CONTIGUOUS_SOURCE_PARTITION_2026-10-17.md).

## Terminal Runs

| File | Scope / Result |
| --- | --- |
| [Initial partition](source-partition-focused-20261017.log) | exit0,22s/5 tasks;22,391 checks; before component/alignment/joint additions |
| [Component negative fixture failure](source-partition-component-20261017.log) | exit1,19s; legacy particle path exhausted its existing allowance BEFORE the capability assertion; not a partition result |
| [Corrected component control](source-partition-component-fixed-20261017.log) | exit0,21s/6 tasks;22,398 partition checks; nonspatial stratified capability control, no allowance enlargement |
| [Initial fused joint](source-partition-joint-focused-20261017.log) | exit0,31s/6 tasks;35,470 checks; earlier source epoch |
| [Final focused/cross-JVM](source-partition-joint-crossjvm-20261017.log) | exit0,29s/7 tasks;35,593 checks; FORMAT5 independently reconstructs three partitioned windows |
| [Final broad](source-partition-broad-final-20261017.log) | exit0,2m15s/66 tasks;35,593 partition/join,4,969 stock checks/202 positive layers; FORMAT5/4/3/2 cross-JVM |

Final session38107 terminal exit0. Source was frozen during final execution;
all six raw logs copied after completion and SHA256 compared to originals.
Earlier logs identify earlier implementation epochs, NOT repeated executions
of the final source. Initial sandbox wrapper-lock denial was followed by
approved access to the existing Gradle cache; all runs stayed offline.
Old evidence manifests/hashes are historical and were not rewritten.

## Reproduction

Cached Java25/MC26.2/NeoForge26.2.0.76, serial from `build/v4-fixes`:

```powershell
.\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets `
  verifyCausalSedimentSourcePartition verifyCausalSedimentStockTrace `
  verifyCausalSedimentStockTraceCrossJvm --console=plain
```

Broad regression adds all `^> Task :(verify\w+)$` tasks from predecessor
`CSG-SOURCE-ARITHMETIC-20261017/reduced-source-arithmetic-broad-final-20261017.log`.
The complete executed task sequence and warnings are retained in the final log.
No client assets, native/game process, JAR rebuild, deployment, player-save,
launcher/JVM/heap/pool or production-default changes.

## Final Source SHA256

Dirty source epoch, not a Git commit or installed artifact.

| Path | SHA256 |
| --- | --- |
| [SparseSedimentSourcePartition.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseSedimentSourcePartition.java) | `6fb69c5222d921f4ac07584224c99bc351ff0d27dec5041ab7f5359f64d1b96b` |
| [CausalExactSpatialJointColumnQuery.java](../../../../src/main/java/com/geolab/worldgen/causal/CausalExactSpatialJointColumnQuery.java) | `b3f2f8d8d7db8f4d1dca3fdad86132fff82d89f46a56a26fe03a7e11fc6967c6` |
| [CausalRockComponentCompiler.java](../../../../src/main/java/com/geolab/worldgen/causal/CausalRockComponentCompiler.java) | `55882f3e3b26a9b6e05384c23fd434fce4c85e166d280186971703b073711d15` |
| [CausalSedimentSourcePartitionTest.java](../../../../src/test/java/com/geolab/worldgen/causal/CausalSedimentSourcePartitionTest.java) | `c5a70b1fc2c645684353b208d2cf4a57f07775628107624f045dc540950c8ae0` |
| [CausalSedimentStockTraceTest.java](../../../../src/test/java/com/geolab/worldgen/causal/CausalSedimentStockTraceTest.java) | `85c690d294a0fc1e4069460ee78a6732966468c2faf19acfcc15da4931a6640c` |
| [build.gradle](../../../../build.gradle) | `7501b377a6cfb572d19c494361d058107198e3b8a56c346193f472fcd7dc4a01` |
| [SparseSpatialSedimentStratigraphy.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseSpatialSedimentStratigraphy.java) | `439b1aa7771be01f3c1e80066ee57f0133221037c970741bf8530c27c34eb838` |
| [SparseSedimentSlabIntegrator.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseSedimentSlabIntegrator.java) | `5ec1ac88b5bb6afc59f8f06482b690afed57c93f37de506266e166755bc2e933` |
| [SparseCertifiedPhaseColumnPlan.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseCertifiedPhaseColumnPlan.java) | `92e9c6c54815c5d10ba3f8a8ce8f32760d842f4d32298990d41fdc7b0a9c2b4c` |

## Log SHA256

| Path | SHA256 |
| --- | --- |
| [source-partition-focused-20261017.log](source-partition-focused-20261017.log) | `60c8dd6471b5e7bb54610502173af476e85d07b24850ec89fcaf9382789ee38f` |
| [source-partition-component-20261017.log](source-partition-component-20261017.log) | `86bddcffcdb0de9b3929b71f7184b1d9a1faea83e047ed57b65127013d2c3bea` |
| [source-partition-component-fixed-20261017.log](source-partition-component-fixed-20261017.log) | `7b13145a7c383a1b2c8a45b7209a2ff94569072f8485df74453050a03d33f2c1` |
| [source-partition-joint-focused-20261017.log](source-partition-joint-focused-20261017.log) | `ace8db208f0694894573e715eed8994774a19a95ce61e7edc971b5efec53a47c` |
| [source-partition-joint-crossjvm-20261017.log](source-partition-joint-crossjvm-20261017.log) | `a0aef4ac1fa1e9727ed460ab21e1916ae6a44db9b522c459d7a79dd5c02d9dc6` |
| [source-partition-broad-final-20261017.log](source-partition-broad-final-20261017.log) | `26353facb10a1238240a6e1c2dd0ef24f1e0123086b3f557641537009c50991e` |

Same-JVM10-cell separate/fused medians56.70405/30.29805ms and
39,017,344/22,337,856 current-thread bytes. Eight-cell standalone partition
median8.85015ms/11,036,600 bytes, work104,306. All raw arrays retained.
No native/light/FULL/client/retained-heap or complete-visible-chunk claim.
M0-M7 and persistent migration goal remain PARTIAL/ACTIVE. Internal playtest.10
JAR unchanged `9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.
