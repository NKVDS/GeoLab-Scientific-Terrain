# Shared Height-Marginal Source Moments

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: explicit detached numerical executor; NOT a production/default route,
natural hydraulic closure, native publication or gameplay acceptance.

Predecessor: [height marginalization](HEIGHT_MARGINAL_SOURCE_INTEGRATION_2026-10-17.md).
The predecessor remains independently executable. Its frozen hashes/logs are
historical and do not identify the source boundary of this implementation.

## Contract And Algorithm

New numerical identity:

```text
inventory-basis-shared-height-marginal-directed-log-slab-v1
```

Explicit APIs:

```java
Footprint.measureSlabsSharedMoments(slabs, maximumSlabs, maximumWork)
Bound.measureSedimentSourcesSharedMoments(slabs, maximumSlabs, maximumWork)
```

The physical model is unchanged: integrate each original affine source and
clipped volume field over the exact original triangle, using nonnegative basis
coefficients for solid and independently for mass. Whole-column inventories
are verification oracles, never substitutes for partial-volume integration.

For each non-whole clipped fan, the three basis integrals share H and C:

```text
I_i = integral(lambda_i * C / H), i in {0,1,2}.
```

Exact proportional/constant-height cases stay exact. A rigorous uniform
geometric-tail bound selects the predecessor finite series when cheap. Other
bases request analytic height marginalization. Sort exact nodal heights once;
at most two nonempty height pieces share contour geometry, clipped-field edge
polynomials and exact polynomial power integrals. For each piece:

```text
I_i,piece = P_i + K_i * log(high/low).
logWidth <= min_i(error_i / (2 * abs(K_i))) for nonzero K_i.
```

There are at most two pieces, so their summed widths stay within each basis's
original allowance. Signed K_i chooses the appropriate endpoint; no negative
result clamp or independent choice of correlated endpoints is introduced.
Every requesting basis also retains the predecessor positive accuracy bound
`integral(lambda_i*C)/(4*max(H))`; a thin positive source must survive final
dyadic compaction. Zero lower height requires an exactly zero logarithmic
coefficient. Equal exact heights only remove empty height intervals.

One certified directed log enclosure per piece serves all requesting bases.
The directed finite atanh series, rigorous tail, depth/term/bit/work limits and
final actual-width checks remain in force. No tolerance/budget widening,
sampling, thin-layer deletion, normalized stock or fallback approval.

Scratch is bounded to three moments/two pieces and invocation-local. Source
groups remain private fixed-policy capabilities tied to exact geometry. Count
admission precedes list copying. Work/cancellation failures withhold the whole
query/batch, including previously computed slices. No global cache or shared
mutable scratch is added. Phase fingerprints include the new numerical identity;
water/air remain correlated observations of ONE existing implicit finite head.
No endpoint becomes a spendable inventory, and no debit authority is added.

The first candidate called the predecessor selector a second time for easy
bases. Its local small-query allocation regression motivated extracting the
unchanged finite-series body: the original entrypoint keeps its arithmetic and
work order; the shared entrypoint reuses its already-proved selection facts.
Both paths remain covered, including the original failed-query work counter.

## Verification

Two additional Gradle tasks invoke the same independent controls through the
explicit shared executor, in separate JVMs from predecessor verification:

```text
verifySparseSedimentSharedMoments
verifyCausalConservativeSharedMoments
```

The mathematical oracle uses exact angular integrals and an independent
`-log(1-u)=sum(u^k/k)` positive-tail series, not production atanh. Controls
include repeated/distinct heights, vertex rotations, translated coordinates,
varying source AND clipped fields, independent mass, positive 2^-200 sources
and exact positive subnormal branches, plus foreign policy/geometry refusal.

Actual finite-history controls use the SAME previously failed full-support
footprint [-64,-64,32,32], slab [-10000,1570], original policy and WORK=8000000.
They compare exact geometry and each event/source inventory, disjoint partial
stock enclosures, predecessor/shared interval overlap and distinct observer
identities. Exact/one-short/multi-slab late budget, pre-copy cardinality,
early/mid/late cancellation and concurrent source scratch are checked. The
source-bearing phase join retains the same pool geometry/correlation.

Measurements use precompiled footprints, four warmups/eight samples, and
alternate bounded/shared execution order IN THE SAME JVM for full-support and
small ten-slab controls. Cross-JVM timings are not a causal speedup comparison.
Thread-allocated bytes are cumulative allocation, NOT retained heap.

Dedicated final-source run: exit0,1m58s,8 actionable tasks (6 executed,2
up-to-date). Each numerical route passes662 mathematical controls; bounded
history passes1836 checks, shared history2944. Shared same-support query work
2073041 versus bounded2654591 (~21.91% less); shared correlated phase join
2116291. Original RATIONAL_BITS_EXHAUSTED/work898756 remains asserted.

Same-JVM alternating final-source medians:

| Precompiled query | Bounded | Shared | Local change |
| --- | --- | --- | --- |
| full-support partial slab | 920.18510ms | 834.73705ms | -9.286% |
| full-support thread bytes | 266537528 | 217564704 | -18.374% |
| 1x1 footprint/ten 1m slabs | 31.67935ms | 30.26340ms | -4.470% |
| small thread bytes | 16383512 | 16215080 | -1.028% |

Eight samples/four warmups are local finite evidence, not a universal
performance guarantee. The first candidate's small allocation regression
(16362856->17043640 bytes) is retained separately, not pooled with the revised
source epoch. The revised small fixture no longer shows that allocation
regression, but both routes still allocate many MB. Full-query835ms/218MB is
still a production blocker, even after avoiding repeated logs; it MUST NOT be
used as a per-voxel default. No successful comparison to the original failing
executor exists for the full support. No complete-generation/chunks/s ratio
can be inferred.

Final broad verification and frozen source/log hashes are recorded in the
[companion evidence index](../feedback/evidence/CSG-SHARED-MARGINAL-SOURCE-20261017/README.md).
The completed frozen-source matrix exits0 in7m26s with83 actionable tasks
(79 executed,4 up-to-date), including74 verify tasks and the retained original
integration diagnostic. All seven source/build hashes were reread unchanged.
This separate JVM run is not pooled with the dedicated performance samples.

## Remaining Migration Gates

This removes repeated analytic work, not the need for a practical realization
architecture. No per-voxel production default is enabled. Multi-basin/saddle
allocation, unknown exterior reconciliation, natural evolving source/receiver
closure, canonical debit ownership, mixed-native quantization/residuals,
grain/weathering/refinement, saved explicit executor/world dispatch, bounded
production byte lifecycle, ServerLevel/light/FULL/render/reopen and long-flight/
save-OOM acceptance remain open. View32/firework33.5m/s/200-250 complete visible
interactive fresh chunks/s is NOT measured or achieved. Installed JAR, saves,
launcher/JVM/heap/pool settings and client assets are untouched.
