# Proved Pure-Range Evidence

2026-10-17 18:58 +08:00. Offline detached QA; no production activation.
[Proof, numerical contract and cost limits](../../../implementation/CERTIFIED_PHASE_PURE_RANGES_2026-10-17.md).

## Completed Source Epochs

| Log | Result / coverage |
| --- | --- |
| [Focused implementation](exact-pure-ranges-focused-20261017.log) | Passed29s/7 tasks;1,919 range checks; original phase and exact source join retained |
| [Additional guards](exact-pure-ranges-controls-20261017.log) | Passed17s/7 tasks;2,096 range checks, explicit full-water mixed-ID/dry and zero-area tangent synthetic negatives |
| [Final broad source](exact-pure-ranges-broad-final-20261017.log) | Passed1m47s/57 tasks; current source hashes below; complete prior regressions plus new range task |

All three processes exited0 and are terminal; final session86689. No source was
edited during its final run. Logs were copied after completion; source/copy
SHA256 equality checked. No source threshold, width/bit/depth/term constraint,
input/candidate cap or work allowance was enlarged to obtain success.

Final source:2,096 pure-range,51,371 exact-phase,73,153 raw-phase and6,863
exact-source-join checks. Exact-join assertion count changes with the smaller
immutable output ownership graph, not missing source scenarios. Six original
multiepoch positive cells include one actually mixed-density cell; four source
requests still exhaust the original allowance. Source moments/preparation,
202-layer stock/tiny positive layers, kernel/spatial/index/work tests, shared
dry/wet/rock/water/provenance/contracts/graph/cancellation and FORMAT5/4/3/2
independent-JVM rebuilds remain. These counts are NOT chunk throughput.

Synthetic-kernel mixed-lake/dry/tangent fixtures exercise the numerical proof
guards directly through test-only reflection. They are clearly NOT accepted
hydraulic/natural history. Separate accepted finite-lake, independent analytic
phase and actual source-history tests retain their own evidence scope.

## Performance

Final same-JVM4 warmup/8 alternating pairs, ONE precompiled inclined finite-
water footprint, all8192 native-height exact records equal:

```text
old exact contact:  median19.39435ms / 82,662,184 thread bytes / work431,743
proved + fallback: median 1.16590ms /  3,136,624 thread bytes / work 46,715
```

About93.99% less time/96.21% less allocation/89.18% less logical work in THIS
phase-only workload. It excludes Plan compilation/history/source integration,
native/light/FULL/send/client/render, retained memory/GC/frame tails and save.
Do not infer complete visible chunks/s or multiply gains across source epochs.

The actual four-height phase/SOURCE join remains4.5049ms/9,516,528 thread bytes/
work50,965; it is not a paired comparison to an earlier source epoch. The mixed-
heavy eight-height exact phase test still allocates1,463,992 bytes vs24,200 raw
bytes, despite pure intervals. Exact interface proof/source integration remain
production blockers, not an achieved200-250 complete interactive visible fresh
chunks/s result.

## Reproduction

From `build/v4-fixes`, serial cached Java25/MC26.2, offline:

```powershell
.\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets `
  verifySparseCertifiedPhasePureRanges verifySparseCertifiedPhaseColumnPlan `
  verifyCausalExactSpatialJointColumn --console=plain
```

The final log lists all additional task and archive-writer dependencies.
Deprecation warnings are preserved. No assets, client/server/native probe,
launcher or installed-artifact task ran.

## Final Source SHA256

Hashes describe this dirty-workspace epoch, not a commit or installed artifact.
Predecessor manifests stay historical; their old source hashes are not expected
to match source files changed by this increment.

| Path | SHA256 |
| --- | --- |
| [SparseCertifiedPhaseColumnPlan.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseCertifiedPhaseColumnPlan.java) | `92e9c6c54815c5d10ba3f8a8ce8f32760d842f4d32298990d41fdc7b0a9c2b4c` |
| [SparseCertifiedPhasePureRangesTest.java](../../../../src/test/java/com/geolab/worldgen/natural/SparseCertifiedPhasePureRangesTest.java) | `119aba8b9fb72bc4f66871aa8cde12041f85275bd2e57d2e9bbc2d73a66acdb3` |
| [SparseCertifiedPhaseColumnPlanTest.java](../../../../src/test/java/com/geolab/worldgen/natural/SparseCertifiedPhaseColumnPlanTest.java) | `5432595042b11555a9a35551ea2abf79a10019cce1337f34d159953d8f4b32fe` |
| [ExactRational.java](../../../../src/main/java/com/geolab/worldgen/natural/ExactRational.java) | `194036b7e7e246d75bb7fd38392542a95b4b7b52f839be6a4db1f3756facb624` |
| [SparseSpatialSedimentStratigraphy.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseSpatialSedimentStratigraphy.java) | `08d54b8a1455848c1f3aca3c382363c5e6d69e9c2b7082d676e27dc1718b727e` |
| [CausalExactSpatialJointColumnQuery.java](../../../../src/main/java/com/geolab/worldgen/causal/CausalExactSpatialJointColumnQuery.java) | `337c9f9225bc6b8488914c030663fc4cee1c0d781a4c62d346a229b1d33c0d2a` |
| [CausalExactSpatialJointColumnQueryTest.java](../../../../src/test/java/com/geolab/worldgen/causal/CausalExactSpatialJointColumnQueryTest.java) | `c22836e9f3fd80e8858dfc6c9449b48c2fb5964c98984304c9b6a703cbbb53b2` |
| [build.gradle](../../../../build.gradle) | `45123821e22ce3954a840b2347a5c4893c5b93f3da2c6babf720d04abebe77a8` |

## Archived Log SHA256

| Path | SHA256 |
| --- | --- |
| [exact-pure-ranges-focused-20261017.log](exact-pure-ranges-focused-20261017.log) | `ec6fadb4993d9c48877992af01c5d28676eb16778745852d97b41ee92e784bb1` |
| [exact-pure-ranges-controls-20261017.log](exact-pure-ranges-controls-20261017.log) | `3af337346600f184a17cb7154da3ccd954d2c51434a1ee1dbc1b703af1cbbc6f` |
| [exact-pure-ranges-broad-final-20261017.log](exact-pure-ranges-broad-final-20261017.log) | `dca828d66c707415561f2a23fc95fafc41690e88f8896c3ebbbddb6e47ee9dd3` |

Internal playtest.10 JAR SHA256 remains
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`;
it predates this work and was not rebuilt/deployed. No game/assets/player-save/
launcher/JVM/heap/pool/production-default/commit/push/desktop changes. Natural
evolving closure, practical source integration/alignment/native quantization,
grains/refinement, saved activation, byte lifecycle and actual FULL/render/
reopen/long-flight/save-OOM/performance gates remain open. Overall goal active.
