# S2 Ice Erosion Ledger

> **S2 阶段档案（2026-11-13 对齐说明）**：本文为 S2 演进切片，凡与 **[V5 总纲](README.md)** 冲突之处，均以总纲为准。

`S2IceErosionLedger` is a bounded, uncalibrated diagnostic over an explicitly
supplied grounded section. It does not change terrain, connect to world generation,
infer ice coverage, calibrate erosion, or place sediment geographically.

Inputs are a `S2IceSectionMesh.MeshPlan`, its exact `S2IceSectionFlow.Plan` and
`COMPLETE` result, finite nonnegative erodible rock inventory (m3) for every bed
edge, explicit erosion coefficient (m per (m/s) per year), duration (years),
deposition/export fractions summing to one (absolute tolerance 1e-12), and evidence.
The volume convention is one metre of along-flow width, not the whole glacier.

For each actual bed edge, the ledger computes its Euclidean length, averages
the endpoint along-flow speeds, and requests
`coefficient * mean speed * duration * bed length` cubic metres. It caps detachment
at that edge's inventory; stock cannot transfer between edges. Missing inventory
is rejected; a request exceeding supplied inventory is capped rather than rejected.
All detached rock is partitioned into deposition and export. Deposition is computed
from its fraction; export is the remainder to retain closure under floating point.

`SolidBalance` reports initial, detached, deposited, exported and remaining stock.
Initial equals detached plus remaining; detached equals deposited plus exported,
within floating-point summation precision. Per-edge balances retain requested and
capped volumes. SHA-256 binds all mesh/flow inputs, parameters, evidence and output.

`LedgerInput` explicitly binds mesh, flow plan, flow result, erosion inputs and
flow evidence. The existing flow result has no source identity field: callers must
retain their pairing provenance. The ledger does not rerun or authenticate the solve.
Output records the supplied geometry fingerprint and a speed digest: these identify
the provided inputs, not independent proof of their scientific validity. The ledger
checks unique real boundary bed edges and honors cancellation without partial results.
Negative/nonfinite parameters or speeds, mismatched dimensions/geometry, incomplete
results, and nonfinite intermediate products/totals are rejected.

Run the single dedicated pure-Java check:

```text
python tools/verify_s2_model.py --only S2IceErosionLedgerTest
```

The Gradle `verifyS2IceErosionLedger` task is also attached to `check`. These checks
do not launch Minecraft and establish no field calibration or gameplay result.
