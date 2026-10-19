# Compiled Source Column Evidence

2026-10-17, Asia/Shanghai. Offline detached QA; no production activation.
[Proof, controls, limitations and workload medians](../../../implementation/COMPILED_SOURCE_COLUMNS_2026-10-17.md).

## Source Epochs

| Log | Result |
| --- | --- |
| [Initial compile](compiled-source-columns-compile-20261017.log) | Passed19s/4 tasks, before new tests |
| [First focused](compiled-source-columns-focused-20261017.log) | FAILED24s/6 tasks: test used non-value rock Properties equality;391 kernel checks had passed |
| [Corrected comparison](compiled-source-columns-focused-r2-20261017.log) | Passed17s/6 tasks;4,217 compiled checks; eager single-slab allocation/work overhead measured |
| [Demand-scoped reuse](compiled-source-columns-demand-20261017.log) | Passed24s/6 tasks;4,503 compiled checks, four old-work-refused requests now independently checked complete |
| [Final broad](compiled-source-columns-broad-final-20261017.log) | Passed2m/59 tasks;391 kernel/4,507 compiled-source checks; previous regressions and FORMAT5/4/3/2 cross-JVM rebuilds |

Every process is terminal. Final session65764 exited0; no source edits during
its execution. Logs copied only after completion; source/copy SHA256 verified.
The test equality correction did NOT change production or relax policy. Later
demand changes remove unused single-slab setup and repeat observations, not
scientific checks or accuracy. Historical manifests remain historical.

Actual mixed-history reference still has four `SPATIAL_WORK_EXHAUSTED` batches;
the explicit compiled source path completes them with SAME4M total allowance.
Each newly completed cell matches an independent original single-cell query.
Neither route is a native/full-world or natural cross-domain closure test.

## Reproduction

From `build/v4-fixes`, cached Java25/MC26.2/NeoForge26.2.0.76, serial offline:

```powershell
.\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets `
  verifySparseSedimentCompiledColumns verifyCausalCompiledSourceColumns `
  verifySparseSedimentSlabIntegral verifyCausalExactSpatialJointColumn `
  verifyCausalPreparedSourceMoments verifyCausalSedimentStockTrace --console=plain
```

The final log lists all59 task executions/dependencies. Additional broad tasks
are the predecessor [pure-range final log](../CSG-PURE-RANGES-20261017/exact-pure-ranges-broad-final-20261017.log)'s
`verify*` tasks plus the two new tasks. No assets/client/server/native probe or
launcher tasks ran. Deprecation warnings remain visible.

## Final Source SHA256

Hashes identify this dirty workspace source epoch, NOT a commit or installed JAR.

| Path | SHA256 |
| --- | --- |
| [SparseSedimentSlabIntegrator.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseSedimentSlabIntegrator.java) | `5260368d21ce973d982053c0e046e1b89afd187d9d71229bba1b0fae43920ee4` |
| [SparseSpatialSedimentStratigraphy.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseSpatialSedimentStratigraphy.java) | `4574496e0dd4f01c4944503b57140d02229cea429f5df56658c3c2ef07b09c36` |
| [CausalExactSpatialJointColumnQuery.java](../../../../src/main/java/com/geolab/worldgen/causal/CausalExactSpatialJointColumnQuery.java) | `eb216530f0665f3d7392b0ce54fd64105e7afbf0304c836ae8f9e4b2db1cb66e` |
| [CausalRockComponentCompiler.java](../../../../src/main/java/com/geolab/worldgen/causal/CausalRockComponentCompiler.java) | `2419a0eb11e78e0b045d560de4812f1b86719a86a32715ba58ee4a0db7e0fbfc` |
| [SparseSedimentCompiledColumnTest.java](../../../../src/test/java/com/geolab/worldgen/natural/SparseSedimentCompiledColumnTest.java) | `2d5cfe27b9143b39619859718363bafc178fdda0c88efbacd264f9bf453fb0d7` |
| [CausalCompiledSourceColumnTest.java](../../../../src/test/java/com/geolab/worldgen/causal/CausalCompiledSourceColumnTest.java) | `06f4a3a3e8cd53b41c607030da5cc02d69c2c78abb261799f7624bd02a22b497` |
| [CausalPreparedSourceMomentTest.java](../../../../src/test/java/com/geolab/worldgen/causal/CausalPreparedSourceMomentTest.java) | `1f65a32231d9589a3b6730f243abf2718209f1a4b69f9699a1be95bbafd9f237` |
| [CausalExactSpatialJointColumnQueryTest.java](../../../../src/test/java/com/geolab/worldgen/causal/CausalExactSpatialJointColumnQueryTest.java) | `7f99156b4933123c5a1d5337f30788e50633b5930ef95fb0c30add95d69a6ae6` |
| [build.gradle](../../../../build.gradle) | `b5409c9ae3f5c393b43a15605e6dc75cde31ebfb1696956c6853555a5e685ebb` |

## Log SHA256

| Path | SHA256 |
| --- | --- |
| [compiled-source-columns-compile-20261017.log](compiled-source-columns-compile-20261017.log) | `a984e02e0c17de519825189a431d0e6a6a305c5af9f1267c84d3f442a7939c20` |
| [compiled-source-columns-focused-20261017.log](compiled-source-columns-focused-20261017.log) | `27f70b32d2f1e07fba25e90d4d5c2352f6aa57f85123945ba4967f438461f493` |
| [compiled-source-columns-focused-r2-20261017.log](compiled-source-columns-focused-r2-20261017.log) | `4e1f37c5bf3f32345cc13da443a1e71223ea8cf286b5dbf940eb0b7e724442ee` |
| [compiled-source-columns-demand-20261017.log](compiled-source-columns-demand-20261017.log) | `da3d4026c65cff5d89aea9f803f7b5dc870486132382c2404fa84bd06eea2070` |
| [compiled-source-columns-broad-final-20261017.log](compiled-source-columns-broad-final-20261017.log) | `cf785c7e90573bdf2a5cab900c5e02a9b78e19790be5e48dc834c00aaf1fc8fd` |

Single-slab requests use exactly the reference path; identical work/bytes are
not evidence of a speedup. Distinct slabs have only modest allocation savings;
the repeated-height case is not representative distinct-voxel throughput.
See the implementation document for same-JVM alternating medians and all open
source/science/native/lifecycle/gameplay/performance gates. Overall goal ACTIVE.
