# GeoLab regional events v2 — implementation contract

> [!CAUTION]
> **历史文档归档（2026-11-13 作废标注）**：本文为 V2–V4 早期阶段记录，现行权威规范见 **[V5 总纲](v5/README.md)**。

> **文档状态（2026-09-11）**：以下为历史计划、阶段性检查或发布当时记录，保留原文用于追溯。当前实现、连续性保障边界和接手流程请从[文档总入口](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/README.md)阅读；历史“通过”不代表全域拓扑或物理模型完备。

Status: implementation in progress; not a release acceptance report.

## Scope

Educational, plausible and visually impressive alpine cold bare-rock terrain.
Keep the tested continuous mountain foundation. No active valley glaciers,
karst dissolution system, lava tubes, invented floating scree or new blocks.
Preserve the configuration screen, individual profiles and composite landscape.
Water spawning remains empty; surface creature spawning remains goats only.

## Regional states (not additional registered biomes)

| Profile | Allowed variants |
| --- | --- |
| horn_peak | intact horn, asymmetric horn, toothed summit, locally collapsed shoulder |
| u_valley | broad trough, stepped rock-bar trough, hanging tributary, partly infilled trough |
| talus_rock_glacier | scree apron, debris cone, blockfall deposit, relict rock-glacier tongue |
| ridge_labyrinth | narrow arete, branching crest, saddle-linked crest, breached crest |
| cirque_lake | shallow infilled basin, bedrock tarn, overdeepened basin, locally deep trough |
| typical_landscape | coherent combinations of all five landform families |

The historical talus_rock_glacier identifier is retained for save/configuration
compatibility. It does not imply active ice movement or an extensive ice mass.
No numerical lake depth or width is a measured natural-world statistic: units
are Minecraft blocks and values are deliberately compressed teaching scales.

## Event contract

World seed + immutable regional coordinates -> bounded speculative candidates
-> geometry/geology/hydrology verifier -> accept or deterministic local repair
-> immutable bounded cache -> surface/subsurface/block realization.

Variability is conditional, not independent random knobs. Uplift potential,
former glacial incision, rock damage, sediment supply and snow exposure are
latent design variables, not physical simulation claims.

Normal:extreme = 3:2 is counted by accepted region plans, not surface area,
individual blocks, lake count or runtime frequency. A shuffled group of ten
region plans has six normal and four extreme members. Extreme strengthens an
allowed chain; it never disables geological or hydrological constraints.

Main dependencies:

1. Crest -> intersecting cirque walls -> horn / arete -> saddle -> valley.
2. Damaged steep shoulder -> scar -> downslope debris deposit -> optional
   covered channel / block void -> re-emergence below the obstruction.
3. Former incision + rock bars -> basin chain -> downstream spillway.
4. Sediment delivery -> partial basin infill -> shallower lake / delta apron.
5. Local strong incision + low infill -> deeper basin, subject to bedrock floor.
6. Water + sheltered cold margins -> discontinuous shore ice and ice fragments.

Water paths must not gain hydraulic head. Covered channels must be associated
with debris and must have a downstream outlet. A groundwater connection does
not imply a player-sized cave. Lakes must retain a continuous bed and banks;
no open conduit that silently empties a supposedly permanent perched lake.
Underground geometry must preserve roof thickness except intentional openings.

## Verification gates before release

- Seed sensitivity, coordinate determinism, negative-coordinate behavior.
- All profile variants reachable; profile choices have actual geometry effects.
- Event dependency DAG complete; no dangling references or unsupported events.
- Exact regional 6:4 selection; no claim of exact rendered-area proportions.
- Candidate rejection and fallback exercised; cache bounded and thread-safe.
- Seam tests at region and chunk boundaries; order-independent results.
- Measured slope/relief, lake depth and connected water routes, roof thickness.
- Correct codec round trips and seeded noise visitor in Minecraft 26.2.
- Dedicated-server startup and client creation of a new composite world.
- Screenshots of horn, arete, valley, debris, deep/shallow lakes and covered reach.
- Water/air appearance, long-range haze without changing user render distance.
- Packaged JAR metadata, resources and checksum; no existing saves overwritten.

## Source verification

Version authority: local build/moddev/artifacts/minecraft-patched-26.2.0.76-sources.jar.
Inspect DensityFunction, RandomState, Aquifer, NoiseBasedChunkGenerator and Feature
before using their APIs. Disabled aquifers still use the global fluid picker;
enabling aquifers alone does not implement independent perched alpine lakes.
Web requests in this run returned no usable content; no online verification is
claimed. Geology references discussed earlier must be rechecked before the
educational release notes are finalized.
