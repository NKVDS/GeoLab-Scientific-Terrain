# Finite and Headless Client Regression

Product: `geolab-0.3.8-playtest.13.jar`, SHA-256
`8833450c3955ac63ded3b1deda19bac9804d6e3a02ab9e4e5f831d46064aac56`.
Branch: `codex/v5-s1-minimal-scene-20261024`, HEAD `8cf47656ee3d4860bdf0195c42f805ad8063b479`.

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path '.gradle-local').Path
$env:JAVA_TOOL_OPTIONS = '-XX:ActiveProcessorCount=2 -Xmx2G -Djava.awt.headless=true'
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx1536m -XX:ActiveProcessorCount=2' -x downloadAssets verifyV5S1WorldStorage runTallClientClassProbe verifyV5S1PlayableContinuation verifyV5S1Scene verifyV5S1Snow -Pv5WorldRun=finite-slot-20261025-a
```

`BUILD SUCCESSFUL in 1m 23s`. Finite fresh/reopen checks 7/8 full-height chunks,
14,680,064/16,777,216 block reads, preserved finite identity, 51 identity checks
and 173,322 sender-collection checks per process. Both stop with peak native
writes eight and final active writes zero. Delayed IO/exploration are disabled
for finite mode. Both child JVMs exit normally.

The same package passes the client-distribution class probe with 12 classes and
3,853,879 render-window assertions. This uses `clientData`, no game window,
native tracker construction and inert render values; actual ViewArea creation,
GPU rendering, client world and FPS remain unverified. Pure continuation,
scene and snow checks pass 617,659/66,933/65,601 assertions. Snow remains
`calibrated=false`; no Part 1 acceptance is added.

See [fresh receipt](fresh.properties), [reopen receipt](reopen.properties),
[fresh log](fresh.log), [reopen log](reopen.log),
[combined Gradle log](../slot-regressions-gradle.log), and
[client log](../slot-client-class.log). The parent `SHA256SUMS-slot.txt` covers
these files. No desktop, original player world or launcher setting was touched;
no branch switch, commit or push occurred.
