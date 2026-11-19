# Final-water bounded input ownership

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Scope: M4 admission hardening of the QA causal water path. This is not an
attribution of the installed game's save OOM to this solver.

`SparseFinalHydrology.solveBoundInternal` now checks the combined long-valued
node/port/triangle/receipt/boundary structural allowance and geometry caps before
copying caller lists or serializing the frozen geometry binding. The two causal
compiler wrappers no longer make their own premature ownership copies. The
bottom-level solver alone takes ownership after admission.

Accepted inputs retain the original work charge and cancellation checkpoints,
numeric operations, physical result and fingerprints. Oversized malformed inputs
deliberately prioritize `WORK_EXHAUSTED` before incomplete/foreign evidence and
element validation, with one consumed entry unit. Null list references and
affordable null elements retain their previous NPE behavior. Caller collections
must remain stable during the synchronous call. Structural limits do not prove
a byte bound or retained-heap bound.

Regression inputs use `AbstractList` instances whose `get` and `toArray` throw.
Both scalar/reference routes refuse lengths of `Integer.MAX_VALUE`, combined
geometry/inventory exhaustion and node/triangle caps without element access.
Cancellation before admission still propagates. Wrapper tests pass lists that
fit the wrapper-only allowance but exceed the complete bottom-level allowance.

Final combined suite: exit 0, 1m34s / 23 tasks. Scalar checks 119,164; original
hydrology 168; fixed-bed wet 8,159; changed-bed rock/water 5,123; sourced rock
evolution 4,127; reconstruction work 11,743,250. Native light, asynchronous
Anvil close/reopen, packaged client RETURN/FIFO/high-Y checks also pass.
Product SHA256 independently matches both launch markers:
`b191196c3e154179f4ffa6a8dd6ad1fed0df4700b4f1dbd6f2a246ea1ddade9e`.
This is a historical internal build, not an installed package replacement.

Raw evidence: [ownership logs](../feedback/evidence/CSG-HYDROLOGY-OWNERSHIP-20261016/).
No production planner speedup, rendered flight, ServerLevel/FULL, save-lifecycle
or OOM resolution is established. M0-M7 remain partial and the target of
200-250 complete visible fresh chunks/s remains unmet/unproven.
