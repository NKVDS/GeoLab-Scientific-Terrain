# V5 Playable Feedback Evidence

Scope: offline investigation and bounded headless fixtures only. No windowed game or desktop interaction. No original-world migration, reopening in Minecraft or modification.

Branch: `codex/v5-s1-minimal-scene-20261024`.
Base commit: `8cf47656ee3d4860bdf0195c42f805ad8063b479`.

## Current Repair Prototype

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

All current server runs use a 2 GiB game heap, two visible processors and sequential Gradle tasks with a 1.5 GiB Gradle heap. These fixtures do not reproduce a long client flight. Current playable fresh shutdown takes roughly nine seconds to save and includes a save-capacity wait warning; finite fresh save/stop takes roughly five seconds. No release-performance or OOM-elimination claim follows from these tests.

## Original and Earlier Evidence

`original/` preserves the reported run's `latest.log`, `options.txt` and `geolab-0.3.8-playtest.10.jar`. Its product SHA is `9cbcb59ef8cfc6f1819a4f21e7a727bd85f80acec79fab9253cdaaefa6c82d92`. The original test world remains in its original run directory and is not copied here.

The `.11` `-rc` files and `feedback11-*-rc-20261025/` refer to SHA `29fae188da8225772756c02b3a215ce29aec7cea59ac1c4439a1cfa1a2107ba7`. `playable-final-gradle.log`, `feedback11-io-final-20261025/`, `feedback11-finite-final-20261025/` and `client-datagen-final.log` refer to the older SHA `9ecdbdcae17a97188e0a2a5d7c9cc2e84a6323f47d73465b06a21af8f04e1f42`. `client-datagen-prior.log` is earlier diagnostic evidence. These are retained as history; current-package lifecycle and client results use the `.12` final files above. Run labels do not indicate release acceptance.

Conclusions and remaining scientific/performance limits are in [the investigation](../../../v5/PLAYABLE-FEEDBACK-2026-10-25.md) and [implementation sections 28-29](../../../v5/S1-IMPLEMENTATION-2026-10-24.md).
