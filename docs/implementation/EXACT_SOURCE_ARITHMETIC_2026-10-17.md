# Exact Source Arithmetic: Profile-Guided Allocation Reduction

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17, Asia/Shanghai. Explicit detached migration QA, no production default
activation. [Predecessor](SOURCE_OCCUPANCY_ALIGNMENT_2026-10-17.md).
[Evidence archive](../feedback/evidence/CSG-SOURCE-ARITHMETIC-20261017/README.md).

## Investigation And Decision

First candidate: replace nested per-degree Bernstein arrays with flat private
ping-pong buffers. `ReusedPoly` preserves coefficient operation order, directed
rounding, integral traversal and logical charges. Arrays grow only as required;
no global/ThreadLocal cache, preallocation of maximum-depth work or escaped
mutable output. The reference polynomial implementation remains executable.

236,386 checks compare EVERY coefficient's raw bits through degree26, exact
rational integral endpoints, work, nonfinite refusal and bounded capacity;
independent translated/angular pinch, constant, subnormal and full-stock
controls pass. Complete accepted-history source receipts also agree.

However this is NOT a demonstrated practical speedup. Final same-JVM
eight-distinct reference/candidate allocate the SAME14,089,608 bytes; single
positive allocations are effectively unchanged. Actual three-epoch mixed
partial slab saves only about165,784 bytes/~0.58%; its time is slightly worse.
The analytic fast paths in ordinary fixtures do not need the series. Keep
`certifiedFootprintSlicesReusedSeriesGeometry` explicit and experimental; do
not combine it into the rational candidate or claim cumulative acceleration.

Then profile64 warmed queries of the actual accepted-history eight-distinct
fixture using programmatic JFR allocation sampling (not a game/JVM setting).
889 allocation samples have1,128,691,304 bytes of statistical weight:

| First GeoLab Owner | Sampled Weight |
| --- | ---: |
| `Arithmetic.reduced` | 791,369,224 |
| `Arithmetic.sub` | 46,235,312 |
| `Arithmetic.dyadicEndpoint` | 45,860,744 |
| `Q.compareTo` | 43,890,400 |
| `Arithmetic.div` | 34,832,520 |

`reduced` accounts for~70.11% of THIS sampled weight, dominated by
`MutableBigInteger`/division/GCD. These are sampled allocation weights, NOT
exact per-owner bytes, retained heap, CPU percentages or universal world
shares. Recording excludes upstream fixture compilation; includes only this
one workload. Profile stack line numbers belong to the earlier source epoch.
No series path is removed based on the absence of samples alone.

## Exact Reduction Candidate

Explicit source APIs `certifiedFootprintSlicesReducedArithmeticGeometry` and
`certifiedFootprintSlicesReducedAlignedGeometry`, and component API
`exactSpatialJointCellsReducedAlignedSources`, select direct reduction.
All old APIs/defaults retain their reference route. Reused series is OFF in
this candidate, allowing an isolated same-JVM comparison.

After checking nonzero denominator and normalizing its sign:

```text
n = 0: canonical (0,1)
d = 1: canonical (n,1), no generic division
d = 2^k: g = min(v2(n),k); canonical (n >> g, d >> g)
otherwise: g = gcd(n,d)
           if g = 1, retain (n,d); else divide both by g
```

For negative numerators the removed binary factor divides exactly, so the
arithmetic right shift equals exact integer division; no rounding occurs.
Power-of-two detection uses the positive denominator's bit length and lowest
set bit. The arbitrary-denominator case keeps the same GCD law. This is
canonical exact arithmetic, not an approximate/normalized scientific model.

EVERY branch still calls `checked` on the SAME reduced numerator/denominator,
including zero. Thus canonical values, rational-bit refusals and logical work
charges remain equal. Reduction still precedes the bit ceiling; huge equal
operands may reduce to1 without a false premature refusal. No rational/width/
depth/term/work limits change. No tiny stock is deleted or mapped uniformly
over a whole column. All independent solid/mass and geometry/alignment
records, observer identities and scientific obligations remain equal.

## Controls And Ownership

