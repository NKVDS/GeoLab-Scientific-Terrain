# Conservative Shared-Contact Footprint

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17, Asia/Shanghai. Explicit detached continuation of the
[inventory-basis sediment model](CONSERVATIVE_SEDIMENT_RECONSTRUCTION_2026-10-17.md),
not production activation. [Source/log evidence](../feedback/evidence/CSG-CONSERVATIVE-FOOTPRINT-20261017/README.md).

## Scientific And Numerical Identity

The underlying reconstruction remains
`inventory-basis-exact-porosity-sediment-wedges-v1` with its original stock,
porosity and exact-contact laws. The new immutable footprint executor is
`inventory-basis-shared-exact-contact-footprint-v1`; its numerical source
observer is separately identified as
`inventory-basis-compiled-source-exact-moment-slab-v1`.

This observer preserves exact affine/constant-denominator moments instead of
unnecessarily enclosing those exact values on a coarser dyadic grid. Therefore
its endpoint records are NOT promised bit-identical to the original
`inventory-basis-positive-moment-slab-v1` observer. They have a distinct query
and observer identity. The physical law, source coefficients, exact event
volumes, policy widths, depth/term/bit caps and original stock identity do not
change. The original observer remains executable with its original outputs
and logical work (actual whole-support reference:1246674).

Old water and phase results bind the old rounded sediment roof. They are NOT
inputs to this executor and are not promoted to authorities by a matching
parent label, small contact displacement or approximate volume agreement.

## Same-Contact Geometric Query

`Program.prepareFootprint(x0,z0,x1,z1,limits,policy)` resolves original indexed
triangles, exact XZ clipping, chronological source groups, exact bed/roof
contacts and source identities once. `Footprint.measureSlabs` accepts multiple
vertical windows against that immutable preparation. It returns:

```text
substrate = integral_footprint(clamp(bed - y0, 0, y1-y0) dA)
cover     = integral_footprint(clamp(roof - y0, 0, y1-y0) dA)
sediment  = cover - substrate
open      = footprint_area * (y1-y0) - cover
substrate + sediment + open = footprint_area * (y1-y0) exactly
sediment = sum(exact per-event source-layer bulk integrals) exactly
```

Bed and roof are the SAME exact rational contacts used by the stock-derived
source wedges, not rounded copies. Source solid and mass remain separate
bounded integrals of their respective coefficient fields. The joint observer
compares the independently clipped bed/roof partition against the actual
event-wedge integral; it does not replace partial-volume source integrals with
whole-column inventories or a residual fill.

`substrateBulkM3` is geometric occupation below the bed, NOT proof of intact
rock source composition, pore content or mass. `unclassifiedOpenM3` is NOT
air or water. No water/air classification, source withdrawal, native block,
global debit or publication authority is granted. In particular, this is NOT
yet a new four-phase hydrology/native joint query.

## Exact Preparation And Ownership

Each compiled source group is privately constructed from a defensively copied
input snapshot. All original coordinates/contacts/solid/mass operands are
bit-admitted, source geometry and zero-height rules validated, and fixed
error coefficients computed BEFORE any vertical-empty dispatch. The private
capability binds original column nodes and the rational-bit policy; foreign
geometry is refused even for an empty demand, and a different policy cannot
reuse validation. No caller-supplied `alreadyValidated` flag is accepted.

Prepared column envelopes use extrema at ALL vertices of the exact clipped
polygon. For an affine low/high field these bound the entire footprint,
including edges, pinches and sloped contact-adjacent binary slices. They are
not centre/corner samples or extrema of a coarser replacement field. Empty
horizontal support keeps the conservative original envelope. The historical
column executor is not silently changed to this preparation.

Event source identity sets are prepared once. A vertical query creates a
source sum only after positive geometric contribution is possible, while
retaining the zero-valued source identities of every contributing event.
Skipped groups have already passed source admission. Local column expansion
is reused within one invocation, then discarded. Footprint and receipt object
graphs retain no parent program, field, stock trace, solver, Arithmetic/Work
callback or mutable expansion/sum cache. They are caller-owned immutable
objects, not entries in an unbounded global cache.

Candidate/event/source/work/bit limits bound preparation. Each query admits
the requested slab count before copying, uses one allowance for the entire
batch, preserves order/duplicates and returns NO prefix on late failure.
Preparation and later queries are distinct budgeted operations; their costs
must be added when used together. No production byte-admission, retained-heap
or unload guarantee is inferred from logical work caps or immutability.

## Independent Evidence

Final frozen-source run:exit0/3m51s/70 Gradle tasks;51,505 shared-contact
controls,269 compiled-source kernel controls and all predecessor regressions.
The full log, failed controls and source/artifact hashes are in the linked
manifest. Detached success is not production, saved-dispatch or gameplay
acceptance.

