# Selected stock-roof native execution and exact pure-range admission

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-18. Actual implementation, not production acceptance. M0-M7 PARTIAL;
goal ACTIVE. No installed JAR, default route, player save or launcher changes.

## Connected owner and output

`CausalJointNativeSection.realizeBatch(CausalJointCapabilityCompiler.Program,...)`
now consumes the CURRENT capability-selected conservative stock roof and finite
water owner. It does not construct or substitute the historical
`CausalRockComponentCompiler.Program` projected-strata owner. Selected water and
intact-rock capabilities are mandatory; water's source must be the identical
immutable surface owner. Output remains detached caller-owned
`LevelChunkSection` storage, not a world installation or publication receipt.

Selected executor:
`selected-stock-roof-exact-pure-range-detached-native-batch-v2`.
The original selected per-cell consumer remains separately callable as
`realizeSelectedPerCellReference` for independent integration and cost controls,
not an implicit fallback. Both equivalent storage implementations bind results
to the selected executor and same program/geometry/water/palette/accounting;
their diagnostic `executionRecipe` differs. The preexisting historical joint
executor/result fingerprint inputs remain unchanged.

## Why the initial connection was too expensive

The first correct selected connection integrated stock/phase/source receipts
for every requested unit cell. Even a section wholly below bedrock, entirely
under one finite pool, or wholly above all surfaces repeated exact slab
arithmetic and produced unnecessary zero-source material receipts. The
three-section fixture allocated about605MB per call in the initial unpaired
measurement. This is cumulative thread allocation, NOT peak or retained heap.

This adapter now prepares the original clipped column footprint and binds the
existing finite basin allocation ONCE per horizontal column. It measures a
requested section's entire vertical slab with `Bound.measureGeometry`:

```text
V = exact (1m * 1m * integer slab height)
substrate == V                  -> geometric ROCK range
finite water lower bound == V   -> WATER range
air lower bound == V            -> AIR range
otherwise                       -> bisect at integer Y; continue to unit cells
```

These are exact rational comparisons against nonnegative measures, not sampled
heights, approximate heads or a tolerance test. Filling the whole slab proves
each constituent unit subvolume has the same phase. A nonzero sediment measure
is never dropped; fully sediment-filled or unresolved unit cells withhold the
ENTIRE native batch. Phase bounds remain correlated with the original finite
pool allocation; the adapter neither quantizes heads nor spends pool budgets.

All original source/layer/entry admission still runs in footprint preparation.
Source moments are not evaluated for a proved zero sediment volume. Accepted
ROCK ranges still call the original conservative `RockColumn.cube` for EVERY
unit cube, preserving thin-intrusion/contact refusals, source properties,
material identity, centre-normal visual axis selection and the old nominal
mass/solid FP accumulation order. Phase homogeneity is NOT material homogeneity.

The same outer work allowance covers footprint preparation, water binding,
range refinement, every rock cube, state plans and native writes. Each range
span respects the supplied cell cap, each underlying preparation/query has a
bounded allowance, and every recursion/loop is cancellation-aware. Maximum
depth is four for a16-cell section. All sections preflight before ANY mutable
native storage allocation; a later refusal, state cap, exhausted write
allowance or cancellation exposes no prefix. Final storage uses the existing
uniform-container optimization only after ALL4096 resolved states agree;
otherwise it writes the complete state array with native counters/locks.

## Runtime evidence

Evidence: `../feedback/evidence/CSG-SELECTED-NATIVE-20261018/`.
`native-final-controls.log`: exit0, BUILD SUCCESSFUL in1m20s;
10 actionable tasks,4 executed/6 up-to-date. Internal tested product:
`build/libs/geolab-0.3.8-csg-native-20261018.jar`, SHA256
`ba7983ad7869f4f0e91fd12553347ba8f19d6c0739c9f2f3c26bd3a8a9191889`.

