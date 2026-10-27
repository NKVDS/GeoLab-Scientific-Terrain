# Bounded Native Exploration and Unload

Branch: `codex/v5-s1-minimal-scene-20261024`.
HEAD: `8cf47656ee3d4860bdf0195c42f805ad8063b479` (existing uncommitted implementation preserved).
Product: `geolab-0.3.8-playtest.12.jar`.
Product SHA-256: `a28009ba95ead803ae947685c52c7e9fdd3c842e7ef17c2b909e7ec634155ab4`.
Separate staged QA SHA-256: `492dc34f1afab8f157fe20f1612b732cb94e9a4cb39d808254be5820f13c7d67`.

The product was unchanged. Only `V5S1ExplorationProbe`, optional wiring in `V5S1WorldProbe`, and Gradle verification wiring were added for this run. The independent QA mod is not part of the product.

## Execution

Working directory: repository worktree `build/v4-fixes` (outer checkout is not the active implementation).

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path '.gradle-local').Path
$env:JAVA_TOOL_OPTIONS = '-XX:ActiveProcessorCount=2 -Xmx2G -Djava.awt.headless=true'
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx1536m -XX:ActiveProcessorCount=2' -x downloadAssets verifyV5S1WorldStorage -Pv5WorldRun=exploration-native-20261025-a -Pv5WorldPlayable=true -Pv5WorldExploration=true
```

Terminal task result: `BUILD SUCCESSFUL in 1m 53s`, 13 actionable tasks, 7 executed / 6 up-to-date. Both child JVMs exited normally. Source run directory is `run-v5-s1-world-verification/trials/exploration-native-20261025-a`; choose a different run ID to repeat, because fresh verification refuses an existing world.

The server binds only loopback with a random port and runs `--nogui`; FML records `Not loading early display in headless mode`. No desktop or windowed game was opened, and the user's original feedback world and launcher settings were not touched.

## Results and Scope

- [Fresh log](fresh.log) and [receipt](fresh.properties): existing 9 full-height chunks / 18,874,368 block reads, sender fixture, real delayed IOWorker pressure check, then eight batches of eight remote full chunks. Writes 64 emerald markers.
- [Independent reopen log](reopen.log) and [receipt](reopen.properties): existing 10 full-height chunks / 20,971,520 block reads, all 16 pressure-fixture edits and all 64 exploration markers verified.
- [Fresh samples](exploration-fresh.tsv) and [reopen samples](exploration-reopen.tsv): every batch explicitly flushes and waits for normal native ticks. All visited targets leave `getChunkNow`, visible holders return to zero, and active writes drain to zero. No extra unload tick or manual ticket removal is used. Six drain ticks include five consecutive absent-target checks.
- Fresh heap samples after advisory GC requests span 353,938,720-355,597,016 bytes, approximately 338-339 MiB; reopened samples span 174,300,360-205,927,176 bytes, approximately 166-196 MiB. These are post-drain samples, not a peak or a comparison with the original client.
- At the final batch sample, collected target weak references are fresh 56/64 and reopened 64/64. Post-stop receipts record 61/64 and 64/64. Remaining references have no diagnosed cause. GC requests are advisory; collection count is recorded without a pass threshold.
- Whole-diagnostic visible-holder peaks 2,831/3,335 include pre-baseline fixtures and intermediate generation neighbors, not exclusively full chunks. Baseline heap has no GC request and cannot establish measured savings relative to later samples.
- Fresh explicit batch flush takes 5,660 ms initially and 1,859-2,214 ms thereafter. Reopen takes 1,226 ms initially and 42-125 ms thereafter. Per-batch flushing prevents a growing snapshot queue and changes shutdown conditions; it does not establish smooth saving or continuous-flight performance.

The inspected V5 generator/continuation has no coordinate-growing cache, and these drained batches show no sustained fresh-heap growth. This does not rule out all caches or native retention and does not reproduce thousands of simultaneously resident client chunks, network delivery, actual rendering, GPU resources, FPS or the original OOM. Scientific/Part 1 acceptance stays 0/79 and 0/6. No branch switch, commit or push was performed.

Files are hashed in [SHA256SUMS.txt](SHA256SUMS.txt). The original parent evidence manifest continues to cover the earlier `.12` package checks; this new run has its own manifest.
