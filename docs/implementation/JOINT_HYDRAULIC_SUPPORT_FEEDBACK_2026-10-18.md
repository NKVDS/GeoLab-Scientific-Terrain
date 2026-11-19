# Joint Geological Final-Water Support Feedback

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-18, Asia/Shanghai. Explicit staging model, not production activation or
natural evolving closure. Goal remains ACTIVE; M0-M7 remain PARTIAL.

## Executed Gap And Change

`NaturalJointGeologicalSupport.prepareExpanded` already expands unsolved support
when a live geological exterior explicitly requests a missing dependency. It
does not see the final stock-roof water allocation. Previously, a subsequent
`WATER_ALLOCATION_BOUNDARY_UNKNOWN` terminated the joint chain without a route
from reached hydraulic edges back to unsolved support assembly.

`CausalJointHydraulicExpansion` now explicitly selects this route:

```text
one resolved recipe, one combined allowance
  -> assemble original unsolved support, including explicit source dependencies
  -> execute ONE complete geological history on that support
  -> reconstruct actual nodal/spatial stocks and exact stock-roof water
  -> complete allocation: detach final owner
  -> actual unknown-exterior contact:
       locate all tied first-contact edges in the refused basin subtree
       map each original cardinal edge to its unique absent primal square
       admit added support, discard failed staging owners
       repeat the ENTIRE geological history with remaining combined allowance
  -> any other refusal: withhold result, no speculative retry or fallback
```

This repairs dependency feedback, not a proof that the growing support is a
canonical natural catchment. A final finite inventory below the exposed edge
still does not prove absence of exterior supply or whole-history influence.

## Refusal Evidence

- `SparseConservativeBasinWater.BoundaryContact` has a private constructor. Only
  the actual solver can issue it at a reached unknown-exterior cap. It retains
  only storage identity, refused basin and exact first unsupported head.
- Old successful arithmetic, stage charges and identities are unchanged. An
  ambiguous sub-saddle receiver has no contact and never triggers this route.
- `SparseBasinBoundaryFeedback.locate` binds domain, forest, storage and contact;
  repeats the actual endpoint/basin assignment; selects only edges with the
  exact contact height whose owners lie in the refused subtree. All tied edges
  are included; other basins and higher edges are excluded.
- Diagnostics use the existing rational bit limit and a remaining work cap.
  Foreign input, arithmetic/work failure or incomplete edge evidence withholds
  the entire diagnostic. No prefix list becomes expansion authority.
- Joint square mapping validates exact lattice coordinates, original node IDs,
  cardinal adjacency and exactly one present side. It does not parse coordinate
  strings, round to a lattice, add a fixed halo, invent a wall or fill shallow
  water to suppress the refusal.

## Identity, Budget And Ownership

New explicit model:
`causal-joint-geological-hydraulic-support-feedback-v1`.
Coordinator:
`whole-history-retry-at-reached-original-primal-edge-v1`.
Diagnostic:
`exact-refused-basin-exterior-edge-feedback-v1`.

The recipe is resolved once. Decreasing the remaining allowance between retries
does not re-resolve the recipe or alter scientific identity. Administrative
tile names/order and failed-round accounting are not final physical inputs.
The final history is recomputed, never concatenated from independent histories.

`Limits.perAttempt` explicitly names per-attempt stage and source-dependency
expansion caps. `maximumHydraulicExpansions` separately bounds final-water
retries. The manifest's combined allowance bounds ALL attempts, failed history/
stock/water work, diagnostics, mapping, receipt copies and final ownership;
there is no reset of that total. Structural tile/square limits are checked
before copying new support; subsequent assembly checks nodes/edges/segments.
`completedSupportTiles=0` means no complete support snapshot was returned by
that failed stage, not that the attempt consumed no preparation work.

Completed owners keep only the last detached joint program, immutable support
tiles and scalar attempt receipts. Failed sources, histories, meshes, capacity
solvers and edge diagnostics are not retained. Cancellation propagates rather
than being converted into an ordinary failure/success.

