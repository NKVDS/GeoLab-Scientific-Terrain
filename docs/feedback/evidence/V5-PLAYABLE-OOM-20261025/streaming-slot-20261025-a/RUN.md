# Native Save Capacity and Streaming

Branch: `codex/v5-s1-minimal-scene-20261024`.
HEAD: `8cf47656ee3d4860bdf0195c42f805ad8063b479`.
Product: `geolab-0.3.8-playtest.13.jar`, SHA-256
`8833450c3955ac63ded3b1deda19bac9804d6e3a02ab9e4e5f831d46064aac56`.
Separate staged QA SHA-256:
`c0a87de10e873e990bd62fc0a182b0fa3a3728ab169ad2142c81559db31c4bd9`.

## Change

The scientific-dimension save path still caps active native snapshots at eight.
At capacity it now waits for a native completion to free a slot, rather than
joining `ChunkMap.synchronize(false)` behind the whole IO queue. The pinned
26.2 `lambda$save$0` callback decrements the native count on successful and
handled-failure completion; a return injection rotates/completes a capacity
future. A shared lock prevents lost notifications. The waiting server thread
does not pump tasks and cannot reenter another save while waiting.

This keeps synchronous backpressure and can still stall a tick. Deferring
unloads was not implemented: holding full chunks in an unbounded backlog would
move the memory problem elsewhere. Final flush retains native full-drain
semantics. Generation identity and terrain production are unchanged from `.12`.

## Execution

From worktree `build/v4-fixes`:

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path '.gradle-local').Path
$env:JAVA_TOOL_OPTIONS = '-XX:ActiveProcessorCount=2 -Xmx2G -Djava.awt.headless=true'
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx1536m -XX:ActiveProcessorCount=2' -x downloadAssets verifyV5S1WorldStorage -Pv5WorldRun=streaming-slot-20261025-a -Pv5WorldPlayable=true -Pv5WorldExploration=true -Pv5WorldStreaming=true
```

`BUILD SUCCESSFUL in 2m 23s`. This includes compilation; it is not a benchmark
against the `.12` run. Both child processes exited normally. Existing full-height
world, generation identity, native sender and independent-reopen checks pass.
Both delayed real-IO pressure fixtures reach eight snapshots; each records
eight capacity waits and eight resumptions while other writes are still active.
Both flush/stop with zero active writes. Reopen verifies all 16 gold-block edits.
This observes partial resumption in this run; the count is scheduling-dependent,
and the QA requires at least one, rather than an exact count of eight.

The streaming fixture visits 64 full chunks in eight batches with no batch
flush, IO join or GC request. After normal-tick unloading it requires zero
loaded targets and zero writes for five consecutive ticks. Reopen verifies all
64 emerald markers. A pre-baseline flush isolates the preceding fixtures.

| Observation | Fresh | Reopen |
|---|---:|---:|
| Peak sampled heap bytes | 1902641152 | 1485970880 |
| Final sampled heap bytes, no GC request | 1502609408 | 1189895968 |
| Final drain ticks | 162 | 46 |
| Maximum synchronous batch visit ms | 596 | 412 |
| Exploration elapsed ms | 27406 | 5156 |

These sparse samples do not demonstrate a heap reduction. Fresh drain takes
more ticks than the `.12` baseline, and the log still contains server overload
warnings. No smooth-tick, FPS or throughput improvement is claimed. The test
has no player, client chunk residency, GPU rendering or actual network sending.
It does not reproduce the original OOM or identify all cumulative retention.
OSHI process-statistics warnings occur during startup; they do not prevent the
world receipts and are retained in the raw logs.

See [fresh receipt](fresh.properties), [reopen receipt](reopen.properties),
[fresh samples](exploration-fresh.tsv), [reopen samples](exploration-reopen.tsv),
[fresh log](fresh.log), [reopen log](reopen.log), [Gradle log](gradle.log).
Hashes are in `SHA256SUMS.txt`. No desktop, game window, original-world change,
launcher-setting change, branch switch, commit or push was performed.
