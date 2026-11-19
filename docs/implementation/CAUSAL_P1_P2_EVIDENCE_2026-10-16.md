# CSG P1/P2 Execution Evidence

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-16. Implements a bounded QA experiment under CSG-RFC-20261015, not approval of a production scientific model, not completion of M0-M7, and not a deployable new saved-world executor.

## Implemented Boundary

`CausalDryCompiler` validates a finite sourced `GeologicalHistory`, derives the roof from that history's actual deformation, closes a restricted denudation inventory, then freezes through the existing `ResolvedRecipe` / `Candidate` / `GateResult` / `FrozenTerrainPlan` contracts. `CausalDryProgram` queries this immutable program and realizes exactly the requested 256 columns through the existing geological interval compiler and model-only `ChunkColumnSnapshot`. No dense regional column grid, worker, cache or Minecraft write handle is created.

Model/executor/evidence identities are separate: `causal-dry-shear-stripping-v1`, `causal-dry-query-compiler-v1`, `causal-dry-analytic-closure-v1`. No production registry, launcher, installed JAR, player save, heap/pool budget or default scientific model was changed by introducing P1.

The existing regional compatibility graph has also lost its unreachable opaque supplier branch. All regional declarations already used typed legacy/lake pipelines; the unused supplier argument and dead branch were removed. Original V1/V2 evaluators remain independent compatibility references. This cleanup is not a causal-model speedup.

## Actual Mathematical Model

Supported deformation is a finite ordered composition of `GeologicalFrame.Fold` vertical shears, `(x,y,z) -> (x,y+f(x,z),z)`, with unit Jacobian. Material orientation and exposed roof consume the same frame. This is prescribed kinematics, NOT a stress/strain, plate evolution or complete orogenesis solution. Existing finite intrusion/cooling teaching assumptions, including unresolved sheet-end mechanics, are retained rather than upgraded by an approval label.

An explicitly prescribed nonnegative stripping rate `r` for duration `t` removes vertical thickness `D=r*t` after formation/deformation. The final surface is `frame.presentY(x,paleoSurface-D,z,0)`. This is not a predicted erosion law, runoff routing, sediment transport or density-independent conversion of arbitrary height change to mass.

Analytic closure is deliberately restricted:

- The paleo surface equals the top sourced layer, and stripping stays inside that homogeneous roof unit.
- Only horizontal-accommodation DIKE_X intrusions are supported; their roofs do not intersect the removed slab. Unsupported sill/stock, fault, metamorphism, unconformity and volcanic closure returns failure before freeze.
- Backtraced country remains within the declared finite historical support. X intervals are transported through accommodation in reverse historical order with outward rounding at every subtraction (not just an FP-error-free sum of nominal displacements). The lower Y bound follows inverse-shear order; the roof bound follows forward order. Layer inventory areas equal this physical support area.
- The removed inventory is `bulk=outputArea*D`, `solid=bulk*(1-porosity)`, `mass=solid*grainDensity`. Roof density must match its sedimentation source. Capacity is charged once for the entire output domain, never once per chunk request.
- The external receiver is a DECLARED, separately allocated finite inventory for this domain, not a solved downstream basin or a reusable global receiver account. Interacting/overlapping output domains with a shared receiver still require the future cross-domain allocation/closure protocol; this experiment cannot certify that protocol.
- Surface bounds and minimum country backtrace are propagated with outward rounding at every shear. There is no sparse-sample envelope assumption or adjustable science tolerance. History admission is bounded to 64 layers, 64 intrusions and 32 shears.
- Required WATER, GLACIER or SEDIMENT_TRANSPORT capabilities fail. Zero stripping removes its module/layer obligation; absence of deformation removes its module. L1-L7 are not turned into seven compulsory barriers.

Queries outside approved support/envelope fail, rather than inventing air or impermeable edges. Voxel centres exactly on the cut belong to air. A realized artifact preserves geological unit/origin/properties/orientation and exact parent identity. Its model-only snapshot explicitly refuses world writes. Cancellation checkpoints prevent a partial artifact from being returned; no cancelled cache entry survives.

