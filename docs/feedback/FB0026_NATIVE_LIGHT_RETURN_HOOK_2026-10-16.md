# FB-0026: native light RETURN-hook bypass

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

2026-10-16 18:24 +08:00. Scope: current working source plus read-only inspection of the installed playtest.10 and Sodium 0.9.2 binaries. No player instance writes, world edits, graphical client launch, or deployment.

## Causal Evidence

1. Installed GeoLab SHA256: `8cb9c55b0df82b9b788b2650fc85e9caa301d1165a84f8b9cc1f9a304457e540`. `javap -p -c` confirms `ScientificClientQueuedLightPayloadMixin` invokes `ScientificClientLightPayload.apply`, not `ClientPacketListener.applyLightData`.
2. Installed Sodium inner JAR read-only copy SHA256: `709bff1cf59d37a8ed59589f7fd7bf335fdc5268602eece5bc6c1269a3bceffb`. Its `core.world.map.ClientPacketListenerMixin.onLightDataReceived` injects at `applyLightData RETURN`, invoking `ChunkTracker.onChunkStatusAdded(x,z,2)`.
3. Sodium `ChunkTracker.updateMerged` ANDs the local and 3x3 neighbouring status bits and requires `3` before inserting a chunk into the ready/load set. GeoLab bypasses the hook on both combined and standalone scientific light packets; successful layer application alone does not satisfy this admission contract. This is a concrete renderer compatibility defect, not a missing texture file or an inference from low throughput.
4. The user instance's latest log is dated 2026-10-15 21:57:35, loads playtest.10 + Sodium 0.9.2 + Iris 1.11.4, shaders disabled. It reports 1169 client-loaded chunks, subsequently empty light queues, and normal all-dimensions-save completion. This run is temporally consistent with FB-0026 but not independently bound to the user's exact reproduction. Do not retroactively replace the feedback's originally unknown version.

## Repair

Keep private compact snapshots and native FIFO drain budgeting. During consumption, reconstruct packet data from copied masks/layers, invoke the actual native `applyLightData`, then preserve the existing combined `enableChunkLight` branch/order. The existing native section decoder still compacts full-bright layers. No direct Sodium dependency or manual renderer-ready bit manipulation is introduced. Ordinary/malformed inputs keep their original runnable.

`ScientificClientLightPayload.nativeData` creates action-local expanded arrays, never adds them to the waiting queue, and does not expose/mutate the private snapshot. This preserves extension points at the native listener method, including Sodium's actual RETURN hook. Other mods' method hooks can now execute normally; their behaviour is not independently certified here.

## Regression Evidence

An isolated QA companion injects a counter at the same native RETURN extension point, independent of the product mixin. Every valid combined/standalone fixture requires exactly one invocation after consumption and zero before consumption. Full wire equality, 514-section masks, mixed/empty/full layers, FIFO, mutation isolation, ordinary runnable identity, chunk-unloaded branch and layer/rebuild/enable ordering are checked.

- Old call restored deliberately: probe fails with `Scientific queued action must invoke native RETURN hooks exactly once`.
- Repair restored: packaged client-distribution probe passes, `assertions=271922`, `native_return_hooks=true`.
- Related probes pass: queue drain 1136 assertions; high-section storage 115221; client position state 33.
- 512 full-bright sky layers: 1,048,576 original payload bytes, zero captured byte-array bytes while queued. This metric excludes object/mask overhead and transient consumption arrays.
- Corrected candidate product SHA256: `ab95fdd77543ad797dce72e14a1f23a86d3965b3b1d21f4d82b61c5c1ed68e0b`. The candidate retains source version metadata `.10`; it is an internal working build, NOT a replacement of the immutable installed `.10`.
- Logs: [negative](evidence/FB0026-20261016/native-return-negative.log), [positive](evidence/FB0026-20261016/native-return-positive.log).

Initial QA harness launch failed because the mod entrypoint was inside the declared mixin package. Moved the mixin into a dedicated `.mixin` package; subsequent launches passed. This harness failure was not a product/game failure.

All invocations used cached Gradle/MC artifacts with `--offline -x createMinecraftArtifacts -x downloadAssets`. No client assets were downloaded. The fixture runs client datagen without a game window or world. Actual Sodium ready-state transition and visible meshes in a real game remain unverified; independent RETURN-hook coverage plus installed-bytecode analysis are not a screenshot or gameplay pass.

## Performance And Remaining Gates

The repair addresses renderer admission, not scientific planning cost. Rehydration adds transient expanded layers and native decoding clones; queued memory remains compact but allocation/GC/frame tails must be measured at sustained input. No 200-250 visible chunks/s claim, no frame-recovery claim, no old-world scientific model change.

The observed historical log has 5-second fresh FULL windows of approximately 91.4, 167.2 and 43.5 chunks/s; corresponding send-ready approximately 73.9, 152.1 and 45.9/s. These are startup windows, not controlled steady flight, and explicitly not rendered throughput. Stage means include waits and cannot identify CPU cost. Re-measure cold startup, 32-view sustained flight, turn/backtrack, light-ready/mesh progression and save/reopen after a separately versioned candidate is approved for installation.

FB-0026 status: code-level compatibility defect localized, candidate repaired, positive/negative transformed-native regression proven; actual user-visible resolution pending. CSG migration and M0-M7 acceptance remain separate unfinished work.
