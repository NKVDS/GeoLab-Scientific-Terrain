# Finite Water Voxel/Native-Layer Evidence

2026-10-17. [Scope, ownership, model limits and remaining gates](../../../implementation/FINITE_WATER_VOXEL_NATIVE_LAYER_2026-10-17.md).
Ten original build logs were copied byte-for-byte from build/ and independently
SHA256-compared. Failures are retained below. These are isolated finite-PL and
native state/count/NBT fixtures, NOT a complete wet chunk, production activation,
ServerLevel/FULL/world reopen, post-tick water mass or visible throughput evidence.

## Runs

| Log | Outcome and scope | SHA256 |
| --- | --- | --- |
| [voxel initial](final-water-voxel-initial-20261017.log) | FAIL: test constructed invalid Bounds before compiler entry | `f2dc7d0ac8c79b24c19d86ccefce3be5c26e29a1f21f7d9fcbbede7a5d829a16` |
| [voxel contracts](final-water-voxel-contracts-20261017.log) | PASS:107 voxel,182 hydrology,119164 scalar,1250735 index checks; earlier narrower matrix | `206a54cc48c728f5383f0639f8ee028ce70bd0e30ce99520be60ef9e8fa72c11` |
| [native initial](final-water-native-first-20261017.log) | FAIL: historical port/context boundary contract mismatch in new fixture; before native-water writes | `1715b863aea375a3690902f907dabdc1ff49faff18b40f4b7aa368ae4056d45b` |
| [native corrected](final-water-native-contract-corrected-20261017.log) | PASS:151636 initial native assertions plus existing native suite;1m36s/10 tasks | `be537209e3deda122810b9396f0b79781fcb862e312166127841549a536ff905` |
| [changed bed](final-water-changed-bed-partition-20261017.log) | PASS:13577 rock/water checks including16-chunk partition and independent clip;21s/5 tasks | `d134a6193683d1ba6aa3df9b63612d414dc27e607877f95af7cdb1c2cc91acbf` |
| [spatial initial](final-water-spatial-matrix-20261017.log) | FAIL: independent fixture formula omitted2/2 rim triangle contribution | `24be1160d121261190e54decaf579484371eb4133e476c3de0663562000816e0` |
| [spatial corrected formula](final-water-spatial-matrix-corrected-20261017.log) | FAIL: natural-height validation correctly refuses native-minimum geological input | `aa5348711f1a6cbf0be982d2676db66629452dfe20c1086c8187c9be2587395a` |
| [spatial natural envelope](final-water-spatial-matrix-natural-envelope-20261017.log) | PASS:186 voxel and13577 changed-bed checks;22s/6 tasks | `8d89a1d648577649bfcae6b61d8dd773516f0f47ae931e2ea423ae53b89aa177` |
| [natural/native matrix](final-water-natural-native-matrix-20261017.log) | PASS:102621 support checks including54 independently clipped real footprints;186 voxel/13577 rock-water/151644 native plus old native suite;1m42s/14 tasks | `14e400f2852ec26d8382e60cac2afcacd8f8285d2b51f1cbd23b794d17f1f7e7` |
| [final broad](final-water-voxel-native-broad-20261017.log) | PASS:exit0/2m58s/37 tasks;27 executed,10 up-to-date | `a8a307bc85fc1d05e27e7a658f31d991d8acb89d3ab9657744898db01734fba6` |

Final broad task set: verifyCausalFixedBedSupport, verifyCausalFixedBedRunoffHistory,
verifyCausalFixedBedGeometry, verifyCausalFixedBedCatchments, verifyCausalRockWater,
verifyCausalRockComponent, verifyCausalRockEvolution, verifyCausalDryDeclarationArchive,
verifyCausalRockManifestArchive, verifyCausalDryProgram, verifyCausalWetProgram,
verifySparseRockProvenance, verifySparseFinalHydrology, verifySparseFinalHydrologyScalar,
verifySparseFinalWaterTransfer, verifySparseFinalWaterVoxelPlan, verifySparseLandscapeEvolution,
verifySparseProcessChronology, verifySparseHistoryReconstruction, verifySparseHistoryReconstructionWork,
verifySparseHistorySpatialIndex, verifyNaturalSparseParentPlan, verifySparseNativeRealization,
verifyArchitectureContracts, verifyPlanningWorkGraph, verifyPlanningCancellation,
verifySparseFinalWaterNativeLayer, plus their compilation/packaging/FML dependencies.

