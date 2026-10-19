# Exact Phase / Source Join Evidence

2026-10-17 18:48 +08:00. Detached offline QA; no production activation.
[Contract, residuals and performance scope](../../../implementation/EXACT_PHASE_SOURCE_GEOMETRY_JOIN_2026-10-17.md).

## Completed Runs

| Log | Result / source epoch |
| --- | --- |
| [Initial compile](exact-source-join-compile-20261017.log) | Wrapper ZIP lock access denied; no Java task executed |
| [Authorized compile](exact-source-join-compile-authorized-20261017.log) | Passed21s/4 tasks; existing cache, offline |
| [First focused test](exact-source-join-focused-20261017.log) | Failed compile: test called nonexistent aggregate water accessor; corrected to exact per-lake sum |
| [Second focused test](exact-source-join-focused-2-20261017.log) | Passed14s/5 tasks,1,804 checks; initial receipt/actual-negative controls |
| [Expanded mixed control](exact-source-join-focused-3-20261017.log) | Assertion failed: first three positive cells were not themselves mixed-density; original samples retained, actual mixed-cell search added |
| [Expanded focused test](exact-source-join-focused-4-20261017.log) | Passed14s/5 tasks,6,861 checks,6 positive cells and1 actual mixed-density cell |
| [Initial broad epoch](exact-source-join-broad-final-20261017.log) | Passed1m48s/56 tasks, before conservative pointwise-alignment obligation fix; historical filename retained |
| [Final broad source](exact-source-join-broad-obligations-final-20261017.log) | Passed2m/56 tasks;6,891 exact-join checks; zero signed residual no longer discharges alignment obligation |

All processes are terminal. Logs were copied only after completion; source/copy
SHA256 equality checked. No source policy, allowance, width, precision or
scientific refusal was relaxed to satisfy the tests. Initial source epochs are
not final-source evidence. The final source was not edited during its run.

Final broad coverage includes51,368 exact-phase/73,153 raw-phase checks,
prepared/moment/source/stock controls, actual retained202-layer history,
original negative-phase refusal, spatial-index/reconstruction work, shared
dry/wet/rock/water/provenance/contracts/graph/cancellation and FORMAT5/4/3/2
independent-JVM input rebuilds. Disk input rebuild is NOT player-world reopen.

## Performance

Final-source `EXACT_JOIN_COST`:4 warmups/8 same-JVM samples, four heights
[2000,1572,1572,1000] at(-35,-46), phase/source preparation included and history
precompiled. Median4.6087ms,9,537,360 thread bytes,work51,021. Raw refuses this
sample, so no paired relative speedup exists. Allocations remain a production
blocker, not evidence of retained heap or frame-tail acceptance.

Separate phase-only paired control:8 heights with Plans precompiled, raw median
0.14075ms/24,200 thread bytes/work598; exact0.51745ms/1,493,680 bytes/work5,922.
Stronger proof remains MORE expensive. Do not combine these workloads/epochs,
call them native chunk costs, or infer complete visible chunks/s. Native/light/
FULL/send/client/render/long-flight/save are not measured.

## Reproduction

From `build/v4-fixes`, cached Java25/MC26.2, serial offline Gradle:

```powershell
.\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets `
  verifyCausalExactSpatialJointColumn verifySparseCertifiedPhaseColumnPlan `
  verifyCausalPreparedSourceMoments verifyCausalSpatialJointColumn --console=plain
```

The final log lists every additional executed task and archive-writer
dependency. Terminal session56175 exited0. No asset task/client/native probe or
installed artifact replacement ran. Deprecation warnings remain recorded.

## Final Source SHA256

These identify dirty-workspace files, not a committed revision or installed JAR.
Predecessor manifests retain their historical hashes; source evolution is not
retroactively represented as their tested epoch.