- Actual accepted three-epoch finite laboratory history:85 nodes and the
  original2237 source entries/364 event-source accounts. Three positive
  footprints, ten positive requested slabs including repeated/parent windows;
  exact substrate/sediment/open partitions and parent-to-cell additivity.
  Event geometry matches the original independent query exactly; each source
  solid/mass interval is unchanged or a subset of the original interval.
- Independent original-stock sums and whole-support contact/source integration
  agree on exact bulk and enclose EVERY original event/source solid/mass
  inventory. This is not a globally nonduplicated native debit operation.
- Separate reflected synthetic controls:flat bed10/roof16 closed-form slabs,
  variable nodal porosity, noninteger rectangles crossing both triangles,
  exact contact tangencies and retained positive subnormal material. These
  are mathematical controls, not accepted natural history or water evidence.
- Numerical kernel controls include independent angular source/mass integrals,
  translated geometry, full-height exact source stocks, changed policy,
  foreign geometry on an empty query, late caller mutation after validation,
  defensive nested copies and a tight100m-slope footprint envelope.
- Count/work/bit exhaustion, exact/one-short final ownership and batch
  allowances, cancellation/retry, concurrency and immutable owner graphs.
- FORMAT5 independent JVMs explicitly rebuild footprint fingerprints and full
  joint/source records after decoding the OLD selected stock route. This is
  NOT saved selection of the new reconstruction or a game-world reopen.
  FORMAT4/3/2 remain historical independent routes.

## Failed Controls And Corrections

All failed raw logs are retained in the evidence directory. No scientific
formula, source inventory, error allowance or work/bit cap was relaxed.

1. A pinched source combined with a minimum-subnormal cut exceeded8192-bit
   rational admission. Both new and reference observers explicitly refuse
   this extreme case; independent flat subnormal cases still must retain
   positive exact bulk/solid/mass.
2. A subnormal source lower-bound check exposed gratuitous dyadic enclosure
   of an ALREADY EXACT moment in the new route. The correction preserves that
   exact moment, rather than deleting the source or widening its tolerance.
3. Receipt-equality assertions then correctly failed because tightened
   endpoints need not be bit-identical. The new query identity and per-source
   subset assertions replace the equivalence claim; whole-support original
   stocks and independent kernel/flat-contact oracles provide separate checks.
4. A test compared a query-model string against a shadowing `QueryLimits`
   constant. It was corrected to the qualified original query-model string;
   production identities were already separate.

## Performance And Remaining Gates

Final frozen-source regression and paired cost results are recorded in the
linked evidence manifest. The controlled scope is ten unit-height slices on
one positive1x1 footprint. Reference includes ten repeated preparations;
candidate includes footprint preparation AND joint geometric accounting in
addition to source integration. Same JVM,4 warmups/8 samples, alternating
reference/candidate order. Raw arrays, separate preparation/query costs and
logical work are retained; do not combine samples across source epochs.

Final-source local medians:

| Operation | ms | Current-thread allocated bytes | Logical work |
| --- | ---: | ---: | ---: |
| Ten original independent slices |21.8587|19,860,480|317011|
| New footprint preparation |0.74735|644,832|8642|
| New joint ten-slab query |19.5568|15,826,408|257265|
| New paired preparation + query |20.3065|16,471,240|265907|

The last row sums each paired sample BEFORE taking the median; it is not the
sum of independently selected medians. Relative local differences are about
7.10% less elapsed time and17.07% less allocated bytes. This is a modest scoped
gain, not an equivalence of endpoints or a complete-generation speedup. Other
development source epochs showed substantial timing variability and are
retained separately, not pooled into this result.

The query still allocates many megabytes per small batch and is
NOT suitable for naive per-voxel production use. Sharing admission/envelopes
does not remove the expensive variable-denominator moment integration and
per-source rational accumulation at positive cut cells. No retained-heap,
frame-tail, light/FULL/client or complete-visible throughput is measured.

Next scientific integration must solve/reconcile water and exterior support
against THIS exact final roof before classifying open volume. Saved selected
model/executor dispatch, canonical source ownership/nonduplicated debits,
mixed-native allocation/quantization/residual policy, grain/weathering/
refinement, natural evolving cross-domain closure, byte lifecycle and actual
ServerLevel/FULL/render/reopen/long-flight/update/save-OOM tests remain open.
View32 sustained33.5m/s and200-250 complete interactive visible fresh chunks/s
are unachieved. M0-M7/overall migration remain PARTIAL/ACTIVE.

No artifact rebuild/deployment, asset download, player-save or launcher edit,
JVM/heap/pool/default change, desktop operation, new subagent, commit or push.
The internal playtest.10 JAR remains the historical artifact, not these sources.
