# Playable Feedback Investigation

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

Branch: `codex/v5-s1-minimal-scene-20261024`, base `8cf4765`.

## User Observation and Scope

The user reported fast initial generation, an isolated high valley with very steep outer sides, plausible long gentle slopes and small hills, and promising snow. After flying and loading more chunks, the client progressively slowed to about 5-6 FPS and ran out of Java heap during save/exit.

This investigation uses offline files and bounded headless fixtures only. No client window or desktop control is authorized. The original test world is preserved and is not migrated, reopened in Minecraft, or modified.

## Original Evidence

Instance: `run-v5-s1-client-verification-20261025`.
World: `saves/V5-PLAYABLE-TEST-20261025`.
Original product: `geolab-0.3.8-playtest.10.jar`, SHA-256
`9cbcb59ef8cfc6f1819a4f21e7a727bd85f80acec79fab9253cdaaefa6c82d92`.

Options recorded render distance 32 and simulation distance 12. At 12:31:43 the telemetry recorded 8,070,901,216 used heap bytes out of 8,405,385,216, 3,714 client chunks, and 4,857 ms of GC in a 5.619-second sample. Frame p95 was about 674.6 ms. Save/exit started at 12:31:44-45; the IO worker reported `OutOfMemoryError: Java heap space` at 12:32:59, followed by the render thread. No useful allocation stack or heap dump was available. These observations establish heap exhaustion, not a uniquely identified leak.

## Confirmed Defects and Remaining Hypotheses

- The inherited scene uses an outlet datum of Y=1000 by default. The old outer field used Y=166 as an absolute datum and blended between them in 192 blocks. The previous one-block boundary test missed the steep drop across the rest of that band.
- Native 26.2 `PlayerChunkSender.collectChunksToSend` bypasses its quota on a memory connection. The existing inert native fixture demonstrates 256 collected chunks for quota 9. Large tall-world packets can therefore arrive in bursts.
- Native `ChunkMap.saveAllChunks(true)` and unload saves do not use the eager-save path's active-write bound. Each save copies section/light data and schedules serialization before disk completion. A large queue can retain many snapshots and NBT arrays. This is a concrete unbounded queue path, but its exact contribution to the user's heap exhaustion was not measured.
- At render distance 32, each pinned native `RotatingSectionStorage` eagerly creates 65 * 65 * 512 = 2,163,200 values in this 8192-block-tall world. Both `ViewArea` render sections and `SectionUpdateTracker` use this shape. The new bounded storage reduces each to 65 * 65 * 65 = 274,625 values. This is an entry count, not a measured heap reduction or proof that these objects caused the reported OOM.
- The proposed source-light expansion hypothesis was disproved: packet construction calls `data.copy().getData()`, preserving the source layer's compact representation.

## Scientific Limits

The finite scene remains a separate frozen fixture. Its inherited relief is a declared initial condition. The playable outer field is still a provisional analytic adapter, not a calibrated causal history. Removing an artificial elevation mismatch does not establish geological validity, and the Part 1 acceptance ledger remains unchanged.

## Fix and Verification

The full-transition regression failed before the fix at `(147,-128)` with a 3-block height step per metre. It samples 40 rays across the whole transition and corners, including multiple seeds and elevation datums; the previous immediate-boundary check did not cover this failure.

Continuation v2 uses the inherited outlet datum for the outer relief and a 768-metre transition. Finite S1 and the analytic field's relative snow thresholds are preserved. Saved v1 playable generators are rejected rather than silently changed.

The full-transition regression now passes 617,659 checks. Five sampled profiles each cover 40 rays over 1,536 metres, including corners: seed 73 at datum 1000 and seeds 0/-918273 at datums 800/1400. Their largest sampled integer height step is one block per metre; relative elevations span -1 to 272 metres. This establishes removal of the sampled datum cliff, not geological calibration or a global slope guarantee. Scene and snow regressions also pass (66,933 and 65,601 checks); snow remains explicitly uncalibrated. See [regression log](../feedback/evidence/V5-PLAYABLE-OOM-20261025/regression-final-gradle.log).

Two native-path bounds now apply only to the registered `geolab:scientific_tall_overworld` dimension type with minY -2048 and height 8192:

