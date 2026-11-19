# Proved Pure Ranges With Exact Contact Fallback

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17. Explicit detached numerical executor; no game/default activation.
Predecessors: [exact contacts](CERTIFIED_PHASE_CONTACTS_2026-10-17.md) and
[exact phase/source receipts](EXACT_PHASE_SOURCE_GEOMETRY_JOIN_2026-10-17.md).

## Equivalence Contract

`SparseCertifiedPhaseColumnPlan` retains scientific MODEL
`original-binary-pl-exact-phase-cut-cells-v1` and its original geometry/plan
fingerprint. New execution identity is
`original-node-proved-pure-ranges-exact-contact-fallback-v1`. Complete Cube
records, exact fractions, directed endpoints, lake IDs and complete-phase
labels are identical to the previous exact contact integrator. This is an
equivalent execution optimization, not a changed sediment/water model.

The old contact measurement kernel remains an independent package-private
test/reference route on the same completed Plan. Neither route interprets a
pure sediment phase as grain/native material authority or source alignment.
The same signed/contact/source residuals and positive-sediment obligations
survive the exact joint-query controls.

## Conservative Proof

For each admitted positive-area triangle patch, an affine bed/surface lies in
the convex hull of its THREE ORIGINAL nodal values. Whole original triangles
can be larger than the clipped footprint; this only makes bounds conservative.
No centre, footprint corner, sampled average or rounded clipped contact is
promoted to exact authority. Sum of admitted exact patch areas must still be1.

Take extrema across original nodes of positive-area patches. In integer cube
coordinates, with U=Y+1, the following sufficient conditions prove full phase:

```text
ROCK:     U <= min(original bed)
SEDIMENT: Y >= max(original bed) && U <= min(original surface)
WATER:    Y >= max(original surface) && U <= min(accepted lake heads)
          AND every positive patch has the SAME nonempty lake identity
AIR:      Y >= max(all original surfaces, all present lake heads)
```

Compile these into integer half-open ranges using floor at top contacts and
ceil at bottom contacts. All admitted bed/surface values are finite binary64
within the native envelope; floor/ceil do not approximate a contact or round a
fractional mixed cube into a full one. Empty/inverted ranges simply admit no
fast cells. A lake head below the ground never creates a water range. Dry or
different-lake patches disable the global water proof, even with equal heads.

Zero-area candidates/tangents still undergo original input/candidate/precision
checks, but cannot lower a bound or change lake identity on positive support.
Only after complete footprint coverage is proved is the immutable range state
retained. At query time proved cells return canonical exact0/1 enclosures;
all unproved heights execute the UNCHANGED exact contact cuts. A conservative
false negative is extra work, not scientific rejection. No tiny source layer,
source validation, numerical width or exact fallback is removed.

## Bounded Ownership

Compilation charges original-node extrema, per-patch bounds and the immutable
range record to the existing total allowance. Measurement charges dispatch,
output and cancellation checkpoints; mixed fallback shares the same allowance.
All-cell work caps, pre-copy count admission, exact/one-short late refusal and
early/middle/late cancellation remain atomic. Constants and Plan ranges are
immutable; scratch and outputs are invocation-local. No mutable lazy cache or
new solver/history/water owner is retained. This does NOT close production
byte/retained-memory/lifecycle acceptance.

## Controls And Performance

Task `verifySparseCertifiedPhasePureRanges` compares complete records against
the old exact contact kernel for translated flat/sloped dry/wet fields,
fractional/integer and adjacent-binary contacts, repeated/reversed requests,
sub-ULP projection, separate accepted finite lakes and a whole8192-height column.
All four proved phases actually bypass contact arithmetic in the tests.
Additional synthetic-kernel fixtures force equal-head different-ID water,
dry/wet support and a zero-area dry tangent; these are NOT accepted natural
history or hydraulic-closure evidence. Existing independent analytic/odd-
denominator, signed-cancellation and actual source/legacy-negative tests remain.

Final-source same-JVM4 warmup/8 alternating pairs,8192 heights of ONE already
compiled inclined finite-water footprint, all exact records equal:

| Route | Median time | Thread bytes | Logical work |
| --- | ---: | ---: | ---: |
| Old exact contact kernel | 19.39435ms | 82,662,184 | 431,743 |
| Proved ranges + exact fallback | 1.1659ms | 3,136,624 | 46,715 |

This workload drops time by about94.0% and allocation by96.2%, but is NOT a
chunk speedup. It excludes Plan compilation, source integration/history,
native storage/light/FULL/send/client/render, retained heap/GC/frame tails and
save. Both variants materialize the same8192 continuous phase observations.

The actual four-height exact phase/SOURCE join still costs median4.5049ms and
9,516,528 thread bytes,work50,965. Its measurements are NOT a paired comparison
to the predecessor source epoch. The mixed-heavy eight-height exact phase
query still costs1,463,992 bytes vs24,200 raw bytes; exact proof remains much
more expensive than unproved raw arithmetic near interfaces. Pure-range
speedups cannot be applied to those different workloads or multiplied across
epochs. The primary source-integration allocation blocker is not resolved.

Final regressions, source/log hashes and reproduction are in
[the evidence manifest](../feedback/evidence/CSG-PURE-RANGES-20261017/README.md).
Predecessor manifests remain historical; their source hashes are not rewritten.

## Remaining Migration

Next execution target is source/event vertical-envelope admission BEFORE
repeated cut preparation, AFTER ALL required source/material/zero-height
validation. Only exact bounds proving zero contribution may prune a job;
partial-volume source mass must still integrate independently. This is a next
implementation target, not already implemented evidence in this increment.

Natural evolving cross-domain closure, practical source execution, pointwise
alignment or explicitly accounted projection, mixed native source allocation/
debits/quantization/residuals, grains/weathering/refinement, saved activation,
production byte lifecycle and actual ServerLevel/FULL/render/reopen/long-flight/
save-OOM acceptance remain open. View32/~33.5m/s/200-250 complete interactive
visible fresh chunks/s is UNPROVED. No internal/player JAR rebuild/deploy,
assets/game/save/launcher/JVM/heap/pool/default/commit/push/desktop changes.