## Scientific/Compatibility Evidence

First combined suite, after the regional dead-branch cleanup: `BUILD SUCCESSFUL in 4m 25s`.

- Corrected seven-pair V1/V2 legacy matrix: two seeds, negative region, dry exclusions, positive river-only, explicit V1 all-modules, V2 all-modules. Candidate witnesses, receipts, audit/reason order, contracts, identities and approvals match. Finite fixture coverage is not an all-seed proof.
- Regional publication: 10 plans, 8 executed nodes, 4 gates. Regional lake contracts: 15,593 checks, four positive lakes with downstream and groundwater receipts.
- Architecture contracts: 85 assertions. Planning graph: 70 checks / 12 scenarios.
- Existing exact-bed topology: 592,739 checks, including independent D4 minimax relaxation, legacy stable routing/merge order, raw-bit forcing, flats, signed zero and conservative upstream pruning. Selector characterization: 148 checks.

Expanded P1 run passes 2,179,173 assertions. It includes two FULL dense requested-chunk comparisons (931,375 and 936,401 voxels), 12 additional multi-shear histories at intrusion/contact/end positions, independent analytical roof and slice-integrated removed mass, bounds, identity, unsupported-process rejection, A/B/A visitation, output-domain slicing, nested immutable ownership, write refusal and mid-realization cancellation/retry. The 65x65 negative-threshold fixture is retained beside the 67x67 positive-geometry case.

The causal roof is also consumed by `MetreCatchmentTopology`: exactly 4,489 bed reads for a 67x67 observation, reused across three forcing scenarios. All upstream supply is counted once. A depression with positive forcing does NOT imply complete support: the observation edge is not a proved divide; the closed-support filter withholds it, and the independent `StaticBasinSolver` reports `UNRESOLVED_BOUNDARY` without parent outlet approval. Escape levels agree. This is an interface/negative-closure test, NOT a positive wet causal executor.

The initial 65x65 version of that fixture failed its expected-positive assertion: nearest sampled-edge relief was about 1.49m, below the unchanged 1.5m criterion. Diagnosis used the actual half-cell geometry. The support was expanded, not the physical threshold weakened. The failed and succeeding run logs are kept separately in `build/`.

## Local Cost Evidence

P1 warm internal observation: compilation 0.4876ms; 32 requested chunks / 8,192 columns took 25.6594ms total; per-chunk median 0.7155ms, P95 1.402ms, 16,256 geological intervals. This is a deliberately restricted dry analytical fixture. It is not a cold production planner benchmark, not a relative speedup over V4-natural, and not complete MC chunks/s.

Topology probe: 257x257 = 66,049 exact bed cells, eight repeated numeric forcing evaluations, three warmup rounds, six measured rounds with rotating mode order. Geometry, routing, merge order and all timed runoff checksums agree. Inputs do not include geology/material/climate sampling cost. Thread allocation is measured by `ThreadMXBean`, not peak heap or GC/frame tails.

| Mode | Median Wall ms | Allocated Bytes / Eight Forcings |
| --- | ---: | ---: |
| Boxed mathematical reference, eight geometry builds | 156.8781 | 47,767,936 |
| Compiled primitive topology, eight geometry builds | 94.1436 | 32,235,008 |
| Same compiled implementation, one shared geometry build | 19.4432 | 13,739,664 |

Same-implementation sharing is about 4.84x faster in this fixture and reduces thread allocation by about 57.4%. Comparing primitive versus boxed fresh builds measures a separate approximately 40.0% wall-time reduction. These are LOCAL kernel observations, not a claim of either gain for whole-world generation.

The crucial precondition is the SAME immutable final bed. Eight existing regional physical domains generally have different beds and cannot share one topology. Changed erosion, deposit, seed/tie model, epoch or bed invalidates the appropriate product. Existing `BudgetSeries` / `PreparedGeometry` reuse already covers same-bed budget retries; this report does not count it as a newly invented optimization. The experiment does not yet establish a frequent new sharing opportunity in production.

