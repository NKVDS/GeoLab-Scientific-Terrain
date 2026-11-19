# playtest.9 OOM / GC regression repair

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Target: `0.3.8-playtest.10`. Incident: 2026-10-11 14:48:56; rejected artifact `0.3.8-playtest.9`, SHA256 `b34d117200bf7bfe6e2a42b9e618b045d565f75b2fd16f639a53b3b791cdbad8`.

## Evidence and attribution

Java heap max 5536 MiB, reported used 5484 MiB. Multiple approximately 5-second telemetry intervals reported 4.7–5.1 seconds of GC collector time; these are aggregate counters, not individual frame pauses. Client chunks peaked at 2467; the light queue peaked at 2429. Shutdown/save subsequently encountered OOM in lighting allocation and palette encoding. No heap dump is available; no retained-heap percentage can be attributed to a particular owner.

The final allocation failure in `PlanningIntegerFieldMemo.Tile.read` is not evidence that memo retention dominated the heap. Existing scope/global budgets are 24/96 MiB, and scope close clears references/reservations. Earlier regional-cache telemetry reported zero entries while heap usage was already high.

Two source-level retention mechanisms were identified:

1. `HornPeakDensityFunction.ColumnCache.nativeSnapshot` in a worker ThreadLocal retained `ChunkColumnSnapshot.owner -> NativeMetreColumnSource -> regional source graph` after regional LRU eviction. Fix removes the worker-local reference; `ScientificGenerationBridge.NoiseSnapshotScope` supplies current/halo lookup only inside a validated NOISE scope, removed in `finally`. Scope-external queries retain the normal publication admission path. No weak reference, replan-on-GC, stale publication or epoch bypass is introduced.
2. Native queued client light actions captured light packet data containing expanded 2048-byte layer arrays. Native decoded client layers could also retain full-brightness expanded arrays. In tall worlds, this scales with both loaded sections and backlog. Fix captures private masks and layers before enqueue, represents exactly all-FF layers with `DataLayer(15)`, and detaches queued actions from packet/list/array ownership. A separate native-decode hook covers fallback decoding. Exact live full-brightness layer counts are unmeasured.

## Semantic constraints

Scientific gate: registered GeoLab scientific OVERWORLD dimension type with exact configured minY/height. Ordinary world actions remain identity-preserving. Malformed payload shape falls back to native action and its validation. Layer application remains SKY then BLOCK then `setLightEnabled`; standalone updates retain rebuild notifications; combined updates call native `enableChunkLight` after current chunk lookup. FIFO is preserved by the existing queue.

All-zero expanded layers deliberately remain expanded: replacing them with default-zero changes `isEmpty()`. Mixed layers clone packet arrays. Compact full-brightness layers expand privately on first write; copy/load/unload/reload and synthetic shade update are differentially checked against native storage. No terrain, scientific detector, material, wire protocol, saved router or world-write authority changes are included.

The `MATERIALS` weak-key map intentionally retains prepared source epochs until FEATURES success/failure and has no demonstrated value-to-key self-cycle. It is not cleared blindly during save. Pending demand tasks are not revoked on shutdown: speculative cancellation must not break demanded save futures. No launcher heap change or view-distance reduction is substituted for a repair.

## Verification status

Initial scope revision passed bridge/publication epoch, native chunk fill (12379 assertions), default-source cancellation and planning cancellation checks. Final-product client FML, materials FML, terrain parity and isolated save/reopen all passed. Evidence below supports a regression-repair playtest package, not live-client acceptance.

### Completed final-product evidence

Product SHA256: `8cb9c55b0df82b9b788b2650fc85e9caa301d1165a84f8b9cc1f9a304457e540`; 3,666,608 bytes, 1671 main classes, 64 JSON resources. Archive/current compiled classes are byte-identical; metadata is playtest.10; no QA companion or game/loader classes are bundled.

- Client FML datagen `runTallClientClassProbe`: PASS, 2026-10-11 15:19 +08:00. Both exact listener redirects and the decode hook transform. Payload probe: 271817 assertions; ordinary action identity, FIFO, mask/layer/rebuild/enable parity, private capture graph, mixed/zero ownership and absent combined chunk covered. Synthetic 512 all-FF layers: 1,048,576 packet bytes -> zero retained payload byte-array bytes. Scope remains allocated native-class fixture; complete handlers/live ClientLevel/flight untested.
- Isolated fresh generation `oom-repair-20261011-a`: PASS, 128 fresh/send-ready targets, 3468.1216 ms (36.9076 targets/s), failure null; tick P95 54.3876 ms, max 260.9039 ms. Target origin (8,8), native fill from saved-world option, dedicated rocks/remediation ON, default bounded memo. Save and stopped region payload checks passed. Historical terrain-remediation baseline: profile, all 128 block/height hashes and dedicated rock counts identical. This prepared-region sample is neither cold-route nor sustained-flight throughput evidence.
- Independent process `runChunkThroughputReopen`: PASS, same SHA, 128 read-from-save/send-ready, zero fresh NOISE and empty regenerated-target-stage map. Saved identity/lifecycle, all 128 block/height/light snapshots, orientation and dedicated rock counts equal; save after reopen and stopped region payload checks passed. Read interval 1008.768 ms is saved-chunk loading, not generation performance.
- Warm target JFR interval: 577 execution samples, category totals consistent. Post-interval server watchdog reports point to QA `SavedWorldReopenProof.snapshot` full-state hashing; they must not be presented as measured production generation stalls or as proof of their absence.

- Final `runMaterialsSectionVerification`: PASS, 2026-10-11 15:25 +08:00, same product SHA. New layer/storage differential probe 116805 assertions; all four section heights (-127, 0, 255, 382), full/mixed/expanded-zero, native COW, publication, shade replacement, unload/reload, translated native notification positions/counts covered. Earlier fixture failure was signed 12-bit packed `BlockPos` Y wrap, corrected using lossless scientific writes and section-zero native oracle; no production changes or removed high-Y assertions. Existing native fill, storage codec, asynchronous engine, geology and sky-source event gates passed.

Packager enforces all final-SHA FML markers, archive consistency, 128-target historical parity, matching JFR interval and independent save/reopen before emitting the immutable distribution. Actual deployment and installed hash readback are recorded separately in FB-0021.

## Limits

No live client flight, renderer heap profile or high-view-distance exit test has been performed by automation. A 128-target dedicated-server save/reopen test cannot prove recovery from the player's integrated-client OOM. The repair removes identified retention paths and reduces demonstrably equivalent light payload storage; it does not establish total peak heap or sustained 200–250 chunk/s. Original performance goal remains paused; this work is scoped to the reported regression.

Independent native-source review found no proven FIFO/order/notification violation. Enqueue-time scan/clone moves work onto the packet-handling frame, and mixed layers are copied again on apply to preserve private snapshot ownership; actual frame cost remains unmeasured. The new client fixture invokes both merged redirect methods and differentially exercises native apply/enable, but does not invoke complete network handlers or construct a live ClientLevel. Its synthetic 512 all-FF layers target 1,048,576 packet data bytes to zero retained payload byte-array bytes, excluding DataLayer objects, masks and references. This is not a measurement of the incident's real layer distribution.
