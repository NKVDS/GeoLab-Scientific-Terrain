# S1 Dry Bedrock Failure Contract

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

Date: 2026-10-29. Code contract for an uncalibrated engineering scenario;
no scientific validation, test outcome, installation or release acceptance is
asserted here.

## Executed Scope

`V5S1SceneGenerator`, model `v5-s1-inherited-weak-band-erosion-history-v10`, binds
`SparseDryBedrockSlopeFailure` (`sparse-dry-bedrock-slope-failure-v3`) to the
exact sparse mesh. Its identity includes the mesh fingerprint, a complete
immutable node-strength map, release policy, global controls and
explicit parameter/exterior evidence. Selecting the failure process without
its bound model is rejected.

The existing warm-rainfall epoch runs regolith production, sediment diffusion
and stream erosion. A separate `terminal-dry-debris-adjustment` epoch has zero
rainfall multiplier and selects talus relaxation plus bedrock failure. Its
one-year duration is an event label, not a measured failure/runout time.
Within each accepted substep, talus relaxes before failure and again after
sediment routing. Failure-created debris can therefore undergo subsequent
loose-debris relaxation. This is not simultaneous rain-triggered failure.

## Discrete Screen

For each ordinary mesh edge and routing-only edge, use the contemporary
surface, including sediment cover:

```text
As_i = A_i * (1 - p_i)                      [m2]
z_i = rock_i + S_i / As_i                   [m]
H = abs(z_a - z_b)                         [m]
beta = atan2(H, L)                         [radians]
theta = (beta + phi) / 2                   [radians]
Hc = 4*c/(rho*g) * sin(beta)*cos(phi)
     / (1 - cos(beta - phi))               [m]
```

`A` is control-volume area in m2; `p` is dimensionless sediment porosity;
`S` is stored sediment solid volume in m3; `rock` is bedrock elevation in m;
`L` is the edge distance in m. Cohesion `c` is Pa, density `rho` is kg/m3,
gravity `g` is m/s2, and friction angle `phi` is radians. S1 uses
`rho=2700`, `g=9.81`, `phi=35 degrees` (converted to radians).
The existing inherited lithology field supplies source-node cohesion:
granite `c=20000`, sandstone `c=10000`. These are explicit engineering
sensitivity assumptions, not measurements or a claim that all sandstone is
weaker than all granite. Only cohesion differs; native material, weathering
and incision still use the same inherited domain. Every mesh node, including
cell centres, receives a strength. Missing or foreign IDs are rejected.
The currently higher source supplies all strength parameters; receiver
strength does not enter that edge's threshold.

An edge is eligible only for positive relief, `beta > phi`, a positive
denominator, finite `Hc`, and `H >= Hc`. The higher surface is the source;
the lower adjacent node is the receiver. `H` is vertex-to-vertex relief, not
a resolved slope-face height. `theta` is recorded event metadata; the code
does not intersect that plane with a three-dimensional rock mass. This is a
Culmann-inspired threshold, not a calibrated Culmann wedge solution.

## Bounded Release

Candidates are sorted by descending relief, with link-index ties;
links are sorted by endpoint indices. S1 selects `ALL_ELIGIBLE_SOURCES`:
after each release it rebuilds candidates from contemporary stock and
geometry, including newly eligible sources. A source releases at most once
per sweep. The explicit 256-event limit is a resource bound, not a prescribed
source count. If an unused eligible source remains when it is exhausted,
the solver returns `UNKNOWN` and discards that trial rather than publishing
a truncated result. Already released sources are not repeatedly destabilized
in this sweep, so this is not a final rock-stability convergence claim.
The old homogeneous constructor retains `BOUNDED_SCENARIO` behavior for
existing callers; that policy may stop after its declared event count.

```text
d_requested = min(H * f, rock_source - naturalMinY, d_capacity) [m]
d = rock_before - rock_after                      [m]
Vrock = d * A_source                             [m3 solid]
Vcover_requested = min(S_source, d * As_source)   [m3 solid]
Vcover = 0 if adding Vcover_requested after Vrock rounds to no receiver change
         Vcover_requested otherwise             [m3 solid]
S_source_after = S_source - Vcover
S_receiver_after = S_receiver + Vrock + Vcover
```

