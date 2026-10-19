# CSG-PHASE-20261017

Evidence for [same-bed joint phase geometry](../../../implementation/JOINT_PHASE_CUT_CELLS_2026-10-17.md).
Date:2026-10-17, Asia/Shanghai. Scope: isolated geometry and existing native
regression; NOT production/world/player acceptance or rendered throughput.

## Raw Runs

Files are copied verbatim from build/ after each process exits, then compared by
SHA256. Earlier runs have earlier source epochs; do not combine their timings
or attach final-source hashes to their intermediate implementations.

| Log | Meaning |
| --- | --- |
| joint-phase-compile-existing-20261017.log | Inherited compilation plus previous voxel/rock-water regression; exit0 |
| joint-phase-analytical-first-20261017.log | New test compile FAILED: missing explicit area, Runnable/Supplier misuse; preserved |
| joint-phase-analytical-second-20261017.log | Corrected analytic geometry plus4096 changed-bed column checks; exit0 |
| joint-phase-interval-parity-20261017.log | First compiled-interval reference/analytic/cost, reconstruction work/index and scalar regression; exit0 |
| joint-phase-chunk-admission-20261017.log | Final focused same-source shared-budget chunk/cancellation/analytic/cost; exit0 |
| joint-phase-native-broad-20261017.log | Final scientific/native regression; exit0,2m48s,38 tasks |

| Raw log | SHA256 |
| --- | --- |
| joint-phase-compile-existing-20261017.log | 4bc06f2ab9978bbb2b9c25d38bb12c2fdee8d097c854b924aa5d6d289c32ed0a |
| joint-phase-analytical-first-20261017.log | c48160e54e40352583dafd9a6e895f544e4d2ebc3823a43bcdfeb700c81f6826 |
| joint-phase-analytical-second-20261017.log | 0ebaa4a53e36db2ee76ccc5ac25242567a5a50975b98653dc8bb10b5cc789ee0 |
| joint-phase-interval-parity-20261017.log | d63de1ec9da414bbe792daf1f55ddadd9f1a0a7046baa3d10da598588bcd44b3 |
| joint-phase-chunk-admission-20261017.log | 9e1c459f6b921c0ba700f2ff77003e91cdbf5bed8ef59bc030af7e4547b728f8 |
| joint-phase-native-broad-20261017.log | bdb5062d9544f3626e6c37668e202eaa9e2fd39099d4df888f96b4d70abcb5ca |

## Final Internal Artifacts

- Product `build/libs/geolab-0.3.8-playtest.10.jar` SHA256
  `ccb42a32ce0597936ee6df9d698b978807f15b59d0881ff76e80047ab30e28b8`;
  independently read hash matches `GEOLAB_MATERIALS_SECTION_LAUNCH_OK`.
  Contains16 phase product/nested classes and no QA/test payload.
- Separate `build/qa-harness/geolab-materials-qa-1.jar` SHA256
  `5d3eae27e6f1b94628e6ff1412156fc0ca9eb8ebadb410c8742fa427350c31d1`.
- Native markers remain explicit: detached water151644 checks, dry
  storage46183664 checks, `world_started=false`, `full=false`.
- Windows OSHI/WMI/Perflib system-information warnings are present. The logged
  rejected-origin attachment errors are intentional corrupt-origin negative
  fixtures, followed by positive identity checks. Neither is treated as proof
  of player-world correctness or performance. Full output is preserved.

## Final Source Epoch

SHA256 values read after the focused chunk run, before final broad verification:

| Path relative to repo | SHA256 |
| --- | --- |
| src/main/java/com/geolab/worldgen/natural/SparseFinalPhaseColumnPlan.java | c23745f3e9e9133998fbb56d1d0abda39864f0010613df35f5eba90d721079b0 |
| src/main/java/com/geolab/worldgen/natural/SparseHistoryReconstruction.java | a9a3d5639f92915b359b80da885970c5bdedd8c01e87e9bde768b1e3384663c4 |
| src/main/java/com/geolab/worldgen/natural/SparseFinalHydrology.java | 45a0a3a7605f87718fd306244062cae952ef4e6a8ae332e4def9d241324c082f |
| src/main/java/com/geolab/worldgen/causal/CausalRockWaterCompiler.java | 069eb98beee2630c65617e580e1a6577bb9fa0ee0655923630e960c3e7562b31 |
| src/test/java/com/geolab/worldgen/natural/SparseFinalPhaseColumnPlanTest.java | 36e48589e26f24657033e8e47a2485d2aa7761fe4403d083cb6d0f8687c6fd50 |
| src/test/java/com/geolab/worldgen/causal/CausalRockWaterTest.java | 0647c4dcefcf38e413f6577a6fab5655c132bab7f1fcef30393a25a18bc2c26d |
| build.gradle | bcc9977157ee22ce56d019a5e14d9a4b380c3f7b05df6e784c2ecda4efad73b2 |

All Gradle commands use cached Gradle9.2.1/Java25/MC26.2/NeoForge26.2.0.76:

```text
--offline --no-daemon --no-configuration-cache --no-problems-report
-g .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets
```

No client assets, installed JAR, launcher, JVM/heap/pool, player saves, Git
commit/push or production registry was changed. Internal product JAR retains
playtest.10 metadata and must not be confused with installed immutable .10.

## Outstanding Evidence

No complete joint material/block quantizer, evolved natural whole-history
closure, world dispatch, byte-bounded production ownership, actual FULL/client
delivery, rendered sustained flight, retained heap/GC-tail or save-OOM gate was
verified by the new cut-cell tests. Local query times are not full chunk rates.
