# Versioned Sediment Stratigraphy And Shared Dispatch

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17. Increment of [CSG migration](CAUSAL_MIGRATION_LEDGER_2026-10-15.md).
QA-only scientific implementation; NOT production activation, an installed
playtest, natural-world calibration or M0-M7 acceptance.

## Scientific Correction And Restricted Law

`SparseLandscapeEvolution.diffuse` computes donor fluxes from the pre-step
state, then applies the step simultaneously. Legacy `SparseRockProvenance`
instead credits each HILLSLOPE arrival before replaying the next transfer.
An actual accepted three-node history demonstrates 0.18769808168255853m3 of
A-source particles reaching C through B in ONE diffusion step in legacy replay.
The new snapshot replay leaves C with B-source particles only. This is a
tracer-timing counterexample, not evidence that scalar geometry, all legacy
histories or the installed renderer are wrong. Legacy science stays unchanged.

The selected law is explicit and conditional on the accepted scalar history:

- Surface-first sediment erosion; homogeneous mobile pools; equal mobility
  among source components, not size-selective transport or active-layer armor.
- Remove each diffusion donor's TOTAL outgoing stock from pre-step layers;
  split this mixture among its outgoing faces; deliver after all removals.
  No receiver can relay new arrivals in the same diffusion step.
- Simultaneous diffusion arrivals into one receiver/step form ONE mixed,
  coeval layer. Face iteration is not vertical chronology. Every contributing
  accepted-transfer index is retained. Stream DEPOSITION events retain their
  actual accepted chronology. Distinct later events remain distinct layers.
- Geological withdrawals carry actual source rock/density and ordered
  epoch/step/node identity. Unsourced initial sediment/mobile or boundary
  imports refuse. No homogeneous stock is inverted into invented layers.
- For each nodal deposit, thickness is solid/(area*(1-porosity)), using actual
  final executed area/packing and bedrock. Source mass uses grain density.
  Solid/mass and scalar-stock checks use the declared execution tolerance;
  raw ledger and surface residuals remain exposed, not silently corrected.

Final model: `surface-first-equal-mobility-coeval-stratigraphy-v2`.
Executor: `accepted-transfers-snapshot-diffusion-coeval-layer-stack-v2`.
Earlier internal v1 retained one layer per diffusion arrival; v2 removes that
unresolved within-step ordering assumption. It is not equivalent optimization
of v1 or legacy homogeneous mixing. Recipe/module fingerprints distinguish it.

