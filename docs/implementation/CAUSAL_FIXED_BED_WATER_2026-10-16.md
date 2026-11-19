# Causal Fixed-Bed Water Integration

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-16. CSG-RFC-20261015 P2 QA increment; NOT completion of M0-M7, a saved executor, natural watershed certification, or installed playtest replacement.

## Executed Chain

`CausalWetCompiler` connects the bounded P1 geological program to existing `NaturalSparseParentPlan`, `SparseLandscapeEvolution`, `SparseHistoryReconstruction` and `SparseFinalHydrology`. It does not add a second hydrological solver or treat an escape potential as a water surface.

1. A fixed support request, source geology, epoch, prescribed climate, numerical model, limits and exterior producer resolve a new recipe. Model `causal-geological-pl-finite-water-v1`, executor `causal-geological-sparse-compiler-v1`, evidence `causal-geological-sparse-water-closure-v1`. None is registered in a production/saved route.
2. Geological history actually supplies every sparse node's post-stripping rock elevation and surface-rock porosity. Node creation cannot substitute an independent random mountain or invent initial sediment. The parent may request additional geological support; missing support remains UNKNOWN.
3. **The initial continuous bed is the piecewise-linear interpolation of those geological nodes, not the original sinusoidal geological surface.** This is an explicit new restricted model. No exact-legacy-equivalence, continuous geological material or eroded-mass claim is made from nodal agreement. The full dry program still defines the source history, not a new wet native publisher.
4. The existing finite-volume history accounts for prescribed rain/non-runoff/runoff over the full actual physical support, not just the output window. All bed-changing coefficients are zero in this version. `STREAM_EROSION` is the existing solver's runoff-carrying epoch selector, but no active erosion capability is advertised by this new recipe.
5. The existing final-water solver consumes executed retained stock once. Additional independent finite receipts and final-boundary evidence must bind that exact parent/final geometry. Replay, foreign geometry, ambiguous source allocation, missing final containment/outlet and exhausted work remain UNKNOWN.
6. The completed immutable program retains only the recipe, output bounds, final sparse field, final water result, immutable solid/historical-water ledgers, fingerprints and work count. No source/exterior callback, declaration, P1 program, parent result, mesh, executed node/transfer/epoch arrays or solver is reachable. Final-water queries share the same final field. A reflection-based ownership test follows the actual owned graph.
7. Demand realization returns 256 model-query columns. It cannot grant world-write authority, native water quantization, complete Minecraft chunks, or lake/river gameplay. Observation order/concurrency never reruns the physical solve or credits stock again.

The fixed support request is part of the model identity and independent of chunk demand. It is a computational request, **not** evidence of a divide. The underlying parent still derives its actual support/halo and asks the exterior producer for evidence. This experiment does not remove canonical cross-parent allocation obligations.

## Scientific Admission Blocker

`SparseLandscapeEvolution.incise` computes bedrock detachment as `(oldRock - newRock) * node.areaSquareMetres()` and credits that quantity as solid volume. Its `Node.porosity` is used to convert **sediment** solid/bulk volume; there is no separate bedrock solid fraction or density/rock-interval withdrawal. That is an existing dense-bedrock constitutive assumption, not proof that every legacy solve is wrong. However, directly mapping the P1 porous geological roof into active incision would misidentify bulk rock removal as solid stock and omit density/material provenance.

Therefore `CausalWetCompiler.Forcing` refuses nonzero diffusion, stream erodibility or transport concentration before preparation. It does not silently change the legacy equation or identity, pass porous erosion, or claim coupled sediment/mass closure. A new geological coupling needs separate rock/loose-material solid fractions, interval/source-aware withdrawal, density/mass accounting, conservative deposition and a new model/executor evidence protocol. Equal bed heights or zero numerical residual from the old bulk/solid equation cannot establish that closure.

The current homogeneous rainfall/runoff and prescribed vertical-shear/stripping histories remain educational proxies. No tectonic stress, calibrated weather/flow, infiltration return, transient hydraulic equilibration, glacier or complete mountain history is claimed.

## Evidence And Preserved Failure

First run `build/causal-wet-program-20261016.log` compiled successfully but its intended positive fixture stopped at `WATER_ROUTING_AMBIGUOUS`: source node `global/corner/-1/3` can reach multiple proven basins. The requested 80x80 output led to a 112x112 physical support crossing toward another depression. The checker was not weakened and no forced drainage tie was added. That exact support remains a negative regression.

