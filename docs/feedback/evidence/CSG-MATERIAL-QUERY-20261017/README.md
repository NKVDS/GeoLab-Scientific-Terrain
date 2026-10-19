# CSG-MATERIAL-QUERY-20261017

Evidence for [evolved rock and spatial sediment queries](../../../implementation/EVOLVED_MATERIAL_SPATIAL_QUERIES_2026-10-17.md).
Scope: QA material identity, actual spatial source inventories, disk and
independent-JVM reconstruction and existing detached native regression. NOT
natural whole-history closure, production world reopen or player acceptance.

## Runs

Logs are copied verbatim only after their processes exit, then SHA256-compared.
Intermediate source epochs are NOT assigned final source/artifact identities.

| Log | Source epoch and interpretation |
| --- | --- |
| material-query-first-20261017.log | Initial standalone source compiler;74210 material checks and existing evolution/dry regression pass |
| evolved-material-query-integration-20261017.log | Evolved rock/wet/component integration;43538 final rock checks,10 Gradle tasks,exit0/1m5s; before spatial sediment |
| evolved-sediment-query-first-20261017.log | First spatial inventory, evolved rock, archives and index;48666 sediment checks,11 tasks,exit0/1m6s; before archive sediment references |
| evolved-material-sediment-native-broad-20261017.log | FAILED test-only boundary counter after adding explicit low-budget historical compilation;source/science unchanged |
| evolved-material-sediment-native-final-20261017.log | Broad run after counter correction;43 tasks,exit0/2m46s;pre archive format2 gate |
| evolved-query-format2-native-final-20261017.log | Final source including explicit format2 and query-module table;see final result below |

## Raw Hashes

| Log | SHA256 |
| --- | --- |
| material-query-first-20261017.log | 95ca5bb2560459475669b44667b3e994128374ebe224f81113322bc9fca222d4 |
| evolved-material-query-integration-20261017.log | 6b7124d9f469adaf0e1098644d9d7b2721f744563571cb1c57c00f288de45912 |
| evolved-sediment-query-first-20261017.log | 424bba480aebd73b59c6a75eed1554528183bfff64f007674f07ba5cd192770f |
| evolved-material-sediment-native-broad-20261017.log | f1d6bb75482f0eedc3ad74bf60a5ebcd248aba01cbbf125463b151de86750bb1 |
| evolved-material-sediment-native-final-20261017.log | b7f2ce50930793f5839f3a3955958fa047c0e71a3f3a1ce5521d8949756274c3 |
| evolved-query-format2-native-final-20261017.log | 54fc3906de3414f4d66ef944ea1980cac26c8d48f4b3245cbe063c12c80415a2 |

## Final Results And Internal Artifact

- Final format2 run:exit0,2m50s,43 Gradle tasks. Material74210, evolved
  rock43538, sediment48669, manifest60413 and separate-JVM21 checks pass.
  Writer PID616 differs from reader PID33312; actual2697-byte wet manifest
  rebuilds4096 terrain/material/sediment columns from disk inputs. Old format1,
  foreign new module versions, wrong version counts and truncated data refuse.
- Existing causal/fixed-bed/physics/provenance/reconstruction/index/work/
  contracts/cancellation and detached native section/light/storage/origin tests
  pass. Native finite water151644 and dry storage46183664 checks remain positive;
  neither establishes ServerLevel/FULL/world reopen or player/rendered behavior.
- Product `build/libs/geolab-0.3.8-playtest.10.jar` SHA256
  `aa7c2effd7fe82eff21d554245624186184293b42154ade9cd241d319a1f2dd5`
  independently matches `GEOLAB_MATERIALS_SECTION_LAUNCH_OK`. It contains17
  selected new material/sediment/evolved-query product/nested classes and zero
  QA/test payload. It is an INTERNAL .10, not a new installed player release.
- Separate `build/qa-harness/geolab-materials-qa-1.jar` SHA256
  `5d3eae27e6f1b94628e6ff1412156fc0ca9eb8ebadb410c8742fa427350c31d1`.
- Final cold-halo diagnostic8936.5259ms and separate warm-native19.3579ms
  include different work; no speedup ratio or cross-epoch inference is valid.
  New snapshot work is included in the fixture's37100-unit rock compile, not
  an extra off-budget step; this is not a complete planner timing experiment.
- OSHI/WMI process/system-report warnings are present. Logged rejected-origin
  attachment errors are deliberate negative fixtures, followed by positive
  identity/storage results. Raw output is retained without removing warnings.

