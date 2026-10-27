# Same-Package Finite and Client Compatibility

Product: `geolab-0.3.8-playtest.14.jar`, SHA-256
`4989620532f5e5abbd28cc38626ea815a4b8387c307c948f088a5dc742847349`.
Branch: `codex/v5-s1-minimal-scene-20261024`, HEAD `8cf4765`.

The completed combined regression command used the existing isolated Gradle
cache, `JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=2 -Xmx2G -Djava.awt.headless=true`,
`--no-daemon --no-configuration-cache --no-parallel --max-workers=2`, a 1536 MiB
Gradle heap, `-x downloadAssets`, and these tasks/properties:

```text
verifyV5S1WorldStorage -Pv5WorldRun=packed-finite-20261025-a
runTallClientClassProbe verifyV5S1PlayableContinuation verifyV5S1Scene verifyV5S1Snow
```

The combined log is `../packed-regressions-20261025-a-gradle.log`;
`BUILD SUCCESSFUL in 1m 31s` includes compilation and is not a benchmark.
Both dedicated-server processes use `--nogui`, localhost and a random port.
Fresh/reopen verify 7/8 full-height chunks, 14680064/16777216 blocks, finite
generation identity, saved edits and a new finite chunk. Each passes 173322
sender checks; peak active saves is eight and writes after stop are zero.
This finite run does not enable the playable delayed-IO/storage census fixture.

The same product passes client-distribution transformation, including the new
received-chunk hook, 12 class checks, 3853879 window assertions and 20 native CPU
render allocation checks. The archived client log is `../packed-client-class.log`.
No window, client world, GPU, actual network delivery or FPS is tested.
Pure continuation/scene/snow checks are 617659/66933/65601; snow is uncalibrated.

The fresh log is copied from the native preserved
`logs/latest.160867759163100.prior`; reopen is copied from `logs/latest.log`.
Both properties files and both logs carry the exact product SHA above. No
existing player world, launcher setting, desktop operation, branch switch,
commit or push was involved. Scientific acceptance remains 0/79 and 0/6.
