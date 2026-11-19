# Client Stutter Review - 2026-10-07

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## Scope and conclusion

Read-only investigation of the reported playtest.6 behavior: fast visible terrain
generation, followed by severe sustained stutter. The initial investigation was
read-only; a subsequently requested minimal frame telemetry implementation and
pure statistics test were added as separate files (described below). No existing
product files, builds, deployment, instance edits, process attachment, or game
launch were performed by this worker.

The strongest next acceleration target is the client chunk-arrival/light/render
handoff, not another NOISE-only optimization. There are several confirmed
height-proportional client paths, but no recording of this player's Render thread
or frame times. Therefore none is yet a measured cause of the reported stutter.

## Actual instance evidence

Read `C:/Users/aaabb/Desktop/.minecraft/versions/26.2-NeoForge_26.2.0.76/logs/latest.log`
(56,597 bytes; last write 2026-10-07 15:44:50 local time). This log records:

- Lines 25/37: GeoLab `0.3.8-playtest.6` loaded from the matching mod filename.
- Lines 113/117: materials experiment-v3, height 8192, `nativeFill=true`, followed
  by `SCIENTIFIC_NATIVE_FILL_APPLIED ... source=world_setting`. This is evidence
  of completed native generation, not merely a configured checkbox.
- Lines 135/137: view distance 32 and Sodium started 10 chunk-builder workers.
- Lines 29/71/73: Sodium `0.9.2+mc26.2`; Iris present but shaders disabled;
  rendering uses the RTX 5070 Ti Laptop GPU, not the integrated GPU.
- Lines 13/89: NVIDIA/AMD workarounds and synchronous GL debug output are active.
  These are context, not proof of a driver-caused regression.
- At 15:41:50, server fresh send-ready was 94.12/s; at 15:42:00 it was 80.48/s.
  NOISE means in these windows were 4.63/6.21 ms, while INITIALIZE_LIGHT means
  were 23.12/25.31 ms. Later windows fell to 0 send-ready/s and then roughly
  10-43/s, with INITIALIZE_LIGHT means reaching 321.30 ms in one window.
  All stage timings explicitly include future waits; they are not CPU times.
- No matching heightmap-size warning, logged gameplay exception, or
  `GEOLAB_TALL_CLIENT` frame/runtime probe marker was found. Their absence does
  not establish correct frame pacing or absence of GC pauses.

`ScientificChunkSendTimingMixin.java:18-20` and
`ScientificGenerationTelemetry.java:48-51` measure server readiness, not packet
delivery, client receipt, installed chunks, completed meshes, or rendered frames.
Thus a network/mesh burst remains a hypothesis, not a conclusion from 94.12/s.

No `.jfr` file was found under this actual instance during this inspection.
The working source was reviewed separately; its byte-for-byte equivalence to the
installed playtest.6 JAR was not established by this review.

## Confirmed height-proportional client paths

Engine references below are entries in the local pinned source artifact
`build/moddev/artifacts/minecraft-patched-26.2.0.76-sources.jar`.

| Path | Source evidence | Consequence and qualification |
| --- | --- | --- |
| Chunk packet application | `ClientPacketListener.java:852-864`, `ClientChunkCache.java:103-129`, `LevelChunk.java:531-541` | Packet handling is moved to the Minecraft thread; each received chunk reads every section, then installs heightmaps and initializes sky-light sources. At height 8192 this is 512 section reads per chunk, including air sections. |
| Empty-section bookkeeping | `ClientChunkCache.java:287-305` | Chunk add/refresh traverses the complete section array; unloading also registers every section. Native NOISE speed does not remove this work. |
| Light-enable/render invalidation | `ClientPacketListener.java:896-907` | Each queued chunk-light action visits all 512 sections and marks a 3-by-3-column full-height range dirty: up to 4,608 section positions per action before renderer-side deduplication. This is not a claim of 4,608 mesh jobs. |
| Per-frame light queue | `ClientLevel.java:285-300,515-518` | Under 1,000 queued actions, vanilla drains at least 10 or one tenth per frame; at 1,000 or more it drains the entire queue in one frame. This is count-based, not a millisecond budget. GeoLab does not currently bound this client arrival work. Actual queue depth is unmeasured. |
| Sky-light source initialization | `ChunkAccess.java:484-485`, `ChunkSkyLightSources.java:33-71` | 256 columns are initialized; empty sections are skipped, and an opaque edge terminates the column scan. It is not an unconditional 8192-by-256 block scan. Steep relief can still increase per-column section traversal. |
| Heightmap installation | `LevelChunk.java:540`, `Heightmap.java:124-132` | Valid received maps copy packed data. A wrong array length triggers re-priming/scanning, but the actual log contains no matching warning. Do not prioritize a hypothesized full-height heightmap rebuild without evidence. |

