# S2 visible seasonal snow v8

> **S2 阶段档案（2026-11-13 对齐说明）**：本文为 S2 演进切片，凡与 **[V5 总纲](README.md)** 冲突之处，均以总纲为准。

## Scope

`s2-finite-seasonal-snow-history-v8` adds a finite, explicit cold-climate
snow history above the continuous v7 rockfall/runoff surface. It is a new
generation identity; v1-v7 remain separately decodable and unchanged.
It does not establish glacier formation, ice erosion, cirques, horns or a
complete high-alpine landscape history.

## Scientific contract

- Global 16 m square cells, initially zero snow and ice, four half-year
  epochs (cold/warm/cold/warm). The frozen support is v7 bedrock plus
  continuous cover, not rounded block height.
- Reference elevation 128 m; cold reference temperature -8 C, warm 1.3 C;
  lapse rate -0.0065 C/m; deterministic seed temperature offset within
  +/-0.25 C. Precipitation is 0.6/0.3 m water/year, respectively.
- Snow fraction is one below 0 C, zero above 2 C, linear between.
  Potential melt is 0.5 m water/K/year above 0 C. Rain is recorded but is
  not routed back through the earlier v7 runoff history.
- A prescribed slope rule retains all snow on slopes at or below 20 degrees.
  Steeper cells have capacity `0.03 + 0.12*exp(-0.08*(angle-20))` m SWE.
  Excess follows strictly downhill eight-neighbour slope weights.
  This is an uncalibrated redistribution rule, not avalanche dynamics.
- One synchronous frozen-donor hop per epoch: incoming snow cannot move
  again until the next epoch. Melt follows transport. This differs from
  the earlier descending-order multihop analysis and must not share its
  identity or claim its provenance receipts.
- Each output cell records initial snow, snowfall, rain, outgoing/incoming
  snow, melt, final snow and closure residual for every epoch. Quantities
  are water depths per equal horizontal cell area, not volumes. No
  stratigraphic cohort identity, firn, compaction or ice is inferred.

