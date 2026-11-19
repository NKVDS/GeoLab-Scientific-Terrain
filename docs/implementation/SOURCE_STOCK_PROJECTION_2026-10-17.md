# Whole-Support Source Stock Projection Accounting

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17, Asia/Shanghai. Detached explicit migration APIs only.
[Predecessor](CONTIGUOUS_SOURCE_PARTITION_2026-10-17.md).
[Evidence manifest](../feedback/evidence/CSG-STOCK-PROJECTION-20261017/README.md).

## Finding

The existing stock executor converts each original nodal component stock `S`
to a binary64 areal value `a = fl(S/A)`, where `A` is its declared node area.
The original PL reconstruction instead integrates that value over its exact
barycentric support integral `B`. Neither `a*A == S` nor `A == B` follows from
the existing tolerance-based compile admission. A locally aligned source/phase
occupancy certificate does not discharge this separate stock obligation.

`SparseSedimentStockProjection` now audits the WHOLE supplied triangulated
support, not an arbitrary enclosing rectangle. For every original node,
chronological event and source, independently for solid volume and mass:

```text
B_i = sum(original signed double-coordinate triangle cross products / 6)
projected_i = a_i * B_i
conversion_i = a_i * A_i - S_i
support_i = a_i * (B_i - A_i)
total_i = projected_i - S_i = conversion_i + support_i
```

All expressions after reading original binary values use bounded exact
rationals. CCW nondegenerate original triangles, consistent node coordinates,
source/material identity, matching stock executor/private trace fingerprint,
node identity/area/bed, chronology and the exact bits of the existing division
are checked. It reports per-node/event/source, aggregated event/source and
overall balances. No integration-interval endpoint is used as exact stock.

## Actual Accepted-History Evidence

The existing three-epoch finite laboratory history has 85 nodes, 2,237
node/event/source entries and 364 aggregated event/source entries. It is an
actual accepted execution, not an assertion of natural exterior closure.
All 2,237 node solid entries have nonzero conversion AND support residuals;
579 have positive total solid residual, none negative, and the others have
exactly cancelling conversion/support terms. Exact whole-support totals:

```text
solid projected-minus-stock =
370468421515336833707 / 2596148429267413814265248164610048 m3
                         ~= 1.4269924528925193e-13 m3
mass projected-minus-stock =
9206461453424044715 / 19807040628566084398385987584 kg
                         ~= 4.6480752102594843e-10 kg
original floating stock-ledger solid = 3174.1737722435323 m3
exact_node_stocks=false; exact_event_source_stocks=false
```

These small signed numerical residuals are NOT new stock or debit credit.
Their scale does not establish a visible terrain defect, renderer failure,
stall or save-OOM cause. No such causal claim follows from this audit.
The original independently clipped whole-rectangle PL integration encloses
the exact audit totals and EACH event/source amount. Original component
stocks are separately matched to the accepted-history trace.

## Explicit Conservation Prerequisite

`Program.sedimentStockProjection` returns immutable diagnostic accounting.
`Program.conservedSedimentStockProjection` additionally returns a private-
constructed `ConservedProjection` only when EVERY node/event/source solid
AND mass residual is zero, and the independently aggregated event/source
balances also preserve stock exactly. Final admission consumes the SAME
allowance as the audit; a one-short request exposes no seal or partial prefix.
Actual nonconservative input refuses `NONCONSERVATIVE_STOCK_PROJECTION`.

The new prerequisite is an OPT-IN detached API. No existing native writer,
world dispatch or historical observer is silently changed to consume it.
Even a successful seal does not prove source ownership, nonduplicated debits,
contact/porosity alignment, physical closure, grains, native quantization,
publication, or full-chunk visibility. All spending/native/publication flags
remain false. No default, recipe identity or archive format changed.

Mathematical controls are explicitly separate from accepted-history evidence:

- Two triangles give exact basis areas 4/3 or 2/3. Zero total and event/source
  residuals with opposite NODE residuals must refuse conservation admission.
- A different 3-by-1 two-triangle support gives exactly representable nodal
  basis areas 1 or 1/2 and positive stocks; this control passes local admission.
  It is not an automatically repaired or naturally evolved terrain sample.
- Binary area division, retained subnormal stock/bit refusal, conflicting
  late material identity, foreign/absent capability, structural caps, exact/
  one-short allowances, early/mid/late cancellation, deterministic retry,
  concurrency and immutable ownership are covered independently.

FORMAT5 independent writer/reader JVMs rebuild the COMPLETE projection records
and the same conservation refusal from saved inputs. Encoding/decoding still
executes no exterior or solver; rebuilding still needs the explicit live
finite laboratory exterior. This is not a saved-world reopen/activation test.

## Repair Boundary And Next Work

This increment diagnoses and guards a prerequisite; it does NOT repair the
scientific representation by rounding the residual to zero. An equivalent
optimization cannot change `fl(S/A)` into `S/B` while keeping the same model:
that changes source concentrations, chronological contacts and potentially
porosity/phase geometry. Nor can it select independent interval endpoints,
normalize output, clamp inventory, prune tiny sources or widen tolerances.

The next representation must carry a coherent exact source/contact law or
an explicitly reconciled signed projection account with an actual spatial
realization rule. Any changed law needs distinct executor/saved identity,
independent stock AND geometry/porosity validation, before source-owner
allocation and native quantization. A signed residual label alone is not
a physically reconciled representation or debit authorization.

Production practicality also remains a blocker: whole-support audit is
invocation-local and bounded, but allocation is substantial; source-slab
integration and mixed native allocation remain expensive/unimplemented.
Do not schedule this audit per voxel, cell or rendered frame. A future
immutable parent-owned result needs explicit byte/lifecycle admission before
reuse; this increment adds no unbounded global cache.

Final validation and current-source timing are recorded in the linked evidence
manifest: broad exit0/2m15s/67 tasks; 143,795 projection controls and complete
independent-JVM records. Whole-support audit median31.3497ms/64,978,152 thread
bytes, work313039, is ADDED verification cost, not a speedup. M0-M7 and overall
migration remain PARTIAL/ACTIVE. Actual ServerLevel,
FULL/render/reopen/long-flight/updates/save-OOM, view32 at 33.5m/s and sustained
200-250 complete interactive visible fresh chunks/s remain unproved/unmet.
No asset download, JAR rebuild/replacement, player-save, launcher, JVM/heap/pool,
production-default, desktop, new subagent, commit or push changes occurred.
