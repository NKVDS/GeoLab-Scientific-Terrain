# Packed Block Storage Repair Prototype

Product: `geolab-0.3.8-playtest.14.jar`, SHA-256
`4989620532f5e5abbd28cc38626ea815a4b8387c307c948f088a5dc742847349`.
Branch `codex/v5-s1-minimal-scene-20261024`, HEAD
`8cf47656ee3d4860bdf0195c42f805ad8063b479`.

## Implementation

Identical packed block arrays are pooled within one 8192-high chunk after V5
generation and after native `LevelChunk.replaceWithPacketData` in the registered
scientific dimension. There is no global pool. Containers, palettes, locks and
sections stay independent. First canonical storage is copied to avoid aliases
from previously exported native raw arrays. Native mutations and raw-array
exports detach shared backing before writing; copies share only immutable data.
Arrays smaller than 256 longs, including tiny biome arrays, are excluded.
Wire format, terrain and saved generation identity are unchanged.

Important limits: native packet serialization also calls the mutable raw getter,
so it conservatively detaches the server arrays. Native Anvil reload has no new
compaction hook. Previously exported/mutated wrappers stay exclusive, including
when native packet refresh reuses them; repeat packets need not stay pooled.
This prototype therefore cannot be described as persistent server compression
or universal deduplication. It adds wrappers and a bounded temporary per-chunk
map; total retained-memory benefit and CPU overhead have not been measured.

## Execution

From `build/v4-fixes`:

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path '.gradle-local').Path
$env:JAVA_TOOL_OPTIONS = '-XX:ActiveProcessorCount=2 -Xmx2G -Djava.awt.headless=true'
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx1536m -XX:ActiveProcessorCount=2' -x downloadAssets verifyV5S1WorldStorage -Pv5WorldRun=packed-storage-20261025-a -Pv5WorldPlayable=true -Pv5WorldSectionStorage=true
```

`BUILD SUCCESSFUL in 1m 38s`, including compilation, not a speed benchmark.
Both processes exit normally. World checks read 9/10 full-height chunks and
18,874,368/20,971,520 blocks. Census covers the same nine chunks in each process.
Both actual delayed-IO fixtures reach eight active snapshots and eight partial
resumptions, finish with zero writes, and the independent reopen verifies all
16 gold-block edits. Existing sender and identity checks pass.

The additional QA uses the actual full-chunk native packet method and its
RETURN mixin on detached `LevelChunk` objects, with the real server level as
context. No fixture chunk is published into a world/cache, no client is
constructed and there is no actual network delivery. Each process performs
18 full-chunk reads (initial plus refresh), compares every section's blocks and
biomes, and verifies a copy made before a refresh retains its independent edit.
Direct native tests cover set/getAndSet, native section copies, raw mutation,
preexisting raw exports, copy after export, palette expansion beyond four bits,
tiny-array exclusion and ordinary Nether dimension/height controls. QA-only
reflection observes immutable backing without detaching it through `getRaw`.

## Payload Results

Values are summed within each population over nine chunks; shared arrays are
counted once per chunk. Different populations are not deduplicated together.

| Population | Fresh block bytes | Reopen block bytes |
|---|---:|---:|
| `.13` baseline native server/copy/section wire read | 1646592 | 1646592 |
| `.14` server before diagnostic serialization | 47104 | 1646592 |
| `.14` native copy before diagnostic serialization | 47104 | 1646592 |
| `.14` server after serialization | 1646592 | 1646592 |
| `.14` per-section wire read without chunk hook | 1646592 | 1646592 |
| `.14` native full-chunk initial receive, hook active | 47104 | 47104 |

Initial received block arrays retain zero equal-but-distinct payload bytes,
versus 1,599,488 in the baseline. That is 97.1% fewer payload bytes in this
specific boundary-focused sample, not 97.1% less total chunk/client/world heap.
Wire lengths remain exactly 1,733,165 fresh / 1,686,297 reopen, matching baseline.
Fresh/reopen biome payload remains 36,864/0 bytes. All containers remain separate.

Fresh saves still take several seconds (saving starts 15:49:44, all dimensions
saved 15:49:50). OSHI warnings remain. This does not certify smooth saves,
long-flight FPS, retained heap or elimination of the original OOM.

Raw receipts, logs, TSVs, exact QA JAR, diagnostic and production sources,
shared-wrapper bytecode and hashes are archived here. Finite lifecycle, client
distribution transform and pure generation regressions are linked in the parent
[manifest](../README.md). No windowed game, desktop operation, player save,
settings, launcher, branch switch, commit or push was used. Finite mode remains;
scientific acceptance stays 0/79 and supporting deliverables 0/6.
