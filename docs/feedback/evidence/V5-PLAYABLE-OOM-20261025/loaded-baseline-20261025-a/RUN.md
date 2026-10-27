# Native Reload Regression Baseline

Product: unchanged `geolab-0.3.8-playtest.14.jar`, SHA-256
`4989620532f5e5abbd28cc38626ea815a4b8387c307c948f088a5dc742847349`.
The separate QA adds a pre-serialization census assertion on independent
reopen; production code was not changed for this baseline.

From `build/v4-fixes`:

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path '.gradle-local').Path
$env:JAVA_TOOL_OPTIONS = '-XX:ActiveProcessorCount=2 -Xmx2G -Djava.awt.headless=true'
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx1536m -XX:ActiveProcessorCount=2' -x downloadAssets verifyV5S1WorldStorage -Pv5WorldRun=loaded-baseline-20261025-a -Pv5WorldPlayable=true -Pv5WorldSectionStorage=true
```

Expected failure: Gradle exits 1 after 1m 9s. Fresh generation saves normally
and records 47104 block payload bytes across nine chunks. Independent reopen
fails with `java.lang.AssertionError: Native disk reload retains equal distinct
block arrays: [-8, -8] duplicate_bytes=415744`. The server then stops and saves
normally, but no successful reopen receipt exists. This is failure evidence,
not a passing lifecycle or a performance benchmark.

Archived: process logs, fresh receipt/census and the exact independent QA JAR.
No player save or desktop was used. The failed isolated world remains in its
trial directory; it is not reused for the repair run.
