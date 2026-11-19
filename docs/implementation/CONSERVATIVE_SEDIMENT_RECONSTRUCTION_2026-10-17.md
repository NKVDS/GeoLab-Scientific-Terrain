# Inventory-Based Exact Sediment Reconstruction

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-17, Asia/Shanghai. Explicit detached new scientific reconstruction,
NOT an equivalent optimization or production activation.
[Predecessor finding](SOURCE_STOCK_PROJECTION_2026-10-17.md).
[Source/log evidence](../feedback/evidence/CSG-CONSERVATIVE-SEDIMENT-20261017/README.md).

## Definition And Compatibility Boundary

`SparseConservativeSedimentStratigraphy` defines
`inventory-basis-exact-porosity-sediment-wedges-v1`, executor
`original-stock-support-exact-contacts-input-bound-v1`. Original immutable
stock-trace components, material identities, coeval chronology and porosity
are inputs. No inventory is scaled, pruned, clamped or replaced by an integral
of the OLD projected field. Original CCW PL nodal basis areas are integrated
exactly using the same bounded support kernel as the historical projection
audit. With original nodal source stocks `S_is`, `M_is`, porosity `p_i`,
original nodal hat function `phi_i`, and `B_i = integral(phi_i dA)`:

```text
source solid areal field: s_s(x) = sum_i(phi_i(x) * S_is / B_i)
source mass areal field:  m_s(x) = sum_i(phi_i(x) * M_is / B_i)
event nodal bulk:         V_i   = sum_s(S_is) / (1 - p_i)
event nodal thickness:    h_i   = V_i / B_i
event bulk field:         h(x)  = sum_i(phi_i(x) * h_i)
event lower contact:     bed(x) + sum(earlier exact event thickness fields)
partial-volume source:   integral_footprint(s_s(x) * clipped_h(x)/h(x) dA)
```

The zero-height case is admitted only with zero source solid/mass. All inputs,
products, divisions, contacts, whole-support stock and pore totals are exact
rationals of the supplied finite binary values. Tiny positive layers retain
positive thickness even when no distinct absolute binary64 top exists.

This is a NEW conservative finite-volume-to-PL reconstruction law: integral-
one basis functions distribute the original inventory from the outset. It is
not post-hoc normalization of old output, and it is NOT numerically equivalent
to `fl(S/declaredArea)` followed by a separately rounded thickness. Consequently
it has its own model/executor/fingerprint and cannot inherit the old phase or
water geometry approval. The phase-reuse flag concerns the old sediment roof,
not the explicitly shared original bed. Old APIs, recipes, saved executors and numerical
results remain executable and unchanged; no default dispatch consumes this API.

## What Is Proved Locally

For EVERY original node/event/source, integrating `S_is/B_i` and `M_is/B_i`
over its original basis gives the ORIGINAL `S_is`, `M_is` exactly. Event bulk
integrates to `sum_i V_i`, with solid plus pores exactly equal to bulk.
At a positive-height point, the implied porosity is
`sum_i(phi_i*h_i*p_i) / sum_i(phi_i*h_i)`: a nonnegative height-weighted mixture,
not a substituted whole-column mean density/porosity. Scientific suitability
of the inherited equal-mobility/coeval sediment process remains separate.

Source grain-density multiplication already contains binary input rounding.
`inputDensityResidualKg = originalMass - originalSolid * originalGrainDensity`
is retained for each source, NOT erased, declared zero or credited as material.
The new representation conserves supplied solid and mass separately; it does
not retroactively prove exact constitutive closure of the accepted solver.

Per-node historical-source-top and executed-surface differences remain signed
exact records. No old final-water level, phase plan, stock debit or native
allocation can be reused merely because these differences are small.

## Executable APIs And Ownership

`CausalRockComponentCompiler.Program.conservativeSedimentReconstruction`
requires the selected stock AND spatial capability; absent/foreign input
refuses without legacy/zero fallback. `Program.slice` integrates a requested
rectangle/slab using the existing proven exact clipping/positive-moment kernel.
It returns exact bulk/event geometry and independent solid/mass enclosures.
Every source is validated before vertical-empty dispatch; rational/source/
candidate/layer/work limits and cancellation withhold the entire result.

Node/source/porosity/contact and material checks, exact basis preparation,
construction and final ownership share ONE total compile allowance. Query
scratch is invocation-local. Column/layer/source output is immutable. The
program retains immutable original indexed geometry and its new exact columns,
not the stock program, old spatial program, solver, parent execution or scratch.
Production byte admission, retained-memory and unload lifecycle remain open.

