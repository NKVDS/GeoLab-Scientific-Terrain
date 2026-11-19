# Accepted Sediment Stock Trace Without Compulsory Height Projection

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17, Asia/Shanghai. QA migration, not production activation.
Later increment: [shared source basis moments](SHARED_SOURCE_BASIS_MOMENTS_2026-10-17.md)
adds a separately identified numerical observer and new source/evidence epoch;
the passing logs/hashes below retain their historical meaning.
Parent: [CSG migration register](CAUSAL_MIGRATION_LEDGER_2026-10-15.md).
Previous blocker: [joint-cell spatial sources](SPATIAL_JOINT_SOURCE_QUERIES_2026-10-17.md).

## Scientific Contract

The old `SparseSedimentStratigraphy.compile` replays accepted transfers AND
projects every retained layer onto absolute double-Y contacts. That projection
is not a prerequisite of particle tracing or exact spatial clipping. The
rejected three-epoch mixed-density history has actual positive retained stock:

```text
node       global/centre/-2/-4
transfer   211
solid_m3   0x1.2dcp-49
thickness  0x1.5c2c4ec4ec4ecp-55 metres
lower_y    0x1.8ad5546a6b949p10 metres
ulp_y      0x1.0p-42 metres
lower_y + thickness == lower_y
```

New `compileStocks` shares accepted transfer replay, not absolute projection.
Private-constructed immutable `StockProgram` owns source/arrival `StockLayer`s,
node metadata, mobile/export inventories and solid/mass ledgers. It retains
neither solver/parent nor mutable pools, geological history or exterior callback.
Every retained arrival and component survives, including the sub-ULP layer;
no discard, one-ULP widening, chronological merge or relaxed balance law.
Positive relative thickness must remain representable; underflow/nonfinite
relative geometry refuses. The trace has no absolute vertical-slice authority.

Unchanged science: surface-first erosion, equal-mobility mobile mixtures,
snapshot diffusion and coeval receiver mixing. These are DECLARED tracer laws,
not verified grain sorting, armoring, sediment fabric or natural hydraulics.
Mass remains source-specific, not one nominal sediment density. Replay/packing
checks retain executed relative tolerance; they are not exact-real-arithmetic
conservation proofs. The exact slab observer encloses specified rounded binary
nodal PL geometry/source concentrations, not arbitrary physical-model/PDE error.

## Explicit Selection

| Product | New identity |
| --- | --- |
| Stock trace | `accepted-transfers-snapshot-diffusion-coeval-stock-trace-v1` |
| Spatial executor | `original-basis-stock-trace-sparse-event-layer-query-v1` |
| Component recipe | `causal-shared-pl-sediment-stock-wedges-component-v1` |
| Intrinsic input archive | FORMAT5; `SPATIAL_STOCK_FORMAT` |

`Manifest.spatialStockRecipe` / `prepareSpatialStock` explicitly select the new
executor and omit the unexecuted `nodal-sediment-stratigraphy` module. Missing
or mismatched source executor refuses before preparation. This is NOT a fallback
after legacy failure. Original nodal/spatial recipes and FORMAT2/3/4 retain their
old branches and continue to refuse the same absolute-height projection.

`SparseSpatialSedimentStratigraphy.compileStocks` consumes stock/arrival lists
directly using the SAME original-PL event/source wedge construction. Trace and
executor bind identity. `nodalFingerprint()` remains a compatibility accessor;
`sourceTraceFingerprint()` names the general meaning. Absolute point-column/
contact queries remain separately fallible. Exact clipping accumulates rational
geometry without the offending absolute-double sum.

The selected completed component feeds existing four-phase/source joint queries,
preserving raw-phase failures, residual obligations, grains and native source
allocation/quantization refusal. No native writer consumes this trace. One
parent/trace/sediment/material/rock/spatial/water allowance covers all stages;
exact and one-short limits are tested. Node/layer/component/event/entry caps and
cancellation apply before output. These do NOT establish production byte/heap
lifecycle bounds.

FORMAT5 stores intrinsic inputs and executor choice. Decode performs no solve or
exterior call; `Inputs.prepare` requires a live exterior. `recompileGeology`
cannot downgrade the selected source law. No executable exterior, whole saved
component or Minecraft world is serialized. Cross-JVM rebuilding is NOT player-
world reopen or saved-world activation.

## Actual-History Evidence

