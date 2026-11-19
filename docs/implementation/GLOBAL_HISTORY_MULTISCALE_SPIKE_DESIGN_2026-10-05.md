# Global History Multiscale Spike Design (2026-10-05)

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

**Status: design only; not implemented, validated, or approved as a production executor.**
This document assigns a test-only feasibility task. It does not select v1 or v2
for native generation, promise `COMPLETE`, or change the original 1 m native
world, 8192-height, new-world-only, actual-history, source-identity, or
deterministic-budget requirements. The 512 m history grid, physical constants,
50 x 200-year clock, and limits are provisional executor choices, not new user
requirements. It authorizes no real-seed or production run or threshold
change. All production, scientific-fidelity, native-publication, and
game/runtime gates remain closed.

## Why The First Task Is An Audit

The unchanged 50-step gate still ends `UNKNOWN` near 2,000,000 stage keys in
both exact sparse-DAG candidates. This shows that the current v1/v2 execution
strategies do not fit the frozen gate; it does not prove that every exact
algorithm is impossible. A coarser mesh changes the declared discrete model.
It can discard within-cell slopes, multiple exits, sinks, and receiver changes,
even while its total solid and water inventories conserve perfectly.

`GlobalNaturalHistoryTest.reference` currently materializes a 49 x 49, 8 m
bowl for **three 1-year steps**. Its zero-rain/zero-stock outer plateau is
fixture data, not a certified boundary for 10,000 years. The existing v1
`Result` exposes completed `NodeStep` histories and signed HILLSLOPE_SOLID,
STREAM_SOLID, and final ROUTED_WATER face receipts, but not Q0/Q1 face
receipts or DIFFUSED/CUT snapshots as public records. The v2 independent
reference has a different split-stage model and must not be used as v1 truth.
There is no calibrated elevation, slope, channel-topology, or resource-detector
error allowance for a 2:1 spatial coarsening. Therefore a full coarse solver
plus a scientific pass/fail tolerance is **not yet a credible narrow task**.

### Sol's next executable task: test-only gate A

Add a fixture-only port/restriction audit under `src/test/java`; do not edit
production classes or select an executor. Stop before writing a coarse physics
runner. Its only decision is whether a single-receiver 2 x 2 aggregation is
already falsified by lost routing information or unusable boundary data.

1. Define one globally addressed 512 m fine `Source` with the existing bowl's
   `r=x*x+z*z`, rock `100+min(64,r)+.01*(x+z)` for `r<64` and `164` otherwise,
   rain `1 m/year` for `r<49` and zero otherwise, and initial sediment bulk
   thickness `.15 m` for `r<=4` **or** at `(-3,0)` and zero otherwise. Use
   the already proposed D=.03, K=2e-7, C=.001, Qmin=.001, runoff=.5, uniform
   porosity=0, and the existing 50 x 200-year v1 recipe. The added outside
   stock patch exercises a hillslope import; this is synthetic fixture data,
   not a calibrated natural-world source. Bind every fact in its fingerprint.
   Keep model parameters and clock unchanged. Use the same fine source for
   both levels; do not sample a new host field at coarse centres.
2. Request a fine account `F=[-4,5] x [-4,5]` and an aligned inner cut
   `B=[-2,3] x [-2,3]` in fine-cell keys. `B` is 3 x 3 coarse cells, with a
   one-coarse-cell interior diagnostic. Use the existing fixture allowance,
   not production-limit edits. Require a genuinely `COMPLETE` global v1
   result for every fine cell in `F` at all 50 steps, with `B` and its full
   one-cell fine-face ring inside `F`. If this fixture is not COMPLETE, or any
   required port/stage cannot be reconstructed, report the gate blocked;
   never insert zero or increase an allowance after seeing the result.
3. From that COMPLETE result, construct the dense, canonically ordered port
   table below. Require nonzero water and solid boundary examples; if the
   chosen sediment patch does not exercise HILLSLOPE_SOLID, revise the fixture
   in a separately reviewed design rather than calling absent evidence zero.
   Cross-check central states and receipts against a parametrized extension
   of the independent materialized v1 reference before treating numeric error
   as meaningful. Its finite outer rim is not the port oracle: compare only
   the interior for which the separate global result is COMPLETE, and reject
   a mismatch or an unverified outer dependency.
4. Restrict each 2 x 2 fine block to one coarse record, telescope fine local
   and face ledgers over each block/step, and report the route-loss diagnostic
   below. Check reversed request order and a translated negative-coordinate
   copy. Output test diagnostics and an explicit gate-A `REJECT` or
   `NOT_FALSIFIED`; neither is production `COMPLETE` or scientific acceptance.