Fingerprint binds MODEL + EXECUTOR + historical spatial owner + original stock
owner + original field owner. Those immutable owners already bind ALL inputs
used to derive exact columns, including source/porosity/bed/chronology/geometry
and historical contacts used by the difference records. No required identity
input is discarded to pretend independence. This avoids a second decimal text
serialization of every derived rational; it is not a public-output hash.

The initial experimental implementation unnecessarily constructed the complete
OLD projection audit first. The final implementation directly validates its
own original stock inputs and reuses only the exact geometric basis kernel.
The old audit still independently executes with identical balances and logical
work, and retains its genuine nonconservative result. New data are not smuggled
into its old receipts or hashes.

## Evidence Scope

- Actual three-epoch finite laboratory:85 nodes,2237 source entries,364 event
  sources; all original solid/mass stocks preserved.12 positive layers are
  below absolute binary64 contact resolution.83 node source tops change;
  maximum old-source-top difference~1.718e-16m, maximum executed-surface
  difference~1.13348e-13m. These are representation differences, not evidence
  for visible terrain defects, performance stalls or OOM causality.
- Independent full-support original-PL integration equals exact derived bulk
  and encloses EVERY original event/source solid and mass account. The actual
  ten-cell window has two positive cells; exact bulk partitions its parent,
  and per-event/source solid/mass enclosures overlap independent parent bounds.
  This is not a canonical global debit or a native quantization receipt.
- Separate reflected mathematical controls: constant contacts, independently
  integrated partial-volume sources, variable nodal porosity, a nonintegral
  rectangle clipping both triangles, positive subnormal contacts and bounded
  refusal. Synthetic data are NOT accepted natural-history evidence.
- FORMAT5 inputs reconstruct the COMPLETE new model's columns/identities and
  three positive partial-height queries in independent writer/reader JVMs.
  Selection is an EXPLICIT test/API invocation after decoding, NOT a newly
  persisted executor choice. `conservative_saved_selection=false` and
  `saved_activation=false`; archive formats are unchanged.
- Exact/one-short work, structural caps, foreign/absent source capability,
  early/mid/late cancellation, deterministic retry, concurrency, immutable
  ownership and late material conflict refusal are covered. A test wrongly
  assumed the actual sample exceeded128 bits; the real refusal control uses
  retained subnormal input, without altering production formulas or budgets.

## Performance And Remaining Gates

The evidence manifest records raw final-source arrays and scope. Initial
audit-backed/decimal-output compiler allocation was~131.94MB; the direct
input-bound compiler allocates~16.64MB on the actual fixture. These are separate
source epochs, NOT a paired production/game-throughput speedup experiment.
No native/client/default deployment or retained-heap conclusion follows.
The partial-height query still allocates megabytes; do not extrapolate its
inverse latency into complete chunks/s. Per-triangle source/contact preparation
still repeats across footprints and is a concrete next optimization target.

Final frozen-source broad regression:exit0/2m31s/68 Gradle tasks,16,667 new
representation checks plus the complete predecessor67-task matrix. Current
same-JVM4 warmups/8 samples:compile median11.30335ms/16,641,144 thread bytes,
work97,086; one1x1x10 positive query median2.3918ms/2,831,792 bytes,work26,154.
Upstream evolution, native/light/FULL/client and retained heap are excluded.

Before publication: compile the SAME exact source contacts into joint phase
geometry; reconcile changed final-bed water/exterior dependencies; persist
explicit selected model/executor identity; establish canonical source ownership
and nonduplicated coherent native allocation/quantization/residual policy;
finish grain/weathering/refinement and byte-bounded lifecycle. Exact local
inventory reconstruction does not supply any of those missing capabilities.

`naturalPhysicalClosureProved`, `globalStockSpent`,
`nativeRepresentationResolved`, `publicationAuthorized` remain false. M0-M7
and the full migration remain PARTIAL/ACTIVE. Actual ServerLevel/FULL/render/
reopen/long-flight/update/save-OOM and view32/33.5m/s/200-250 complete interactive
visible fresh chunks/s remain unproved/unmet. No assets downloaded, product JAR
rebuilt/replaced, player saves edited, JVM/heap/pool/launcher/defaults changed,
desktop controlled, new subagents spawned, commits made or remote writes made.