`MetreCatchmentTopology` preserves legacy minimum-neighbour/unsigned-tie routing, not a newly calibrated steepest-gradient/flat-resolution model. Exact legacy equivalence and a correct minimax escape do not certify every physical interpretation of that legacy routing. New water-model adoption must resolve that distinction and retain independent source/receiver/closure evidence.

## Whole Legacy Planner Control

After kernel/parity evidence, the equivalent compiled topology was made the default in WORKING SOURCE, without requiring user launch flags. The boxed selector remains directly callable as an independent regression reference and through the existing optional diagnostic property. Saved model/recipe/evidence identities do not change. This is an equivalent numerical implementation switch, not production adoption of the QA causal model.

`benchmarkTopologyColdMatrix` runs six separate JVMs in OFF/ON/ON/OFF/OFF/ON order, seed 73, the actual remediation model, one whole-region preparation, approval compilation and 81 requested chunk snapshots. Both modes use the same 4G test heap and JFR profile configuration; no other test was run concurrently. Client/engine LIGHT/FULL/rendering and flight are absent. OS/thermal noise and the small sample count remain limitations.

| Run | Compiled | Prepare ms | Approval Compile ms | Snapshots ms | Total ms |
| --- | --- | ---: | ---: | ---: | ---: |
| 1 | false | 9442.314 | 251.517 | 189.945 | 9883.776 |
| 2 | true | 9312.837 | 236.002 | 189.170 | 9738.009 |
| 3 | true | 8939.617 | 536.144 | 192.793 | 9668.553 |
| 4 | false | 9437.991 | 254.312 | 193.206 | 9885.509 |
| 5 | false | 9513.879 | 253.071 | 189.790 | 9956.740 |
| 6 | true | 9343.161 | 250.236 | 181.294 | 9774.690 |

All runs: checksum `c1f37fd15b0c1efc`, recipe `f0d17f7e014584cd3c812f4692e1a9d98f09e149c62fc517a840985625d9d4c2`, approval `3aed5f9d3555fc45c2153c030c6cc0462f241b9fb781f6d000e2b796e33b789b`. Median preparation: 9442.314 -> 9312.837ms (~1.37%); median total: 9885.509 -> 9738.009ms (~1.49%). This small observed difference is not strong evidence of a stable whole-planner gain. It FAILS the RFC's architecture-level major-speedup gate. Do not divide the region's potential chunk count by this latency and report it as playable throughput.

The important remaining performance problem is still roughly nine seconds of cold scientific preparation in this controlled fixture. A faster topology container alone does not remove most of that wait. Demand-driven causal compilation, actual reductions in field/material/history work, positive wet closure and controlled full-client evidence remain necessary.

Offline JFR inspection of compiled run 2: 1,886 execution samples, one truncated stack. Inclusive occurrences include `MaterialRunoff.discharge` 397, `GeologicalField.sample` 347, `GeologicalEnvironment.at` 295, `GeologicalHistory.sample` 180, `SurfaceWeathering.apply` 100, versus `MetreCatchmentTopology.survey` 71 and sorting 20. These overlap and must not be summed or interpreted as exact CPU percentages; forcing callbacks inside `accumulate` are not evidence that accumulation arithmetic itself dominates.

Allocation sample weights sum to 26,242,567,384 bytes across this recording (~26.2GB decimal), NOT retained heap. Large sampled sites include Control double-array copies (~1.224GB at one stack), weathering Receipt decimal/text construction (~1.129GB at one stack), memo-read Sample construction (~1.047GB), geological inverse Point construction (~0.687GB at one stack), and deposit profile Samples (~0.672GB). Distinct stacks/sites overlap semantically but each table weight is a sampled allocation attribution, not a census. GC event durations sum to 0.546s and GCPhasePause durations to 0.265s; these categories may overlap and are NOT additive. Main-thread park events total about 5.09s in ordered domain waits: that identifies waiting on worker completion, not proof that the wait API is the root bottleneck. No live renderer or OOM causality is proven by this recording.

