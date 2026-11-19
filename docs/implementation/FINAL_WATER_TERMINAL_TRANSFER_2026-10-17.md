# Atomic terminal finite-water transfer

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: P2/P3 implementation increment, not overall migration acceptance.
Executor: `SparseFinalWaterTransfer.VERSION = sparse-final-terminal-water-transfer-v1`.
Scope: one donor, all of its actual final exports, one independent terminal
receiver, exact adjacent PL interfaces. No production/default route is changed.

## Binding and ownership

- `Parent.of(NaturalSparseParentPlan.Result)` takes the actual retained shared
  `Identity` and source fingerprint. Seed, model, recipe, geological host and
  approval epoch must agree. Region-specific parent/boundary IDs remain distinct.
  The same epoch sequence, physical integration policy and stage are required;
  different remaining-work reservations do not describe different physics.
- `NaturalSparseParentPlan.Result` now retains these two immutable provenance
  values. Its existing fingerprint formula, numerical operators, domain and
  legacy budget policy are unchanged. No recipe-reconstruction or world-load
  authority is added. Direct `Parent` construction has the same caller-owned
  authoritative binding obligation as `SparseFinalHydrology.solveBound`.
- Reject history continuation, inherited water and actual historical water
  imports/exports. This version consumes independent finite rainfall histories;
  it cannot silently repurpose their already-exported stock.
- AABB separation establishes disjoint positive-area supports, not natural
  catchment closure. Before any publication, each outlet must match an actual
  receiver exterior triangle edge, exact final endpoint elevations and its
  opposite receiving vertex. The third vertex must be below both seam endpoints.
  Thus the directly downhill connector is on the actual receiver PL triangle;
  a gap or seam-height mismatch is not accepted as an implied conduit.
- Donor and receiver `solveBound` calls independently verify their exact
  mesh/plan/execution/frozen bindings. No caller-supplied transfer quantity or
  extra receipt is accepted. Every actual export needs one route, duplicate
  port allocations refuse, and all actual export volume is delivered once.
- Source accounts bind the actual donor water result and port, not the receiver.
  Receipt IDs retain source-port lexical order so digest ordering cannot change
  FP accumulation of several exports. Receiver receipts bind its exact parent,
  geometry, node, actual finite quantity and donor execution result.
- Receiver export is unresolved rather than discarded. The physical component
  must expand before supporting another downstream receiver or a dependency ring.
- A single fixed allowance covers transfer inventories, both water solves,
  geometric seam checks and backwater checks. Size/cap admission precedes
  external list copies. Cancellation propagates; no partial program survives.
  This is structural work accounting, not retained-byte/heap certification.
- A completed detached `Program` retains two immutable water results, transfer
  records, shared identity/source strings and one combined ledger. No meshes,
  history arrays, sources, declaration callbacks or solver scratch are retained.

## Fixed downstream datum and backwater

The port datum must equal the receiving final-bed node, not a sampled initial
height or caller-selected head. The receiving pond cannot invalidate that datum.
Checking its approximate bisection head alone would be insufficient near the
threshold. For every present receiver lake, integrate water at the minimum
declared port datum over its already-wet triangles using the polygon reference
integral. This is a storage lower bound for that lake reaching the datum.
Require that lower bound minus **all** receiver finite input exceed the original
volume tolerance, and require the computed lake head below the datum.

This is intentionally conservative for multiple disconnected lakes. Failure
means `BACKWATER_UNRESOLVED`, not proof of an unphysical terrain candidate. It is
a finite PL numerical check using existing volume tolerances, not an interval
arithmetic theorem. It runs for declared routes even when the donor has no actual
overflow; otherwise receiver rainfall could invalidate the connector unnoticed.
Near-threshold, pooled, multi-receiver and transient backwater need a joint solve.

## Evidence and failure history

Initial failing log: `causal-final-water-transfer-20261016.log`. The fixture used
the same local centre node ID inside the donor and as its outside endpoint;
the existing Mesh ownership guard correctly refused it. Donor centre IDs were
renamed, not the guard relaxed.

Second failing log: `causal-final-water-transfer-fixture-20261017.log`. The fixture
mistakenly assumed a 10.666...m3 source capacity. For the four-triangle, 4m2
square pyramid, the exact 4m spill capacity is **16/3m3**, so that input correctly
overflowed the small unwalled receiver. The positive input was corrected to
`16/3 + .001`; excessive-inflow negative controls remain. No solver threshold,
boundary gate or declared scientific tolerance was relaxed.

