# MC 26.2 generation audit and demand-driven redesign

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Status: source audit + two executable QA-only prototypes. No production scheduler/terrain/save-format change or deployment. Target200-250 fully visible fresh chunks/s remains unachieved. User resumes investigation on2026-10-15; earlier pause is not an instruction to remain idle after this request.

## 1. Evidence boundary

Exact stack: Minecraft26.2 / NeoForge26.2.0.76 / Java25, from gradle.properties and FML. Primary implementation oracle: local `build/moddev/artifacts/minecraft-patched-26.2.0.76-sources.jar`, SHA256 `838c29ec3f8d70de84febbe02464e56731ef0038a5a6bada72d2c8e6d6d8e84f`. This is the pinned NeoForge-patched source, not a claim about every26.2 loader/build.

Official context, not substitutes for the local oracle: [NeoForged26.2 migration primer](https://docs.neoforged.net/primer/docs/26.2/) and [Mojang26.2 release notes](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-2). The release adds Vulkan support; this does not establish that our CPU planning, packet handling or custom tall-world path can generate250/s.

Installed playtest.10 repair remains SHA256 `8cb9c55b0df82b9b788b2650fc85e9caa301d1165a84f8b9cc1f9a304457e540`; .10 live acceptance has not been supplied. Latest player log inspected remains2026-10-11 14:48:56 (.9 incident). Working build JAR `40d0bc52e6ec666e4267bd2c1fc2e568be7e12e7df9f2afe9291b81e5dbcf916` contains the earlier default-OFF height experiment, NOT the immutable installed repair. New work is isolated in materialsQa; no production classes changed this round.

## 2. Native path, and where GeoLab intervenes

| Step | Native source entry / behavior | GeoLab path / restriction |
| --- | --- | --- |
| Demand and readiness | ChunkMap/GenerationChunkHolder + ChunkGenerationTask: acquire dependency holders, load persisted status, choose loading/generation steps | Regional trajectory hints do not create chunks; current hint examines one center-ray region |
| Dependency scheduling | ChunkGenerationTask.runUntilWait/scheduleLayer waits for scheduled layer futures; ChunkPyramid defines status-specific neighborhood | Do not conflate one holder with one complete generated chunk; native holder futures already share work |
| STRUCTURE_STARTS/REFERENCES | Structure references require starts within8; structure generation obeys saved structure choice | Disabling a task's work does not automatically remove its pyramid dependency |
| BIOMES | Generator creates quart-resolution biome data asynchronously | Tall height still has section/biome overhead; cannot skip biome data without changing valid storage |
| NOISE | ChunkStatusTasks.generateNoise -> NoiseBasedChunkGenerator.fillFromNoise/doFill | ScientificAsyncNoisePreparation.fill waits for4 current/+X/+Z/+XZ snapshots before engine palette acquisition; native exact fill bypasses generic density voxel loops only after capability/approval gates |
| Scientific preparation | Not native | ScientificGenerationBridge.regionAsync -> RegionalAlpinePlanSource route -> RegionalLakePlanSource: parent inputs ->8 physical domains -> ordered lake/conflict settlement -> parent rebudget/rivers -> final domains -> frozen approval |
| SURFACE/CARVERS | Surface rules and carvers still have their status steps | Existing surface no-op is capability-scoped; no permission to drop foreign rules/carvers |
| FEATURES | Prime four heightmaps, biome decoration with write radius1, border ticks | ScientificAsyncNoisePreparation transfers exact NOISE owner to material application; release after FEATURES. Native generation halo still applies |
| INITIALIZE_LIGHT/LIGHT | Initialize sources; async lighting requires neighboring initialized chunks | Custom8192-height sky/block-light and exact storage rules; cannot label an unlit chunk complete |
| FULL | Proto->LevelChunk, entities/block entities/tick containers/NeoForge Load event on main executor | Do not move arbitrary world/entity publication to CPU worker threads |
| Send readiness | ChunkMap.getChunkToSend -> holder.sendSync and ticking future | Existing telemetry's ready event is NOT client-visible completion |
| Packet delivery | PlayerChunkSender sends chunk+light inside batches; ACK adjusts desired quota | Native memoryConnection collection bypasses the quota limit; see section4 |
| Client install | ClientPacketListener.handleLevelChunkWithLight: update block data, enqueue light apply, then enable chunk light | .10 detaches compact light payload; FIFO drain has a time budget. Packet/batch receipt does not await queued light/renderer/GPU |
| Rendering and save | Section mesh scheduling/uploads; native save futures/storage encoding | First visible mesh, collision readiness, save and successful reopen require separate evidence; none follows from send-ready alone |

Source pointers: ScientificAsyncNoisePreparation.java:28; ScientificGenerationBridge.java:271/317; ScientificNativeChunkFillMixin.java:20; RegionalLakePlanSource.java:43/64/99/142; ScientificChunkStageTimingMixin.java:23; ScientificRegionalPrefetch.java:32.

## 3. Actual native dependency sizes

The FML probe queries real ChunkPyramid.GENERATION_PYRAMID and LOADING_PYRAMID, not a hand-transcribed wiki table. For a FULL target:

| Required stage | Generation accumulated radius | Positions for one target | Union envelope for16x8 targets |
| --- | ---: | ---: | ---: |
| EMPTY / STRUCTURE_STARTS | 11 | 529 | 1140 |
| STRUCTURE_REFERENCES / BIOMES | 3 | 49 | 308 |
| NOISE / SURFACE / CARVERS | 2 | 25 | 240 |
| FEATURES / INITIALIZE_LIGHT | 1 | 9 | 180 |
| LIGHT / SPAWN / FULL | 0 | 1 | 128 |

LOADING pyramid: radius1 through INITIALIZE_LIGHT, radius0 for LIGHT/SPAWN/FULL. These are conservative square unions when all generation dependencies are needed, not counts of fresh work in an existing world. Stage populations overlap; never sum them as independent full chunks or multiply529 by target count as a speedup opportunity. Native scheduling already deduplicates shared holders.

Our further positive interpolation halo is a separate requirement. It must not be removed merely because native fill is requested: unsupported capabilities fall back to native sampling. A future exact preflight can choose a minimal native-execution footprint only if it proves the selected path and preserves all fallback/query reads.

## 4. Confirmed burst mechanism, not yet incident attribution

PlayerChunkSender.collectChunksToSend has a quota-limited branch only for `!memoryConnection && pendingCount > floor(batchQuota)`. The memory branch collects every ready pending chunk, distance-sorts it, and removes all collected keys. sendNextChunks still has quota/admission/ACK checks, but they do not bound that returned memory batch.

Executable native-class fixture:256 ready inert LevelChunks, native holder futures/sendSync, real ChunkMap lookup and real private collectChunksToSend, quota9. Memory collection=256; network collection=9. This is directly verified behavior. No live ServerPlayer, packet serialization, complete sendNextChunks or client frame was exercised.

QA-only counterfactual: retain native nearest-ready order, take bounded prefix, reinsert deferred suffix into native pending set. Quotas1/9/13/64 each eventually drain exactly256 unique ready chunks, preserve7 unready pending chunks, and maintain pending XOR emitted partition.84992 assertions. It demonstrates lossless subdivision, NOT production integration or improved FPS.

Implications: a cold regional approval can release many pending NOISE/FULL futures together; an unbounded local send batch can then create a client install/light/mesh flood. This is a plausible amplifier of reported stutter/OOM, not proof of its retained-heap share. .9 has no heap dump. .10 already removes separate identified retention paths; do not undo it.

Production design must bound *in-flight work*, not just one packet batch: count/bytes/age and downstream light/mesh lag, ACK semantics, per-player fairness, dimension changes and cancellation. A packet-count cap alone is not a hard heap bound and can shift backlog onto server LevelChunks. Never raise a forced minimum to250/s if the client cannot consume250/s. Start with scientific integrated-world gate and native adaptive quota; retain ordinary worlds/network defaults. Do not require end users to set diagnostic JVM flags.

## 5. Confirmed center-ray blind spot; second prototype

Existing RegionalPrefetchTrajectory scans a40-second center ray plus visibleBlocks and returns the first noncurrent region. ScientificRegionalPrefetch admits at most one speculative region per world. It does not enumerate the swept visible square, its flanks, or multiple players' union. This is a confirmed geometric limitation, not evidence that admitting unlimited speculative work is safe.

New shadow-only SweptRegionFrontierPrototype intersects each candidate regional support with the continuous moving view-envelope via two slab time intervals. Conservative half-extent=(viewRadius+1)*16 includes the far block of a tracked chunk. Sort by first intersection deadline. Pure calculation; no planning/snapshot admission/cache/pool change.

Verification compares against an independent discrete native-coordinate chunk-window oracle at0.1-second samples across125 trajectories: negative/positive positions and boundaries, axis/diagonal/reverse motion,33.5blocks/s, radius32, horizon40s. Every sampled visible region must be present with deadline<=sample time; duplicate keys/order checked. Conservative edge false positives allowed; no claim about unsampled arbitrary acceleration/turns or exact native tracking shape. Detailed counts/example are in generation-mechanism-result.json.

At(0,0), +X flight, the existing hint is(1,0). The independent sampled square window also reaches(0,1) and(1,1), neither root nor that hint. The conservative prototype returns6 keys total, including2 additional z=-1 edge-overfetch keys: distinguish actual sampled omissions from conservative extra planning. Final150258 assertions/125 trajectories, maximum8 frontier keys in tested cases. A future scheduler should choose earliest *unsatisfied* dependency deadline with demand promotion, not launch all candidates. Recompute on turns, preserve actual demands when discarding obsolete hints, reserve byte/CPU credits, and age requests to avoid starvation. Existing40s horizon need not grow just because the algorithm changes.

## 6. Proposed main mechanism: evidence-first, exact demand materialization

This is the architecture-level candidate with potential to reduce actual computation, not merely hide latency. Current physical region contains2048x1024 columns =8192 chunk positions. Eight512x512 domain host patches alone contain2,097,152 columns; the two double arrays per StagedMetrePatch account for32MiB raw payload for one whole-region set, before alternative stages, materials, hydrology and objects. This is a layout arithmetic bound, not incident heap attribution.

For128 requested chunks, direct columns=32768; region/direct area ratio64. That is NOT a64x available speedup: source catchments, receiver routes, conflict ordering and global approval may require the larger support. Current full-array witnesses and region-wide receipt fingerprints also encode this dependence. Warm prepared-region measurements still fall far short of250/s, so eliminating cold planning alone is insufficient.

Replace the monolithic raster-first operation with:

```text
saved recipe + model versions + seed
  -> activated scientific process graph (L1-L7 are responsibility tags, not7 mandatory barriers)
  -> dependency-closed physical component plan
  -> immutable process/ledger/boundary certificates
  -> queryable exact spatial program + sparse modifications
  -> requested16x16 columns / affected sections only
  -> native chunk status + real light + bounded delivery/mesh
```

Key contracts:

- Separate evidence support, write support, materialization support and engine halo. A process may need a large upstream proof while only one chunk requires voxel output. Never equate a small requested box with a closed catchment.
- Activation follows the saved world declaration: a future full-world recipe requires all declared scientific responsibilities; a restricted alpine recipe activates its transitive requirements only. Optional architecture layers/solvers/material work remain inactive when irrelevant, but a required scientific obligation cannot be disabled for speed.
- Canonical keys include world identity, seed, recipe/model version, physical support and epoch. Region accounting tiles do not salt physical random draws or become artificial impermeable walls. Share exact immutable common facts; do not retain unbounded graphs.
- Split topology/eligibility from expensive forcing/material evaluation. Exact necessary-condition rejection or proven interval enclosure can skip work; unknown/refinement cases run the existing exact path. A coarse guessed sample may prioritize a candidate but cannot approve it. Bounds must include floating-point error and discontinuities.
- Compile geological/geomorphic history into immutable operators and funded sparse cut/deposit/water events. Evaluate unmodified substrate analytically at demand; materialize only affected columns/sections. Preserve8 rock types, axis/fabric, top/side textures and existing light/save semantics. A heightfield optimization may not silently discard multi-layer occupancy/caves when a recipe activates them.
- Carry exact budgets and boundary interfaces in certificates. Conservation, rainfall ownership, receiver reachability, competition and ordered lake settlement remain. Mutual dependencies form one solve component; no 'first finished domain wins'. If closure includes all8 domains, keep the full solve until a valid smaller proof exists.
- Existing D8/pit/flat discovery needs all observations in its defined support; simply changing its grid spacing or dropping search boundaries is NOT equivalent. Incremental boundary/flat summaries require explicit correctness proof; otherwise retain dense D8 there. This may cap achievable gains.
- Certificates must be generated by trusted constructors and bound to the immutable program actually realized, with chunk-level exact checks and adversarial differential tests. Replacing a dense hash with a convenient label is not a certificate. New witness/hash representation needs explicit saved recipe/executor identity; old saves keep old route.
- Use bounded reusable primitive scratch only after source/compiler lifetimes are proven. Do not restore ThreadLocal pins to regional graphs, expand pools/memo budgets, or trade the .9 OOM for a faster short benchmark.

Credits must cover transient solver arrays, queued closures/retained parents, admitted approved programs, materialized snapshots and packet/light/mesh backlog together. A byte-bounded memo or LRU alone is not a bound on all live heap. Reserve before allocating, transfer ownership between stages, and release after the final consumer; keep a separate demanded-save progress lane so throttling does not deadlock shutdown. Exact numerical limits need measurements, not new arbitrary large heaps.

The user's speculative-decoding analogy remains useful as a *proposal/verification* mechanism: inexpensive drafts rank likely feasible operators; batched exact checks reuse shared fields and accept only exact dependency-closed results; rejected drafts fall back to exact generation without modifying already published terrain. Draft quality determines wasted work. Bound the number/bytes of drafts and retain deterministic final ordering; otherwise speculation aggravates the existing resource flood. It is not permission to display unverified terrain or substitute low-resolution science.

Potential gain derives from avoiding repeated dense history/material scans and realizing32768 demanded columns rather than millions of unnecessary output columns. Neither the reducible fraction nor a speed multiplier has yet been measured. For water-coupled components much of the dense scientific solve may remain; if so, the next candidate is a separately versioned event/topology-first physical model with scientific validation, not falsely described as identical terrain.

## 7. Feasible Java mod boundaries

A saved custom ChunkGenerator codec is possible, returning asynchronous exact fills while retaining valid native chunk states. It can remove our dependence on accidental NoiseBasedChunkGenerator implementation details. However, current native fill already skips the generic voxel loop; swapping class names does not remove the dominant regional scientific work or client flood.

Author-source cross-check: [C2ME](https://github.com/RelativityMC/C2ME-fabric) explicitly targets concurrent generation/loading/I/O; [Voxy](https://github.com/MCRcortex/voxy) identifies itself as an LOD renderer. These support treating parallel chunk scheduling and distant representation as different problems, not claiming identical full-chunk speed from a large render-distance demonstration. Neither was installed or compatibility-tested with our26.2 NeoForge/tall-world mixins; C2ME's README is not evidence that its code can be transplanted safely or that its parity claims satisfy our deterministic scientific receipts.

Do not globally mutate ChunkPyramid, mark unfinished chunks FULL, omit lighting, or send temporary fake terrain as 'complete'. Conditional zero-write FEATURES may justify a smaller custom dependency contract only after proof that structures/carvers/decoration/other mods cannot write neighbors. Vanilla shared static pyramids are not per-world toggles. Distant LOD is an optional separate visual product and cannot count toward200-250 full editable chunks/s. Client regeneration from a seed/recipe would need exact edit/network reconciliation and is not first priority.

## 8. Priority and measurable gates

1. **P0 stability/observability:** obtain .10 live retest; instrument actual local batch sizes, packet bytes/queued age, install/light/mesh timing, frames and heap/GC, plus successful exit/reopen. Preserve ordinary worlds and cap telemetry overhead. Confirm unbounded collection is reached in the player scenario before calling it the incident cause.
2. **P1 downstream-aware scheduling:** integrate bounded local admission and swept-view deadline planning behind an experiment gate. Demand upgrades hints; no nested-pool joins; byte/work reservations precede allocation; cancellation never revokes demanded save futures. Compare time-to-visible, tails and peak heap, not just NOISE throughput. Rejected admission must back off, not spin or run on the render/server thread.
3. **P2 evidence/materialization separation:** first implement one exact dry-substrate program and sparse operator with full dense-oracle parity; then geology; then water closure. Prove the physical dependency graph before changing publication granularity. This is the major compute-reduction experiment, not another small memo toggle.
4. **P3 native realization:** profile prepared-plan material/section/heightmap/light work afterP2; batch immutable section plans and avoid duplicate NOISE/FEATURES work only with exact material/notification parity. Keep main-thread world publication.
5. **P4 optional changes of model/transport:** only if exact-route measured ceiling remains inadequate; new saved identity, no silent migration, explicit compatibility/scientific acceptance.

Baseline controls must be same-JAR/OFF-ON-reverse or randomized fresh seeds, cold edges/corners, warm regions, route turns, revisits and multi-player demand. Record fresh versus saved targets and each readiness boundary. All source/water/material/history/approval receipts, per-block/height/light results, edit/reopen and failure/cancellation gates must pass. Client flight with Iris/Sodium is a separate required gate; headless fixtures cannot establish it.

Workload sanity: radius32 square envelope=4225 chunks. At33.5blocks/s, axis continuum frontier=136.09375 chunks/s;45-degree motion~=192.4656/s, before native dependency overhead. These are conservative square-window estimates, not exact tracking measurements.200/s has little diagonal margin;250/s remains a sensible engineering target, not a promised result. Initial full4225/250=16.9s even at a sustained250/s and zero startup cost. Define and measure the first usable ring separately from complete32-view readiness. Cold128 latency is not steady-state bulk rate:8192-chunk regional proof cost may be amortized, so do not extrapolate6/s to every chunk along a route.

## 9. This round's artifacts and verification

New QA files: GenerationMechanismProbe.java; SweptRegionFrontierPrototype.java. MaterialsSectionQaMod calls the oracle before existing verification. No new production mixin/property/save route. Evidence: `evidence/GENERATION-MECHANISM-20261015/` with captured Gradle logs and result JSON. Run command:

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache runMaterialsSectionVerification
```

Final combined verification: BUILD SUCCESSFUL in1m33s. Native dependency/batch probe passed84992 assertions; swept-frontier prototype passed150258 assertions across125 trajectories. All existing real section/material/heightmap/async/lighting gates passed. Final log: `evidence/GENERATION-MECHANISM-20261015/final-probe-gradle.log`; generated receipt: `evidence/GENERATION-MECHANISM-20261015/generation-mechanism-result.json`. These are correctness fixtures, not a full-world throughput or gameplay acceptance test. No generation-speed/frame improvement claimed. No install, player save edit, launcher setting change, process kill, commit or push.
