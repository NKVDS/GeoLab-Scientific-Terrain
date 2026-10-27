# V5 Playable Feedback Evidence

Scope: offline investigation and bounded headless fixtures only. No windowed game or desktop interaction. No original-world migration, reopening in Minecraft or modification.

Branch: `codex/v5-s1-minimal-scene-20261024`.
Base commit: `8cf47656ee3d4860bdf0195c42f805ad8063b479`.

## Current Repair Prototype

Product: `build/libs/geolab-0.3.8-playtest.16.jar`.
SHA-256: `0919ce978690f0ad61d3b77be29b62b3efd29d15736ed6e7da9f06a7b8c39799`.
Native packet size queries and writes now preserve managed shared arrays.
Mutable exports still detach; wire format and terrain/history are unchanged.

| Evidence | Contents |
|---|---|
| [Failing baseline](wire-share-baseline-20261025-a/RUN.md) | Unchanged `.15` fails the new native size-query sharing assertion; expected failure and exact QA preserved |
| [Packet repair and streaming](wire-share-repair-20261025-a/RUN.md) | `.16` playable fresh/reopen, repeated byte-identical writes, nine-chunk census, 64 streaming edits and 16 delayed-IO edits independently verified |
| [Finite and headless regressions](wire-share-finite-20261025-a/RUN.md) | Same `.16` finite fresh/reopen, client transforms/window/native CPU render, continuation/scene/snow; observed combined success in 1m 33s |
| [Client process log](wire-client-class.log) | Both packet hooks transformed; 12 classes, 3853879 window checks and 20 native CPU render checks; no game window/GPU |
| [Package readback](package-check-wire.txt) | Metadata, registered packet mixin, bytecode and storage classes; independent QA excluded |
| [Current hashes](SHA256SUMS-wire.txt) | `.16` package and archived new evidence |

Nine boundary-focused chunks retain 47104 block-array payload bytes both
before and after packet serialization, instead of 1646592 after serialization
in `.15`. This is not whole-heap or FPS evidence. Streaming still has high
heap samples and a fresh overload warning; saving is not certified smooth.
The original long-flight OOM remains unverified. Scientific acceptance is
0/79 and 0/6. The previous index is preserved as `README-playtest15.md`, and
the old loaded manifest retains that file's original digest.

## Earlier .15 Prototype

Product: `build/libs/geolab-0.3.8-playtest.15.jar`.
SHA-256: `c80cdeda4cf68bdf8cbbdea4227831aa1916c190064044d7a9a54f26f08a6bd0`.
Adds per-chunk sharing after native FULL/proto disk reads, scoped to the V5
generator and registered scientific dimension. Terrain/history and earlier
send/save/render bounds remain unchanged. Serialization still detaches backing;
this is not a total-heap, long-flight FPS or OOM-elimination result.

| Evidence | Contents |
|---|---|
| [Failing baseline](loaded-baseline-20261025-a/RUN.md) | New disk reload regression on unchanged `.14`; independent reopen fails with 415744 duplicate bytes in one chunk; expected failure preserved |
| [Read repair and streaming](loaded-repair-20261025-a/RUN.md) | `.15` playable fresh/reopen, nine-chunk census, native FULL/proto and Nether controls, 64 streaming edits and 16 pressure edits independently verified |
| [Finite lifecycle](loaded-finite-20261025-a/RUN.md) | Same `.15` finite fresh/reopen and storage controls; 7/8 full-height chunks, zero writes after stop |
| [Combined regressions](loaded-regressions-20261025-a-gradle.log) | Finite lifecycle, headless client/window/native CPU render, continuation/scene/snow; successful in 1m 24s |
| [Client class log](loaded-client-class.log) | Same SHA, 12 classes, 3853879 window checks, 20 native CPU render checks; no window/GPU |
| [Package readback](package-check-loaded.txt) | Metadata, common read mixin and bytecode constants, storage classes, independent QA excluded |
| [Current hashes](SHA256SUMS-loaded.txt) | `.15` product and archived new evidence |

Peak sampled streaming heap is still high, fresh server overload warning
remains, and saving is not certified smooth. Original-world recovery, actual
client flight and scientific calibration are unverified. Acceptance stays
0/79 and 0/6. Previous index is preserved as `README-playtest14.md`; the old
manifest keeps its digest and now references that preserved file.

## Earlier .14 Prototype