These numerical forcings and capacities are explicit artificial scenario
parameters, not site measurements. Temperature-index accounting omits
radiation, wind, sublimation and the full snowpack energy balance.
The 128 m reference is a game-scenario coordinate, not a claim that a real
mountain at that absolute elevation has high-alpine climate.
Conceptual references: [HEC snow properties](https://www.hec.usace.army.mil/confluence/hmsdocs/hmstrm/snow-accumulation-and-melt/snow-properties),
[HEC temperature-index method](https://www.hec.usace.army.mil/confluence/hmsdocs/hmstrm/snow-accumulation-and-melt/temperature-index-method),
and [NRCS climate glossary](https://www.nrcs.usda.gov/resources/education-and-teaching-materials/climate-glossary).
These sources do not calibrate the chosen parameters.

## Boundaries and native representation

Four transport halo cells plus one geometry ring enclose the finite causal
domain. The valid domain shrinks one cell each epoch. Output patches are
4x4 cells with at most 196 support samples; 16 completed immutable patches
are cached. Their underlying v7 sampling has additional cost. Cancellation
never publishes a partial snow patch.

Columns interpolate final SWE bilinearly on the global cell-centre lattice,
including negative coordinates. This display interpolation is not a claim
of exact native per-cell volume conservation. Prescribed display density
350 kg/m3 converts SWE to depth; it is not simulated compaction. Depth is
rounded down to eighth-block units, then written as full snow blocks and
0-7 partial snow layers. Quantization loses less than one eighth metre per
column. Native heightmaps must use actual block-state predicates.

Public column coordinates remain limited to +/-30,000,000. The bounded
support halo permits evaluation at those edges without making the external
halo playable. Chunk generation precomputes all columns and checks height
limits before mutating the chunk.

## Evidence

The focused pure Java test passed 325 checks. Receipt:
`work/s2-model/run-47nb7qrx/results.json`.
Coverage includes independent flat seasonal accounting, downhill transfer,
closure, exact overlap histories, signed patch boundaries, cache eviction
and request order, cancellation/retry, world limits, display conversion,
and retained snow on the actual seed-73 v7 column at (400,400).

The affected v7 runoff regression reused those compiled classes and passed
4711 checks. Main/test compilation succeeded with `--no-problems-report`;
the first Gradle attempt failed while writing an existing diagnostic HTML
file, after compilation. The optional report was disabled, not the compiler.

The isolated native FML probe also passed with `.41` product SHA-256
`6382a0d3093fbed423422e433b773b7d89c37cf5417c440fb212e8e4b333e405`.
Receipt: `build/s2-snow-fml-runtime/trials/s2-snow-20261105-b/s2-snow-fml-success.properties`.
Seed 73 chunk (25,25) had 232 snow-layer columns and 24 bare columns;
there were zero full snow blocks, so this fixture does not prove a full-block
snow witness. All 98,304 native block positions matched an independent
history-chain oracle, as did base columns and both generation heightmaps.
The oracle rejected an intentionally corrupted snow state, which was then
restored. v8/v7/v1 and missing-model codec roundtrips passed.

The first native attempt stopped before runtime because the QA resource
directory was added twice and its temporary tasks were incompatible with
configuration-cache serialization. The script now sets a single resource
directory; use a fresh run ID and `--no-configuration-cache`:

```text
.\gradlew.bat --no-daemon --no-problems-report --no-configuration-cache --init-script .\tools\qa-s2-snow-fml.init.gradle -Ps2SnowFmlRunId=<fresh-run-id> verifyS2SnowFmlProbe
```

This detached probe alone does not prove preset loading or saved-world
reopening. Those were subsequently checked with the isolated world harness
below. The QA companion is separate from the product JAR.

## Saved-world and deployment evidence

`tools/qa-s2-snow-world.init.gradle` runs the actual S2 preset with seed 73,
ordinary height, and a separate QA companion. It checks FULL/light-correct
chunk (25,25), 98,304 blocks, 1,024 heightmap entries and 256 open-sky light
samples per phase against the independent chain. Graceful shutdown saves
the world; the second JVM reads and hashes the saved MCA payload before
loading it, verifies persisted seed/model, and compares the runtime semantic
digest against the fresh receipt. No persisted blocks are altered.

Successful evidence directory:
`build/s2-snow-world-runtime/trials/s2-snow-world-20261105-b/`.
Both phase receipts and archived logs were retained. The observed semantic
SHA-256 is `68ad30ca7a4e7d4b884c8ddc9b3830a5fd6d5d2e097709f4a3a7d85e984edeae`;
the saved chunk payload SHA-256 in both receipts is
`5494efadd5235497d65049e3ba78029734aa0e8700767246fcc694fd1b9c8d4f`.
The witness at (400,118,400) has three snow layers; surface Y spans 118..137.

The initial run-a failed only in post-save verification: Minecraft 26.2
stores generation data in `data/minecraft/world_gen_settings.dat`, under
lowercase `data`, rather than `level.dat/Data/WorldGenSettings`. The harness
was corrected from pinned game source. Run-b generated, validated and saved
successfully, but a Groovy multiline string error stopped the Gradle receipt
summary. After correcting that line and preserving `fresh.log`, only the
reopen phase was run with `-x runS2SnowWorldFresh`; it completed successfully.
The fresh receipt was read back separately. This was not an uninterrupted
green execution of the original two-phase command. No product code or JAR
changed during these QA corrections.

The verified product was installed using `tools/deploy-playtest.ps1`; its
active SHA and unique GeoLab JAR count were checked, `.40` was backed up,
and the other three active mod hashes were preserved. See the
[.41 playtest record](PLAYTEST-41-2026-11-05.md). This evidence does not cover
client rendering, extended ticking, long-flight performance, full-block
snow witnesses or complete S2 acceptance. The current increment ends at a
playable seasonal-snow prototype, not a completed glacier/valley model.
