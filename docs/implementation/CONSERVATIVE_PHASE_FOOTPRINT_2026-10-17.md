# Correlated Finite-Pool Phase Footprints

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: isolated conditional observer; migration PARTIAL, no publication or gameplay acceptance.

## Contract

`SparseConservativePhaseFootprint` binds a conservative sediment footprint to
the exact hydraulic domain and its finite single-basin pool. Executor:
`same-stock-roof-correlated-finite-pool-slab-v1`. Domain, pool and stock-derived
geometry fingerprints must agree. No old rounded roof or old hydrology receipt
can supply approval for the new contacts.

Every slab uses the SAME implicit head bracket. Lower water pairs with upper
air; upper water pairs with lower air. Bounds across slabs share the same head
correlation identity, not independently selectable/spendable endpoint stocks.
Geometry-only queries return no source certificate. Source-bearing queries
also run the original compiled partial-source integration and require exact
substrate/sediment/open/total geometry agreement. Failure is atomic, including
late source refusal after successful geometry work. Work limits, cancellation
and caller-owned immutable result lifetimes remain explicit.

This observer does NOT resolve spatial water-source ownership, debit the pool,
certify intact rock provenance, close evolving natural hydrology, quantize mixed
voxels or authorize native publication. It still calls the original source
integrator, not the later bounded-recursion candidate.

## Verified Scope

- `verifySparseConservativePhaseFootprint`: 54 synthetic mathematical controls,
  independent cubic partial volumes, rational/irrational heads, positive thin
  water, shared anticorrelation and original input-bit admission.
- `verifyCausalConservativePhaseFootprint`: 12092 actual finite-history controls;
  same stock roof, independent full-storage parity, vertical/horizontal
  partition, shared head identity, atomic refusal and preserved old routes.
  Actual sample: 3 positive sediment-source slabs, 3 positive water slabs,
  2 slabs with uncertain water volume.
- Dedicated run exit0/19s. Broad predecessor matrix plus these tasks exit0/4m4s,
  78 actionable tasks (74 executed, 4 up-to-date).
- First broad attempt failed before tests on the sandboxed Gradle wrapper lock;
  authorized retry was offline using existing cache, with assets excluded.

Logs: [evidence index](../feedback/evidence/CSG-CONSERVATIVE-PHASE-FOOTPRINT-20261017/README.md).
These logs precede the bounded-source candidate; they are not a final-source
regression claim for subsequent edits.

## Scoped Costs And Outstanding Performance

Dedicated run: precompiled 1x1 footprint and pool, ten 1m slabs, 4 warmups,
8 alternating samples. Geometry: 0.7052-1.1275ms, about 626-627KB thread
allocation, work5044. Including original source integration: 21.2073-30.4543ms,
about 16.42-16.44MB thread allocation, work262309. Broad JVM samples were slower
(geometry0.95-1.46ms, source32.6-42.7ms); do not pool these or claim a speedup.

No upstream history, finite-head solve, native fill, lighting, FULL, client,
retained heap or complete visible chunks/s was measured here. These local
costs remain too high to extrapolate per-block production. View32/firework
flight at33.5m/s and200-250 complete interactive visible fresh chunks/s remain
unproved. Invisible ground, long-flight updates, severe frame tails and save
OOM still require actual gameplay acceptance. Installed playtest.10 unchanged.
