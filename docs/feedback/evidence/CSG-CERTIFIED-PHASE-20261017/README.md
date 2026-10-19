# Certified Original-Contact Phase Evidence

2026-10-17 18:30 +08:00. Detached/offline QA only. No production activation.
[Contract and cost limits](../../../implementation/CERTIFIED_PHASE_CONTACTS_2026-10-17.md).

## Runs And Preserved Epochs

| Log | Result | Source epoch |
| --- | --- | --- |
| [Initial sandbox attempt](certified-phase-initial-20261017.log) | Failed: global wrapper ZIP lock access denied | No Java compile/test executed; no cache repair/download |
| [Authorized initial controls](certified-phase-initial-authorized-20261017.log) | Passed,33s,7 tasks | First generic prepared-layer phase implementation;50,476 phase checks |
| [Expanded controls](certified-phase-controls-20261017.log) | Passed,13s,5 tasks | Odd slopes, signed projection, late bit refusal and first cost;50,703 phase checks |
| [Contact-only kernel](certified-phase-contact-kernel-20261017.log) | Passed,24s,7 tasks | Positive-part contact kernel, absolute bound,138 kernel comparisons;51,362 phase checks |
| [Final broad source](certified-phase-broad-final-20261017.log) | Passed,1m49s,55 tasks | Final source hashes below;51,367 phase checks; signed-cancellation negative added |

All logs were copied from `.tmp-recon` after terminal completion and source/copy
SHA256 independently compared. The wrapper-lock failure was retried with normal
required authorization, not a new cache or download workaround. Historical
source epochs/timings are retained, not rewritten as final-source evidence.

Final-source coverage includes old phase73,153, prepared moments88, moments48,980,
stock4,893, old joint5,013, kernel11,788, spatial42,138, FORMAT4 archive4,204,
FORMAT5/4/3/2 independent-JVM rebuilds, spatial index1,250,735,
reconstruction-work11,743,250, shared dry/wet/rock/water/provenance/graph and
original scientific refusals. These are assertion/task counts, not chunks/s.

## Reproduction

From `build/v4-fixes`, serial offline Gradle, existing cached Java25/MC26.2:

```powershell
.\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets `
  verifySparseCertifiedPhaseColumnPlan verifySparseFinalPhaseColumnPlan `
  verifyCausalSpatialJointColumn verifySparseSedimentSlabIntegral --console=plain
```

The final broad log lists every additional actual `> Task :verify...` and archive
writer dependency; it includes all prior prepared-source broad tasks plus both
phase suites. No asset task, client/server process, native probe or installed
artifact replacement was requested. Final Gradle session8896 exited0 and is
terminal. Deprecation warnings are recorded; there was no Java test failure.

## Measured Scope

`EXACT_PHASE_PAIRED_COST` uses final-source same-JVM4 warmup/8 alternating pairs,
eight integer heights, precompiled raw and exact Plans for one inclined finite-
water1x1 footprint. Median raw0.13805ms/24,200 thread bytes/work598; exact
0.52095ms/1,494,832 bytes/work5,922. Different numerical output records, same
original contact field. This is a numerical proof cost REGRESSION against raw,
not a throughput improvement. Plan preparation/upstream/source/native/light/
FULL/client/retained heap/GC/frame tails/save are excluded. Do not combine
different epochs or reciprocate these samples into complete chunk throughput.

The actual accepted-history counterexample is x=-35,y=1572,z=-46: exact air0/1,
signed projection residual-315/288230376151711744m3 and absolute bound its
positive magnitude. Old negative-phase joint refusal stays required. Neither
the exact observer nor those diagnostics grants source/native publication.

## Final Source SHA256

Hashes identify these final dirty-workspace files, NOT a Git revision or an
installed JAR containing this work. Source/runtime defaults were not activated.

| Path | SHA256 |
| --- | --- |
| [SparseCertifiedPhaseColumnPlan.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseCertifiedPhaseColumnPlan.java) | `3385aa7a13ad95a4b8c72027316f821867680cf80f03196791408b041050f108` |
| [SparseHistoryReconstruction.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseHistoryReconstruction.java) | `9d8c0f04c2a9f28d21d6c14e4d57b22e7b99e8ca18fe243649c831bcb921ab02` |
| [SparseFinalHydrology.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseFinalHydrology.java) | `281c642c87633387c840fdcf75062a105b2536d5b32d643648e0c449c98bc9ff` |
| [SparseSedimentSlabIntegrator.java](../../../../src/main/java/com/geolab/worldgen/natural/SparseSedimentSlabIntegrator.java) | `47413315dad531714f5ae3d372dd74f3093e4f2742ea43a3f438b8c61cfe0d94` |
| [SparseCertifiedPhaseColumnPlanTest.java](../../../../src/test/java/com/geolab/worldgen/natural/SparseCertifiedPhaseColumnPlanTest.java) | `b9d4bc2fc11e010675580da13fbb1b1f97b5587ee4d404b3830c5a0c1b8d01ab` |
| [SparseFinalPhaseColumnPlanTest.java](../../../../src/test/java/com/geolab/worldgen/natural/SparseFinalPhaseColumnPlanTest.java) | `fcb2edaf93721a0dc330445aa579efcc07e1d016678296274a0fb92a31ce952d` |
| [CausalSpatialJointColumnQueryTest.java](../../../../src/test/java/com/geolab/worldgen/causal/CausalSpatialJointColumnQueryTest.java) | `f36292edbef304e02e0e59c7ec45068acbcf86c16640704354dff4eff3f54732` |
| [build.gradle](../../../../build.gradle) | `6ecdafeceb54915a3252ca14401ec1c926af659cac05728b6464bc77efae7757` |

## Archived Log SHA256

| Path | SHA256 |
| --- | --- |
| [certified-phase-initial-20261017.log](certified-phase-initial-20261017.log) | `5683bf3dec3ce41f5f74e653414bacef4807a62d82255e73266483fbdf512335` |
| [certified-phase-initial-authorized-20261017.log](certified-phase-initial-authorized-20261017.log) | `8bb1d3a0bd5874942da5a679cc0457eff2bb2cc674a1d5e205c6c8f2a84ebf53` |
| [certified-phase-controls-20261017.log](certified-phase-controls-20261017.log) | `9cc3e05dbccb193321cd803a65523e19ed19ea88a3905333737d76afda5f4364` |
| [certified-phase-contact-kernel-20261017.log](certified-phase-contact-kernel-20261017.log) | `b6b057be3912ca4f97817cc3a82da7088b4081100f7d3610baa6c52b25c594dc` |
| [certified-phase-broad-final-20261017.log](certified-phase-broad-final-20261017.log) | `b970495641b83292b520857d3bc10ff333b5bfe1179817c1e47fdb16337714cf` |

Internal playtest.10 JAR remains
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`,
predates this increment and was not rebuilt or deployed. Natural closure,
source/grain/mixed-native closure, saved executable activation, byte lifecycle,
actual FULL/render/reopen/long flight/save-OOM and view32/33.5m/s/200-250 complete
interactive visible fresh chunks/s remain UNPROVED. Overall goal stays active.