## Final Source Epoch

SHA256 read during the final format2 scientific/native run; source remains
unchanged throughout it. Documentation is not included in this table.

| Path relative to repo | SHA256 |
| --- | --- |
| src/main/java/com/geolab/worldgen/geology/GeologicalMaterialQueryProgram.java | 6d18c903d881be288ff616e6aa3e0546a737d6eb41b7deccaaecb0923addfc05 |
| src/main/java/com/geolab/worldgen/geology/GeologicalContinuousProfile.java | c20c385d4bae19a12ebd6cc5f099983794729623366c5dc5a718eb227e7e056f |
| src/main/java/com/geolab/worldgen/geology/GeologicalRayCompiler.java | 9e35030f56f4bd08acbb9e0c0a1296e0e5a8dc7544db616753c77a8d6add4015 |
| src/main/java/com/geolab/worldgen/natural/SparseFinalSedimentQuery.java | 2d9aa2e426e7dc5a3e9e1dcdc3898ac1bba1cf0e0b256d174cd18999260a99bd |
| src/main/java/com/geolab/worldgen/natural/SparseHistoryReconstruction.java | 95e64a4a5bd628a2ae568f1ecd3aafff624bbc537f2923fcaab8255121a4a087 |
| src/main/java/com/geolab/worldgen/causal/CausalRockEvolutionCompiler.java | 60954ec3757f1cefd82fa2f5974dcfca740022c124ed90ba59d82f53bcdf97ce |
| src/main/java/com/geolab/worldgen/causal/CausalRockWaterCompiler.java | 8eb38da34eb8b7b21e3ed6b51d81a64d469f0ca6f87e92edbc70e61bb7254eed |
| src/main/java/com/geolab/worldgen/causal/CausalRockComponentCompiler.java | f775d6d2f6607168bfc58390f526d573dddf1cbcf614dd6b243e415d8441baf2 |
| src/main/java/com/geolab/worldgen/causal/CausalRockManifestArchive.java | 22e5e2cb7b6306f187888c5bc52c1b760c7c7ece59029d5f7baff6a5b66bcd82 |
| src/test/java/com/geolab/worldgen/geology/GeologicalMaterialQueryProgramTest.java | fc6e9267c686e08f583449667fa8dc2d98c5ec3362eb76489616729ce9045a89 |
| src/test/java/com/geolab/worldgen/causal/CausalFinalRockQueryTest.java | 4be2386aeede72b4cd44002b1abfbbe4e069b3ad0445670af9b58e04ad19f48f |
| src/test/java/com/geolab/worldgen/causal/CausalFinalSedimentQueryTest.java | 5bb6b7856cc118d07e4f9b1a1d76f85d12c959310e6d424e14c2ddd941ac0d60 |
| src/test/java/com/geolab/worldgen/causal/CausalRockManifestArchiveTest.java | cb058ba1637dc67f9581dbdadee94c1e358f429e9a3f5df58755c3e89e8ea983 |
| build.gradle | de690f26eb9def1985f36f6408352b44abcc85990084e1acf127bdf4cfddc215 |

## Commands

All builds use cached Gradle9.2.1,Java25,MC26.2 and NeoForge26.2.0.76:

```text
--offline --no-daemon --no-configuration-cache --no-problems-report
-g .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets
```

Main added tasks: `verifyGeologicalMaterialQueryProgram`,
`verifyCausalFinalRockQuery`, `verifyCausalFinalSedimentQuery`.
Archive tasks: `verifyCausalRockManifestArchive` and
`verifyCausalRockManifestArchiveCrossJvm` (depends on a separate writer JVM).
Final regression also invokes existing causal/fixed-bed/physics/contracts/
reconstruction/work/index/cancellation and `runMaterialsSectionVerification`.

No client assets, installed JAR/player save, launcher/JVM/heap/pool, production
world defaults, Git commit/push or desktop control is changed. An internal
playtest.10 artifact is not a newly installed player release.

## Performance Limits

No controlled complete cold-planner speedup or retained-heap measurement exists
for this increment. Local phase/scalar query timings exclude critical upstream
and/or native/client work. Different-stage cold-halo and warm-native diagnostics
must not be divided, pooled across source epochs or sold as full chunk rate.
200-250 complete VISIBLE fresh chunks/s, frame tails, long-range integrity and
save-OOM acceptance remain unmet/unproven. All M0-M7 migration gates are partial.
