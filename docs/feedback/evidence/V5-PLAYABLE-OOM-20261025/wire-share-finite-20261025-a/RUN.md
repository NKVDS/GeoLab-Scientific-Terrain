# Finite Lifecycle and Headless Regressions

Product: `build/libs/geolab-0.3.8-playtest.16.jar`.
SHA-256: `0919ce978690f0ad61d3b77be29b62b3efd29d15736ed6e7da9f06a7b8c39799`.
Branch: `codex/v5-s1-minimal-scene-20261024`.
Base: `8cf47656ee3d4860bdf0195c42f805ad8063b479`.

From `build/v4-fixes`:

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path '.gradle-local').Path
$env:JAVA_TOOL_OPTIONS = '-XX:ActiveProcessorCount=2 -Xmx2G -Djava.awt.headless=true'
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx1536m -XX:ActiveProcessorCount=2' -x downloadAssets verifyV5S1WorldStorage runTallClientClassProbe verifyV5S1PlayableContinuation verifyV5S1Scene verifyV5S1Snow -Pv5WorldRun=wire-share-finite-20261025-a -Pv5WorldSectionStorage=true
```

Observed Gradle result: `BUILD SUCCESSFUL in 1m 33s`. No raw Gradle
terminal transcript was saved; the process logs and lifecycle receipts are
archived here. `fresh.log` is copied from the unique fresh `.prior` log;
`reopen.log` is the subsequent independent JVM log. The staged materials QA
JAR is archived unchanged.

Finite generation identity and history remain unchanged. Fresh/reopen read
7/8 full-height chunks and 14,680,064/16,777,216 blocks. Each process passes
eight repeated native packet size/write controls, preserves shared backing,
matches pre-sharing native bytes and isolates subsequent copy mutation.
Native FULL/proto/ordinary-dimension, raw export and palette resize controls
also pass. After shutdown active writes are zero; peak snapshots are eight.
This finite run does not enable delayed save pressure or streaming exploration.

The same-package headless client log is `../wire-client-class.log`.
It confirms the size/write hooks on transformed `PalettedContainer$Data`,
12 client classes, 3,853,879 window checks and 20 native CPU render checks.
Exact client QA JAR and changed source are in the sibling repair directory.
No game window, GPU or live client world was created.

Continuation/scene/snow checks are 617,659 / 66,933 / 65,601; snow is
`calibrated=false`. Scene remains `v5-s1-cover-limited-regolith-history-v6`,
history `55c3330c8031228e7d12540ee00887cd8a229aa060b29f09524fc7da172cc61f`,
continuation `v5-s1-provisional-analytic-continuation-v2`.
These regressions do not establish scientific calibration, FPS, retained-heap
benefit, smooth saving or elimination of the original OOM. Acceptance remains
0/79 and 0/6. No desktop, player saves/settings, launcher, branch switch,
commit or push was used.