The scientific height is explicit in `TallWorldSpec.java:26-28`: -2048 through
6143, 512 sections, about 21.33 times the 24-section ordinary overworld span.

## GeoLab and Sodium handoff risks

1. **Sodium retains full-height bookkeeping, including empty sections.** The
   installed nested Sodium JAR contains the expected render/map mixin classes
   and `RenderSectionManager`; its mixin JSON routes chunk-map and extractor
   behavior through Sodium. The matching public release source loops over all
   section Y values on chunk add/remove. Section add allocates a render-section
   record before testing air; air avoids initial meshing but still has graph and
   region bookkeeping. For a square 65-by-65 chunk upper-bound at distance 32,
   512 sections would mean 2,163,200 records, not necessarily actual loaded or
   meshed sections. Arrival-driven allocation/graph churn is a plausible primary
   target. Do not delete empty nodes blindly: graph connectivity is functional.
   [Release source](https://raw.githubusercontent.com/CaffeineMC/sodium/mc26.2-0.9.2/common/src/main/java/net/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager.java)

2. **Dirty work is handed to Sodium rather than eliminated.** Its extractor
   replaces section dirty operations with rebuild scheduling. Chunk-data arrival
   also updates Sodium's chunk tracker after vanilla installation. Full-height
   invalidation can therefore multiply cache/graph work even when meshing is
   asynchronous. Actual upload stalls, waits, queue depths and rebuilt-section
   counts are not measured here.
   [Extractor source](https://raw.githubusercontent.com/CaffeineMC/sodium/mc26.2-0.9.2/common/src/main/java/net/caffeinemc/mods/sodium/mixin/core/render/world/LevelExtractorMixin.java),
   [Chunk-map source](https://raw.githubusercontent.com/CaffeineMC/sodium/mc26.2-0.9.2/common/src/main/java/net/caffeinemc/mods/sodium/mixin/core/world/map/ClientChunkCacheMixin.java)

3. **A separate linear sky-read fallback exists.**
   `ScientificSkyLightStorageMixin.java:41-53` searches upward through absent
   layers to the tall ceiling for each visible sky-light lookup. This can be
   O(512) map lookups in the worst case; `ScientificSkyLightEngineMixin.java:53-55`
   routes scientific `getLightValue` through it on both server and client.
   It is a candidate for equivalent cached section-level lookup, but only after
   profiling call frequency and proving invalidation correctness. Do not label
   this the Sodium mesh hotspot: Sodium's cloned sections obtain section light
   arrays via `getDataLayerData`, not this per-block lookup.
   [Cloned-section source](https://raw.githubusercontent.com/CaffeineMC/sodium/mc26.2-0.9.2/common/src/main/java/net/caffeinemc/mods/sodium/client/world/cloned/ClonedChunkSection.java)

4. **Transport bounds are safety limits, not throughput controls.**
   `TallChunkPacketLimits.java` permits a six-MiB section buffer;
   `ScientificPacketSplitterScopeMixin.java` bounds reassembly at eight MiB and
   copies exact encoded bytes. These do not establish actual chunk payload size,
   queue memory, packet rate or WAN bandwidth. Integrated play still applies
   section data on the client thread even without WAN latency.

5. **The iterator correction is not a performance fix.**
   `ScientificClientSectionIteratorMixin.java:20-35` adds the omitted last value
   of exact tall storage. Vanilla `RotatingSectionStorage.java:24-40` allocates
   `(2r+1)^2 * sectionCount` values, but Sodium replaces important terrain/view
   behavior. Do not attribute Sodium's live allocation to vanilla storage from
   this mixin alone. QA controllers are property-gated and no probe activation
   was observed in this player's log.

Public release sources were checked to understand handoff semantics, not to
assert byte-identical decompilation of the installed Sodium JAR.

## Existing JFR: useful, but not the player's client

`run-chunk-throughput-probe/trials/ui-v3-native-20261007-b/throughput-result.json`
explicitly describes 128 targets, no client, no flight and no full 32-radius
coverage. Its JFR covers 71 seconds including startup. `jfr summary` reports
14,597 execution samples and 57 `minecraft.ClientFps` events; read-back found
all 57 FPS values equal to zero. Event existence is not rendered-client proof.

Its filtered 3.77-second generation summary has 499 samples, no Render-thread
entry, and leading methods `LinearPalette.valueFor` (62),
`ZeroBitStorage.unpack` (39), and serialization/palette operations. The separate
uniform-v3-native summary has 512 samples and likewise no Render-thread entry.
These support server allocation/packing follow-up, not an explanation of this
client's stutter. The older 2026-10-04 dedicated-server diagnostic reports GC
pauses up to 149 ms, but it is another build/workload and cannot quantify .6 GC.

## Smallest measurable next step

1. Keep the same .6 world/seed, native option, shaders-off state and JVM memory
   for an approved future recording. Compare 60-second stationary and matched
   flight segments at distance 32; then repeat the flight at distance 8. A saved
   route is useful to separate render/chunk-load work from fresh generation.
   Do not compare unrelated newly generated worlds as the only control.
2. Capture actual client-process JFR plus frame intervals, not just one-second
   FPS. Collect Render-thread execution/native samples, GC pauses, allocation,
   monitor/park waits and Sodium worker activity. Report P50/P95/P99 frame time,
   count of frames over 50/100 ms and maximum stall alongside server telemetry.
3. Add diagnostic-only timers/counters in a later authorized change: chunks
   applied per frame; `LevelChunk.replaceWithPacketData` and sky-source time;
   light-queue depth and `pollLightUpdates` duration; dirty-range calls and
   deduplicated targets; Sodium section-add/build/upload duration and queues.
   Aggregate once per second; avoid per-section logging during measurement.
4. If arrival/lighting dominates, test a scientific-only millisecond budget
   for queued light actions and coalesced dirty ranges before changing generation.
   Preserve every action and packet ordering; do not drop sections, shorten the
   world or defer block installation arbitrarily. Verify backlog convergence,
   lighting correctness and ordinary-world equivalence. If Sodium section-add
   churn dominates instead, investigate sparse/batched graph representation with
   connectivity tests; if GC or upload/wait dominates, optimize that measured path.

Pass evidence must show smoother frame tails without an ever-growing client
backlog, missing geometry/light, changed terrain fingerprints, or slower
generation hidden by withholding delivery. No pass/fix claim is made here.

## Requested minimal frame telemetry implementation

Added independent files, awaiting parent-owned registration and verification:

- `src/main/java/com/geolab/client/ScientificClientFrameTelemetry.java`:
  `install()` adds a listener for the existing NeoForge `FlipFrameEvent`.
- `src/main/java/com/geolab/client/model/ClientFrameWindow.java`: dependency-free
  collector with 4096 duration slots, byte state flags and a reusable sort buffer.
- `src/test/java/com/geolab/client/model/ClientFrameWindowTest.java`: executable
  pure statistics tests; not game/event integration tests.

Pinned `Minecraft.java:1327-1329` places RenderFrameEvent.Pre/Post only around
`GameRenderer.render`, after extraction and before blit/submit/present. Measuring
Pre-to-Post would miss critical arrival/extraction work. Instead,
`Minecraft.java:1353-1368` fires FlipFrameEvent after submit, present (if an image
is acquired), and endFrame, but before the limiter. Consecutive Flip endpoints
measure the wall-clock cadence of successive frame cycles, including intervening
limiting, packet/tick work, extraction, rendering and CPU-side present waits.
It is not a HEAD-to-TAIL exclusive CPU duration of `renderFrame`, not a GPU fence,
and not proof that a frame was visibly displayed when minimized/surface-invalid.

Telemetry is automatic only in the registered scientific overworld with exact
-2048/8192 bounds. No JVM argument, Sodium/Iris change, player identity, world
name, position, seed, screenshot, network transmission or private-data read is
used. Leaving/changing client levels resets endpoints; partial windows are
discarded. The first endpoint after reset is not counted, avoiding loading/menu
gaps being attributed to gameplay.

At the first endpoint at least five seconds after the window begins, three log
lines report the window and distributions for all scientific intervals and for
active/unpaused intervals. Paused/inactive classification uses either endpoint;
active/unpaused requires both endpoints. State-transition counts are explicit;
state changes occurring entirely between endpoints are not observed. Pause and
inactive counts can overlap. End-of-window current pause/focus flags are logged.

Nearest-rank P50/P95/P99 use the latest at most 4096 intervals retained within that
window; overwrites and percentile sample counts are explicit. Maximum and strict
`>50`, `>100`, `>250` ms counts cover every interval in the entire window, including
overwritten ones. Empty populations report zero samples (zero percentiles are
sentinels, not evidence of zero latency). Very long stalls extend the observed
window beyond five seconds and are retained rather than split or clamped.

Per-frame collection allocates no telemetry objects; sorting/summary creation
and logging happen once per window. The collector uses roughly 68 KiB of primitive
arrays. This worker did not register it, compile it or execute its tests. Parent
verification entry point: `com.geolab.client.model.ClientFrameWindowTest`.