Product: `build/libs/geolab-0.3.8-playtest.14.jar`.
SHA-256: `4989620532f5e5abbd28cc38626ea815a4b8387c307c948f088a5dc742847349`.
Terrain, continuation v2, save bounds and render window remain unchanged from
`.13`. Identical block-state payloads share immutable storage within one chunk
after V5 generation and initial native full-chunk packet reads. Mutations and
mutable raw-array exports detach first. Long-flight FPS, total retained-heap
benefit and elimination of the original OOM remain unverified.

| Evidence | Contents |
|---|---|
| [Packed storage results](packed-storage-20261025-a/RUN.md) | `.14` playable fresh/independent reopen; native packet reads/refresh, copy/raw-array/palette-resize controls; initial receive payload 1646592 to 47104 bytes over 9 sampled chunks |
| [Finite receipts and logs](packed-finite-20261025-a/RUN.md) | Same `.14` finite fresh/reopen, 7/8 full-height chunks, finite identity retained and zero active writes after stop |
| [Combined regressions](packed-regressions-20261025-a-gradle.log) | Finite lifecycle, headless client transform/storage, continuation/scene/snow; successful in 1m 31s |
| [Client class log](packed-client-class.log) | Same SHA, received-chunk hook transformed, 12 classes, 3853879 window checks and 20 native CPU render allocation checks; no game window/GPU |
| [Package readback](package-check-packed.txt) | `.14` metadata, mixins, wrapper and render storage classes, independent QA excluded |
| [Current hashes](SHA256SUMS-packed.txt) | Product and archived `.14` evidence |

The nine chunks deliberately cross lithology boundaries. Their 97.1% reduction
is only block-array payload at initial receive, not whole-client memory.
Serialization detaches server arrays; native disk reload is not compacted;
refreshed exclusive arrays need not be pooled. Wire sizes are unchanged.
Actual network delivery, GPU rendering, smooth saving and loaded-player flight
remain unverified. The `.13` streaming results do not certify `.14` flight.
The preceding index is preserved byte-for-byte as `README-playtest13.md`.

## Earlier .13 Prototype

Product: `build/libs/geolab-0.3.8-playtest.13.jar`.
SHA-256: `8833450c3955ac63ded3b1deda19bac9804d6e3a02ab9e4e5f831d46064aac56`.
Scene/history/continuation remain unchanged from `.12` below. The save-capacity
wait now resumes when a native write frees a slot; the limit remains eight.
It still applies synchronous backpressure, and no FPS or heap reduction has
been demonstrated.

| Evidence | Contents |
|---|---|
| [Capacity and streaming](streaming-slot-20261025-a/RUN.md) | `.13` fresh/reopen; 64 exploration edits and 16 pressure edits preserved, eight partial resumptions in each delayed-IO fixture, snapshots <= 8, no batch flush or GC requests |
| [Finite receipts and logs](finite-slot-20261025-a/) | `.13` finite fresh/reopen, 7/8 full-height chunks, zero writes after stop |
| [Combined regressions](slot-regressions-gradle.log) | `.13` finite lifecycle, headless client class/storage probe, continuation/scene/snow; successful in 1m 23s |
| [Client class log](slot-client-class.log) | Exact `.13` SHA, 12 classes and 3853879 storage assertions; no game window or GPU test |
| [Package readback](package-check-slot.txt) | Version, mixins, bytecode, window storage, continuation and independent QA exclusion |
| [Streaming baseline](streaming-native-20261025-a/RUN.md) | Unchanged `.12`, no batch flush/GC; 64 markers independently reopened |
| [Current hashes](SHA256SUMS-slot.txt) | `.13` product and current/new evidence; each streaming run also has a local manifest |
| [Native render allocation](native-render-allocation-20261025-a/RUN.md) | Unchanged `.13`, separate QA; actual native CPU render values, mesh reset and thread allocation counters; no GPU/live world or retained-heap measurement |

Raw `.13` streaming samples still show high heap use, a longer fresh drain
than the baseline and server overload warnings. This small no-player server
fixture does not reproduce client flight or establish release performance.
No windowed client, desktop operation, original-world change, setting change,
branch switch, commit or push was performed.

## Earlier .12 Prototype

Product: `build/libs/geolab-0.3.8-playtest.12.jar`.
SHA-256: `a28009ba95ead803ae947685c52c7e9fdd3c842e7ef17c2b909e7ec634155ab4`.
Scene: `v5-s1-cover-limited-regolith-history-v6`.
Continuation: `v5-s1-provisional-analytic-continuation-v2`.
History: `55c3330c8031228e7d12540ee00887cd8a229aa060b29f09524fc7da172cc61f`.