If step 1's 50-step fixture or step 3's independent reference is too large or
cannot be made complete within the existing fixture allowance, the smaller
deliverable is only a failing/blocked fixture and port-coverage report. Do not
replace missing outside histories by a closed rectangular boundary. The real
seed is not a substitute for this bounded test oracle.

## Restriction And Port Contract

For fine spacing `s=512 m`, map signed fine keys to coarse keys with
`(floorDiv(x,2), floorDiv(z,2))`; coarse spacing is `2s`, area `4s^2`, and D4
face width/centre distance are both `2s`. A coarse cell's bedrock height is
the area-weighted mean of its four fine bedrock heights; sediment is the sum
of **solid cubic metres**, stored water is the sum of cubic metres, and
rainfall input is the sum of fine area-times-rate. With the fixture's common
porosity and runoff fraction, use those same values and the original D/K/C/
Qmin, so coarse surface is `mean(rock) + sum(solid)/(4s^2*(1-porosity))`.
This equals mean fine surface only for this uniform-porosity fixture. No rule
for heterogeneous porosity, erodibility, rainfall-runoff correlation, or
subgrid storage is being approved. Restrict **initial** stocks once; later
fine aggregates are observation targets, never state resets for a coarse run.

Build the port table only from a COMPLETE fine result whose account contains
both endpoints of every inspected cut face. Key it by `(step, named substage,
process, canonical fine FaceKey)` and preserve signed orientation first-to-
second. Enumerate every fine face crossing `B`, including executed zeros:

| Substage | Fine evidence | Units and use |
| --- | --- | --- |
| DIFFUSED | HILLSLOPE_SOLID `FaceTransfer` | Signed solid m^3; apply before ROUTE0. |
| ROUTE0/Q0 | `NodeStep.receiverBeforeCut` and `dischargeBeforeCut` at the sender | Signed water m^3/s; imported rate is Q0 support, not a stored-water receipt. |
| ROUTE1/Q1 | `receiverAfterCut` and `dischargeAfterCut` | Signed water m^3/s; imported rate supports Q1 after CUT, before PASS capacity. |
| PASS | STREAM_SOLID `FaceTransfer` | Signed solid m^3; import joins mobile supply before PASS export/deposition. |
| ROUTE2/Q2/WATER | ROUTED_WATER `FaceTransfer`; cross-check final receiver/Q2 times `dt*secondsPerYear` | Signed water m^3; its rate supports Q2, and the same volume enters the final water ledger once. |

For Q0/Q1/Q2, each sending fine node contributes its named discharge once on
the face to its named receiver; do not add both endpoints' discharge. Verify
the receiver is strictly downhill in that substage and that no face receives
opposing positive senders. A missing `FaceTransfer` is an executed zero only
after COMPLETE plus full account-face enumeration and reference cross-check;
missing Q0/Q1 histories, absent outside nodes, UNKNOWN, nonfinite quantities,
or unmatched identities are errors. A zero is not inferred from location on
`B` or from the source's initial terrain. Group the two aligned fine faces
per coarse boundary face, summing **signed** amounts for conservation while
also retaining separate gross inward/outward amounts for topology analysis.
Internal fine faces cancel in a coarse ledger but remain in the route audit.

For a later coarse run, the substage order is fixed: previous stock; internal
diffusion proposals and actual boundary DIFFUSED solid ports from that same
previous state, with a simultaneous conservative update; ROUTE0 and external
Q0 rate imports before Q0/CUT; ROUTE1 and external Q1 rate imports before
Q1/PASS; actual PASS solid imports before its capacity/outgoing decision;
FINAL; ROUTE2 and external Q2 rate imports before Q2/WATER, with the matching
ROUTED_WATER volume counted once in the final ledger. Exterior phase-specific
geometry, if needed for a boundary coarse route, must be restricted from
COMPLETE fine reference states at that phase and labelled **oracle ghost
data**. The public v1 `Result` lacks DIFFUSED/CUT states; obtain them from the
independent materialized reference or reconstruct them from the complete
state/receipt/local-process ledger and cross-check, never from initial host
geometry. An external outgoing port cannot be used as free supply or imposed
despite insufficient coarse stock/capacity: report the mismatch. A boundary
donor must have enough stock for its prescribed export; the coarse
internal-face limiter must account for that committed export and cannot
silently scale or clip it. Never re-inject local rainfall or fine interior
flux as an external source. This is an oracle-forced boundary scheme, so
boundary-cell accuracy cannot validate a production operator. Oracle ports
are not a production algorithm for obtaining those ports.

