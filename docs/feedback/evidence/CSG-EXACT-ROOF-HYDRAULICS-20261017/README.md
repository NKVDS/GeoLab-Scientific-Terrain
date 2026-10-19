# Exact-Roof Hydraulic Domain Evidence

2026-10-17, Asia/Shanghai. [Implementation](../../../implementation/CONSERVATIVE_EXACT_ROOF_HYDRAULICS_2026-10-17.md).
Frozen-source detached finite-laboratory evidence, NOT production activation.
M0-M7/full migration PARTIAL; goal ACTIVE. No assets downloaded or installed
JAR/launcher/save/JVM/heap/pool/default/desktop/subagent/commit/push changes.

## Runs

| Log | Result | Meaning |
|---|---|---|
| [source-bit-failed.log](source-bit-failed.log) |exit1/29s|Geometric storage passes; full-support partial material query hits unchanged8192-bit cap. Failure retained, no cap widening.|
| [geometry.log](geometry.log) |exit0/38s|Distinct geometry-only observer; unchanged source refusal asserted; source/footprint regression passes.|
| [topology.log](topology.log) |exit0/29s|Initial exact plateau forest, flood controls, ownership/work/cancellation and absolute costs.|
| [broad-final.log](broad-final.log) |exit0/2m52s/73 tasks|Frozen source including strengthened sub-ULP wrong-merge identity control, complete predecessor matrix and old FORMAT5/4/3/2 rebuilds.|

The domain has85 nodes/144 faces/24 unknown exterior edges,83 roofs different
from old rounded heights, one actual basin/root,5529.6m3 retained stock and
explicit inherited13/35184372088832m3 reduction residual. Multi-basin controls
are mathematical synthetic fixtures, NOT actual accepted multi-basin water
allocation. Actual critical-level connectivity is independently flood-filled.
No old water result is consumed. Neither domain nor forest allocates water.

Source/stock reconstruction identity and old queries are unchanged. The new
pure geometric observer never claims a source inventory receipt. The new
domain and forest have separate executor identities. Saved selected activation,
world dispatch/reopen and complete interactive visible fresh throughput remain
UNMEASURED/unproved.

## Cost Arrays

Final broad log,4 warmups/8 measured samples, same JVM; all operations on the
same85-node/144-face support. Preparation excludes upstream sediment
reconstruction. Storage head1575 cuts the exact roof positively.

```text
prepare_ns=[1742100,1576000,2053600,1782500,1965900,1796000,1532200,1436100]
prepare_thread_bytes=[1370312,1370312,1370312,1370312,1370312,1370312,1354672,1354672]
storage_ns=[3091400,3298000,3129200,3096600,6164000,4495400,3094800,3008400]
storage_thread_bytes=[1180528,1180528,1180528,1180528,1180528,1180528,1180528,1180528]
topology_ns=[721000,815800,796300,1058800,1668500,877200,827500,786700]
topology_thread_bytes=[274600,274600,274600,274720,258960,258960,258960,258960]
```

Medians:prepare1.76230ms/1,370,312 bytes; storage3.11290ms/1,180,528 bytes;
topology0.82165ms/266,780 bytes. Sample-wise combined total5.81385ms/2,817,620
bytes, NOT sum of medians. Logical work25022+9474+7145=41641. The different
head10000 correctness query uses11584 work. Absolute costs, no old/new paired
speedup, no inversion into chunks/s, no retained-heap/frame-tail measurement.
Do not combine timing arrays across the development logs.

## SHA256

Predecessor evidence hashes remain historical after these sources change.
Do not rewrite their manifests as if they described this epoch.

| Artifact | SHA256 |
|---|---|
| [Hydraulic domain](../../../../src/main/java/com/geolab/worldgen/natural/SparseConservativeHydraulicDomain.java) | `c9296fa8b41c17ecfc32fb36c38202a31801fb508a93b1e1232919ad531a51e9` |
| [Exact forest](../../../../src/main/java/com/geolab/worldgen/natural/SparseExactHydraulicTopology.java) | `e8620c98feda4ba42b6eeb1e96c744711f8a43357a3a62df5856167f89f6fbf0` |
| [Conservative program](../../../../src/main/java/com/geolab/worldgen/natural/SparseConservativeSedimentStratigraphy.java) | `22374cbefa686fb66257a24bb35e6cd3b8152d3484756e3abeef2144d733d7a3` |
| [Exact kernel](../../../../src/main/java/com/geolab/worldgen/natural/SparseSedimentSlabIntegrator.java) | `432cbefe237676f97cabd2e51f9ede4f85d02c7caf4a7c25d3d4451a8c1c3193` |
| [Actual domain test](../../../../src/test/java/com/geolab/worldgen/causal/CausalConservativeHydraulicDomainTest.java) | `d1e21c3f26fd6e4f05727fc3145f8214e148cbc7d2c499697fe6a7178f7bb53e` |
| [Topology controls](../../../../src/test/java/com/geolab/worldgen/natural/SparseExactHydraulicTopologyTest.java) | `8b43498e3df58b2fdc4cf74f0110db734a84dc706d314458c7655cef27f0e0c9` |
| [Storage controls](../../../../src/test/java/com/geolab/worldgen/natural/SparseExactRoofStorageTest.java) | `9edffb332ed2bf37ac30f70459d1319994c91c6c5b71725df3bb7b63b066f8af` |
| [Gradle](../../../../build.gradle) | `4e0bb497d00afdaa2afbdaf78852495f32bff689cd8eef14334bb4a486724c28` |
| [Preserved failure](source-bit-failed.log) | `e5bb57b91dd8c10d4812a75a335cf8c2a9926272d9c34799b5a3eb5113a32ae9` |
| [Geometry run](geometry.log) | `e0bf53f90bb56c928a947a22fed1a875e7f05badc068c301e5c8477c8592928a` |
| [Topology run](topology.log) | `134f26ecff55c120832ee99195656736ee8f2992f4b7344a126467193490688e` |
| [Final broad run](broad-final.log) | `0f16287a5ef66daf1810bf75d59c66cb9e68da444de06b51d11e648c0ba00ef7` |
| [Unchanged internal JAR](../../../../build/libs/geolab-0.3.8-playtest.10.jar) | `9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020` |

## Reproduce Offline

```powershell
$verify = @(Select-String -Path .tmp-recon/conservative-footprint-broad-final-20261017.log -Pattern '^> Task :(verify\w+)$' | ForEach-Object { $_.Matches[0].Groups[1].Value })
$verify += @('verifySparseExactRoofStorage','verifySparseExactHydraulicTopology','verifyCausalConservativeHydraulicDomain')
& .\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets @verify --console=plain
```
