# Exact Final-Water Volume Probe Optimization

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

## Scope And Semantics

`SparseFinalHydrology.Solver.volume()` no longer constructs three `Point`s,
input/output lists and clipped polygons for every triangle/head trial during
hypsometry inversion. The eight wet-vertex masks select scalar fan integrals.
Intersection evaluation retains the reference C->A->B->C traversal, identical
floating-point expressions and ordered `volume +=` operations, including
initial positive zero. Finite-input/intersection/output guards remain.
The internal scalar kernel consumes already validated geometry; it does not
replace the public reference's counter-clockwise input validation.

Published shoreline polygons and their final storage integration still use
the independent original `clip`/`polygonVolume` implementation. No retained
geometry cache, mutable shared scratch, physical tolerance, water routing,
receipt stock, work checkpoint or scientific identity change was introduced.
The package-private polygon-reference solve selects only the repeated volume
probe implementation; all other stages are shared. Analytic sorted-height
oracles in existing causal-water tests remain independent of both probes.

Current main-source callers are the QA-only causal wet and rock/water
compilers. This is a migration-kernel improvement, not evidence of a deployed
legacy cold-planner speedup or a live-world fix.

## Verification

`verifySparseFinalHydrologyScalar` passes **119,124** checks:

- Eight clipping masks; translated world-limit coordinates; signed zero,
  subnormal heights, exact/ULP contacts, cyclic input permutations;
  100,000 deterministic randomized triangles; nonfinite/overflow refusal.
- Complete polygon-reference versus scalar solve fingerprints, raw physical
  ledgers, lakes, exports, shoreline polygons, query values, work and failure
  semantics; retained inventory, new receipts, finite containment, supported
  export, partial/merged/ambiguous basins, source replay and exact budgets.
- Early/mid cancellation and clean retry; measured checksum bit parity.

First focused suite passes exit 0, 28s, including existing hydrology, fixed-bed
water, sourced erosion, changed-bed water and 11,743,250 reconstruction-work
checks. The first complete-solve benchmark failed its positive-completion
precondition with an excessive 200m3 fixture; no cost from that run is used.
The corrected fixture uses independently tested finite two-lobe receipts
(1m3 left, 0.3m3 right), without relaxing physical predicates or limits.
Both passing and failed raw logs are retained.

Final same-source suite passes exit 0, **1m33s / 20 tasks**: scalar parity,
fixed-bed water (8,158), changed-bed water (5,122), detached native sections,
chunks, native synchronous/threaded light and asynchronous Anvil close/reopen,
plus packaged client RETURN/FIFO/high-Y fixtures. The FML harness exits before
world creation; client-class fixtures open no graphical game.

Independent artifact SHA256 matches BOTH FML and client-class launch markers:
`d6e51ce678561c808f3df4c0fa76d06b62c44e9ca347352a3de5ade057e1629d`.
New compilers are packaged; isolated QA/test classes are absent. This internal
`.10` artifact does not replace the installed immutable `.10`.

## Controlled Cost Evidence

Each pair executes the reference and candidate on identical prebuilt inputs;
measured order alternates. Thread allocation comes from `ThreadMXBean` and is
not retained heap. Raw timing/bytes arrays are in the final retry log.

| Measurement | Reference median | Scalar median | Relative change |
| --- | --- | --- | --- |
| 200,000 triangle/head queries; 4 warmup + 8 measured pairs | 7.16785ms | 2.01525ms | 71.88% less time; 3.56x kernel rate |
| Query-thread allocation | 39,387,392 bytes | 0 measured bytes | Probe allocations eliminated in this fixture |
| 64 full final-water solves; 8 triangles, 627 work/solve; 6 warmup + 8 measured pairs | 5.73365ms | 4.4175ms | 22.95% less time |
| Full-solve thread allocation | 21,376,584 bytes | 13,398,528 bytes | 37.32% lower |

Full-solve costs include input ownership, topology, solve, result/polygon
construction and fingerprints, but exclude upstream geological planning,
erosion, native realization/light/FULL/save/client. This tiny finite laboratory
fixture is not an extrapolation to large natural basins or Minecraft chunks/s.
The same native run's legacy cold-halo diagnostic is still **8927.3082ms**;
the prior 8900.2449ms/9580.2349ms observations are separate runs, not a controlled
improvement. Native assembly absolute times also vary between runs; retain
paired comparisons rather than pooling epochs or selecting a fastest value.

M0-M7 remain partial. Natural exterior/receiver/cross-domain closure,
weathering/grain/transient coupling/refinement, wet/cover native quantization,
saved scientific identity, real ServerLevel/FULL/world reopen and rendered
flight/lifecycle/retained-heap gates remain open. **200-250 complete visible
fresh chunks/s remains unmet/unproven.**

Raw evidence (including the prior metered reconstruction suite):
[CSG-HYDROLOGY-SCALAR-20261016](../feedback/evidence/CSG-HYDROLOGY-SCALAR-20261016/).
No deployment, player-save/launcher/JVM edit, asset download, heap/pool increase,
commit or push.
