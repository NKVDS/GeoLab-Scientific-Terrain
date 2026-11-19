# Final PL bed containment without prescribed hydraulic walls

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Scope: QA causal fixed-bed and sourced-rock/erosion/particle/final-water chains.
No product solver, production route, installed package or saved world changed.

## Boundary semantics

`SparseFinalHydrology.finalBoundary()` enumerates actual exterior triangle
edges by incidence=1. Without a `BoundarySupport`, the unresolved terminal is
at the minimum final elevation of the edge's endpoints; this is the exact
minimum on a linear edge. A historical `NO_FLUX` witness is not an infinite
final hydraulic wall. Water exceeding geometric capacity must refuse
`WATER_BOUNDARY_UNKNOWN` unless a separately supported receiving port exists.

Both existing positive fixtures now finish with an empty final-boundary list.
The historical parent still has explicitly prescribed laboratory no-flux
faces. This proves final terrain containment for these finite inputs, not
natural whole-history exterior closure, river dynamics or downstream routing.

## Independent checks

- Fixed bed: original analytic history -> nodal elevations -> independent
  sorted-height cubic triangle storage integral; 2,764.8m3 finite input.
- Changed bed: actual executed erosion/deposition/packing -> final nodal
  elevations -> the same independent integral; 7,372.8m3 finite input. The
  final bed differs from its initial roof; particle mass/solid gates remain.
- Unwalled and prescribed-wall runs retain exact input/export quantities,
  lake count, focus-node matching and wet-triangle membership. Head difference
  must be <=1e-8m. Storage difference must be <= the sum of the two original
  solver error allowances; each unwalled residual must satisfy its own
  original allowance. Adjacent wet exterior triangles are checked against
  actual final edge heights. No declared solver tolerance was changed.
- Repeating identical unwalled inputs must preserve the exact fingerprint.
  Changing boundary evidence must change the fingerprint. Finite 1e12m3
  additional-source negative controls must refuse unresolved exterior escape.
- Existing unknown historical exterior, foreign bed/receipt, replay, budget,
  cancellation, ownership and ambiguity tests remain active.

## Diagnostic failure and correction

Initial test hypotheses demanded raw-bit equality across different boundary
evidence. Both failed: changing the upper head bracket changes bisection
iterations and the residual within the original tolerance. The solver's
independent volume oracle passed before that assertion failed. Corrected
tests compare physical closure within the existing allowance, while retaining
raw-bit repeatability for identical evidence. Product numerical code unchanged.

| Fixture | Unwalled minus prescribed storage (m3) | Original volume allowance (m3) |
| --- | ---: | ---: |
| Fixed bed | -4.574667400447652e-8 | 2.7648e-7 |
| Changed bed | 5.2262294047977775e-8 | 7.3728e-7 |

Targeted corrected run: exit 0, 12s / six tasks; wet 8,594 checks, rock/water
5,132 checks. Failed, diagnostic and corrected raw logs are retained under
`../feedback/evidence/CSG-UNWALLED-20261016/`. Later verification, if any, is
recorded in the migration ledger rather than retroactively replacing this run.

## Remaining gates

Natural exterior inputs/receivers still need a whole-history physical producer;
local slopes alone cannot certify a divide. `BoundaryWitness` binds identity,
query and explicit stocks/flux, but its evidence text/boolean is not itself a
natural-domain proof. Parent compilation already refuses unknown witnesses
and unclosed active exterior diffusion. Future natural producers must provide
independently checked whole-history evidence, rather than relabel these
laboratory faces or infer no-flux from a final ridge sample.

No native wet quantization, ServerLevel/FULL/world reopen, rendered flight,
retained-memory or whole-generation performance result follows. The 200-250
complete visible fresh chunks/s target remains unmet/unmeasured for this route.
M0-M7 remain partial; see [migration ledger](CAUSAL_MIGRATION_LEDGER_2026-10-15.md).