Passing incremental logs:

- `causal-final-water-transfer-inventory-20261017.log`: 56 checks.
- `causal-final-water-transfer-seam-20261017.log`: 70 checks.
- `causal-final-water-transfer-parent-20261017.log`: 81 transfer checks and
  2,897 existing parent checks, exit 0 / 28s. Actual global parent compilation,
  distinct region contexts and `Parent.of` are exercised, not just hand-built
  serialization records. Explicit laboratory history boundaries remain.

The analytic source capacity, polygon-reference full-field storage sum, finite
supply sweep, no-source case, stale datum/endpoint, missing/duplicate route,
overlap/gap/seam mismatch, foreign source/seed/epoch, receiver export/backwater,
unknown donor/receiver, unreadable oversized lists, exact/insufficient budgets,
early/late cancellation and deterministic retry form the regression matrix.
Raw logs are archived under
`../feedback/evidence/CSG-TERMINAL-TRANSFER-20261017/`.

## Terminal verification

- First combined run `causal-final-water-transfer-final-20261017.log` completed
  exit 0 / 3m10s / 16 Gradle tasks. This includes seven legacy numerical pairs.
  Its 113-check transfer binary predates the final detached-identity and
  zero-overflow backwater hardening; it is not counted as the final binary test.
- Final current-source run `causal-final-water-transfer-verified-20261017.log`
  completed exit 0 / 32s / 16 tasks. Transfer 120; final hydrology 168; scalar
  parity/ownership 119,164; actual parent 2,897; causal wet 8,594; changed-bed
  rock/water 5,132; sourced rock evolution 4,127; reconstruction work
  11,743,250; architecture 85; work graph 70; dry dense oracle 2,179,173.
  Total reported assertions: 14,062,780, plus the cancellation task's checks.
  These are focused numerical/ownership tests, not game throughput evidence.
- Positive hand-built fixture: actual transfer `0.001000000000000334m3`, final
  combined storage `5.334333333326688m3`; input `16/3 + .001m3`. The actual
  `NaturalSparseParentPlan` integration independently passes the same finite
  ledger/storage obligations on two 3x3-cell parents with different parent IDs.
- Both runs use cached dependencies and `--offline`, `-x downloadAssets`,
  `-x createMinecraftArtifacts`. No new native/renderer/FULL/save lifecycle test
  or complete visible-chunk benchmark is claimed. `git diff --check` passes.

Final source SHA256, not an installed-artifact hash:

| Source | SHA256 |
| --- | --- |
| `SparseFinalWaterTransfer.java` | `d742f27272c6822de08355454ae2eb277660c6f45bf09b53dd6803419047047f` |
| `SparseFinalWaterTransferTest.java` | `ef269980d99f7c70aab8ffd7837449c67e7ef7c92362106b41eac161c51257e5` |
| `NaturalSparseParentPlan.java` | `94d3b49d21afebdf0c674dd731c7729630ac47c3b6b907349e52a54c5c93beeb` |

## Remaining obligations

- This produces a closed **two-domain final finite inventory** for admitted
  inputs. It does not prove natural whole-history divides, upstream support,
  exterior diffusion/sediment exchange, infiltration, evaporation or river flow.
- Laboratory climate/boundary declarations are explicit fixtures. Turning off
  rainfall outside a rectangle is not a generic natural-boundary algorithm.
- Anti-replay here is within one atomic component. There is no world-wide or
  persistent stock registry and no authority to compose separately compiled
  components that consume the same donor. Publication remains unauthorized.
- Existing per-output causal declarations still need a canonical shared
  physical-component recipe before general geological cross-domain assembly.
  The source metadata added here does not make those distinct recipes equal.
- Geological grain/weathering/transient feedback/refinement, wet native
  quantization, actual ServerLevel/FULL/FEATURES/world reopen/player edits,
  rendered sustained flight, retained-heap/save-OOM and M0-M7 acceptance remain.
- No full-generation performance improvement has been measured here. Kernel
  cost diagnostics exclude upstream planning/native/light/FULL/client. The
  200-250 complete visible fresh chunks/s goal remains unmet/unproven. No
  installed JAR, player save, launcher/JVM settings or asset download changed.

Related: [migration register](CAUSAL_MIGRATION_LEDGER_2026-10-15.md),
[unwalled final containment](FINAL_WATER_UNWALLED_BED_2026-10-16.md),
[architecture and acceptance gates](../design/CAUSAL_SCIENTIFIC_GENERATION_ARCHITECTURE_2026-10-15.md).
