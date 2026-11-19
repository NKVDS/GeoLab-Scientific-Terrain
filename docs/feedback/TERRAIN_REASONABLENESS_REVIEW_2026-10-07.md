# Independent Terrain Reasonableness Review

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

Date: 2026-10-07. Read-only review of the current development checkout and two archived FB-0001 F2 images. No build, benchmark, game operation, save edit, or deployment was performed. Only this report was created. The working tree can change concurrently during performance development.

## Verdict

**C: intrinsic design/representation problems AND slow generation that obscures the wider terrain.** The evidence does not support B (otherwise plausible terrain hidden only by loading). The straight channel geometry and sandstone proxy survive complete loading. Conversely, two local images cannot prove absence of large relief throughout the world.

Evidence grades: **D** = directly read code or visible archived image; **H** = historical recorded measurement, not rerun here; **I** = inference requiring the proposed test. Scientific admission verifies specified contracts, not visual plausibility or field calibration.

Affected identity: material experiment **v2**, model `v4-regional-alpine-geological-materials-1m-experiment-v2`, options revision 4. Installed `.3` and archived `.2` retain this morphology. Development `.4` is not a deployed morphology fix; material experiment v3 is not implemented. This is not the historical global V4 natural route, nor the older overall generator V2/V3.

## Findings, Highest Impact First

### P1: The parent drainage lattice is directly expressed as straight channels

**D, high confidence.** `RegionalParentDrainage` uses 128 m nodes, 2 m endpoint cuts, fixed bank slope 0.7, and 64 m support radius. It constructs straight segments for every non-sink graph edge, independently of discharge. `route()` writes every metre along that straight edge. Its four-neighbour topology permits only axis-aligned paths. Thus the coarse hydrological accounting grid is also the visible channel alignment: long straight reaches and right-angle junctions are a predictable output, not a missing-chunk illusion.

References:
- `C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/natural/RegionalParentDrainage.java:17` (spacing/cut), `:77` (segments), `:149` (bed envelope), `:178` (route).
- `C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/natural/GlobalNaturalHistory.java:274` (four neighbours).

The graph has real upstream accumulation and strict downhill receivers; it is inaccurate to say it has no hydrological basis at all. The error is treating a coarse D4 teaching/accounting proxy as sufficiently resolved natural morphology. A uniform *endpoint* cut is not a uniform actual incision: a straight interpolated bed can cut more than 2 m into intervening convex host terrain. Channels are carved before positive-discharge admission (`RegionalLakePlanSource.java:21`, `:56`); dry or rejected transfers can leave their troughs in the inherited host. This is not itself proof of an invalid dry valley, but it is not evidence of an executed palaeovalley history either.

Minimal v3 direction: retain the basin and water accounts but refine routes on a continuous/material-aware surface inside complete physical support; derive incision and section geometry from an explicit process, and verify confluences and the final receiver. Do not merely jitter a polyline or relax admission.

### P1: The native water writer does not establish a verified running-fluid handoff

**D for code gap; I for exact runtime consequence.** `AlpineSurfaceFeature.java:306` calls `NativeWaterBlockWriter`; its `setWater` at line 309 sets the chosen LEVEL with flag 2 and adds no explicit fluid scheduling/postprocessing. The only direct WATER scheduling in this feature is at line 68 in another legacy branch. `NativeWaterBlockWriter.java:11` checks occupancy and writes states only. A correct static LEVEL/discharge budget is not a proof of water evolution. Vanilla callbacks might schedule some updates, so this review does **not** claim that no water ever ticks.

References:
- `C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/AlpineSurfaceFeature.java:306`.
- `C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/metre/NativeWaterBlockWriter.java:11`.
- `C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/metre/VanillaWaterColumn.java:17`.

`VanillaWaterColumn` explicitly rounds modeled depth to vanilla ninths, minimum 1/9 m; shallow flow can genuinely appear as a very thin sheet. It does not force *every* water column to minimum depth: deeper columns and source LEVEL 0 exist. It allows up to 1+1/9 m head error because a sub-voxel bed is raised to the voxel top. That is a substantial visual/head error for a centimetre-scale stream and should be measured separately from flow conservation. Repeatedly seeding thin flowing states is not a durable physical source model.

Minimal direction: first instrument a fresh native channel's scheduled fluid ticks and level evolution, including boundaries and reload. Then implement a deliberately specified runtime handoff, with update budgets and a settled-state water/material test. Adding ticks blindly can drain isolated flowing states or alter the admitted static water, so it is a changed-behaviour v3 item unless a narrowly scoped compatibility correction is separately proven.