FORMAT2-8 and their old dispatch remain independent; this new coordinator is
not silently selected by an old archive. A persisted new selection is NOT YET
implemented. No production registry/default/installed JAR/save/launcher/JVM/heap/
worker/assets/desktop/Git publication change is included.

## Verification

Evidence: [raw logs and source hashes](../feedback/evidence/CSG-HYDRAULIC-FEEDBACK-20261018/README.md).

- Initial dedicated run: exit0/1m30s. Lower storage/allocation543 checks; new
  coordinator2,751; old intrinsic joint79,333; FORMAT8 archive4,621; separate
  writer5/reader9. Old successful joint work remains674,359 with unchanged
  stage charge values.
- Expanded dedicated run: exit0/1m6s. Coordinator2,758 checks, including actual
  positive incision AND sourced deposition; exact/one-short combined cap,
  zero/one expansion, tile/square pre-admission, tile-name collision, invalid
  overlap, unknown exterior, cancellation/retry/concurrency and detached owner.
  Selected conservative-water84,528 and primal archive4,312 also pass.
- Actual final-water counterexample: one initial square returns2 reached edges;
  three-square recomputation returns2 edges; four-square recomputation succeeds.
  Attempt work is5,345 +13,707 +31,355. Total50,464 includes admission, mapping,
  receipts and snapshot. The final exact node/roof/retained-stock map and pool
  records match direct computation of the final whole support, including changed
  tile ordering/names. No easier fixed-bed fixture replaces geological evolution.
- Final frozen broad matrix, including mixed source-dependency/final-water
  expansion: exit0/8m18s;89 distinct verify tasks plus original diagnostic,
  101 actionable tasks(99 executed,2 up-to-date). Final coordinator2,762 and
  lower independent543 checks pass. Source/test/build edits stayed frozen.

## Performance And Remaining Work

The expanded dedicated JVM measured a small FOUR-SQUARE finite laboratory,
4 warmups/8 samples, geological compilation included. Median direct complete
support:9.35505ms /10,155,492 cumulative current-thread allocated bytes. Median
three-attempt feedback:14.9457ms /19,316,624 bytes. Separate sequential series,
not randomized controls, a general overhead ratio or a speedup experiment.
This is NOT the older189-node fixture, a chunk cost, retained heap, cold game
startup, ServerLevel/native/light/FULL/send/render/save/reopen or complete
visible chunk throughput. Repeated complete solving is a real cost; correctness
feedback is not itself an acceleration. Production allocation remains a blocker.

Natural evolving exterior/source/receiver closure, global stock debits/spatial
water source partition, losses/transients, cross-domain reconciliation,
mixed-native residuals/whole-history spatial mass, grain/weathering/refinement,
complete saved components/world dispatch and production byte lifecycle remain
open. Invisible ground, stale updates, severe stutter and save OOM are not
proven fixed. The32-view/33.5m/s/200-250 complete visible fresh chunks/s target
is NOT achieved or measured by this change.

## Final Frozen Result

The final Gradle session72523 is terminal exit0, not a live observation timeout.
All799 independently recomputed main/test/build/config/historical-JAR path/hash
pairs match before/after. Broad log SHA256:
`f152e7463f972b031e5e981e8d595db6d9c94cd5239b5ab239f79041d764e0d5`.
Historical internal JAR remains unreconstructed/uninstalled:
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.
It does NOT contain the migration source and is not a playtest delivery.

Final broad JVM's small-lab medians:direct8.61075ms/10,153,736 cumulative
thread bytes; three attempts14.9341ms/19,331,632. Its separately launched
189-node FORMAT8 archive fixture median176.444ms/196,453,392 bytes includes
geological compile and joint support/history/stocks/water/snapshots but not
decode/IO/footprints/native/client/save/retained heap. Series are not pooled,
not causally compared with earlier epochs and not converted to chunk/s.

M2/M3/M4/M6 advance only in the stated dependency-feedback scope; all M0-M7
remain PARTIAL. No final migration completion or gameplay bug-fix claim.