- The formerly rejected three-epoch mixed-density history retains202 layers;
  stock work63,332, spatial work7,070. Explicit shared component completes
  with work135,291 and three positive joined-source cells. This is NOT the
  easier single-rain substitute used in the preceding increment.
- A test-only malformed spatial program deletes exactly the tiny nodal event.
  Correct full-footprint event bulk is enclosed by
  `[9.525256019905932e-4,9.525256019905933e-4]`m3; deletion yields
  `[9.525256019905586e-4,9.525256019905587e-4]`m3. Disjoint bounds distinguish
  the actual contribution despite larger neighboring stock. Three sources
  distinguish BOTH solid and mass. This negative is never production authority.
- Successful old histories retain exact arrivals/components, mobile/export/
  solid/mass ledgers and actual source integrals under a distinct identity.
  DECIMAL128 surface-first and snapshot/coeval negative controls remain.
  Late/exact/one-short budgets, ownership caps, cancellation/retry, concurrency,
  immutable ownership and foreign execution rejection pass.
- FORMAT5 fixture is3,227 bytes. Canonical roundtrip, truncation, trailing data,
  oversize, FORMAT4 masquerade, no automatic execution and no downgrade pass.
  Separate JVMs rebuild actual selected stocks, exact tiny-event observations
  and three positive joined source/phase records using a live finite laboratory
  exterior. This is not evidence of natural exterior closure.
- Final source epoch passes exit0/1m30s/51 actionable tasks:4,881 new trace/
  component/archive checks,461 nodal checks,5,011 joins,9,463 kernel,42,138
  spatial,4,204 FORMAT4 checks plus FORMAT5/4/3/2 cross-JVM reconstruction,
  old index1,250,735/work11,743,250 and shared dry/wet/provenance/graph regressions.
  No native launcher, ServerLevel/FULL, JAR packaging or client test ran.

## Performance And Open Gates

Same-JVM4 warmup/8 alternating measured pairs, successful old physical history:
projected trace median2.23625ms/3,415,512 allocated thread bytes versus stock
trace1.9696ms/3,271,104 bytes (~11.92% time/~4.23% allocation reduction locally).
This removes a representation prerequisite; it does not remove transfer replay
or scientific verification. Excludes upstream parent compilation, spatial
integration, native blocks, lighting/FULL, client, retained heap and saving.
No whole-game speedup or complete-visible chunk rate follows from this result.

The harder certified single-cell query still takes median26.16815ms and
25,878,536 thread bytes in this epoch; an eight-height batch allocates about
43.77MB. Different workloads are not speed comparisons with the trace result.
Do NOT attach this observer to every native voxel. Reuse across sources,
subdivisions and demands, plus bounded native allocation, remain necessary.
Rational-bit/depth/work refusals remain valid. Natural inflow/receiver/physical
closure, grains/weathering/refinement, native source debits/quantization/
residuals, byte-bounded ownership and saved executable world dispatch remain
open. Actual ServerLevel/FULL, rendering/long-flight updates, player-world reopen
and save-OOM acceptance are unproved. View32/33.5m/s/200-250 complete interactive
visible fresh chunks/s is NOT established. M0-M7/overall goal remain partial/active.

## Reproduction

```powershell
.\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets `
  verifySparseSedimentStratigraphy verifyCausalSedimentStockTrace `
  verifyCausalSedimentStockTraceCrossJvm verifyCausalSpatialStratigraphy `
  verifyCausalSpatialJointColumn verifyCausalRockManifestArchive `
  verifyCausalStratifiedManifestArchive verifyCausalSpatialManifestArchive `
  verifyCausalSpatialManifestArchiveCrossJvm --console=plain
```

[Raw logs and source identities](../feedback/evidence/CSG-STOCK-TRACE-20261017/README.md).
No JAR rebuild/deployment, game launch, asset download, player-save, launcher/
JVM/heap/pool/default activation, commit/push or desktop-control change.
Code: [trace](../../src/main/java/com/geolab/worldgen/natural/SparseSedimentStratigraphy.java),
[spatial](../../src/main/java/com/geolab/worldgen/natural/SparseSpatialSedimentStratigraphy.java),
[component](../../src/main/java/com/geolab/worldgen/causal/CausalRockComponentCompiler.java),
[archive](../../src/main/java/com/geolab/worldgen/causal/CausalRockManifestArchive.java),
[tests](../../src/test/java/com/geolab/worldgen/causal/CausalSedimentStockTraceTest.java).