The corrected single-basin fixture requests 64x64 output and executes a 96x96 physical support: 85 nodes, 144 triangles. Its exterior is explicitly a **prescribed finite laboratory no-flux enclosure**, with separately bound final containment only through head 1750m. This is legitimate fixture boundary input, NOT a natural ridge/divide discovery or permission to create walls in game. An unproved exterior remains UNKNOWN. The positive result is one finite standing lake, not a naturally closed catchment or flowing river. P2's full natural-boundary/receiver/leakage requirements remain open.

Corrected four-task run passes in 19s: 8,151 new causal-water checks, P1 2,179,173 assertions (931,375 and 936,401 dense voxel comparisons), existing final hydrology 168 and landscape evolution 150 checks. The positive water source is 9,216m2 * 0.5m/year * one year * 0.6 runoff = 2,764.8m3. An independent sorted-height cubic triangle integral (not the solver's polygon clip) matches final lake storage; every final bed query agrees with an independent barycentric oracle. No unaccounted source/outlet or invented shallow top-only water.

Expanded run `build/causal-wet-program-20261016-r3.log` passes in 40s: **8,158 new checks**, plus chronology 131, sparse spatial index 1,250,735, parent 2,897, shared compiler 86, sparse native-dry 810, architecture 85 and graph 70/12 scenarios. Reconstruction test also passes (its marker has no count).

Additional negatives cover replay through distinct receipt IDs for one source account; reserved retained-stock replay; foreign final geometry; missing final boundary for excessive finite water; early and one-unit-short late combined work; oversized input rejected before owned-copy allocation; porous-rock erosion admission; unsupported coordinates/overflow. A-B-A and concurrent demand, cancellation before/mid source, inside numerical evolution, inside final-water work and mid demand, plus retry identity/ledger immutability all pass. Scoped cancellation is propagated, not recoded as scientific infeasibility. Evolution now checks cancellation every 1,024 logical visits; final hydrology checks at its work checkpoints. These are not hard realtime latency guarantees for all hashing/validation phases.

The one parent + final-water solve consumes 28,111 deterministic logical work units. Parent/water stages share a combined allowance; moving to the next stage cannot reset it. Logical units are not CPU time, retained bytes, peak heap or native chunk throughput. The input-copy check bounds receipt/boundary ownership against remaining work before allocation; it does not replace full lifecycle/heap verification.

## Performance And Remaining Gates

No controlled cold/warm/tail or whole-game performance result is claimed for this new water model. No per-region one-metre column array or worker/cache was added; the final field still owns sparse vertices/triangles/index and water geometry. That representation can reduce demand realization work, but does not prove reduced total planning, bounded all-world support or a major speedup. The fixed-bed homogeneous-climate laboratory model is a smaller scientific load than the complete requested generator and must not be benchmarked as equivalent full-world work.

The separately measured legacy-equivalent geological-property route remains OFF: latest source epoch gave ~5.30% lower measured planner total, but 81 snapshots were ~15.85% slower. Those measurements predate this QA integration and are not pooled with it. The final **200-250 complete, interactive, visible fresh chunks/s** goal remains unmet/unverified.

Required next work: geological solid/mass/provenance-aware incision/deposition; independently supported natural upstream/divide/receiver and canonical cross-domain source allocation; leakage and actual stream receivers; coupled bed-change/topology invalidation and refinement; saved selective executor + eight oriented rocks/details; native water/section/light/FULL/save-reopen and controlled flight/memory/tail evidence. No installed-package replacement, save edit, launcher/heap/pool change, asset download, commit or push.

Latest-source combined regression and packaged native probe pass with exit 0 in 33s: new wet 8,158, dry 2,179,173, landscape 150, final-water 168, property 168,995, control projection 15,251 and runoff 5,636 checks. Native fixtures pass payload 271,922, drain 1,136, storage 115,221 and position 33 assertions; `native_return_hooks=true`, `live_world=false`, `game_window=false`. This is not an actual rendered world or save-reopen test.

Independent latest product JAR readback is SHA256 `eabca1f2272c4d5abef3762ed1b225a55116133240fe1c5d69b562b485346bee`, matching the probe marker. Product contains the unregistered QA compiler but no test classes or isolated client-hooks QA companion/config. Metadata still says playtest.10; this internal working artifact is NOT the installed immutable `.10`. Prior property-only SHA `907925b788f7f1950b1ca4b05f4e3723fba8c32ac0a66bf12374c010cbb17c4f` predates this integration.

All four new raw logs, including the original ambiguous fixture failure, are copied under `docs/feedback/evidence/CSG-WATER-20261016/`. Property experiment logs and profiler tables remain in their separate `CSG-PROPERTY-20261016` archive. `git diff --check` and referenced-document link checks pass. All launched command sessions completed. A CIM process inventory attempt was denied access and is not treated as process-lifecycle evidence; the completed Gradle exit codes and lower-permission process listing are separate checks.
