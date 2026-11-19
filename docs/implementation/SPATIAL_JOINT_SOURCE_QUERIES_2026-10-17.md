# Spatial Joint Source Queries

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17. Increment of [the migration ledger](CAUSAL_MIGRATION_LEDGER_2026-10-15.md).
Explicit selected-model observation; NOT native allocation, natural calibration,
saved executable activation, production enablement or overall acceptance.

## Joined Contract

`CausalRockComponentCompiler.Program.spatialJointCells(x,z,heights,limits)` now
joins actual selected chronological PL source wedges to the same-footprint
rock/sediment/water/air cells. The entry accepts only a private-constructed
completed component; caller-made cubes/strata records cannot establish a join.
Both selected spatial strata and actual final-water capabilities are required.
Unselected stages are not synthesized or rerun by an observer.

Observer: `joint-cell-certified-spatial-sediment-sources-v1`. One input admission,
one phase/rock column preparation, bounded per-height raw measurements, one
atomic certified source batch, then per-cell coherence/obligation checks. All
stages debit ONE total allowance.1..1024 heights retain request order and
duplicates. Candidate/layer/job/per-cell component caps and policy bit/depth/
width bounds remain separate. A late failure returns no prefix; cancellation
propagates. Retained outputs contain immutable facts, not the parent component,
field, solver or callback. These are logical bounds, not retained-byte proof.

Each result preserves raw phase volumes, intact-rock material/property/normal/
mass facts and existing material authority. Its sediment observation integrates
each event/source's solid and independent mass over the actual1x1x1 footprint.
No whole-column density, centre sample, average corners or whole-layer stock
substitutes for partial volume. Continuous vertical-source/packing uncertainty
is replaced by the selected model's declared enclosures. Grain/fabric/native
integer source allocation, mixed occupancy and unrelated rock obligations remain.
No native caller consumes this new type; existing native refusals are unchanged.

## Numerical Geometry Boundary

The old phase engine retains raw FP volumes; the source observer integrates
exact binary-rational PL contacts. They are NOT silently equated. A signed,
outward-rounded residual records `rawPhaseSedimentBulk - certifiedBulk`.
Its entire interval must fit the executed source model's existing numerical
tolerance (with the existing64-ULP arithmetic floor). Tolerance is not enlarged
by requested source widths. A nonzero discrepancy remains an explicit
`SEDIMENT_PHASE_GEOMETRY_ALIGNMENT` obligation. This residual encloses the
comparison, NOT the unknown integration error of the old FP phase engine.
Raw negative phases still refuse rather than clamp or borrow positive source
stocks. Publication, native quantization and native source allocation stay false.

## Required Work Only

The original `jointColumn` still constructs its aggregate sediment inventory
and Frechet redistribution constraints; identity and numerical results remain
unchanged. The selected spatial bridge instead uses
`same-footprint-phase-rock-deferred-spatial-sources-v1`: prepare the same raw
phase/rock geometry but OMIT the unused whole-column inventory/constraints.
The deferred plan alone still declares unresolved sources/packing and cannot
select sediment blocks. Only successful per-cell source integration replaces
those obligations. Actual retained source components are independently capped.

The same-JAR aggregate reference remains a control, never a refusal fallback.
Execution identities differ intentionally; all measured actual per-cell phase,
rock, source, residual and obligation records compare exactly. Final diagnostic
epoch, four warmup pairs/eight alternating pairs, six requested heights:

| Measure | Aggregate-reference path | Required-only path |
| --- | --- | --- |
| Median latency |3.8880ms|3.74565ms |
| Median allocated current-thread bytes |6,581,456|6,227,168 |
| Logical work |44,473|43,687 |

This is a small local reduction (~3.7% time/~5.4% allocation), not an architecture-
level speedup. Six heights include repetitions/air/rock under THIS finite input;
this does not contradict the harder partial observer's ~26.85ms/~25.88MB cost
in its previous distinct workload. Do not pool either source epoch or convert
these scopes to chunk throughput. Upstream geology/history/strata compilation,
native writes/light/FULL/client and retained heap are excluded. The remaining
allocations and certified-integration cost are production blockers.

## New Upstream Representation Blocker

