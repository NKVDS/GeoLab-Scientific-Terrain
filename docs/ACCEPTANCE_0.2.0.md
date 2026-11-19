# GeoLab 0.2.0 acceptance record

> [!CAUTION]
> **历史文档归档（2026-11-13 作废标注）**：本文为 V2–V4 早期阶段记录，现行权威规范见 **[V5 总纲](v5/README.md)**。

> **文档状态（2026-09-11）**：以下为历史计划、阶段性检查或发布当时记录，保留原文用于追溯。当前实现、连续性保障边界和接手流程请从[文档总入口](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/README.md)阅读；历史“通过”不代表全域拓扑或物理模型完备。

The release is evaluated against the agreed alpine cold bare-rock scope and the
later request to replace artificial channels with fine permeating connections.
Historical RC1 documents remain as development records; the release README is
the current feature and installation contract.

| Requirement | Evidence / gate |
| --- | --- |
| Five individual landform profiles and composite option | Existing preset editor, six settings/biome resources, six-profile native runtime audit |
| Distinct variants for every family | 20 reachable variants in planner tests; four variants per individual profile in runtime audit |
| Conditional, connected events | Dependency validation, paired collapse/deposition, lake excavation/infill, topology and water-route tests |
| Preserve speculative generation approach | Bounded candidates, rejection/repair exercised, bounded immutable plan/network caches |
| Normal:extreme 3:2 | Exact 6:4 regional groups tested at positive and negative coordinates; no area-ratio claim |
| World-seed variation and stable generation | Seed-sensitive planner, deterministic repeats, concurrent-cache tests, bound noise visitor in native runtime |
| Fine underground permeability rather than engineered channels | Multiple distinct voxel paths, cross-connections, no channel-axis surface cutting, face-connectivity tests |
| Collapse enlargement and obstruction variants | Conditional converged chambers and blocked/rerouted paths; actual air/water samples in generated chunks |
| Surface/subsurface transitions | Existing contained depressions only; separate feed and return mouths; actual exposure samples in both wet profiles |
| No broad flattening or newly excavated ditch for transitions | Exposure code fills pre-existing air above the bed and opens two narrow mouths; bed-preservation and rejection tests |
| Lake depth and underground water placement | Lake-bed checks, multi-interval columns, complete planned-water comparison in selected regions |
| Stable native fluid behavior | Explicit perturbation, 1200 ticks, missing-water count zero; ice permitted only on marked exposed surfaces |
| Deep-blue water, cold air, long soft-distance treatment | Validated biome attributes and client lake/sky views; no user render-distance override |
| Vanilla materials and spawn restrictions | Archive resource checks; no custom block/fluid registry; all non-goat spawn lists empty |
| Usable configuration UI | Client click verification of all six choices, selected-state persistence, corrected alpha and layout |
| Runtime-compatible distributable | Java 25 bytecode, Minecraft 26.2 dependency, NeoForge runtime, packaged-JAR code-source and checksum comparison |

Authoritative final run: `build/release-validation-final.log`.
The release packager must require explicit success markers, six successful
profiles, exposure samples, a completed live-fluid pass and zero missing water.
Gradle's exit status alone is not accepted: a deliberately failed server audit
was observed to shut down with a successful Gradle task result.

Additional evidence: `build/qa/config-after-fix.png`,
`build/qa/seepage-cavity-nightvision.png`, native screenshots under
`run-packaged-client/screenshots`, and the preserved RC1 package.

Limitations are explicit in the release README. This is a compressed educational
terrain model, not a pressure solver, a seasonal glacier simulator or an
exhaustive guarantee for every seed or third-party mod combination.
