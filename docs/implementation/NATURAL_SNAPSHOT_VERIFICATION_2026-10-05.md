# Natural source snapshot verification — 2026-10-05

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Scope: `codex/v4-natural-rebuild-20261005`, based on `fcd6d82`,
model `v4-natural-1m-v1`. This is a source verification record, not a
candidate-JAR, scientific-calibration or gameplay acceptance report.

This record preserves the earlier `78751c7` snapshot checks. Main source has
since changed in the narrow v1 upstream-pruning/surface-cache revision. Its
fresh compilation, downstream checks and still-failed production gate are in
[`GLOBAL_HISTORY_REVERSE_ROUTE_OPTIMIZATION_2026-10-05.md`](GLOBAL_HISTORY_REVERSE_ROUTE_OPTIMIZATION_2026-10-05.md).
The historical results below are not substituted for the new revision's checks.

## Environment and initial reproduction

The repository wrapper uses Gradle 9.2.1 with Java 25, Minecraft 26.2 and
NeoForge 26.2.0.76. The earlier ZIP-lock access error was resolved by running
the wrapper with permission to write the shared Gradle cache. An active
Gradle lock, damaged distribution or missing native DLL was not established.
No shared lock or cache was deleted.

The initial command was:

```text
.\gradlew.bat --no-daemon compileJava compileTestJava verifyNaturalFoundation verifySeededV4
```

Compilation succeeded. The combined run ended `BUILD FAILED in 1m 58s`
with two failures:

- `verifyNaturalEventClosure`: `IllegalArgumentException: Backward native event dependency`.
  The test fixture placed FINAL_DRY (phase 8) before CROWN (phase 6).
  The fixture now orders CROWN → RIDGE → FINAL_DRY. A subsequent direct Java
  run also exposed the missing direct material input to CANDIDATE; the fixture
  now joins its saved MATERIAL_SETTLEMENT lineage when constructing it.
  Product chronology/material validation and UNKNOWN/soft-target assertions
  remain unchanged.
- `verifyGlobalRoutedFluvialHistory`: routed-v2 fixtures passed, then the
  real fixed-seed history returned `UNKNOWN / WORK_EXHAUSTED`.
  This is an unresolved production limitation, not a fixture-order defect.

Sol diagnosed and repaired the fixture. Astra reviewed the fixture/production
evidence boundary and the history budget failure; neither review itself is
test or runtime evidence.

## Commands after the source freeze

```text
.\gradlew.bat --no-daemon compileJava compileTestJava verifyNaturalFoundation verifySeededV4
.\gradlew.bat --no-daemon --continue verifyNaturalProductionHistory
```

The first command covers compilation, executable contracts, fixtures and
legacy seeded-V4 regression. The second executes both the actual v1 history
and experimental routed-v2 history on seed `440088799599254137`, at 512 m
planning spacing, without changing their 50-step/10,000-year clocks or budgets.
Planning spacing does not change the 1 m final-block contract.

These are the reproducible Gradle entry points, not two successful reruns.
The post-edit foundation rerun was not started: automatic permission review
timed out, including its one permitted retry. The production aggregate was
therefore not launched through Gradle. No lock, cache or fallback Gradle
installation was changed to bypass that permission boundary.

The two changed test sources were instead compiled with Java 25 into a
workspace-only output directory, against the unchanged main/test classes from
the successful initial compilation. Four relevant fixture entry points and
both real-seed production entry points were run directly. This verifies the
changed tests and records the production failures; it does not verify the
updated Gradle task graph or claim a clean full foundation/check run.

Local raw direct-Java output is retained in
`build/qa-source-snapshot-20261005/direct-checks.log`; generated build output
is outside the source commit. The relevant results are also preserved below.

## Gate semantics

- `verifyGlobalNaturalHistoryFixtures` and
  `verifyGlobalRoutedFluvialHistoryFixtures` explicitly pass `fixtures`.
- `verifyGlobalFinalHydrology` executes the existing finite-history
  hydrology fixture suite; it does not authorize native Minecraft water.
- `verifyNaturalProductionHistory` requires both production-history tasks.
  Both must report COMPLETE; the routed-v2 production test also requires
  positive executed erosion and solid transport, matching the v1 checks.
