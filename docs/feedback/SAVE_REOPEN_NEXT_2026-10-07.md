# Same-world save/reopen acceptance handoff

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Implemented only in `src/throughputQa`; `main` and `build.gradle` were not edited by this child. The discovered QA entry point is `ChunkThroughputQa.java` (there is no `ChunkThroughputQaMod.java`). Parent owns Gradle integration and actual FML executions.

## Invocation contract

1. Build the final product and updated QA jar, then create a NEW isolated trial with the existing fresh setup task. The same product SHA must be used on the subsequent restart. Old throughput receipts lack the new snapshots and intentionally cannot be promoted into save/reopen proof.
2. Fresh run keeps existing properties, with `geolab.throughputReopen=false` (default). Optional `geolab.throughputOriginX` and `geolab.throughputOriginZ` default to `8`/`8`; the target remains a bounded 16x8 rectangle. A cold boundary run can use `120`/`64`. Bounds use `Math.addExact` and the supported world border, and the origin/dimensions are in the receipt. Start the timed interval before adding all target tickets: cold-region planning wait is included.
3. Wait for complete server shutdown and inspect `throughput-result.json`: `failure=null`, fresh/send-ready/target counts all 128, `save_reopen_proof_format=1`, `saved_target_region_payloads_verified_after_stop=true`, and 128 `save_reopen_chunk_snapshots` entries.
4. Parent may register a read-only JavaExec preflight with main class `com.geolab.qa.throughput.SavedWorldReopenProof`, throughput QA runtime classpath, and arguments `[projectDir.absolutePath, existingRunId]`. It must succeed BEFORE starting FML. This helper opens MCA with `RandomAccessFile(...,"r")`, never Minecraft `RegionFile`, because the latter can create/write headers. No fresh-world setup task may run on reopening.
5. Restart FML in EXACTLY the same `run-chunk-throughput-probe/trials/<existingRunId>` game directory with `geolab.chunkThroughputProbe=true`, same run ID, same target origins, and `geolab.throughputReopen=true`. Keep `level-name=GeoLab-Throughput-QA`; do not pass a world-name override, copy the world, rewrite expected-profile, replace product, delete prior receipts, or remove the level data. Preserve singleton runtime choice; saved explicit native choice must stay effective even if the legacy JVM flag differs.
6. Parent must verify `throughput-reopen-result.json`, not rely on Java/server exit code: `save_reopen_acceptance=true`, `read_from_save=true`, `failure=null`, send-ready/target counts 128, fresh-noise count 0, `regenerated_target_stages={}`, 128 snapshots, and post-stop disk payload validation true. Existing broad `acceptance=false` remains honest: this is save/reopen persistence acceptance, not client flight or full 32-radius coverage.

## Evidence and failure gates

- Constructor enforces current trial-directory suffix, run ID, real-path equality, exact QA world-name, loopback IP and ephemeral port. Fresh mode refuses existing `level.dat`; reopen requires it and a successful fresh format-1 receipt. The real server world path is checked against the allowed QA directory after startup.
- Before FML reload, all 128 saved target coordinates must exist in their MCA, be FULL and light-correct, have minimum section -128, every block section from -128 through 383 exactly once, and all four saved heightmaps. Missing or corrupt data stops rather than silently creating terrain. External MCA payloads are explicitly rejected; ordinary bounded QA target payloads should not need them.
- Actual loaded `PrimaryLevelData` must report read-from-save, exact tall identity and approved planning lifecycle must match the fresh baseline, and the generator/RandomState must retain exact profile and saved native choice. Product SHA and expected-profile are strict; no allow-mismatch escape exists.
- NOISE/SURFACE/FEATURES invocations on any saved target fail before executing their work, including during startup before the measured interval. LIGHT or FULL loading stages may still execute. The receipt records regeneration attempts separately from fresh noise count.
- All block states and four runtime heightmaps are hashed with stable registry names and sorted properties, including axis. Prior numeric-state hashes are also compared. Each chunk additionally records dedicated rock counts, per-rock axis counts and deterministic coordinate witnesses, max surface Y, and 512-section geometry.
- Sky/block light is sampled every 8 Y over the full -2048..6143 envelope at nine stable columns: 9,216 sample positions per chunk. Explicit high-Y witnesses cover -2048,-1,0,2031,2032,2047,2048,4095,4096,6143. Top witness must be air/sky=15/block=0. Hashes and exact witnesses compare after restart. This is strong distributed light sampling, not an exhaustive light check at every voxel.
- A dedicated-rock profile must contain at least one oriented rock block across targets, preventing vacuous axis evidence. The real warm baseline observed in existing receipts has schist but zero gneiss; this probe verifies axes present in actual terrain and does not claim all possible gneiss axes were generated.
- After fresh and reopen shutdown, MCA section/status/heightmap checks run again. Receipts use CREATE_NEW and different filenames; the original fresh receipt is preserved. Failure receipt fields distinguish incomplete validation from acceptance.

## Validation performed by this child

Pinned `C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot\bin\javac.exe` compiled both changed QA classes against current `build/classes/java/main`, pinned Minecraft/NeoForge 26.2.0.76 merged jar, and cached dependencies. Output directory: `build/save-reopen-typecheck`. Final exit code 0. Initial classpath misses (jspecify, commons-lang3, Dist API) were resolved from existing cache without downloads.

Minecraft source in the pinned sources jar was inspected: chunk serializer writes `minecraft:full`, `isLightOn`, all block sections, and serialized heightmap keys; `TallWorldSectionNbt` expands out-of-byte section Y to IntTag. The disk check follows that format.

No Gradle build, game/FML run, downloads, deployment or GUI was executed by this child. Parent must integrate tasks/properties and obtain real fresh/reopen receipts before claiming the save/reopen acceptance gate passed.

## Pinned 26.2 storage-path correction

The first actual final-product fresh trial `long-flight-repair-20261007-a` reached all 128 targets, but the QA post-stop disk check used the obsolete `WORLD/region` layout. Its failure receipt and world are preserved as originally produced. Parent supplied the runtime rate 39.2316 targets/s; this child has not independently re-run that trial.

Read pinned `minecraft-patched-26.2.0.76-sources.jar`, `DimensionType.java`: `getStorageFolder(name, baseFolder)` returns `name.identifier().resolveAgainst(baseFolder.resolve("dimensions"))`. Therefore minecraft:overworld is `WORLD/dimensions/minecraft/overworld`, and the region directory is below that. The QA helper now follows this explicit pinned format, rejects the old-layout fallback, and checks each ancestor and final directory for real-path identity and containment within the exact allowed world. MCA files retain their own regular-file/real-path checks.

`SavedWorldStoragePathTest` covers synthetic modern layout, rejection of old-only layout, rejection of missing world, and no fallback even when both layouts exist. It never opens actual saves. Parent can run its main on the throughput QA runtime classpath; this child performs pinned javac type checking only. No product code was modified. The next actual fresh/reopen proof must use a new trial (parent plans `long-flight-repair-20261007-b`), not repair or overwrite trial-a.

The parent reported the approximately 33-second full-snapshot scan's watchdog stack at `contentHash`: that is QA validation work after the throughput interval, not evidence of a gameplay stall. The measurement and validation scopes remain separate.