`CAUSAL_SELECTED_NATIVE_SECTION_OK checks=168050` covers:

- Actual11-provider selected owner, finite positive basin water, complete
  rock/water/air sections, both palettes, independently queried current cells.
- All registered block states/axes and raw accounting agree with the original
  selected per-cell source-integrating path; reversed requests and cell caps
  1/17/64 do not alter equivalent result identities or storage.
- A nonuniform flat section has256 rock and3840 air cells; refinement finds the
  exact integer top1601 rather than refusing or flattening the section.
- A0.125m DIKE_X inside a whole substrate cube retains
  SOURCE_BOUNDARY_UNRESOLVED; the preceding complete air section is withheld.
  Geometrically solid unsourced depth is also refused.
- Actual binary NBT codec/write/read/restore and native occupancy/fluid counters;
  no omitted state/axis and no shared mutable storage across concurrent results.
- Missing capabilities, uncovered support, mixed cells and real positive
  sediment history, duplicate/out-of-range requests, state/work limits,
  preflight and mid-native-write cancellation, clean retry, mutation isolation.

The existing historical joint180,519 checks and complete bootstrap harness also
pass. Its old dry/light/Anvil fixtures are separate evidence; they do NOT prove
that this selected stock-roof adapter has entered ServerLevel/light/FULL,
client rendering or world save/reopen.

The full103-verifier regression and original source integration diagnostic
completed:exit0/7m11s,118 actionable tasks,114 executed/4 up-to-date.
Independently re-enumerated ALL961 src/config paths AND hashes match before
and after native plus broad verification. Actual executed verifier names match
the103 preregistered names exactly. Historical internal playtest.10 JAR and
three FORMAT10 goldens match both original and final-before inventories.
Original rational refusal and original-policy bounded diagnostic remain intact.
`verification-summary.json` binds product,log hashes and these reconciliations.
Broad log SHA256:
`8fa790d9369a85523eeefa1b4e3637cd2c5d04ef24a2abae4a06553a2fb2b50f`.

## Paired local cost

`cost-summary.json` is derived from the final runtime log: same source/factory,
four warmup pairs, eight measured pairs, alternating order, same three detached
sections (12,288 cells); upstream history compiled before measurement.

| Quantity | Per-cell reference | Exact range path |
| --- | ---: | ---: |
| Median wall milliseconds |194.7808|14.8314|
| Median cumulative thread bytes |609,325,040|49,057,864|
| Logical work |5,910,262|574,318|

Local median reductions:92.3856% time,91.9488% allocation. All raw samples,
including the slow range sample17.5762ms, are retained. Earlier
`native-exact-range.log` has a separate passing106,586-check diagnostic epoch;
it is not the final source freeze.

Scope: pure-phase native realization only; no positive sediment in the COST
fixture. No upstream planning, mixed quantization, light, FULL, publication,
client mesh/frame/flight, retained heap, GC or real player save/reopen cost.
Do NOT extrapolate this local reduction to complete-chunk throughput.

49MB per three sections is STILL a significant allocation cost; this change
does not settle the memory/latency production gate. Existing positive-sediment
source integration and history reconstruction costs remain unresolved. Target
200-250 complete visible fresh chunks/s is UNMEASURED and not achieved by this
evidence. Invisible ground, stale entity updates, severe stutter and save OOM
are not declared fixed.

## Remaining migration obligations

Heterogeneous geological interface clipping/refinement; mixed native
quantization and exact residual/source/mass accounting; grains/packing,
weathering/refinement; canonical world/component ownership and durable debit;
spatial water provenance and whole-history spatial rock mass; natural evolving
exterior/inflow/receiver/leakage closure; saved-world executor dispatch;
byte admission, revoked task/snapshot/unload lifetime; real
ServerLevel/light/FULL/render/save/reopen; controlled cold/warm and client-tail
performance. No requirement is completed by merely refusing the unsupported
case or by passing the detached fixtures above.