## Information-Loss And Error Report

At each of ROUTE0, ROUTE1, and ROUTE2 in each coarse cell and step, classify
all fine routes and gross discharge/solid flux that cross its four coarse
faces. Convert Q0/Q1 rates by the fixed step duration for this **diagnostic
only**, not as additional water receipts. Record each outward direction's
gross amount, internal fine sink storage, and receiver changes from the
previous step. A coarse D4 node can
name only one outlet or a sink. More than one positive outward direction, or
both retained sink water and outward discharge, is `UNREPRESENTABLE` by that
single-receiver state. Report its count, affected steps/cells, and fraction
of gross flow outside the largest outlet; do not cancel opposite flows first.
In gate B, for a representable cell compare the coarse receiver with the
unique fine exit and compare the exact step of each route/sink switch. This
classification can reject an *exact single-outlet* coarse topology without
implementing coarse physics. A
zero count does **not** prove that coarse slopes, capacity, or later deposits
will reproduce the fine history.

If gate A is not falsified, a separately reviewed test-only gate B may
extract/parameterize the current independent materialized v1 loop as a coarse
runner with the above ports and reference ghost geometry. It must compute its
own internal coarse faces and 50-step history; fine aggregate states may not
be fed back. Compare per-step/final mean bedrock and surface (m), total solid
and stored water (m^3), internal signed face flux by process (m^3), Q0/Q1/Q2
and slope, route/sink event steps, and any resource/detector quantities that
actually have implemented definitions. Exclude forced boundary faces from
claims of predictive flux accuracy; report their mismatch separately. Compare
the interior cell and unforced internal faces first. Piecewise-constant or
interpolated prolongation to fine observation points is only an error probe:
it cannot create missing subgrid routes/material or certify 1 m native block
columns, the 8192-height envelope, or Minecraft runtime behavior.

## Frozen Screening Criteria And Work

Gate A has hard **numerical/accounting** checks, not scientific fidelity
thresholds: no duplicate/missing stage or face identity; no nonfinite stock;
identical inventories/receipts under reversed request order, and equal
normalized numeric results after translating the source **and** keys across
negative coordinates (identifiers deliberately change); and per-step/total
solid and water residual bounded by the
existing v1 rule `1e-8 + recipe.relativeBalanceTolerance * max(1, scale)`
in cubic metres. This is the current solver's roundoff/accounting rule, not a
terrain-accuracy allowance. The independent v1 comparison uses its already
declared same-discrete-model tolerances; do not loosen them post hoc. Gate A
rejects an **exact** single-outlet 2 x 2 representation if any cell with
positive routed flow has multiple outward directions or a simultaneous
internal sink; it rejects the accounting implementation if ports are
incomplete or ledgers fail. A later approximate multichannel/subgrid model
is a different proposal requiring its own error allowance. Report every
unrepresentable event rather than hiding it behind a percentage cutoff.

There is **no predeclared scientifically justified nonzero bound** yet for
coarse-vs-fine height, slope, event time, sediment, or resource-detector error.
The production constants themselves are uncalibrated. Record absolute error,
relative error with denominator and units stated, maxima, spatial/temporal
locations, and full distributions; do not turn a convenient 1%, one block, or
one step into acceptance after seeing results. Two resolutions measure a
difference, not spatial convergence or an error bound. Scientific selection
would require independently calibrated tolerances and at least a third mesh
level plus 200/100/50-year temporal comparison before the unchanged real-seed
and adjacent-region gates can be considered.

Print separate, cumulative manifests for (a) COMPLETE fine-reference work,
(b) port extraction/restriction/diagnostics, and, only in gate B, (c) coarse
stage keys, internal face evaluations, oracle port/ghost reads, and logical
work with a stated counting rule. Include elapsed time and peak memory as
secondary measurements. Do not compare unlike work counters as equivalent,
hide oracle cost, reset at a step/tile, or claim the 2M-key/40M-work production
limits are met while the reference supplies the outside history. An eventual
production executor must fund and reconcile its own actual external ports.

**Exit:** gate A can falsify this simple coarsening or justify only a further
test-only gate B. Neither gate permits production replacement, native
publication, game/runtime acceptance, a rectangle wall, shortened history,
budget increase, or a `COMPLETE` label for the real source. All such gates
remain closed until separately evidenced and reviewed.