- Chunk sender collection respects the native quota and caps each returned batch at eight. Deferred chunks return to the native pending set. The transformed-native collection fixture checks loss/duplication, quotas, repeated draining and ordinary-world behavior; it does not send real network packets.
- Before a dirty chunk save copies section/light data, eight active writes trigger synchronous backpressure. The `.12` prototype waited for native `ChunkMap.synchronize(false)`; `.13` waits for an individual completion to release capacity, as documented below. This covers unload and flush paths as well as eager saving. It does not bound all resident chunks, rendering storage or total heap.

The client render fix wraps storage construction in both `ViewArea` and `SectionUpdateTracker`. It retains a vertical window around the camera, reuses overlapping section objects and resets only values entering that window. Full 512-section world bounds remain available to the native Octree. This is bounded eager allocation, not sparse allocation. Selection uses the exact min/max section bounds of the scientific tall world; another dimension with those same bounds would also match. Nonmatching-height dimensions retain native storage.

The headless native-tracker and inert-render-value probe passes 3,853,879 assertions. It covers teleports, camera positions outside world bounds, window edges, aliasing, complete iteration/release coverage, dirty-state reset on reentry, overlap identity and ordinary-height native behavior. A one-section move along one axis resets 4,225 values. It checks the transformed `SectionUpdateTracker` constructor and transforms the `ViewArea` class; it does not construct a real `ViewArea`, initialize GPU rendering or measure FPS. See [client verification](../feedback/evidence/V5-PLAYABLE-OOM-20261025/render-window-final-gradle.log).

Earlier repair prototype: `build/libs/geolab-0.3.8-playtest.12.jar`, SHA-256
`a28009ba95ead803ae947685c52c7e9fdd3c842e7ef17c2b909e7ec634155ab4`.
Package readback verifies this version, all three new mixin registrations and their bytecode, the bounded storage and its window class, continuation v2 and absence of the independent QA mod/classes. Runtime probe classes remain in the product; this is not a claim that it contains no test code. The following earlier package checks use this exact SHA; `.13` evidence is separate below.

The bounded dedicated-server fixtures use a 2 GiB game heap, two visible processors, a 1.5 GiB Gradle heap and sequential tasks. The fresh playable world and its independent-JVM reopen pass with 9/10 full-height chunks and 18,874,368/20,971,520 block reads. Both runs pass the sender fixture (173,322 checks). Each pressure fixture first drains initial saves, dirties 16 chunks, delays the real IOWorker, exercises the eight-write limit and finishes with zero active writes. The independent reopen verifies all 16 persisted gold-block edits; this detects dropped saves as well as the queue bound. Post-stop receipts also require peak writes <= 8 and zero active writes.

The finite mode also passes fresh/independent-JVM reopen on the same current package, reading 7/8 full-height chunks and 14,680,064/16,777,216 blocks. It retains the finite generation identity, passes the sender fixture and drains writes to zero after stopping. Its fresh save/stop takes about five seconds; the deliberately delayed 16-chunk pressure fixture runs only in playable mode. See [finite package verification](../feedback/evidence/V5-PLAYABLE-OOM-20261025/finite-render-window-final-gradle.log).

The same JAR passes the headless client-distribution class transform probe (`classes=12`, `game_window=false`). This is a `clientData` task, not a rendered client world. The [playable lifecycle log](../feedback/evidence/V5-PLAYABLE-OOM-20261025/playable-render-window-final-gradle.log) and [client-class log](../feedback/evidence/V5-PLAYABLE-OOM-20261025/render-window-final-gradle.log) record separate tasks. Archived receipts, per-process logs, package check and hashes are indexed in [the evidence manifest](../feedback/evidence/V5-PLAYABLE-OOM-20261025/README.md).

## Bounded Exploration and Unload Diagnostic

The optional QA-only `-Pv5WorldExploration=true` extends the existing fresh/reopen lifecycle. Trial `exploration-native-20261025-a` passed `verifyV5S1WorldStorage` in 1m 53s on the unchanged `.12` product SHA above. Only the separate QA harness and Gradle verification wiring changed. No new product version was built.

After the existing world and delayed-IO checks, each process waits for a stable native holder count, visits eight batches of eight remote full chunks, explicitly flushes each batch and waits through normal server ticks for all visited targets to leave `getChunkNow`. The QA does not call an extra unload tick or remove native tickets. Fresh generation writes 64 emerald markers; the independent-JVM reopen verifies all 64. The existing 16 gold-marker checks, full-height reads, identity checks and sender fixture also pass. Per-batch flushes intentionally prevent a growing save backlog, so this is a post-save retention diagnostic, not continuous flight or a loaded-player workload.