Every run used the existing cached Gradle9.2.1, `.gradle-local-5`, Java25,
MC26.2/NeoForge26.2.0.76 and these flags:

```text
--offline --no-daemon --no-configuration-cache --no-problems-report
-g .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets
```

Nonfatal OSHI/WMI/Perflib diagnostics are system-info failures; no registry or
system repair was attempted. The invalid-origin deserialize errors in the
passing native suite are intentional existing negative tests. No live world
or graphical client was started; the dry fixture does use native async region
IO/close/reopen, not a complete ServerLevel/player-world reopen.

## Source And Artifacts

These hashes identify the final tested dirty source, not a committed revision.
Main files are under `src/main/java/com/geolab/worldgen/`; tests use the same
relative packages under `src/test/java/`, and probes use `src/materialsQa/java/`.

| File | SHA256 |
| --- | --- |
| `natural/SparseHistoryReconstruction.java` | `2664fee8c55f6b5196c17edca23fd4e8d27140fce5fb58f3ba89ae493624abc7` |
| `natural/SparseFinalHydrology.java` | `e166be23081fe6829f222b3361c76e7519f1599eb2c317f46bf454f99a476b94` |
| `natural/SparseFinalWaterVoxelPlan.java` | `9d0055d370e4ee6713e81c9ab9e3bdb56d40cf72720542b317145332d99002d4` |
| `natural/SparseFinalWaterNativeLayer.java` | `07be927e733785196155bf2d1fea853c15a8aa0ff2cc0cb5f1ae466d3aea8d98` |
| `causal/CausalRockWaterCompiler.java` | `9c7c07a399184a19c53be9049da5a49d0ee52f0ebccfcb4906013d13bae542dd` |
| `natural/SparseFinalWaterVoxelPlanTest.java` | `4fb67793e92e1602eb25b9a0c10b4918fb705ceefff245bc2e8e96682079e9e0` |
| `causal/CausalRockWaterTest.java` | `0e584151d062af2dc76d3309a23d35d137bd04c7aeb9bf8141d05b803ac935a6` |
| `causal/CausalFixedBedSupportTest.java` | `dceedd3eb30af1a4db8295fbe3f4c7096251211a6b575a595c04196b9444a0ae` |
| `com/geolab/qa/materials/FinalWaterNativeLayerProbe.java` | `ddb6c38682656f1e3f03163315820b44ee324e8f133fd095da1ed676a9374c71` |
| `com/geolab/qa/materials/MinecraftSectionStorageProbe.java` | `6e9baebdc7057b94dfd61e0b39b868859b46e45afbe669e2852eb99175930ac1` |
| `build.gradle` | `92e605d767847b337626903a94413ad4d641e4f4333a34f9b75d89e2b5fa594d` |

Internal product `build/libs/geolab-0.3.8-playtest.10.jar`:
`3ff6b6b3d938c714cb31233ede1f647d9ca640672299c720e4b8d4715227a3da`.
Native launch marker agrees with independently hashed current bytes. ZIP
inspection finds12 new water-intent/native product/nested classes and ZERO
QA/test companion payload. The separate harness is
`build/qa-harness/geolab-materials-qa-1.jar`:
`5d3eae27e6f1b94628e6ff1412156fc0ca9eb8ebadb410c8742fa427350c31d1`.
An initial readback used the incorrect build/libs harness path; it did not
modify anything, and the actual task-defined qa-harness artifact was located
and read instead. Neither artifact was deployed to the player's instance.

The product still carries historical `.10` metadata. This is an internal dirty
working build, not a new immutable player release or a report that installed
playtest.10 has been retested. Player saves, launcher/JVM/heap/pool configuration,
assets, Git history and desktop state were not modified.

## Performance Scope

This increment has NO controlled whole-planner/visible-client speed comparison.
Final reused old-engine diagnostic: cold halo8603.1484ms versus a distinct
warm-native observation15.1252ms. Different included work prohibits their ratio;
cross-run fluctuations must not be attributed to new footprint/native QA code.
Current finite-water footprint accounting and conservative native writes are
not a production speedup. Retained heap, flight/frame tails, water ticks,
long-range updates and save OOM remain untested. The200-250 complete visible
fresh chunks/s target and overall M0-M7 migration remain unmet/incomplete.
