# Dedicated Rocks: Independent Materials Experiment V3

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## Identity And Scope

This is **V4 regional generation with materials experiment v3**, not the historical
overall generator V3. Its saved model is
`v4-regional-alpine-geological-materials-1m-experiment-v3`.

The existing experiment-v2 constant, constructors, profile encoding, defaults,
vanilla proxy mapping, and NativeNoiseSectionPlan remain unchanged. No old world,
packaged playtest, preset resource, or user save is migrated. The original
experiment-v1 rejection also remains in force.

New explicit APIs are `ScientificGenerationOptions.regionalAlpineDedicatedRocks`
and `ScientificTerrainSelectionModel.selectRegionalAlpineDedicatedRocks`.
Restoration, copies, and module edits preserve v3 once explicitly selected.
The existing materials checkbox still selects v2. The new-world bare-rock preset
page now exposes a separate **Dedicated rocks (materials v3)** checkbox only
while scientific materials are active. In Chinese it reads
`专用岩石（材料实验 v3）` in the localized resource
("dedicated rocks / material experiment v3"). A restored v2 leaves it unchecked;
checking explicitly chooses v3 and unchecking explicitly returns to v2, retaining
module/private choices. Restored v3 is checked. It does not silently update a
profile merely because the page, checkbox, or settings draft was opened.

To intentionally select v3: open the scientific new-world bare-rock preset;
if materials are disabled, open Configure, enable Scientific materials, and
accept that draft. On returning to the preset, check Dedicated rocks (materials
v3), then accept the preset. Canceling the preset does not commit to CreateWorldScreen.
The tooltip describes only the rock palette and explicitly disclaims additional
terrain/fluid processes. The current-model label distinguishes experiment v3.
Configure is placed below the measured checkbox height and wrapped current label;
the checkbox reserves its icon width to keep its wrapped label in the right pane.

V3 follows the existing RegionalMaterialsPlanSource / RegionalLakePlanSource
geological recipe because `isRegionalAlpineMaterials()` covers both explicitly
versioned experiments. These source files were not edited. The new model ID and
profile fingerprint create independent recipe/cache/save identities. Geological
history, physical properties, source inventories, funding, geometry, climate,
approval checks, epochs, root/child ownership, and write leases are not replaced
or bypassed by the palette adapter. Identity separation is not an assertion that
all model-seeded downstream planning outputs are byte-identical to v2.

## Rock And Asset Contract

| Product block | Existing lithology | Old v2 proxy | Model / faces | States |
| --- | --- | --- | --- | --- |
| geolab:sandstone | SANDSTONE | minecraft:sandstone | cube_all, sandstone.png on all six faces | 1 |
| geolab:mudstone | MUDSTONE | minecraft:stone | cube_all, mudstone.png on all six faces | 1 |
| geolab:limestone | CARBONATE_ROCK | minecraft:calcite | cube_all, limestone.png on all six faces | 1 |
| geolab:quartzite | QUARTZITE_PROXY | minecraft:sandstone | cube_all, quartzite.png on all six faces | 1 |
| geolab:hornfels | HORNFELS_PROXY | minecraft:stone | cube_all, hornfels.png on all six faces | 1 |
| geolab:marble | MARBLE_PROXY | minecraft:calcite | cube_all, marble.png on all six faces | 1 |
| geolab:schist | SCHIST_PROXY | minecraft:deepslate | cube_column: schist.png side, schist_top.png end | 3 |
| geolab:gneiss | GNEISS_PROXY | minecraft:stone | cube_column: gneiss.png side, gneiss_top.png end | 3 |

The broad CARBONATE_ROCK field is not renamed or refined into a mineral survey:
"limestone" is the already registered visual teaching product. Metamorphic
`*_PROXY` scientific labels retain their declared uncertainty. Sandstone and
quartzite no longer share their desert-sandstone visual only on the explicit v3
route; no texture similarity is used to infer lithology.

GeoLabRockBlocks already registers eight distinct blocks and their BlockItems.
Gameplay hardness/resistance are stone-like 1.5/6, not SI rock resistance or
conductivity. Pickaxe tags and self-drop loot tables remain the existing ones.

The deterministic original Python asset generator remains the source for eight
16x16 opaque RGB side/all textures, two distinct end textures, eight blockstates,
eight block models, eight client-item definitions, eight loot tables, the pickaxe
tag, and the existing contact sheet. No asset bytes were changed by this route.
No external image asset, art dependency, or new rendering dependency was added.
`--check` compares all 44 generated files without writing them.

## Faces, Normals, And Physics