### P1: High absolute altitude is being mistaken for a demonstrated alpine relief spectrum

**D for field scale and candidate limits; I for prevalence across seeds.** The active base field blends altitude controls spaced 4096 m apart with support radius 8192 m. The only residual has 256 m spacing and magnitude at most 1.5 m. This strongly smooth host naturally produces broad, nearly planar local slopes and long, parallel one-block contour steps. The screenshot steps are compatible with ordinary voxel quantization of such a slope; they do not by themselves prove a repeated staircase code bug.

Reference: `C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/natural/NaturalTerrainField.java:12`, `:60`, `:129`, `:158`.

The code-supported host envelope is altitude 598.5..3501.5 m (world Y -425.5..2477.5), from positive normalized weights and bounded residual. These are conservative bounds, **not attained extrema**, not local relief, and not the final eroded/deposited surface. There is no basis here to promise a 2900 m mountain, steep relief inside a 512 m view radius, or that travelling farther definitely reveals the intended alpine morphology.

The regional default calls `SeededV4MountainAssembler.assemble`, NOT its global `assembleContinuous` alternative. `findMountain` tries only four 202x330 m windows fixed near the western side of each 512 m domain. Failure preserves the host. The incision parameter is capped at 1; ridge generation requires a successful mountain/cirque and an observed 48 m ring with at least 8 m drop. These conditional subtractive local operations cannot be assumed to supply the missing broad ridge/valley spectrum.

References:
- `C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/natural/RegionalLakePlanSource.java:96`.
- `C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/metre/SeededV4MountainAssembler.java:118`, `:225`, `:250`, `:332`.

Minimal v3 direction: quantify current multiscale relief first; give the regional parent a causally specified ridge/valley hierarchy at appropriate scales, then re-run process/material/water closure. Do not add arbitrary noise and call it geological history. Log attempted/accepted mountain and ridge coverage, including rejected reasons, so successful host fallback cannot be mistaken for successful mountains.

### P2: Quartzite is deliberately rendered as sandstone; eight new rocks do not fix this route

**D, high confidence.** `GeologicalMaterial.Lithology.QUARTZITE_PROXY` uses `Proxy.SANDSTONE`; `NativeRockBlockStates.state` maps this to `Blocks.SANDSTONE`. Regional metamorphism can turn sandstone into quartzite while retaining the same visible block. Thus a coherent metamorphic outcrop can still look like a desert. Sandstone can occur in mountains; its occurrence is not categorically unscientific. The teaching/visual defect is concealing the material distinction, not the existence of sandstone at altitude.

References:
- `C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/geology/GeologicalMaterial.java:17`.
- `C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/NativeRockBlockStates.java:18`.
- `C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/geology/RegionalMetamorphism.java:20`.

The writer still uses vanilla `NativeRockBlockStates`; registration of dedicated rocks is not natural-generation use. Exact screenshot lithology and its seed remain unverified; colour alone cannot distinguish sandstone from the quartzite proxy. Minimal v3 fix: route preserved lithology identity to dedicated blocks, including intact clasts, without changing physical properties, provenance or sediment budgets. Keep the old v2 mapping for old worlds.

### P2: Optional-process fallback can approve a plain host without proving the selected experience

**D for fallback; I for this screenshot's exact fallback history.** `RegionalLakePlanSource` accepts the inherited host first, catches mountain/solid/lake failures, then keeps the previous accepted state. It chooses only one of DEBRIS/ANCIENT_ICE per domain even when both are selected; RELICT_TONGUE is explicitly withheld. River projection onto a changed final bed can also be rejected. These are honest conservation-preserving failures, but generic final approval does not establish substantial visible coverage or a fully realized native channel network.

Reference: `C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/natural/RegionalLakePlanSource.java:63`, `:94`, `:107`, `:109`, `:129`.

The lake alternative at lines 122-129 can start again from host plus ice, so it can replace an earlier mountain candidate; this should be exposed in final geometry diagnostics, not counted as simultaneous success. Basin graph closure is not final one-metre connected-water coverage. Do not force rejected candidates through: repair their evidence/geometry, or accurately report withheld selected modules and measure final feature coverage.

## What Loading Explains

Both F2 images were independently viewed. They show pale, largely uniform terrain, broad low-curvature slopes, long contour terraces and straight narrow blue channels. The first also has abrupt distant visibility limits against sky. There are no F3 coordinates or seed in the images. They prove the local appearance, not world-wide relief or water dynamics.

