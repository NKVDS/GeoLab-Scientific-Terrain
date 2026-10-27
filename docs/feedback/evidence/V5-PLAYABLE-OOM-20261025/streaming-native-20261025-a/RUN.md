# Native Streaming Baseline

Product: `geolab-0.3.8-playtest.12.jar`, SHA-256
`a28009ba95ead803ae947685c52c7e9fdd3c842e7ef17c2b909e7ec634155ab4`.
Branch: `codex/v5-s1-minimal-scene-20261024`, HEAD `8cf47656ee3d4860bdf0195c42f805ad8063b479`.

The QA-only streaming mode visits eight batches of eight remote full chunks,
with two ordinary ticks between batches. It does not flush, join IO or request
GC between batches. A single pre-baseline flush isolates the preceding world
and delayed-save fixtures. After the final visit it waits for all targets to
leave `getChunkNow` and active writes to reach zero for five consecutive ticks.
There is no player, renderer or network delivery in this workload.

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path '.gradle-local').Path
$env:JAVA_TOOL_OPTIONS = '-XX:ActiveProcessorCount=2 -Xmx2G -Djava.awt.headless=true'
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx1536m -XX:ActiveProcessorCount=2' -x downloadAssets verifyV5S1WorldStorage -Pv5WorldRun=streaming-native-20261025-a -Pv5WorldPlayable=true -Pv5WorldExploration=true -Pv5WorldStreaming=true
```

`BUILD SUCCESSFUL in 1m 42s`. Fresh writes 64 emerald markers; an independent
JVM reopens this isolated world and verifies all 64, plus the preceding 16
gold-block edits. Snapshot peaks are eight, final active writes and loaded
targets zero, batch flushes and GC requests zero in both processes.

| Observation | Fresh | Reopen |
|---|---:|---:|
| Peak sampled heap bytes | 1868038144 | 1246232576 |
| Final sampled heap bytes, no GC request | 1300234240 | 1246232576 |
| Final drain ticks | 93 | 48 |
| Maximum synchronous batch visit ms | 594 | 305 |
| Exploration elapsed ms | 27222 | 5150 |

These are sparse heap samples, not allocation peaks or retained-heap
measurements. Weak-reference collection without a GC request has no pass
threshold and cannot establish a leak. This small server workload does not
reproduce the original 3714 resident client chunks, continuous flight or FPS.
Heap use remains substantial; no release-readiness or OOM-elimination claim
follows. The `.12` full-queue save barrier remains in this baseline.

Files: [receipts](fresh.properties), [reopen receipt](reopen.properties),
[fresh samples](exploration-fresh.tsv), [reopen samples](exploration-reopen.tsv),
[fresh log](fresh.log), [reopen log](reopen.log), [Gradle log](gradle.log).
Hashes are in `SHA256SUMS.txt`. No window, desktop operation, original-world
change, launcher-setting change, branch switch, commit or push was performed.