Next performance investigation should target avoiding repeated field/material/history construction and eager diagnostic text while preserving numeric formulas, origin/orientation and exact receipt identities. A lazy/compiled evidence representation needs independent parity and bounded ownership; deleting provenance, weakening rejection, adding unbounded caches or enlarging heap is not an acceptable substitute.

## Reproduction And Remaining Gates

Use the existing cached Gradle 9.2.1 with `.gradle-local-5`, `--offline --no-daemon --no-configuration-cache --no-problems-report`, excluding `createMinecraftArtifacts` and `downloadAssets`. No client assets were downloaded.

- `verifyCausalDryProgram`: dry analytical compilation, requested realization and oracle/negative closure matrix.
- `benchmarkCatchmentTopology`: local kernel sharing versus repeated rebuilding; not an acceptance benchmark.
- `verifyCompiledCatchmentPublicationParity`: full-region old/compiled topology OFF/ON contracts, witnesses, water/source/receiver receipts, identities and approval comparison, including positive lake publication.
- `verifyStaticBasins`, `verifyBasinGeometryReuse`: existing independent static-water and same-bed-budget contracts.

Completed combined run: `BUILD SUCCESSFUL in 2m 16s`; compiled-topology publication parity 63 checks / six OFF-ON pairs, including six positive lake closures; static basins 3,517 assertions; same-bed budget geometry reuse 11,565 checks (raw-bit exact). The 512-pattern/256-random-bed topology suite and full publication tests complement each other; neither alone is a universal proof.

Default-on regression: `BUILD SUCCESSFUL in 4m 23s`; corrected seven-pair legacy matrix, water 21,092, lakes 15,593, topology 592,739, selector 150, architecture 85, graph 70/12 scenarios. The transformed-client probe again passes all native RETURN, FIFO, compact-payload, high-section and position assertions; `live_world=false` remains explicit. Cold-matrix combined run passed in 1m 43s. Final inverse-coordinate outward-bound source passed P1 (2,179,173 assertions) and packaged transformed-client regression in 27s. No remaining test process.

Raw logs: `build/causal-migration-p1-p2-20261016.log` (65x65 fixture failure); `build/causal-migration-p1-p2-20261016-r2.log` (expanded P1/local cost/full-region parity); `build/causal-migration-default-topology-20261016.log` (default-on suite); `build/causal-topology-cold-matrix-20261016-1852.log` (six cold processes). Six `build/planning-csg-topology-20261016-1852-*.jfr` files retain offline profiler evidence. The tests do not overwrite an installed package.

Copies of the five logs (including final bounds verification) and four offline profiler tables/scope are archived in `docs/feedback/evidence/CSG-P1P2-20261016/`, so normal build-directory cleanup does not erase the report's core raw evidence. JFR originals remain under build/.

P1 checkpoint INTERNAL artifact, still carrying `.10` source metadata: `build/libs/geolab-0.3.8-playtest.10.jar`, SHA256 `8e0293e1bad3806ea03b4d993ca7960b720c8442ba01cba269508fc8f4b05674`. Its transformed-client marker matched the independently read JAR hash at that checkpoint. It is superseded by subsequent Control/scalar-query work; current source/artifact evidence is tracked in [the property-program report](GEOLOGICAL_PROPERTY_PROGRAM_2026-10-16.md). QA companion classes/config were absent from that checkpoint product JAR. Installed immutable `.10` remains SHA256 `8cb9c55b0df82b9b788b2650fc85e9caa301d1165a84f8b9cc1f9a304457e540`, unchanged. This is NOT a new immutable release, deployment or user acceptance.

Remaining blockers to overall migration acceptance: calibrated positive wet causal executor; coupled erosion/deposition/water and adaptive physical closure; canonical cross-domain allocation/ports and saved executor; real eight-rock/orientation/lifecycle integration; cancellation/lease/bounded-memory revalidation of those products; controlled cold/warm planning and complete visible-client throughput, long-distance stability, save/reopen. FB-0026's candidate native RETURN-hook repair still lacks real in-game mesh validation. Transient light reconstruction allocation/frame-tail cost remains unmeasured. The 200-250 complete visible interactive fresh chunks/s target is NOT achieved or verified. No overall goal completion or deployment.