| Path | SHA256 |
| --- | --- |
| [ExactRational.java](../../../../src/main/java/com/geolab/worldgen/natural/ExactRational.java) | `194036b7e7e246d75bb7fd38392542a95b4b7b52f839be6a4db1f3756facb624` |
| [SparseCertifiedPhaseColumnPlan.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseCertifiedPhaseColumnPlan.java) | `475cbadfa05522cc435722df93cf8814cc7602dd2939062a51b48fc36fbc9fd1` |
| [SparseSpatialSedimentStratigraphy.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseSpatialSedimentStratigraphy.java) | `08d54b8a1455848c1f3aca3c382363c5e6d69e9c2b7082d676e27dc1718b727e` |
| [CausalExactSpatialJointColumnQuery.java](../../../../src/main/java/com/geolab/worldgen/causal/CausalExactSpatialJointColumnQuery.java) | `337c9f9225bc6b8488914c030663fc4cee1c0d781a4c62d346a229b1d33c0d2a` |
| [CausalRockEvolutionCompiler.java](../../../../src/main/java/com/geolab/worldgen/causal/CausalRockEvolutionCompiler.java) | `a1772ef1f2b81fe6cc3cc2f90fd144409b4e3f3fed2c7d64440788bd8d8a4453` |
| [CausalRockComponentCompiler.java](../../../../src/main/java/com/geolab/worldgen/causal/CausalRockComponentCompiler.java) | `32b03a78b1917dd571c933c5f83738ae2a4de8b4e7ad54c52ee69ec75d8042fc` |
| [SparseCertifiedPhaseColumnPlanTest.java](../../../../src/test/java/com/geolab/worldgen/natural/SparseCertifiedPhaseColumnPlanTest.java) | `5432595042b11555a9a35551ea2abf79a10019cce1337f34d159953d8f4b32fe` |
| [CausalExactSpatialJointColumnQueryTest.java](../../../../src/test/java/com/geolab/worldgen/causal/CausalExactSpatialJointColumnQueryTest.java) | `c22836e9f3fd80e8858dfc6c9449b48c2fb5964c98984304c9b6a703cbbb53b2` |
| [CausalSpatialJointColumnQueryTest.java](../../../../src/test/java/com/geolab/worldgen/causal/CausalSpatialJointColumnQueryTest.java) | `da00cd4397b6d4eda222f5c8dd7e02a4e9a260bbd04457b3fa984cb8583d7aca` |
| [build.gradle](../../../../build.gradle) | `6f53694f1d35923f8d3dd434b47cc9509dc1498b3a951f5ff4c1f87affc683e9` |

## Archived Log SHA256

| Path | SHA256 |
| --- | --- |
| [exact-source-join-compile-20261017.log](exact-source-join-compile-20261017.log) | `5683bf3dec3ce41f5f74e653414bacef4807a62d82255e73266483fbdf512335` |
| [exact-source-join-compile-authorized-20261017.log](exact-source-join-compile-authorized-20261017.log) | `7f3f9e79e4ea78c84f05712d77bdde0239c51e8431045b1efa88eb3c2ee60026` |
| [exact-source-join-focused-20261017.log](exact-source-join-focused-20261017.log) | `ccec922a1832b915a94c3abb728db79f712571c8dd0c9dbb08c111eabf18c686` |
| [exact-source-join-focused-2-20261017.log](exact-source-join-focused-2-20261017.log) | `1cc88b3d56a6b17c80061b987d02b1000b855be292b6c88a6fd92750943b21e9` |
| [exact-source-join-focused-3-20261017.log](exact-source-join-focused-3-20261017.log) | `91670c330b555a125129d3f6e9c7758b2beb1424baf30e819ec6bf7646e6362c` |
| [exact-source-join-focused-4-20261017.log](exact-source-join-focused-4-20261017.log) | `4eccd215e5b899d3abdbc438d62d8c08df080f23bf0aecefddfdf56eef600792` |
| [exact-source-join-broad-final-20261017.log](exact-source-join-broad-final-20261017.log) | `4bf61e4d72ba6a262d543db94da59f37cf71a733fd28a67585971a417e5afb9a` |
| [exact-source-join-broad-obligations-final-20261017.log](exact-source-join-broad-obligations-final-20261017.log) | `f71ab2af7de74a1bc6014e91e027ab919ba093becbbbb87b41189e7be99b1775` |

Internal `geolab-0.3.8-playtest.10.jar` SHA256 remains
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`,
predates this increment and was not rebuilt/deployed. No game/assets/player-
save/launcher/JVM/heap/pool/default/commit/push/desktop changes. Overall goal
stays active; full natural closure, practical source/grain/mixed-native
allocation, saved activation, byte lifecycle and actual gameplay/performance
acceptance remain open.
