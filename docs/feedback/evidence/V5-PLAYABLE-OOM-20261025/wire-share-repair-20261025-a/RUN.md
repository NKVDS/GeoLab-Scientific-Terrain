# Read-Only Packet Storage Repair

Product: `geolab-0.3.8-playtest.16.jar`, SHA-256
`0919ce978690f0ad61d3b77be29b62b3efd29d15736ed6e7da9f06a7b8c39799`.
Branch `codex/v5-s1-minimal-scene-20261024`, HEAD
`8cf47656ee3d4860bdf0195c42f805ad8063b479`.

## Narrow Production Change

The common `ScientificPackedSerializationMixin` intercepts the pinned native
`PalettedContainer.Data` size/write methods only for the existing managed
storage wrapper. Size uses the backing array length; writing copies primitive
long values into the buffer, with the original bits/palette/payload order.
No array reference escapes. The outer container lock and native read path
remain unchanged. Unmanaged native storage executes the original methods.
Mutable raw export and mutation still detach before access. There is no
global pool, terrain/history, storage format or generation identity change.

Source authority is `build/moddev/artifacts/minecraft-patched-26.2.0.76-sources.jar`:
`PalettedContainer.Data.getSerializedSize`/`write` and
`FriendlyByteBuf.writeFixedSizeLongArray`. The latter writes longs without
altering or retaining the input array. The repair does not expose that array
even to the destination buffer.

## Command and Lifecycle

From `build/v4-fixes`:

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path '.gradle-local').Path
$env:JAVA_TOOL_OPTIONS = '-XX:ActiveProcessorCount=2 -Xmx2G -Djava.awt.headless=true'
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx1536m -XX:ActiveProcessorCount=2' -x downloadAssets verifyV5S1WorldStorage -Pv5WorldRun=wire-share-repair-20261025-a -Pv5WorldPlayable=true -Pv5WorldSectionStorage=true -Pv5WorldExploration=true -Pv5WorldStreaming=true
```

`BUILD SUCCESSFUL in 2m`, including compilation, not a performance benchmark.
Fresh/independent JVM reopen read 9/10 full-height chunks and
18,874,368/20,971,520 blocks. All 16 delayed real-IO gold edits and all
64 streaming emerald edits are verified independently on reopen. Both
pressure runs reach eight snapshots and eight partial resumptions, with
zero active writes after flush and shutdown. Native FULL/proto/ordinary
dimension, copy/raw export/palette resize and repeated wire controls pass.

## Payload Census

Each population covers the same nine deliberately boundary-focused chunks:

| Block-array payload bytes | Fresh | Independent reopen |
|---|---:|---:|
| Server before packet serialization | 47104 | 47104 |
| Server after packet serialization | 47104 | 47104 |
| Native save copies after packet serialization | 47104 | 47104 |
| Native full-chunk received population | 47104 | 47104 |
| Bare per-section packet decode before full-chunk compaction | 1646592 | 1646592 |
| Native wire bytes | 1733165 | 1686297 |

The first four populations have zero equal-but-distinct block bytes. In `.15`
server arrays after serialization were 1,646,592 bytes. Wire sizes are unchanged.
The eight repeated native mixed-section writes match their pre-sharing native
bytes exactly and preserve source, peer and copy backing identities; editing a
copy afterwards leaves source and peer unchanged. Actual native full-chunk
packet read/refresh and raw-array aliasing controls also pass.

This is payload accounting, not a retained-heap or FPS measurement. Sections
read in isolation are not automatically compacted; full-chunk receive is.
Previously exported/mutated exclusive arrays need not re-share, and palette,
container, lighting, rendering and other allocations are not reduced by this
specific repair.

## Streaming Limits

| Observation | Fresh | Independent reopen |
|---|---:|---:|
| Targets / batches | 64 / 8 | 64 / 8 |
| Per-batch flush / GC requests | 0 / 0 | 0 / 0 |
| Loaded targets after drain | 0 | 0 |
| Peak sampled heap bytes | 1942487040 | 1334238624 |
| Final sampled heap bytes | 1441792000 | 1111040480 |
| Final drain ticks | 132 | 37 |
| Maximum synchronous batch visit ms | 644 | 371 |
| Weak targets collected at post-stop receipt | 32 | 32 |

Sparse heap samples remain high and are not a controlled performance comparison.
A fresh overload warning remains; final fresh saving starts at 16:27:04 and
all dimensions save at 16:27:09. No smooth-saving, total-heap improvement,
long-flight FPS or original-OOM-elimination conclusion follows. This is a
bounded no-player server fixture, not actual client network delivery or GPU
rendering. Raw logs, receipts, TSVs, staged QA and relevant sources are archived.
No window, desktop, original world/settings, launcher, branch switch, commit or
push was used. Scientific acceptance remains 0/79 and supporting items 0/6.