| Evidence | Contents |
|---|---|
| [playable-render-window-final-gradle.log](playable-render-window-final-gradle.log) | Current-package playable fresh/reopen; build successful in 1m 18s |
| [playable receipts and process logs](feedback12-playable-final-20261025/) | `fresh.properties`, `reopen.properties`, `fresh.log`, `reopen.log`; exact product SHA |
| [finite-render-window-final-gradle.log](finite-render-window-final-gradle.log) | Current-package finite fresh/reopen; build successful in 1m 1s |
| [finite receipts and process logs](feedback12-finite-final-20261025/) | Same four files, finite generation identity, exact product SHA |
| [render-window-final-gradle.log](render-window-final-gradle.log) | Current-package headless client class/storage probe; 3853879 assertions, build successful in 26s |
| [client-render-window-final.log](client-render-window-final.log) | Client-distribution process log; actual transformed tracker constructor, inert render values, ViewArea class transformation; `game_window=false`, rendering unverified |
| [package-check-final.txt](package-check-final.txt) | ZIP metadata, three registered mixins and bytecode, bounded storage, continuation v2, zero independent QA entries, SHA |
| [SHA256SUMS-final.txt](SHA256SUMS-final.txt) | Hashes for the current product and archived final evidence; paths relative to this directory |
| [regression-final-gradle.log](regression-final-gradle.log) | Earlier-package pure continuation, scene and snow regressions; those production generation paths have not changed in `.12` |
| [bounded exploration/unload](exploration-native-20261025-a/RUN.md) | Same `.12` product, QA-only extension; eight batches / 64 targets, explicit per-batch flush, normal-tick unload, independent-JVM verification of 64 edits, process logs/receipts/heap samples and separate hash manifest |

The playable pressure fixture drains initial saves before making 16 gold-block edits, delays the real IOWorker and flushes. Both processes observe peak writes 8 and zero active writes after flush. The second process verifies all 16 edits. The sender test exercises transformed native collection, not actual network sending. The finite fixture does not run the delayed-save test.

The bounded client storage changes each native storage at radius 32 from 2163200 entries to 274625 (87.3% fewer entries). The headless probe checks window boundaries, teleports, world-exterior camera positions, no aliasing, iteration, dirty-state reentry, overlap identity and ordinary-height native behavior; moving one section along one axis resets 4225 values. It does not construct a real ViewArea or exercise GPU rendering, so neither heap-byte savings nor FPS improvement has been measured.

All server runs use a 2 GiB game heap, two visible processors and sequential Gradle tasks with a 1.5 GiB Gradle heap. These fixtures do not reproduce a long client flight. The earlier `.12` playable fresh shutdown takes roughly nine seconds to save and includes a save-capacity wait warning; finite fresh save/stop takes roughly five seconds. No release-performance or OOM-elimination claim follows from these tests.

## Original and Earlier Evidence

`original/` preserves the reported run's `latest.log`, `options.txt` and `geolab-0.3.8-playtest.10.jar`. Its product SHA is `9cbcb59ef8cfc6f1819a4f21e7a727bd85f80acec79fab9253cdaaefa6c82d92`. The original test world remains in its original run directory and is not copied here.

The `.11` `-rc` files and `feedback11-*-rc-20261025/` refer to SHA `29fae188da8225772756c02b3a215ce29aec7cea59ac1c4439a1cfa1a2107ba7`. `playable-final-gradle.log`, `feedback11-io-final-20261025/`, `feedback11-finite-final-20261025/` and `client-datagen-final.log` refer to the older SHA `9ecdbdcae17a97188e0a2a5d7c9cc2e84a6323f47d73465b06a21af8f04e1f42`. `client-datagen-prior.log` is earlier diagnostic evidence. These are retained as history; current-package lifecycle and client results use the `.12` final files above. Run labels do not indicate release acceptance.

Conclusions and remaining scientific/performance limits are in [the investigation](../../../v5/PLAYABLE-FEEDBACK-2026-10-25.md) and [implementation sections 28-30](../../../v5/S1-IMPLEMENTATION-2026-10-24.md). The previous index is preserved byte-for-byte as `README-playtest12.md`; only its pathname changed in the older hash manifest, retaining its original digest.
