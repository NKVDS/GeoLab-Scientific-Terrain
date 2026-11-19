# Reusing already-computed source-series integrals

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: explicit experimental observer only; NOT selected by the causal joint
query, production world generation or saved physical models. No new player JAR.

## Change and admission

The positive-minimum-height source-series remainder already evaluates the next
product integral. An invocation-local immutable `Bound` retains that value for
the next iteration, avoiding a second identical integration. No coefficients,
polynomial scratch arrays, footprint owners or global cache are retained.
Zero-minimum cases do not perform extra integration just to populate this slot.
Coefficient recurrence, order, directed endpoints and physical inputs remain
unchanged. Performed logical work decreases; the skipped operation is not charged
as though it ran. Distinct `REUSED_SCALED_SHARED_QUERY` identifies changed
numerical admission and possible refusal positions. Existing observers/defaults
remain available and unchanged.

## Evidence

Directory: `../feedback/evidence/CSG-REUSED-SOURCE-INTEGRALS-20261018/`.
`focused.log`: exit0, 1m36s, seven actionable tasks (five executed,two up-to-date).
Kernel568, shared actual-history3,045 and current joint3,732 checks pass.
All876 frozen source/config hashes were reread after completion, BEFORE the
subsequent cut-rock epoch's source edits: zero drift. Log SHA256:
`2f414194f546d44f71f7a320484fca81b87c5132ae5026e14d9cf2baa2514b6c`.

Coverage includes complete canonical endpoints, unchanged stopping boundaries,
immutable/mutable ping-pong polynomial storage, zero/pinched height, exact and
one-short own allowances, cancellation/retry, concurrent observations, and
complete actual finite-history physical receipt equality (normalizing only the
admitted observer provenance). No scientific precision or physical oracle was
relaxed. This epoch has focused verification, NOT its own full100-task sweep.

## Larger-support cost and decision

Same JVM, four warmups/eight rotating samples per mode;96x96m support with a
partial-height slab; footprint/source preparation INCLUDED, history precompiled.

| Mode | Median ms | Median cumulative thread bytes | Logical work |
| --- | ---: | ---: | ---: |
| Unscaled shared | 499.47095 | 237,158,944 | 2,477,832 |
| Scaled shared | 498.93240 | 235,771,680 | 2,469,828 |
| Reused scaled shared | 495.82710 | 235,690,648 | 2,466,624 |

Incremental reuse reduces median time by0.6224%, cumulative allocation by0.0344%
and logical work by0.1297% against scaled shared in this fixture. Timing samples
overlap; these data do NOT establish a meaningful runtime speedup. Retain as an
explicit experiment; do not promote it to the joint query merely to advance an
executor version. Roughly0.5s and236MB allocated per observation remain expensive.
This does not invalidate the separate smaller four-cell scaled-series result;
it limits generalization of that result to larger scientific demands.

The laboratory exterior is prescribed, not naturally closed. Finite water solve,
native/light/FULL/client/save/reopen and retained heap are excluded. Allocated
bytes are not retained memory. Complete visible chunks/s remains UNMEASURED;
200-250/s and the full causal migration remain unmet.