| Observation | Fresh process | Independent reopen |
|---|---|---|
| Targets / batches | 64 / 8 | 64 / 8 |
| All visited targets absent after each drain | Yes | Yes |
| Visible holders after each drain | 0 | 0 |
| Active writes after each drain and shutdown | 0 | 0 |
| Heap samples after advisory GC requests | 353,938,720-355,597,016 bytes (about 338-339 MiB) | 174,300,360-205,927,176 bytes (about 166-196 MiB) |
| Weak references collected at final batch sample | 56 / 64 | 64 / 64 |
| Weak references collected in post-stop receipt | 61 / 64 | 64 / 64 |
| Explicit batch flush | First 5,660 ms, later 1,859-2,214 ms | First 1,226 ms, later 42-125 ms |

Both runs record at most six drain ticks, including five consecutive absent-target checks. Peak visible-holder counts are 2,831/3,335 over the whole diagnostic, including pre-baseline world fixtures and intermediate generation neighbors; these counts are not full resident-chunk counts. The pre-baseline heap samples have no GC request and must not be compared with post-GC samples as a measured memory saving. GC is advisory, and remaining weak references are not classified as a leak or given an unmeasured cause.

No heap growth across the sampled drained fresh batches was observed, and many earlier chunks were actually collected. This narrows the tested path: no coordinate-growing cache was found in the inspected V5 generator/continuation, and this small post-save/unload workload did not retain all visited full chunks. It does not rule out caches elsewhere, retained native resources, simultaneous residency of thousands of client chunks, renderer/GPU allocation or the original flight OOM. The multi-second explicit flushes also remain a performance concern. Logs, receipts and TSV samples are archived in [the exploration evidence](../feedback/evidence/V5-PLAYABLE-OOM-20261025/exploration-native-20261025-a/RUN.md).

## Streaming Without Batch Flush and Save Capacity

The QA-only streaming fixture visits eight batches of eight remote FULL chunks,
with two ordinary ticks between batches and no per-batch flush, IO join or GC
request. It waits for native unloading and zero active writes at the end. A
pre-baseline flush isolates earlier fixtures. On the unchanged `.12` product,
`streaming-native-20261025-a` passes fresh/independent reopen and verifies all 64
emerald markers and 16 earlier gold markers. Peak sampled heap is
1,868,038,144/1,246,232,576 bytes; final drain takes 93/48 ticks. This improves
coverage of native unload saves, but is still a small server fixture without a
player, renderer or real network sending. See [baseline evidence](../feedback/evidence/V5-PLAYABLE-OOM-20261025/streaming-native-20261025-a/RUN.md).

Current repair prototype: `build/libs/geolab-0.3.8-playtest.13.jar`, SHA-256
`8833450c3955ac63ded3b1deda19bac9804d6e3a02ab9e4e5f831d46064aac56`.
Its only additional production behavior change is save-capacity waiting.
The eight-snapshot limit remains; a completed native write releases a slot
without requiring the entire queue to drain. A lock and rotating future avoid
lost notifications; the server does not pump tasks while waiting. The pinned
native completion decrements the count on success and handled write failure.
Final flush still drains all native writes. This remains synchronous and can
stall a tick. Deferring unloads was not implemented because an unbounded queue
of retained full chunks would shift rather than bound memory pressure.

On this exact `.13` package, `streaming-slot-20261025-a` passes in 2m 23s,
including compilation. Both delayed real-IO pressure fixtures reach eight
snapshots, record eight waits and eight partial resumptions while other writes
remain active, and finish with zero writes. Independent reopen verifies all
16 gold edits and 64 emerald markers. Streaming batch flushes/GC requests are
zero. Peak sampled heap is 1,902,641,152/1,485,970,880 bytes, final sampled heap
1,502,609,408/1,189,895,968 bytes, and final drain takes 162/46 ticks.
Fresh/reopen maximum synchronous batch visits are 596/412 ms. These sparse
samples do not demonstrate reduced heap use or smoother ticks; fresh drain is
longer than the baseline, and overload warnings remain. No direct performance
comparison is claimed. See [capacity and streaming evidence](../feedback/evidence/V5-PLAYABLE-OOM-20261025/streaming-slot-20261025-a/RUN.md).

