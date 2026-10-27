# Native Reload Storage Repair

Product: `geolab-0.3.8-playtest.15.jar`, SHA-256
`c80cdeda4cf68bdf8cbbdea4227831aa1916c190064044d7a9a54f26f08a6bd0`.
Branch `codex/v5-s1-minimal-scene-20261024`, HEAD
`8cf47656ee3d4860bdf0195c42f805ad8063b479`.

## Change and Controls

Native `SerializableChunkData.read` returns are compacted before publication
when the actual generator is V5 and the dimension type is the registered
scientific tall world. The existing helper also requires minY -2048 and
height 8192. FULL results expose their wrapped sections through
`ImposterProtoChunk.getSections`; unfinished proto results use their own.
The pinned source is `minecraft-patched-26.2.0.76-sources.jar`, native read
lines 245-366. Terrain, generation identity, format and pool scope are unchanged.

The independent native NBT control serializes detached mixed sections, parses
them and invokes the transformed native read. It checks FULL and proto
branches, ordinary Nether storage, copy/edit isolation and exported raw-array
mutation isolation. These controls do not themselves use disk or publish
fixture chunks. Actual disk loading is tested separately by independent JVM
reopen and pre-serialization census; the same census failed on unchanged `.14`.

## Command

From `build/v4-fixes`:

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path '.gradle-local').Path
$env:JAVA_TOOL_OPTIONS = '-XX:ActiveProcessorCount=2 -Xmx2G -Djava.awt.headless=true'
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx1536m -XX:ActiveProcessorCount=2' -x downloadAssets verifyV5S1WorldStorage -Pv5WorldRun=loaded-repair-20261025-a -Pv5WorldPlayable=true -Pv5WorldSectionStorage=true -Pv5WorldExploration=true -Pv5WorldStreaming=true
```

`BUILD SUCCESSFUL in 1m 55s`, including compilation, not a speed benchmark.
Both processes stop and save normally. World reads are 9/10 full-height
chunks and 18874368/20971520 blocks. All 16 delayed real-IO gold edits and
64 streaming emerald edits are independently verified on reopen. Each pressure
fixture reaches eight snapshots and eight partial resumptions; active writes
after flush and shutdown are zero. Sender/identity/packet/copy/raw controls pass.

## Census and Streaming Limits

Across the same nine deliberately boundary-focused chunks, fresh/reopen
pre-serialization block arrays total 47104/47104 bytes with zero
equal-but-distinct bytes. Previous `.14` reopen totaled 1646592 bytes.
Native section wire sizes remain 1733165/1686297 fresh/reopen. Serialization
still conservatively detaches storage; after serialization server arrays again
total 1646592 bytes. Previously exported/mutated exclusive arrays need not
re-share. This is a sample payload result, not total retained-heap reduction.

| Observation | Fresh | Independent reopen |
|---|---:|---:|
| Streaming targets / batches | 64 / 8 | 64 / 8 |
| Per-batch flush / GC requests | 0 / 0 | 0 / 0 |
| Loaded targets after final drain | 0 | 0 |
| Peak sampled heap bytes | 1895825408 | 1318584320 |
| Final sampled heap bytes | 1460666368 | 1201668096 |
| Final drain ticks | 146 | 36 |
| Maximum synchronous batch visit ms | 663 | 341 |
| Weak targets collected at batch-eight sample | 0 | 16 |
| Weak targets collected at post-stop receipt | 31 | 16 |

Heap sampling is sparse and no explicit GC is requested. Remaining weak
references are not classified as leaks. A fresh server-overload warning remains;
fresh saving starts at 16:06:55 and all dimensions save at 16:07:00. These are
small server fixtures without a player, actual network delivery or rendering.
No FPS, smooth-save or original-OOM-elimination conclusion follows.

Raw logs, receipts, TSVs, exact independent QA JAR and relevant sources are
archived here. Same-package finite/client/generation regressions and package
readback are indexed in the parent manifest. No game window, desktop control,
player world/settings, launcher, branch switch, commit or push was used.
Scientific acceptance remains 0/79 and supporting deliverables 0/6.
