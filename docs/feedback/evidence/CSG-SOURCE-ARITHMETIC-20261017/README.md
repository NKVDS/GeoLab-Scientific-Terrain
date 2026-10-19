# Exact Source Arithmetic Evidence

2026-10-17. Offline detached QA, not production activation.
[Proof, profiling scope, ineffective candidate, costs and open gates](../../../implementation/EXACT_SOURCE_ARITHMETIC_2026-10-17.md).

## Terminal Runs

| File | Scope / Result |
| --- | --- |
| [Series focused](reused-source-series-focused-20261017.log) | exit0,26s/6 tasks,236,386 kernel/4,054 source controls; no practical allocation gain |
| [Series and allocation profile](reused-source-series-profile-20261017.log) | exit0,21s/7 tasks,4,066 source controls,actual mixed-history sample,64-query JFR |
| [Raw allocation recording](source-integration-allocation-20261017.jfr) | 244,939 bytes; sampled allocation, not retained heap; earlier source epoch |
| [Reduction focused](reduced-source-arithmetic-focused-20261017.log) | exit0,27s/7 tasks,11,086 arithmetic/4,066 source/236,386 series controls |
| [Final broad](reduced-source-arithmetic-broad-final-20261017.log) | exit0,2m16s/65 tasks,4,157 reduced-source controls,4,955 stock checks,202 positive layers,FORMAT5/4/3/2 separate-JVM reconstruction |

Final session90297 terminal exit0. Source was frozen during final execution;
logs/JFR copied after completion and checked against originals. Earlier logs
are earlier source epochs, not repetitions under the final hash. Source hashes
below identify ONLY the final epoch; profile stack line numbers refer to the
earlier series-only code. Historical predecessor manifests are not rewritten.
No native/game process, assets download, JAR rebuild or deployment.

## Reproduction

Cached Java25/MC26.2/NeoForge26.2.0.76, serial offline from `build/v4-fixes`:

```powershell
.\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets `
  verifySparseSedimentReducedArithmetic verifyCausalReducedSourceArithmetic `
  verifySparseSedimentReusedSeries verifyCausalReusedSourceSeries `
  verifyCausalSedimentStockTrace verifyCausalSedimentStockTraceCrossJvm --console=plain
```

Final broad adds the predecessor occupancy final log's `^> Task :(verify\w+)$`
tasks; complete dependency/task list is in the final log. Optional profiling:
`profileCausalSourceIntegrationAllocation`. It records64 warmed compiled-
reference eight-distinct queries via JFR APIs, not launcher/JVM arguments.
The fixed recording path is a local diagnostic; archived recording is immutable.
Warnings and outlier timing samples remain in raw logs.

## Final Source SHA256

Dirty source epoch, not a Git commit or installed artifact.

| Path | SHA256 |
| --- | --- |
| [SparseSedimentSlabIntegrator.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseSedimentSlabIntegrator.java) | `5ec1ac88b5bb6afc59f8f06482b690afed57c93f37de506266e166755bc2e933` |
| [SparseSpatialSedimentStratigraphy.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseSpatialSedimentStratigraphy.java) | `439b1aa7771be01f3c1e80066ee57f0133221037c970741bf8530c27c34eb838` |
| [CausalExactSpatialJointColumnQuery.java](../../../../src/main/java/com/geolab/worldgen/causal/CausalExactSpatialJointColumnQuery.java) | `b0c557a19887c012093822692d8ee173910576864276201066a44dd96a13f8f8` |
| [CausalRockComponentCompiler.java](../../../../src/main/java/com/geolab/worldgen/causal/CausalRockComponentCompiler.java) | `8109bbca1f035a79443ee7d10647dacf3a3d1d07f496f7078df02d81d4950b92` |
| [SparseSedimentReusedSeriesTest.java](../../../../src/test/java/com/geolab/worldgen/natural/SparseSedimentReusedSeriesTest.java) | `35443e1d1435438b4ec67db6557c26e776dfe3c04502412fc16b0eb18f9b3ceb` |
| [SparseSedimentReducedArithmeticTest.java](../../../../src/test/java/com/geolab/worldgen/natural/SparseSedimentReducedArithmeticTest.java) | `ab3c010e975280e4179c3eca00e4e3d9b794a4095e54cd2ac87d9eff4daf4974` |
| [CausalReusedSourceSeriesTest.java](../../../../src/test/java/com/geolab/worldgen/causal/CausalReusedSourceSeriesTest.java) | `9618ec391f1927a2f7f69467b3026de770f989b5b2896aef8a964b705d43357a` |
| [CausalSedimentStockTraceTest.java](../../../../src/test/java/com/geolab/worldgen/causal/CausalSedimentStockTraceTest.java) | `58f0f307fe2db0f4da7971b9cbbc33b5a8c4d7cd326f6f520cf466ffb9f97c24` |
| [build.gradle](../../../../build.gradle) | `257f742fa78de1849fd890cf4200de553df1730b17d7834cd4bc5e20a5e314f6` |

## Log / Recording SHA256

| Path | SHA256 |
| --- | --- |
| [reused-source-series-focused-20261017.log](reused-source-series-focused-20261017.log) | `9f8976a633e48b9616f3af3a017445982000b1849b1e6bbdea5bd2e2ef197836` |
| [reused-source-series-profile-20261017.log](reused-source-series-profile-20261017.log) | `56af90ad4f858deed038cc7d81109c373f42302495c94701d4daa4f44ea83d19` |
| [source-integration-allocation-20261017.jfr](source-integration-allocation-20261017.jfr) | `49aa7370e7ff9952cf0ed97c5daab006080c36009d1b5e1bc3308d94a566896e` |
| [reduced-source-arithmetic-focused-20261017.log](reduced-source-arithmetic-focused-20261017.log) | `217ace19e6914ed2b14399e6598cb9a4ff426fa149d0d4d3edd84a140c7f88aa` |
| [reduced-source-arithmetic-broad-final-20261017.log](reduced-source-arithmetic-broad-final-20261017.log) | `c5d1a67a578ece61c92cbcff7981c12972c66e35c29458a2eed56880784a18e1` |

Paired results are workload-local, no native/light/FULL/client/retained-heap
or complete-visible-chunk claim. M0-M7 and persistent migration goal remain
partial/ACTIVE. Internal playtest.10 JAR remains unchanged.