The same `.13` package passes finite fresh/reopen (7/8 full-height chunks,
14,680,064/16,777,216 reads, finite identity retained, zero writes after stop),
headless client class/storage checks (12 classes, 3,853,879 storage assertions),
and continuation/scene/snow regressions (617,659/66,933/65,601 checks).
The combined regression task passes in 1m 23s. Package readback confirms version,
IO/sender/render mixins, capacity-future bytecode, storage/window classes,
continuation v2 and absence of independent QA classes. The scene/history identity
is unchanged. Evidence and separate `.13` hashes are indexed in [the manifest](../feedback/evidence/V5-PLAYABLE-OOM-20261025/README.md).

## Native Render CPU Allocation Diagnostic

The unchanged `.13` product now passes an additional separate client-hooks QA
fixture using actual pinned native `RenderSection` constructors and resets.
An allocated-fields dispatcher has only the reset lock and an empty GPU-buffer
map; its real GPU constructor is never invoked. CPU mesh fixtures verify
overlap retention, horizontal slab reset/reuse, vertical overlap, teleport
release and no repeated close of old meshes. The task and existing client
regressions pass in 29 seconds with 20 new assertions and the same product SHA.

Current-thread cumulative allocation counters give 33,906,632 bytes for native
full-height radius 8 versus 884,608 bytes for the window at radius 8. Window
radius 16/32 construction allocates 6,468,792/49,432,632 bytes. Thirty-two
horizontal section moves create no additional RenderSections but still allocate
native AABBs (8,654,336 thread bytes at window radius 32). These are allocation
samples, not retained heap or GPU memory. Native full-height radius 32 was not
constructed; no extrapolated byte saving is claimed. This supports keeping the
window implementation but does not identify the original OOM's retention cause
or establish sustained-flight performance. See [method, raw log, QA source and
hashes](../feedback/evidence/V5-PLAYABLE-OOM-20261025/native-render-allocation-20261025-a/RUN.md).

## Earlier .14 Packed Storage Result

The preceding repair prototype is `build/libs/geolab-0.3.8-playtest.14.jar`, SHA-256
`4989620532f5e5abbd28cc38626ea815a4b8387c307c948f088a5dc742847349`.
It shares immutable identical block-state arrays within each chunk after V5
generation and initial native full-chunk packet receive. Copies and mutations
remain independent; raw-array exports detach. There is no global pool. On nine
deliberately boundary-focused chunks, initial received block payload falls from
1646592 to 47104 bytes. This is 97.1% fewer array payload bytes in that sample,
not a total client heap or FPS measurement. Serialization detaches server
arrays, native disk reload is not compacted, and refreshed exclusive arrays
need not remain shared. Wire sizes match the baseline. Terrain and generation
identity are unchanged from `.13`.

The exact `.14` package passes playable fresh/independent reopen, native packet
read/refresh and aliasing controls, delayed real-IO pressure with all 16 edits
preserved, finite fresh/independent reopen, headless client transformation and
generation/snow regressions. Methods, raw receipts, package readback and hashes
are in [the manifest](../feedback/evidence/V5-PLAYABLE-OOM-20261025/README.md).
No loaded-player streaming run or long-flight validation was performed on `.14`;
earlier `.13` streaming evidence must not be attributed to this package.

## Native Disk Reload Repair and Decision

The earlier disk-reload repair prototype is `build/libs/geolab-0.3.8-playtest.15.jar`, SHA-256
`c80cdeda4cf68bdf8cbbdea4227831aa1916c190064044d7a9a54f26f08a6bd0`.
A new regression first reproduced the `.14` omission on an independent JVM
reopen: chunk `[-8,-8]` retained 415744 equal-but-distinct block-array bytes.
The `.15` RETURN hook compacts native `SerializableChunkData.read` results only
for a V5 generator in the registered scientific tall dimension. Both FULL and
unfinished proto results are covered. Native Nether reads retain their storage;
edit/copy/raw-export isolation controls pass. No global pool, terrain, history,
save format or generation identity change was added.