Historical `CHUNK_THROUGHPUT_2026-10-07.md:9` describes a 128-target fresh send-ready probe, not sustained flight. Its table at lines 15-22 records 4.958/s default candidate and 13.812/s experimental native. These are far below 200-250/s, but must not be presented as fresh measurements or exact installed `.3` flight throughput. FB-0004 separately records the user's rejected `.3` experience.

Slow loading can hide a distant summit and prevent obtaining a representative panorama. It cannot bend already generated grid channels, add subregional relief to the approved heightfield, change the quartzite proxy, or prove fluid evolution. A faster exact NOISE writer should preserve these appearances; its speed improvement is not morphology remediation.

## Active Route and Other Boundaries Checked

- `RegionalMaterialsPlanSource.java:16` delegates nonempty module sets to `RegionalLakePlanSource`; all-disabled uses dry geological exposure. `RegionalLakePlanSource.java:24` creates `GeologicalEnvironment`, which wraps `RegionalAlpineEnvironment` and `NaturalTerrainField`.
- `GeologicalEnvironment.java:43` freezes continuous fields; `MetreRegionalEnvironment.java:109` uses the continuous field, not the older bilinear grid fallback. Do not blame the 16 m control storage grid without evidence. `NativeMetreColumnSource.java:243` floors final surface to voxel height, making smooth-slope contour terraces expected.
- Seasonal cover uses the final mineral bed and warm-season offset (`SeasonalSurfaceCover.java:48`); there is no promise that all alpine surfaces are snowy. Lack of snow alone is not a proven bug.
- Sediment and native water writers check the actual substrate; no evidence here justifies weakening those checks. Final material arrays, section state, runtime ticks and rendered frame are different verification layers.
- No boundary seam is proven by the screenshots. Adjacent-region final candidate selection, lake replacements and river projection need an explicit seam test, not an assumption that analytic-host continuity proves final continuity.

## Minimal Next Work and Reproducible Acceptance

1. **Compatible v2:** continue exact performance work and retain geometry/state fingerprint comparisons. Add diagnostics and offline surveys without changing results. Do not silently migrate old worlds or replace their rock mapping.
2. **Independent v3:** first route lithology to dedicated rocks; separately redesign parent relief/channel refinement and the fluid lifecycle. Version identities and receipts must distinguish all changed behaviour. Keep source inventory, parent water, approval epochs and write leases intact.
3. **Numerical survey:** seeds 73-76, default modules and explicit all-disabled baseline. Sample base and final heightfields over at least X/Z -8192..8192 at 16 m spacing, plus metre-resolution windows at fixed origin and extrema. Record min/max, p05/p95, slope distribution, relief in 128/512/2048/8192 m windows, ridge/valley spacing, host-to-final delta, candidate rejection/coverage. Include negative coordinates and all 512/1024/2048/4096 m boundaries. This review did not run that survey, so no empirical broad-relief guarantee is claimed.
4. **Drainage audit:** export D4 graph and final accepted one-metre wet geometry together. Measure direction histogram, straight-run lengths, confluences, bed/head descent, final gaps, dry cuts, sink handling and cross-domain receipts. Reconcile these against water accounts rather than treating counts as connectedness.
5. **Static camera survey:** in independent test worlds wait for a fully loaded fixed 32-chunk-radius view; record JAR hash/model/profile/seed, XYZ/yaw/pitch/FOV and delivered/rendered chunk status. Capture origin plus selected local minimum, maximum, ridge and valley from equal camera height above ground, in four headings. Include a wider overview across several kilometres. Controlled pregeneration is acceptable for this morphology survey only; it is not flight-performance acceptance.
6. **Water test:** record actual LEVEL, fluid amount, scheduled updates and neighbouring states at creation, after 20/200/1200 ticks, after a local update and after save/reopen. Test thin stream, deeper reach, confluence, lake spill, cross-chunk boundary. Measure modeled versus realized head/depth and any budget-relevant loss/expansion; inspect default and native writer paths separately.
7. **Separate flight acceptance:** fresh 33.5 m/s sustained flight, 32 chunks, minimum 200 complete fresh send-ready chunks/s and target 250, with visible holes, collision, tick/frame times and turns/boundaries recorded. Neither a static panorama nor a 128-target probe replaces this.

## Review Limitations

Read via PowerShell `Get-Content`/`rg`; images via `view_image`. A few exploratory wildcard/path searches failed and were corrected by reading the actual metre package/files; these did not produce validation evidence. No external scientific references were needed for the direct implementation findings. No live game, fluid engine or quantitative heightfield experiment was run, and archived screenshot coordinates/seed were not recovered. Findings describe code mechanisms and visible symptoms without declaring the entire world's relief absent or certifying the redesigned solution in advance.