Only schist/gneiss are RotatedPillarBlocks. Their AXIS is the greatest absolute
component of the frozen Structure normal; ties prefer Y, then X, then Z.
For axis=y, end textures occupy up/down and side textures north/south/east/west.
The existing blockstate x=90,y=90 variant puts ends on east/west for axis=x;
x=90 puts ends on north/south for axis=z. The side/end distinction is preserved
by rotating the complete cube-column model, not by swapping geological identity.

The normal is a plane normal, not a fiber direction. AXIS quantizes an arbitrary
continuous folded normal to one of three unsigned coordinate axes, losing sign
and oblique dip/strike. Worst nearest-axis angular error is about 54.7 degrees.
Banding is a visual aid, not a faithful continuous cross-section. The six
cube_all rocks have no AXIS property even if their pixels show veins/bedding;
using the same texture on all faces does not create scientific anisotropy.

GeologicalFrame still transforms the continuous normals for folds and fracture
evidence, but runoff and erosion consume scalar conductivity/resistance/joint
proxies. This change implements no directional hydraulic/conductivity tensor,
elastic cleavage, directional mining hardness, anisotropic fracture transport,
or transported-clast rotation solver. Minecraft face shading is not physics.

## NOISE And FEATURES Connection

NOISE selects v3 only from the canonical saved density profile. The unchanged
v2 occupancy plan is compiled first, then DedicatedRockNoisePalette compiles
bounded, immutable per-column rock overrides before mutation. Only geological
intervals are overridden. A section that was uniform only because mudstone and
hornfels shared STONE is not bulk-written as one v3 rock; normal/identity changes
also disable that uniform shortcut. Unsupported lithologies retain native
vanilla rock mapping. Existing AIR skips, heightmap accounting, section permits,
live-snapshot checks, and bridge write leases are retained. Deposits and snow
remain exact STONE placeholders for FEATURES. Water remains deferred.

FEATURES derives the same v3 decision from the saved density profile. Its
geological validation, exactness fast-path, leased realization, deposit
validation/writes, and standing-water bed validation use the same selected
palette. Only exact STONE placeholders are replaceable, not arbitrary legacy
rock proxies or player edits. The bottom three substrate blocks still become
BEDROCK. Snow writes and liquid occupancy/levels retain their existing paths.

Intact deposits can use the eight dedicated identities only when their existing
SedimentMaterial has `grains.blocks()==1`, a funded source unit ID, matching
original proxy, and unambiguous source lithology/presentation. Fine particles,
sand, gravel, matrix mixtures, legacy deposits without sediment receipts,
unsupported lithologies, and ambiguous source variants retain the original
deposit proxy. No new draw, donor stock, source credit, or particle conversion
is performed. GeologicalMaterial, SedimentMaterial, and their fingerprints are
not rewritten.

Existing receipts preserve unit/proxy, not necessarily the exact allocated full
material variant. If source variants conflict (including quartzite/sandstone
sharing a unit/proxy or conflicting schist/gneiss displayed normals), the
adapter deliberately does not choose a new identity. When resolved, a clast
displays its recorded source representative normal, not a newly solved physical
deposition orientation. SourcedRockInventory itself aggregates continuous
orientation within unit/alteration; this limitation is not repaired here.

## PBR Decision