This is NOT a calibrated HEC active-layer model. The
[HEC technical reference](https://www.hec.usace.army.mil/confluence/rasdocs/rassed1d/1d-sediment-transport-technical-reference-manual/continuity-limiters/sorting-and-armoring/active-layer-mixing-method)
distinguishes mixing layers, substrate and competing depositional exchange
assumptions. Our restricted equal-mobility tracer does not supply grain classes,
active-layer thickness/exchange, armor or material feedback into scalar fluxes.
Those unsupported processes remain acceptance obligations.

## Ownership, Queries And Activation

`SparseSedimentStratigraphy.Program` owns immutable nodal columns/layers/source
components, mobile/export inventories and ledgers, NOT source history, solver,
mesh, parent or callbacks. Compiler allowance spans replay and output ownership;
node/layer/catalog caps refuse before admitted ownership. Cancellation yields
no partial Program and clean retry is deterministic. This is a logical allowance,
NOT a byte bound, wall-clock bound or proof covering every hash/string byte.

Indexed `slice(node,minY,maxY,limits)` performs binary layer lookup and bounded
intersection. The ENTIRE slab must lie inside that represented nodal sediment
column; rock/air/foreign nodes/extrapolation refuse. Raw packing residual is
returned. Slice component count bounds distinct sources, while layer count and
logical work also bound repeated layer ownership. Nodal layers do NOT resolve
an arbitrary x/z footprint or authorize native sediment blocks.

`CausalRockEvolutionCompiler.prepareSurfaceStratified` selects this tracer
INSTEAD OF legacy audit under the remaining combined allowance. Its actual
source inventory feeds `SparseFinalSedimentQuery`; optional strata are retained
by the detached output. No homogeneous fallback on failure. Unused legacy
particle limits are absent from the selected recipe and do not affect identity.

`CausalRockComponentCompiler.prepareSurfaceStratified` carries the same law
through shared physical support and optional final-water solve. Observers reuse
one frozen program; support seed/output rectangles are not shared recipe input.
Same resolved support reproduces identical execution/program identities.
Different executed supports remain distinct, never implicitly composable.
Disabling final water skips only that solver, not historical erosion/runoff or
required source tracking. Joint phase queries still lack lateral vertical
source allocation; adding nodal strata does not weaken their refusal gates.

## Saved Input Dispatch

`CausalRockManifestArchive.FORMAT=2` remains the exact legacy18-module schema
and unchanged binary layout. Additive `STRATIFIED_FORMAT=3` has19 exact modules,
the selected source model/executor and explicit node/layer/component/work limits.
The inactive legacy allowance is normalized to an internal sentinel and is NOT
written into format3. Foreign format/module/input/trailing bytes refuse.

`Inputs.surfaceStratified` declares selection before encoding. Decoding does no
geology/physics/exterior work. `Inputs.prepare(support,liveExterior)` recompiles
actual input geology and dispatches the saved selected law; normal `finish`
still solves all physical obligations. Calling legacy-only `recompileGeology`
on selected inputs throws, preventing silent model downgrade. Format2 old
constructors/decoding/dispatch stay homogeneous. No executable exterior,
publication certificate, cache result or live world state is serialized.

## Verification And Cost

[Evidence index and source epochs](../feedback/evidence/CSG-STRATA-20261017/README.md).

- Actual three-node same-step relay counterexample; independent DECIMAL128
  parcel reference (34 digits) for multi-step deposition/re-entrainment;
  buried-first negative control differs in24 source/layer observations.
- Actual convergent two-slope diffusion: two accepted faces/distinct sources,
  one coeval receiver layer, independent uniform-donor volume check and retained
  transfer lineage. Source/density, slabs/partitions, packing/residuals, caps,
  exact/one-short allowance, cancellation/retry, concurrency and immutability.
- Actual causal geology/evolution -> strata -> spatial aggregate integration;
  shared positive sediment/water, view order/concurrency, inactive legacy limits,
  selective final water, old-route identity, retained-owner graph, late failure.
- Format3 dry/wet disk-input rebuild; every header/module-byte perturbation and
  every truncation rejected; format2 regression; separate writer/reader JVMs
  compare actual layers, nodal slices, source inventories, water and4096 columns.
  This is NOT a player-world reopen, FULL or client render test.

Earlier v1 broad run passed49 tasks/3m. Final v2 focused run passed10 tasks/34s;
the final current-source broad/native regression passed53 tasks in3m12s:
365 strata,4158 causal evolution,5886 shared component,3853 archive and4
separate-JVM assertions. The current-source complete native regression is
 recorded in the evidence index, not inferred from this focused run. Existing
 native dry/storage/light and joint-section regressions also passed; their
 `actual_world=false`/`full=false` markers remain authoritative.

Performance PROBLEM: v2 focused absolute85-node96x96m compile samples
10.4517..15.0338ms, median14.1193ms; current-thread allocations
16,160,560..16,339,976 bytes, median16,281,912 bytes. Three warmups/eight samples;
includes parent, geological profiles, evolution, strata and detached queries,
but geology is precompiled. Excludes native/light/FULL/client and retained heap.
Different scientific models are NOT equivalent OFF/ON performance controls.
No speedup, complete-chunk rate, frame-tail or OOM claim follows.

Final broad-run samples are separately retained: median13.82145ms and
16,317,720 current-thread bytes (10.7888..14.3643ms). Do not pool these with
the focused samples above or infer a scientific-model speedup from run noise.
All11 terminal logs were archived/hash-compared; product/native-marker and
source-set separation readback passed; no Java/Gradle process remained.

## Remaining Acceptance

Lateral stratigraphic geometry/contacts and conservative refinement; grain
classes/weathering/hydraulic feedback; evolving natural support and exterior
inflow/receiver/source ports; mixed-cell joint native representation; complete
joint chunks/light; production saved activation/exterior persistence;
byte-bounded transactional lifecycle; actual ServerLevel/FULL/player-world
reopen/client-render/flight gates. No all-world support is inferred from a
finite laboratory or prescribed historical walls.

The200-250 complete interactive visible fresh chunks/s target, sustained
view32/33.5-block-per-second flight, long-distance updates and save-OOM recovery
remain unmet/unproven. No installed JAR, player save, assets, launcher/JVM/heap/
worker pools, production defaults, commits/pushes or desktop control changed.