The three-epoch mixed-density fixture is NOT accepted. It exposes
`ROCK_STRATIGRAPHY_HEIGHT_UNRESOLVED` before this bridge: node
`global/centre/-2/-4`, accepted transfer211, positive stock
`solid_m3=0x1.2dcp-49`, thickness`0x1.5c2c4ec4ec4ecp-55`m,
lower contact`0x1.8ad5546a6b949p10`, ULP`0x1.0p-42`m. The test explicitly proves
positive finite stock/thickness and `lowY+thickness==lowY`; this is not zero stock
or overflow. The scalar trace cannot finish its compulsory absolute-double
layer projection. Diagnostic output now preserves these exact inputs.

Do NOT discard tiny layers, widen them to an ULP, merge different ages without
a constitutive rule or relax balances. Next migration: separate accepted stock/
arrival tracing from optional absolute nodal projection; let the spatial route
consume exact/relative layer stock geometry with an explicit executor identity.
Old saved nodal/FORMAT3/4 semantics must remain reconstructible. This is pending,
not fixed by the passing single-epoch case below.

An INDEPENDENTLY DECLARED single-rain-epoch mixed-density fixture supplies four
positive joined cells in five examined footprints. It also retains four exact
`SPATIAL_RATIONAL_BITS_EXHAUSTED` refusals and one raw-negative-phase refusal.
Finite policies do not guarantee every supported physical geometry succeeds.
Independent source mass is resolved for successful cells without assuming a
single density. Natural formation, multiepoch thin-layer support, grains and
native mass/quantization remain unaccepted.

## Verification And Reproduction

Subsequent explicit [stock-trace migration](SEDIMENT_STOCK_TRACE_2026-10-17.md)
supports this rejected three-epoch history without absolute nodal projection,
via a different component recipe/FORMAT5. The original route and negative here
remain unchanged. Do not reinterpret the earlier source epoch as having run it.

Final diagnostic-source broad regression: exit0/1m34s/48 actionable tasks;
5,011 join checks,9,463 kernel,42,137 spatial,4,204 FORMAT4 and5 actual joined
cross-JVM checks. FORMAT2/3, original index/work, causal dry/wet/provenance,
joint phase/rock/source refusals and selective work graph regressions pass.
No native Minecraft launcher or JAR packaging ran in this matrix.

[Raw failures, source epochs and hashes](../feedback/evidence/CSG-SPATIAL-JOINT-20261017/README.md).
The initial rock test incorrectly used object equality for private rock facts;
it now compares actual identities/material/property/normal/mass values. The
three-epoch height refusal and single-epoch rational-bit refusal are preserved,
not reclassified as successful publication. Atomic exact/one-short/late budget,
component/layer caps, oversized input before reads, negative raw phases,
cancellation/retry, order/duplicates, concurrent scratch and owner exclusions
are covered. FORMAT4 QA snapshots now compare actual joined cell/source records
across separate JVMs, requiring live exterior; this is not world reopen.

```powershell
.\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets `
  verifyCausalSpatialJointColumn verifyCausalJointColumnQuery `
  verifyCausalSpatialManifestArchive verifyCausalSpatialManifestArchiveCrossJvm `
  --console=plain
```

Implementations: [spatial join](../../src/main/java/com/geolab/worldgen/causal/CausalSpatialJointColumnQuery.java),
[phase/rock preparation](../../src/main/java/com/geolab/worldgen/causal/CausalJointColumnQuery.java),
[shared component entry](../../src/main/java/com/geolab/worldgen/causal/CausalRockComponentCompiler.java),
[stock replay/height diagnostic](../../src/main/java/com/geolab/worldgen/natural/SparseSedimentStratigraphy.java).
[Actual-history tests](../../src/test/java/com/geolab/worldgen/causal/CausalSpatialJointColumnQueryTest.java)
and [restart tests](../../src/test/java/com/geolab/worldgen/causal/CausalSpatialManifestArchiveTest.java)
remain distinct from kernel mathematics and real game acceptance.

M0-M7/overall migration remain partial/active. Evolving natural exterior/inflow/
receiver closure, trace/height separation, production-cost certified integration,
grains/weathering/refinement, mixed native quantization/debits/residuals, saved
executable dispatch and byte-bounded lifecycle remain. Actual ServerLevel/FULL,
player-world reopen/render/flight,32-view sustained travel,200-250 complete
interactive visible fresh chunks/s, frame tails and save-OOM are unproved.
No native launcher/JAR rebuild/install/assets/player saves/launcher/JVM/heap/
pool/default activation/commit/push/desktop changes in this increment.