The exact package passes playable fresh/reopen with 9/10 full-height chunks,
18,874,368/20,971,520 block reads and all 16 delayed-IO edits preserved. Across
the same nine boundary-focused chunks, pre-serialization block payload on
reopen is now 47104 bytes instead of 1646592, with zero equal-but-distinct
bytes. Fresh also records 47104 bytes. Native wire sizes remain 1733165/1686297
bytes. Serialization still detaches arrays, and previously exported or mutated
exclusive arrays need not re-share; this is not persistent compression or a
measured total-heap improvement.

Both processes also pass 64-target streaming with no per-batch flush or GC
requests, and independent reopen verifies every marker. Active writes after
shutdown are zero. Peak sampled heap remains 1895825408/1318584320 bytes;
final drain takes 146/36 ticks and maximum synchronous batch visits are
663/341 ms. Fresh retains a server-overload warning and takes about five
seconds from saving worlds to all dimensions saved. These sparse samples do
not establish better memory use, smooth saves or FPS.

Same-package finite fresh/reopen, headless client class/window/native CPU
render checks and continuation/scene/snow regressions pass in a combined
1m 24s task. Scientific acceptance is unchanged. Failed baseline, raw receipts,
TSVs, native-read controls and package readback are linked from
[the evidence manifest](../feedback/evidence/V5-PLAYABLE-OOM-20261025/README.md).

The user's cliff concern was justified by a height-datum defect. Keep the finite fixture and the separately versioned playable prototype, with the corrected datum. Continue treating the outer field as provisional rather than a scientifically accepted landscape. Later client testing must create a new test world because v1 playable generators are not migrated.

The sender/save bounds and bounded renderer storage pass the stated fixtures, but they are not evidence that long-flight memory exhaustion is eliminated. The earlier `.12` playable fresh run takes about nine seconds from `Saving worlds` at 14:20:33 to completed saving at 14:20:42. The new streaming fixture avoids per-batch flushing but still does not repeat a loaded-player shutdown workload; overload warnings and substantial heap use remain. Saving is not certified smooth. Renderer entries at radius 32 are 87.3% fewer per storage, but retained client heap, GPU costs and actual rendering remain unmeasured. The generator inspection and bounded unload diagnostics narrow one retention hypothesis without ruling out all caches or other cumulative paths. Do not silently change user settings or claim measured FPS improvements.

Real-client FPS, sustained exploration, end-to-end network sending, the cumulative heap-retention cause and recovery of the original crashed save remain unverified. This is a repair prototype, not a release-ready build. Part 1 acceptance remains `0/79`, with `0/6` supporting deliverables. No windowed client, desktop controls, original world changes, branch switches, commits or pushes were performed during this feedback investigation.

## Read-Only Packet Serialization Repair

Current prototype: `build/libs/geolab-0.3.8-playtest.16.jar`, SHA-256
`0919ce978690f0ad61d3b77be29b62b3efd29d15736ed6e7da9f06a7b8c39799`.
New native controls first fail on unchanged `.15` because a packet size query
detaches shared block arrays. Fixed-version source confirms size/write paths
export raw arrays even though these operations are read-only. The narrow
managed-storage hook reads internal length and copies primitive longs into
the native buffer, preserving packet order, outer locking and mutable-export
isolation. Unmanaged storage follows native methods. Terrain/history and save
format are unchanged.

Eight repeated native size/write passes preserve backing identities and match
the unshared native bytes exactly; subsequent copy edits remain isolated.
Across the same nine boundary-focused chunks, server payload stays 47104 bytes
before and after serialization, as do save copies and native full-chunk reads.
The old after-serialization population was 1646592 bytes. Native wire sizes
remain 1733165/1686297 bytes. This measures only block-array payload.

Same-package playable fresh/reopen and 64-target streaming pass in 2m, with
all 16 delayed-IO edits and 64 streaming edits independently reopened. Peak
snapshots remain eight and writes after stop zero. Sampled peak heap remains
high at 1942487040/1334238624 bytes; drain takes 132/37 ticks. Fresh still has
an overload warning and takes about five seconds to save. No whole-heap,
FPS, smooth-saving or original-OOM-elimination claim follows.

Finite fresh/reopen, headless client packet hooks/window/native CPU render,
continuation/scene/snow pass together in 1m33s. Full Gradle terminal logs were
not saved this round; process logs, exact QA, receipts and commands are
[archived](../feedback/evidence/V5-PLAYABLE-OOM-20261025/README.md).
No game window, desktop, player saves/settings or launcher was used.
The branch is unchanged. Scientific acceptance remains 0/79 and 0/6.