- The old `verifyGlobalRoutedFluvialHistory` task remains an aggregate of
  its fixtures and production branch.
- Both `check` and `test` retain the production-history aggregate as a
  dependency. They continue to fail while either production history is unknown.

Passing foundation contracts cannot bypass production history. Passing the
history gate would still leave native realization/publication, all enabled
landform witnesses, independent science and real-game performance open.
The production model still selects v1; this change does not promote
experimental routed-v2 or alter generation output.

## Frozen-run results

| Check | Result | Scope |
| --- | --- | --- |
| Initial `compileJava` / `compileTestJava` | passed | Java/NeoForge compilation before that snapshot's final test/gate edits; precedes the subsequent v1 revision linked above |
| Initial `verifySeededV4` | `SEEDED_V4_PLAN_SOURCE_OK` | legacy V4 regression, not natural-world acceptance |
| Final changed-test `javac` | exit 0 | both edited test sources compile against those main classes |
| Final `NaturalEventClosureTest` | exit 0; `NATURAL_EVENT_CLOSURE_OK checks=22` | chronology, direct material dependency and event aggregation fixture |
| `GlobalNaturalHistoryTest fixtures` | exit 0; checks=1552 | finite v1 fixture histories |
| `GlobalRoutedFluvialHistoryTest fixtures` | exit 0; checks=247 | finite routed-v2 fixture histories |
| `GlobalFinalHydrologyTest` | exit 0; checks=331 | finite water inventory, merge/spill, funded deposition and shared observations |
| `GlobalNaturalHistoryTest production` | exit 1; `UNKNOWN / WORK_EXHAUSTED` | v1 real-seed history remains incomplete |
| `GlobalRoutedFluvialHistoryTest production` | exit 1; `UNKNOWN / WORK_EXHAUSTED` | experimental v2 real-seed history remains incomplete |
| Updated full Gradle foundation/check | not run | automatic approval timeout prevented the post-edit Gradle rerun |

The direct commands use this local classpath (quotes are required in PowerShell):

```powershell
$qaClasspath = 'build/qa-source-snapshot-20261005/classes;build/classes/java/main;build/classes/java/test;build/resources/main;build/resources/test'
javac -encoding UTF-8 -cp 'build/classes/java/main;build/classes/java/test' -d build/qa-source-snapshot-20261005/classes src/test/java/com/geolab/worldgen/natural/NaturalEventClosureTest.java src/test/java/com/geolab/worldgen/natural/GlobalRoutedFluvialHistoryTest.java
java -Xmx4G -cp $qaClasspath com.geolab.worldgen.natural.NaturalEventClosureTest
java -Xmx4G -cp $qaClasspath com.geolab.worldgen.natural.GlobalNaturalHistoryTest fixtures
java -Xmx4G -cp $qaClasspath com.geolab.worldgen.natural.GlobalRoutedFluvialHistoryTest fixtures
java -Xmx4G -cp $qaClasspath com.geolab.worldgen.natural.GlobalFinalHydrologyTest
java -Xmx4G -cp $qaClasspath com.geolab.worldgen.natural.GlobalNaturalHistoryTest production
java -Xmx4G -cp $qaClasspath com.geolab.worldgen.natural.GlobalRoutedFluvialHistoryTest production
```

These commands require the compiled classes from the initial build. For a
fresh checkout, use the Gradle entry points above; local `build/` classes are
not shipped with the source snapshot.

Production work excerpts under the unchanged allowance:

```text
v1: UNKNOWN / WORK_EXHAUSTED
globalNodes=41146 stageKeys=1999867 faces=81237
logicalWork=27150084 maximumStackDepth=250
first-registration physical=2000000 diagnostic=0 receipt=0

v2: UNKNOWN / WORK_EXHAUSTED
globalNodes=41829 stageKeys=1999794 faces=82604
logicalWork=39825827 maximumStackDepth=242
first-registration physical=817308 diagnostic=1182416 receipt=276
```

The fixed stage-key allowance is exhausted; COMPLETE and the positive
erosion/transport assertions are not reached. Wall-clock durations from
these diagnostic runs are not a gameplay performance benchmark.
No new candidate JAR, native-world acceptance, held-out DEM validation or
client performance result is established by this record.
