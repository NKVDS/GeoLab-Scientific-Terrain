# Source Occupancy Alignment Evidence

2026-10-17. Detached offline QA; no production activation.
[Construction, controls, actual mismatches and costs](../../../implementation/SOURCE_OCCUPANCY_ALIGNMENT_2026-10-17.md).

## Terminal Runs

| Log | Result |
| --- | --- |
| [Compile](source-occupancy-alignment-compile-20261017.log) | exit0,19s/4 tasks |
| [Focused](source-occupancy-alignment-focused-20261017.log) | exit0,26s/8 tasks,82 kernel/2,866 alignment checks |
| [Controls](source-occupancy-alignment-controls-20261017.log) | exit0,21s/6 tasks,85 kernel/2,916 alignment checks |
| [Cross-JVM rebuild](source-occupancy-alignment-rebuild-20261017.log) | exit0,25s/9 tasks,85 kernel/2,917 alignment/4,907 stock checks |
| [Final broad](source-occupancy-alignment-broad-final-20261017.log) | exit0,2m3s/61 tasks,85 kernel/2,918 alignment checks |

Final session78407 exited0. No source edits during final execution. Logs
copied after terminal completion and SHA256 checked against originals.
Earlier logs are earlier source epochs; predecessor manifests remain unchanged.
No Minecraft assets downloaded, no client/server/native/live-world probe.

## Reproduction

Cached Java25/MC26.2/NeoForge26.2.0.76, serial offline from `build/v4-fixes`:

```powershell
.\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets `
  verifySparseContactDisplacement verifyCausalSourceOccupancyAlignment `
  verifyCausalSedimentStockTrace verifyCausalSedimentStockTraceCrossJvm --console=plain
```

For the final broad set, use the predecessor compiled-source final log's
`^> Task :(verify\w+)$` tasks plus both new tasks. The final log records all
61 executed/dependency tasks. Deprecation warnings are preserved.

## Source SHA256

Hashes identify a dirty source epoch, not a commit or installed artifact.

| Path | SHA256 |
| --- | --- |
| [SparseSedimentSlabIntegrator.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseSedimentSlabIntegrator.java) | `c684928bba5b4012f9e7b6e9fd5fc8b4df693ad5d32a8e6a310f6335c60a26cd` |
| [SparseSpatialSedimentStratigraphy.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseSpatialSedimentStratigraphy.java) | `a72c3336be4fd2b07b8720e33c75f736df8fa90ef1886531153f03f7614dffa4` |
| [CausalExactSpatialJointColumnQuery.java](../../../../src/main/java/com/geolab/worldgen/causal/CausalExactSpatialJointColumnQuery.java) | `ae4d1791d9ac11d7a4400855a4aad675946f7a7c8da730988b1873009e750516` |
| [CausalRockComponentCompiler.java](../../../../src/main/java/com/geolab/worldgen/causal/CausalRockComponentCompiler.java) | `fa89cd9326d5516a2c77b2a182dae58a44f54488dad3223474a99fab57aaaf0d` |
| [SparseContactDisplacementTest.java](../../../../src/test/java/com/geolab/worldgen/natural/SparseContactDisplacementTest.java) | `d337e00edd24a51ca3fa6d6f7c16fb3a3e7a58cbf6619540d698d66f43122f68` |
| [CausalSourceOccupancyAlignmentTest.java](../../../../src/test/java/com/geolab/worldgen/causal/CausalSourceOccupancyAlignmentTest.java) | `d8521d96040891eaaeae7e114ce4edb90a027987fcb278c0099e944d34c1df7e` |
| [CausalSedimentStockTraceTest.java](../../../../src/test/java/com/geolab/worldgen/causal/CausalSedimentStockTraceTest.java) | `814c09b6a780ab1e435b74f472ad7287cebdf65e66471e22776f1dab4dadfbf0` |
| [build.gradle](../../../../build.gradle) | `6a4c87a9aa5911e037f65582feb4ca4f357d4db4956caee286eeb0727a41d8db` |

## Log SHA256

| Path | SHA256 |
| --- | --- |
| [source-occupancy-alignment-compile-20261017.log](source-occupancy-alignment-compile-20261017.log) | `a984e02e0c17de519825189a431d0e6a6a305c5af9f1267c84d3f442a7939c20` |
| [source-occupancy-alignment-focused-20261017.log](source-occupancy-alignment-focused-20261017.log) | `806fa3c0f3f01c9aeab2e142aa60b92714c72124ae77e8fb212f0e1217dedf8c` |
| [source-occupancy-alignment-controls-20261017.log](source-occupancy-alignment-controls-20261017.log) | `e83a610d30b9b279d04e98f7a9aa0ad1f5226e163d56b0ddcd3e968c14d9cd3b` |
| [source-occupancy-alignment-rebuild-20261017.log](source-occupancy-alignment-rebuild-20261017.log) | `7596a9124252363f22345df07cf28ec11506ffc9eadfc9d97dc9c4784be12f4a` |
| [source-occupancy-alignment-broad-final-20261017.log](source-occupancy-alignment-broad-final-20261017.log) | `60d83c0aa2b55ce120d98f3e4f759c07cb42fdb923e9a4d0f69cf9fa0abf6667` |
