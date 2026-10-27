# Shared Packet Storage Baseline Failure

Product: unchanged `geolab-0.3.8-playtest.15.jar`, SHA-256
`c80cdeda4cf68bdf8cbbdea4227831aa1916c190064044d7a9a54f26f08a6bd0`.
Branch `codex/v5-s1-minimal-scene-20261024`, HEAD
`8cf47656ee3d4860bdf0195c42f805ad8063b479`.

The new independent QA first prepares two identical mixed native sections and
their native copy, sharing the payload. It captures native wire bytes before
sharing, then checks size queries, eight packet writes, byte equality and
copy/edit isolation without exporting a raw array for observation.

The unchanged product fails on the first size query:

```text
java.lang.AssertionError: Native size query detached shared payload
```

The Gradle verification exits 1 after 35 seconds. The new QA fails before a
successful fresh receipt or reopen. The dedicated server saves and stops
normally after the QA failure. This is an expected regression failure, not a
successful world verification or a reproduced original OOM.

Command from `build/v4-fixes`:

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path '.gradle-local').Path
$env:JAVA_TOOL_OPTIONS = '-XX:ActiveProcessorCount=2 -Xmx2G -Djava.awt.headless=true'
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx1536m -XX:ActiveProcessorCount=2' -x downloadAssets verifyV5S1WorldStorage -Pv5WorldRun=wire-share-baseline-20261025-a -Pv5WorldPlayable=true -Pv5WorldSectionStorage=true
```

`failure.log`, the exact staged independent QA JAR and its new probe source
are archived here. The pinned native `PalettedContainer.Data.getSerializedSize`
and `write` call `BitStorage.getRaw`; the old wrapper must detach before a
mutable array export. No window, desktop, player save/settings, launcher,
branch switch, commit or push was used.