Mandatory visuals remain conventional PNG textures plus vanilla cube parents.
The current product contains no custom model loader/shader material channel or
normal/roughness/height-map binding. Official NeoForge model documentation
describes per-face sprite references and model/UV rotations, not a PBR contract
for these assets: [Models](https://docs.neoforged.net/docs/resources/client/models/).
Its texture documentation specifies PNG texture resources and ordinary metadata:
[Textures](https://docs.neoforged.net/docs/resources/client/textures/).
The retrieved documentation is 26.1 while this checkout targets Minecraft 26.2
and NeoForge 26.2.0.76; actual 26.2 engine probes remain the compatibility gate.

Therefore adding `_n`/`_s`/height textures alone would not prove that this vanilla
rendering route consumes them. Optional shader-pack PBR would be a separate,
explicit compatibility product with a verified loader, channel encoding, and
26.2 runtime test. No PBR pack or normal/roughness/height asset is implemented or
claimed supported. No shader is required to see these dedicated rocks.

## Verification And Parent Handoff

Completed in this child (before the parent requested no further compilation):

- `python tools/generate-rock-assets.py --check`: PASS, 44 files, 8 rocks, 10 textures.
- Lightweight javac of ScientificGenerationOptions and its two standalone tests:
  PASS, output isolated in `build/rock-integration-lightweight`.
- `java -cp build/rock-integration-lightweight com.geolab.worldgen.DedicatedRockGenerationOptionsTest`:
  PASS, explicit materials-v3 identity and unchanged v2/default choices.
- Existing `ScientificGenerationOptionsTest` on that same isolated classpath:
  PASS, saved profile compatibility and original-v1 rejection retained.
- `git diff --check`: PASS.

UI follow-up lightweight verification:

- `javac -cp build/classes/java/main -d build/rock-integration-ui-lightweight src/main/java/com/geolab/worldgen/ScientificGenerationOptions.java src/main/java/com/geolab/client/model/ScientificTerrainSelectionModel.java src/test/java/com/geolab/client/model/ScientificTerrainSelectionModelTest.java`: PASS.
- `java -cp "build/rock-integration-ui-lightweight;build/classes/java/main" com.geolab.client.model.ScientificTerrainSelectionModelTest`:
  PASS, 96 assertions including checkbox on/off, unchanged unchecked v2/default,
  restored checked v3, draft cancellation, copying, and module edits.
- Both localized JSON files parsed successfully and the new keys were read back.
- Actual Minecraft 26.2 patched sources in the existing source JAR confirmed
  Checkbox.builder/maxWidth/getBoxSize/getHeight and Font.wordWrapHeight APIs.

UI follow-up changed only ScientificTerrainPresetScreen, the associated selection
model and focused selection test, en_us/zh_cn strings, and this report. It changed
no main generation code, settings screen, default preset, build task, or saved world.

No Gradle task, game server, new-world UI, actual NOISE+FEATURES world, reload,
or client rendering was run by this child. Sources are finalized in an internally
coherent batch. The parent observed an intermediate compileTestJava failure when
IntactClastIdentityTest arrived before its helper overload; that exact overload
now exists package-private in the same geology package. This is a source-level
repair, not a claim that a subsequent full compilation passed.

Build.gradle was not edited. Add these entries to the existing verification
JavaExec task map (testClasses dependency and test runtime classpath inherited):

```groovy
verifyDedicatedRockGenerationOptions: 'com.geolab.worldgen.DedicatedRockGenerationOptionsTest',
verifyDedicatedRockNoisePalette: 'com.geolab.worldgen.DedicatedRockNoisePaletteTest',
verifyIntactClastIdentity: 'com.geolab.worldgen.geology.IntactClastIdentityTest',
```

Then run the new tasks plus existing `verifyScientificGenerationOptions`,
`verifyScientificRockType`, `verifyNativeNoiseSectionPlan`, `verifyGeologicalSectionWrite`,
`verifyNaturalSelectionModel`, `verifyScientificNativeChunkFill`, `verifySeasonalSurfaceCover`,
`verifyGenerationBridgeCacheEpoch`, and `verifyPublicationCacheEpoch`.
The existing NativeStandingWaterRealizationTest class is not registered as a
standalone task in this build; add a JavaExec entry for it if running it separately.
GeologicalSectionWriteTest
now checks both legacy and dedicated leased section loops against unchanged
frozen geology, voxel counts, AIR, and deposit/snow placeholders.

Existing `runMaterialsSectionVerification` additionally contains upgraded
DedicatedRockPaletteProbe and GeologicalValidationProbe. They compare registered
NOISE/FEATURES states, all eight rocks/three normals, resource/loot contracts,
section palette codec round-trips, actual ProtoChunk validation, exact-STONE
fallback, and unrelated-edit rejection. They do not prove client rendering or
new-world v3 generation. Register no extra QA entrypoint for these probes.

Remaining gates: full client-screen compilation, new generation-test executions,
actual selected-v3 world NOISE/FEATURES/save-reopen, actual checkbox click/layout
verification, and client visual inspection of all faces/axes. The visible UI
opt-in is implemented, but no actual game click or rendering is claimed verified.
V3-only palette override compilation has not been benchmarked; v2 bypasses it.

## Parent Consolidated Verification: 13:44 +08:00

The parent compiled the finalized client screen and throughput QA and verified
the product JAR against all 1548 compiled product classes, 64 parsed JSON
resources, and absence of QA classes. SHA-256:
`162eaf96ec89c1f8370be8029ebfa48d39e824e48508fc17d7fb1f2784f943ad`.
Assets remain unchanged: 44 files / 8 rocks / 10 textures pass `--check`.

Selection-model 96 assertions, dedicated generation options, 208904 dedicated
NOISE palette checks and 9 intact-clast identity checks passed. The prior combined
regression also passed 163895 legacy NOISE plan checks and 805322 geological
writes for each legacy/dedicated route. The actual transformed Minecraft bootstrap
probe passed 4316 registered palette/resource/codec checks, 32 actual geological
validation checks, and existing NOISE/heightmap/section safety probes. It is not
a client rendering test.

The new independent real-world trial `dedicated-rock-native-20261007-a` selected
materials v3 in its saved profile and completed all 128 fresh NOISE targets,
FEATURES, lighting, FULL and ready-to-send callbacks. After the timed interval,
actual target BlockStates contained 36951808 quartzite and 44567467 schist blocks.
The other six registered rocks had zero occurrences in this seed/location; this
does not prove all eight naturally occur there. All eight and three oriented axes
are covered separately by the registered palette probe.

V3 elapsed=8971.1006 ms, throughput=14.2680 target chunks/s, tick P95=49.5054 ms,
max=192.1326 ms. Same-binary v2 trial `basin-reuse-native-20261007-b` measured
8870.2353 ms / 14.4303/s with zero dedicated blocks and 128/128 hashes matching
the frozen v2 baseline. Two separate cold-process short runs are not a stable
overhead percentage or evidence of 200-250/s acceptance. Both explicitly enabled
experimental native fill; it remains OFF by default. Startup since mod loading
was 117335.1512 ms for v3 and 117885.5552 ms for v2, not exact GUI button timing.

The v3 timed JFR recorded 1213 execution samples: FEATURES 413, NOISE 334,
LIGHT 31, regional terrain sampling 28. Top methods include actual geology
validation 263, section setBlockState 243 and palette idFor 62 samples. Sampling
does not establish precise CPU durations; it supports continuing hot-path work
on actual validation and uniform section storage, not skipping validation.

Result JSON and JFR summary are archived under
`evidence/P0-20261007/throughput/dedicated-rock-native-20261007-a-*`.
Result SHA-256 is `cbf08ed7537c4c1f454d9ae53a365d0698cb9fd496ab0463736f909030bbe98a`.
JFR, logs, generated QA save and the exact tested JAR remain in the isolated trial.
World save completed, but reopening that save has not been tested. No user mod
directory, save or config was changed. Actual GUI clicking/visuals/PBR,
sustained flight, terrain morphology and fluid evolution remain unverified or
unremediated; none is certified by the palette connection.

## Compact GUI Source Review

This follow-up performed no build, game launch, actual click, or rendered screenshot.
The preset source did not require a layout change for scaled 320x240/426x240 with
the shipped English/Chinese strings. Only this report changed during the review.

Evidence: the local Minecraft 26.2 patched sources define Font line height as
9px, Checkbox box size as 17px, and checkbox text as at most two 9px rows.
Its measured widget height is therefore 17px for one row or 18px for two rows.
Two-row checkbox text starts at paletteY-1 because integer centering uses
`17/2 - 18/2`; the row allocation still ends before Configure.

Read-only inspection of the existing client JAR's default ASCII font atlas used
the BitmapProvider source formula (rightmost nontransparent column + 1 advance).
Non-ASCII glyphs were conservatively assigned 9px, consistent with the standard
16px-wide Unihex glyph's width/2+1 advance; their actual glyph pixels were not
measured. English package/current-v3/checkbox advance bounds were respectively
221/176/154px; Chinese bounds were 141/88/106px. Greedy whitespace wrap of these
shipped strings gives the conservative row counts below. A first broader bitmap
scan failed with `GetPixel: Parameter must be positive and < Width`; its output
was discarded. The corrected scan was restricted to the 16x16 ASCII grid and
completed successfully. Neither scan initialized a game or rendered the UI.

| Scaled GUI / language | Right X / pane width | Checkbox text limit | Package / current / checkbox rows | Configure Y range |
| --- | --- | --- | --- | --- |
| 320x240 English | 138 / 166 | 145 | 2 / 2 / 2 | 164..184 |
| 320x240 Chinese | 138 / 166 | 145 | 1 / 1 / 1 | 163..183 |
| 426x240 English | 174 / 236 | 215 | 1 / 1 / 1 | 163..183 |
| 426x240 Chinese | 174 / 236 | 215 | 1 / 1 / 1 | 163..183 |

These use half-open Y envelopes. Package text starts at 78 and ends by 96;
current model text starts at 112 and ends by 130. The checkbox box starts at
138; its two-row text envelope is 137..155, and its widget ends by 156.
Configure has an 8px separation after the measured widget. Bottom status text
is 198..207; Cancel/Done occupy 212..232. Thus Configure retains at least 14px
before status, and status retains 5px before footer buttons. At 320px, Cancel
and Done X envelopes are 16..158 and 162..304; at 426px they are 16..211 and
215..410, with a 4px inter-button gap. Checkbox text reserves 21px for box/gap
and stays inside the right pane rather than crossing its right edge.

The calculation also allows a three-row current label: Configure ends by 191,
still 7px before status. Arbitrary resource-pack fonts/translations requiring
four or more current-label rows can exceed this compact layout (four rows would
end Configure at 200). Such custom fonts, smaller-than-240px scaled heights,
actual shader/font rendering, hover tooltips, and runtime pointer/focus behavior
remain unverified; no universal custom-font/layout guarantee is claimed.
