# V5 .17 isolated streaming exploration

Date: 2026-10-27. Branch `codex/v5-s1-minimal-scene-20261024`, HEAD
`8cf47656ee3d4860bdf0195c42f805ad8063b479`. No branch switch, commit,
push, production source edit, desktop operation or windowed game.
Only a newly created isolated QA world was opened and reopened.

Product: `geolab-0.3.8-playtest.17.jar`, SHA-256
`3898254bcb3d2d8e13c636f6b850fc313349dcd95a7a5a19170b72de996a7993`.
Both native receipts match this product. This tests the current dry gravity
prototype, unlike the previous .13 streaming evidence.

Environment:

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path '.gradle-local').Path
$env:JAVA_TOOL_OPTIONS = '-XX:ActiveProcessorCount=2 -Xmx2G -Djava.awt.headless=true'
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx1536m -XX:ActiveProcessorCount=2' -x downloadAssets verifyV5S1WorldStorage -Pv5WorldRun=v5-talus-exploration-20261027-a -Pv5WorldPlayable=true -Pv5WorldExploration=true -Pv5WorldStreaming=true
```

Result: exit 0, `BUILD SUCCESSFUL in 2m 5s`.

| Measurement | Fresh | Reopen |
|---|---:|---:|
| Batches / target chunks | 8 / 64 | 8 / 64 |
| Loaded target chunks after drain | 0 | 0 |
| Active writes after stop | 0 | 0 |
| Peak save snapshots | 8 | 8 |
| Reopened exploration edits verified | 0 | 64 |
| Peak sampled heap bytes | 2094006272 | 1201668096 |
| Final sampled heap bytes | 1203240960 | 911736832 |
| Maximum unload/drain ticks | 154 | 168 |
| Maximum synchronous visit batch ms | 670 | 618 |
| Exploration elapsed ms | 28783 | 18530 |
| Explicit batch flushes / GC requests | 0 / 0 | 0 / 0 |

Both passes also verified 86 gravity-altered columns. The 16-save pressure
fixture preserved all edits on reopen. Weak-reference collection at receipt
time was 32/64 fresh, 0/64 reopen; collection is advisory and no forced GC
was used. Zero loaded targets does not prove every heap reference was freed.

Warnings and limitations:

- Server overload warnings: fresh 3282 ms / 65 ticks; reopen 5325 ms / 106 ticks.
- Both launches emitted Windows Perflib counter lookup errors and OSHI process
  detail NullPointerExceptions during system reporting; the server continued.
  Process RSS telemetry therefore was not validated.
- No `OutOfMemory` occurred in this bounded run, but fresh peak heap approached
  the 2 GiB cap. These sampling points do not prove retained-heap improvement.
- This is a real headless dedicated-server world with the QA preset override,
  not a rendered client flight. It does not establish FPS, GPU/network behavior,
  smooth ticks, client retained heap, scientific calibration or resolution of
  the user's reported client OOM. It is not production acceptance.
- Existing .13 observations are not a controlled performance baseline for .17;
  do not infer a speed or memory improvement from one run of each version.

Raw receipts, per-batch heap/storage samples, fresh/reopen server logs and the
complete Gradle log are archived alongside this file. The generated world
remains under `run-v5-s1-world-verification/trials/v5-talus-exploration-20261027-a`.