S1 sets the dimensionless release fraction `f=0.20`. The fraction explicitly
sets the release amount; the threshold equation does not supply that volume.
The debit uses the representable bedrock elevation difference, never lowers
rock below `naturalMinY`, and requires positive finite rock volume. Existing
cover is stripped only up to the solid volume corresponding to depth `d`;
thicker cover may remain. If a positive cover amount would produce exactly
zero representable receiver credit, it remains at the source: neither a
source debit nor a transfer is recorded. This numerical retention rule is
used in both the non-reversal check and mutation. The original full-stripping
capacity bound remains conservative when less cover moves. Other invalid or
unrepresentable debits/credits still fail closed. A covered source is not
treated as bare rock and its cover is not duplicated at the receiver.

The capacity bound solves the remaining source-to-receiver surface gap,
including both source lowering and porous receiver storage:

```text
C = S_source / As_source                            [m]
r = A_source / As_receiver                          [dimensionless]
q = As_source / As_receiver                         [dimensionless]
gap(d) = H - d*(1+r)
         - min(S_source, d*As_source)*(1/As_source + 1/As_receiver) [m]
d_covered = H / (2+r+q)                             [m]
d_capacity = d_covered                    if d_covered <= C
             (H-C-S_source/As_receiver)/(1+r) otherwise [m]
```

The first branch retains some cover; the second exhausts it. This prevents
the ideal arithmetic release from reversing the two graph-node surfaces.
The code also computes the actual rounded bedrock debit, cover removal and
receiver credits before mutation and checks `sourceSurface >= receiverSurface`.
If rounding crosses the bound, a search of at most 64 iterations, each charged
to the work budget, retains a non-reversing lower bound. No positive
representable release or a nonfinite capacity/surface causes an arithmetic
failure rather than publishing a partial event.

## Accounts And Failure Handling

`BEDROCK_SLOPE_FAILURE` books `Vrock` from source rock to receiver sediment
and adds it to detached-bedrock totals. A separate `HILLSLOPE` transfer books
`Vcover` between sediment stores; it does not add detached rock. Thus a
`HILLSLOPE` ledger entry can represent stripped cover as well as diffusion;
both contribute to the cumulative hillslope-transferred account. Disabling
diffusion alone does not disable failure-induced cover transport.
Subsequent `TALUS` entries may move the same solids again; summed movements
are not unique supplied volume. Receiver bulk thickness follows its own area
and porosity. Water/mobile sediment are not directly added by this operator.

Dry release only follows internal links; it does not cross exterior ports.
This closed gravity boundary is an explicit engineering assumption, separate
from fluvial import/export. C1 code reconstructs rock cuts and sediment
transfers and compares the aggregate solid balance; that is an implemented
check, not a claim that this document has run it or established validity.

The operator rejects nonfinite, negative or unrepresentable stock changes.
Debit/credit checks allow at most eight ULPs at the inventory scale. It runs
on a copied split-step trial; only accepted state and transfers are committed.
Work, state and talus limits still apply. Event-budget exhaustion maps to
`STEP_EXHAUSTED`. A failed trial must not leave an
accepted partial release. `releaseDryFailure` catches arithmetic failures as
`TIME_STEP_UNRESOLVED`; the solver returns `UNKNOWN` with the last accepted
state and discards the failed trial and its transfers.

## Developer And Player Limits

The intended visible effect is a locally lowered rock source and added loose
debris at a connected lower node, then discrete talus redistribution. There
is no trajectory, momentum, impact, fragmentation, pore pressure, dynamic
runout, progressive fracture or calibrated recurrence model. Graph spacing,
control-volume areas, routing-only connectivity, sorting and the release
budget affect the result. Talus graph stability does not establish continuous
slope stability, exhaustion of bedrock failures or a complete debris cone.
The capacity bound establishes only graph-node non-reversal for that local
release. It does not establish physical runout capacity, debris containment,
calibrated deposition geometry or final rock stability.

S1 still starts from an inherited ice-free valley; this process does not
explain the valley's origin. The outer playable analytic terrain continuation
is not evolved by this sparse failure model. A local scarp/debris change is
not evidence of a physically complete mountain, valley or cone. Parameters,
release fraction and exterior closure remain uncalibrated engineering inputs.
