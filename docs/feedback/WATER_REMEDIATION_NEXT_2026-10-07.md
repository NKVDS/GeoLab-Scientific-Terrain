# Water remediation: frozen `.7` / `.8` blocker (2026-10-07)

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## Result

No production water-model change was made. The seed-73 failure is not a missing display conversion or an `UNKNOWN` that should be suppressed. The inherited 128 m parent accounts rainfall at coarse node centers, while the metre routing fixes the stream source and receiver at those same centers. Those sites overwhelmingly lie on open sloping sheets, not on natural valley bottoms. A strictly descending line does not establish a channel. The existing cross-section solver correctly refuses to infer a contained water surface there.

The independent read-only `WaterRemediationBlockerProbe` compiled against each frozen `0.3.8-playtest.7` and `.8` JAR, with the same full seed-73 publication bounds `[-1024,1024) x [-512,512)`. Both returned identical results:

| Observation | Count / amount |
| --- | ---: |
| Parent cells in complete closure | 2,035 |
| One-hour declared liquid rain / retained inventory | 5,968.643471982946 / 5,968.643471982938 m3 |
| Positive-discharge parent transfers | 143 |
| Complete strict-downhill D4 routes | 140 |
| Routes with an unconfined cross-section already at their fixed source | 139 |
| Transfers lacking a downhill source direction with both banks above source bed, at fixed 6 m half-width | 142 |
| Same test allowing any bank up to 39 m on both sides | 138 |
| Accepted physical channels | 0 |
| Final compiler rejection reasons | 139 `UNCONFINED_SECTION`, 3 no strictly downhill route, 1 insufficient confined-section capacity |

The `q` range is approximately `0.0009391513` to `0.2918176` m3/s. The 140 paths have no detours beyond the 128 m direct line in this observation. The rainfall account is nonzero and conserves its declared inventory; painting that discharge into a shallow voxel without a physical section would be a false river.

The wider-bank test is only a necessary topographic test, not a capacity or catchment approval. Four sources pass the 39 m test but fail the 6 m test; moving or widening their sections alone still would not prove complete flow, valid rainfall ownership, or a coupled receiver. The report does not claim that no physically possible river exists anywhere in the region.

The probe also has a deliberately non-production numerical fixture: the same positive routed supply on a naturally confined synthetic valley conserves flow and reaches its known receiver, while a strictly descending inclined sheet is rejected as `UNCONFINED_SECTION`. This confirms the section rejection is about geometry, not a blanket inability to render shallow water. Fixture supply is expressly **not** certified seed-73 catchment evidence.

## Exact missing evidence

`RegionalParentDrainage` discovers a complete *lumped* 128 m rainfall graph, then `route()` binds every transfer to two graph node centers. `DownhillMetreRoute` looks for a D4 descent between those fixed endpoints; it does not locate an actual convergent metre catchment or a banked valley. `MetreSurfaceFlowCompiler.solve()` asks for a cross-section with left and right banks above the channel bed and sufficient Manning/critical capacity. On this host, almost every fixed source lacks that section at the first metre. `RegionalLakePlanSource` has no accepted water to project. Independently, its lake proposal reports no closed, positive-runoff depression for the published final beds; `StagedMetreHydrology` cannot invent an open basin's water stock.

## Next model boundary

Meaningful remediation requires a **new saved water/terrain model version**, not a silent change to the existing remediation-v1 identity. It should derive a one-metre convergent catchment and banked thalweg from the exact final natural bed over a publication-independent complete support; associate coarse rainfall with disjoint fine catchment ownership, and prove the mapped fine supply sums to the original parent credits exactly once. Only candidate reaches with surveyed D4 descent, two-sided bank containment, section capacity, non-overlapping reach ownership, explicit downstream receiver, seasonal liquid phase, and unchanged final-bed/material witness should enter the current hydraulic compiler. Otherwise retain `UNKNOWN`/withhold. A bona fide closed-lake path needs a complete non-boundary catchment, lower external receiver, local dam/floor conductance, and the existing recharge/outflow and parent rebudget receipts. No open-basin flat water, bookkeeping-edge incision, or invented runoff is admissible.