- 11,086 exact arithmetic checks: signed/zero/subnormal/extreme binary inputs,
  random dyadic/integer/coprime/general and negative denominators, exact
  operations, canonical invariants, bit ceilings, zero denominator and SAME
  charge after each operation. Original generic reference remains executable.
- 25 actual positive neighboring source batches and the original six positive
  three-epoch cells, including actual mixed density. Complete immutable exact
  receipts and source IDs/materials/independent mass equal, not merely interval
  overlap. Synthetic sloped/pinch/tiny/full/repeated/reversed/empty controls
  are separately identified, not natural closure evidence.
- Exact/one-short source and joint allowances, late bit/depth/component failure
  after successful/reused prefix, empty material conflict, cap-before-input-
  reads, early/mid/late cancellation, deterministic retry, caller mutation and
  concurrent invocations. No successful prefix or scratch/field owner escapes.
- Joint comparison includes phase, all source receipts, rational residual,
  material/obligations, observer IDs and each directional occupancy certificate.
  The new optimization does NOT turn signed-zero into local alignment.
- FORMAT5 reconstructs six actual aligned-source queries in independent JVMs,
  checks old/reduced exact records and directional certificates in both, and
  preserves2 locally aligned/4 mismatch cases and202 positive stock layers.
  Formats2/3/4 and their independent-JVM rebuilds remain unchanged.

Final broad session90297 exited0 in2m16s:65 Gradle tasks, including11,086
arithmetic/236,386 series/4,157 reduced-source/4,066 reused-series checks;
previous85 contact/2,918 occupancy/391 compiled-kernel/4,507 compiled-source
and all selected phase/stock/archive/index/work/shared regressions pass.
Final stock controls count4,955 with202 positive layers. No source changes
during this run. The initial wrapper sandbox lock denial was rerun with
approved access to the existing cache; all actual Gradle test runs passed.

## Final Paired Costs

SAME final-source JVM per task,4 warmup/8 alternating pairs. Compilation of
requested footprint/source columns, complete receipts and (for joint) local
alignment are included. Medians of CURRENT-THREAD bytes, not retained heap;
upstream history, native writes/light/FULL/client/render/save are excluded.

| Workload | Reference ms | Reduced ms | Reference Bytes | Reduced Bytes | Same Work |
| --- | ---: | ---: | ---: | ---: | ---: |
| Actual mixed-history partial slab | 27.8112 | 23.95345 | 28,565,432 | 18,782,264 | 527,020 |
| Four-cell aligned joint | 3.15475 | 2.3697 | 5,775,640 | 3,555,544 | 31,163 |
| Eight distinct source slabs | 6.7695 | 4.47995 | 14,103,920 | 7,974,016 | 80,355 |
| Single positive source slab | 4.1916 | 2.8045 | 8,720,496 | 4,985,816 | 49,265 |
| Single empty source slab | 0.45165 | 0.22195 | 943,928 | 446,872 | 6,660 |

These are local workload reductions, not a rigorous population speed estimate.
Single empty candidate includes a2.7644ms outlier, preserved in raw arrays;
do not hide tails behind the median. Earlier focused same-JVM runs also show
lower allocation/time for direct reduction; cross-epoch values are NOT paired
or added. The logical allowance deliberately does not shrink just because
generic integer allocation is avoided; native hardware cost differs from
logical scientific work.

## Remaining Work

Even after this change a positive slab allocates~4.99MB and mixed-history
partial slab~18.78MB. Practical distinct-source integration/batching remains
a production blocker. Inspect remaining exact geometry/rational work before
attempting another guessed optimization. No evidence of200-250 complete
interactive visible fresh chunks/s, frame tails or save-OOM repair follows
from these small detached queries.

Nonzero geometry displacement needs explicit accounted representation;
mixed-native stock debits/quantization/residuals, natural evolving cross-domain
closure, grains/weathering/refinement, saved executable activation/dispatch,
production byte lifecycle and actual ServerLevel/FULL/render/reopen/long-
flight/save-OOM/view32/33.5m/s acceptance remain open. M0-M7 and overall
migration remain partial; persistent goal ACTIVE.

Internal playtest.10 JAR unchanged:
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.
No rebuild/deploy/assets/game/player-save/launcher/JVM/heap/pool/production-
default/commit/push/desktop changes. No new subagents spawned.
