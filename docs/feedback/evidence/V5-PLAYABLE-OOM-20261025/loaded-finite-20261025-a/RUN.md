# Same-Package Finite and Headless Regressions

Product: `geolab-0.3.8-playtest.15.jar`, SHA-256
`c80cdeda4cf68bdf8cbbdea4227831aa1916c190064044d7a9a54f26f08a6bd0`.

From `build/v4-fixes`, with the same bounded heap/processor environment as the
playable repair run:

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx1536m -XX:ActiveProcessorCount=2' -x downloadAssets verifyV5S1WorldStorage runTallClientClassProbe verifyV5S1PlayableContinuation verifyV5S1Scene verifyV5S1Snow -Pv5WorldRun=loaded-finite-20261025-a -Pv5WorldSectionStorage=true
```

Combined task: `BUILD SUCCESSFUL in 1m 24s`. Finite fresh/independent reopen
read 7/8 full-height chunks and 14680064/16777216 blocks, retain finite identity
and finish with zero active writes. Section census and native FULL/proto,
ordinary-dimension, edit/copy/raw controls pass. Finite mode does not run the
playable delayed-IO or exploration fixture.

Headless `clientData` verifies 12 classes, 3853879 window assertions and
20 native CPU render allocation/lifetime controls, with the exact product SHA.
It opens no game window and tests no GPU or real client world.
Continuation/scene/snow pass 617659/66933/65601 checks; snow is uncalibrated,
and the continuation remains provisional. Full combined log and separate client
log are in the parent directory; finite receipts, logs and TSVs are here.
No release, FPS or scientific acceptance is claimed.
