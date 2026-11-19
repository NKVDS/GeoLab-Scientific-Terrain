# S2 transported snow provenance history

> **S2 阶段档案（2026-11-13 对齐说明）**：本文为 S2 演进切片，凡与 **[V5 总纲](README.md)** 冲突之处，均以总纲为准。

`S2TransportedSnowLayerHistory` is a pure mass-provenance attachment to
`S2SpatialSnowSourceHistory`. Its plan wraps the public source-history plan and an
independent provenance-work cap. Evaluation runs the source ledger afresh and carries
that completed result as the authority for snow totals, physical ice, climate forcing
and ordered transfer events. It does not modify the source ledger or Minecraft.

Despite the class name, the output is **not physical snow stratigraphy**. Each transfer
and snow melt treats all origin cohorts currently held by the donor cell as a
homogeneous mixture and withdraws water from them in proportion to their stocks. Every
transfer and melt receipt labels this non-physical accounting convention. The model
does not claim surface-to-depth order, compaction, densification, percolation,
firn formation, snow-to-ice conversion, glacier presence or a transported snow age.

## Origin identity and observations

The global cohort table distinguishes:

- declared initial snow at a cell, whose prior age is unknown;
- direct snowfall at a cell and named epoch;
- external boundary input from a named event, whose prior age is unknown.

Each cohort retains its initial evidence, admitted water, final water, cumulative melt,
cumulative domain export and observed ablation-season-end count. Relocation never
changes its origin or earlier observed count. Initial and external ages remain unknown
regardless of how many marked ends are observed while this run tracks them; that count
is not an inferred age. Direct snowfall birth epochs are source identities, not dates
or calibrated observations.

For every epoch the replay admits direct snowfall, applies caller events in their
original order, then allocates the source ledger's authoritative snow melt. This allows
an earlier receipt to supply a later event while retaining origin through multiple
hops. Only after all events and melt does one synchronized marked ablation end increment
each still-present cohort once globally, rather than once per occupied cell or hop.
Every cell is reconciled to the source ledger's final snow after each epoch. Physical
ice is neither partitioned nor changed by provenance accounting and remains represented
only by the carried source result.

Final output contains ordered transfer receipts, compact nonzero melt receipts,
canonical coordinate-ordered cell stocks and a canonical global cohort table. Per
cohort closure is:

```text
globally admitted snow = final snow + cumulative melted snow + cumulative exported snow
```

Internal relocation cancels globally. Lists are immutable. The SHA-256 fingerprint uses
structured encoding and binds the version, explicit mixing/non-physical policy, freshly
evaluated source fingerprint, work cap, ordered receipts, final stocks, cohort totals and
actual operation count. Cell and cohort output order is canonical; event order remains
caller-significant.

## Bounded and atomic execution

The independent cap is 1 through 1,048,576 operations. Cohort creation, event handling,
cell reconciliation, every inner cohort withdrawal traversal, global survival/closure
scan and final stock visit are charged. The existing source evaluator retains its own
bounds. Cancellation is polled throughout replay and fingerprinting. Invalid input,
source refusal, budget exhaustion or cancellation returns no source result, receipts,
stocks, cohorts, fingerprint or exposed partial operation count.

Focused verification command:

```text
python tools/verify_s2_model.py --only S2TransportedSnowLayerHistoryTest
```

Gradle task: `verifyS2TransportedSnowLayerHistory`. The focused test uses the public
production plan types and covers an independently calculated proportional mixture, two
epochs, multi-hop relocation, unknown-age boundary input, export provenance, warm melt,
cell/global/cohort closure, synchronous observed-end counts, immutable output,
fingerprints, budgets, cancellation and invalid/reordered event input. No terrain seam,
world generation or game-state write is required.

## Verification result

On 2026-11-05 the focused verifier passed **71 checks**. Evidence:
`work/s2-model/run-r0rpxpis/results.json`. Verification found and fixed a Java
method-name collision and an endpoint-index collision between the domain boundary
and cell `(0, 0)`. The mixed-source example includes both endpoints and verifies
their independent stocks. Earlier failed compiler and model runs remain in `work`.
The initial sandbox attempt failed with `PermissionError: [WinError 5]`; the focused
verification was subsequently run outside the sandbox. No Gradle, Minecraft,
terrain-generation or deployment check was run.