The existing fixed 16,384-column/385-step parent interval support cannot certify a re-sited fine catchment and receiving path in general. Expanding support must preserve globally addressed ownership, shared boundary receipts, deterministic work caps, and cross-publication equality; exceeding a cap still remains `UNKNOWN`. A new process model also needs a new fingerprint/recipe identity, baseline diff against frozen v1, and complete publication/engine tests. This is a domain-model change, not a local constant change in one of the assigned water files.

## Verification scope

Frozen input JAR SHA-256 values were independently read before the probes:

- `.7`: `2957790bad40be67748b73106d7bb2512620f1450fd1d6b7dadb19327943ac2e`
- `.8`: `9ac0480657c68c176104f3b5d4e0db4261e9b8e5426667914c5d0e31360a9220`

The historical publication evidence read was `build/terrain-remediation-off-20261007-a.json`, which has eight dry accepted domains, no water witnesses, no lake closure receipts, and precisely the same river rejection counts. No new complete publication was run.

Commands used (no Gradle, game, world creation, GUI, product build or deployment; only independent probe compilation):

```powershell
javac -encoding UTF-8 -cp build/libs/geolab-0.3.8-playtest.8.jar -d .tmp-recon/water-next/classes src/test/java/com/geolab/worldgen/natural/WaterRemediationBlockerProbe.java
java -Xmx512m -cp '.tmp-recon/water-next/classes;build/libs/geolab-0.3.8-playtest.8.jar' com.geolab.worldgen.natural.WaterRemediationBlockerProbe
java -Xmx512m -cp '.tmp-recon/water-next/classes;build/libs/geolab-0.3.8-playtest.7.jar' com.geolab.worldgen.natural.WaterRemediationBlockerProbe
```

Both runs: `WATER_REMEDIATION_BLOCKER_OK checks=38058 product_changed=false minecraft_runtime=false`. The probe neither modifies product classes nor proves Minecraft fluid ticks, visible water, final publication under a changed model, or game acceptance. It does reproduce the published zero-water reason counts and keeps all rejected physical candidates rejected.

## Isolated fine-catchment foundation

`FineCatchmentChannelSurvey` is a new, standalone production helper, not registered in or invoked by either saved water model. It samples a bounded final-bed rectangle at one-metre resolution, assigns each column to exactly one inherited 128 m parent rain account by floor-divided world coordinates, and preserves the unsurveyed remainder of each account. Strictly lower D4 receivers form an acyclic graph; each column's allocated runoff is accumulated once to its terminus. Boundary-connected exits remain `OPEN_BOUNDARY_UNKNOWN`, equal-height interior dead ends remain `FLAT_UNKNOWN`, and only an interior non-flat minimum without a boundary contributor is marked `CLOSED_MINIMUM`. Closure here is topology only, not standing-water approval.

The helper returns immutable survey evidence and fingerprints that bind the sampled bed, parent amounts and lineage. Its optional two-sided bank search reports necessary local geometry only; it does not certify Manning capacity, seasonal liquid phase, receiving ownership, or a river. The 16,384-column cap and missing-credit/nonfinite-bed failures block incomplete observations rather than filling gaps. No terrain carving, lake fill, existing route edit, recipe fingerprint change, or published water output resulted.

The independent fixture run compiled the new helper against frozen `.8` dependencies and passed `FINE_CATCHMENT_SURVEY_OK checks=2665 integrated=false` when run with either frozen `.8` or `.7` runtime dependencies. Fixtures cover a converging valley, unconfined inclined sheet, separate saddle basins, an unresolved flat, four negative-coordinate parent owners, input-order-independent fingerprints, strict receiver invariants, rate/count conservation, and rejected incomplete inputs. No Gradle, Minecraft runtime, publication, or saved-model integration was run.

Next integration must occur under a new model identity. It needs publication-independent complete support (or retain `UNKNOWN`), a single reconciliation of fine owner shares to inherited parent credits, a demonstrated mapping from candidate thalwegs to parent transfers and downstream receivers, and independent bank/capacity/phase/material checks before any existing hydraulic compiler can accept a reach. The helper alone does not resolve seed-73's zero-water publication.
