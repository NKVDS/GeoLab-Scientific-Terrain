# Remote source checkpoint: 2026-10-19（历史交接）

> 2026-10-23：新生成开发已改为[V5 重写路线](../v5/README.md)。本交接保留原源码状态、实验和同步证据；其中旧的继续迁移/修补安排不再作为 V5 新工作要求。V5 本轮仅完成设计文档，尚未实施。

This checkpoint publishes the previously uncommitted development tree from
`build/v4-fixes`, based on `812a47c`. The outer checkout's `main` at `5d52674`
is an older snapshot, not the current implementation. Local caches, worlds,
distribution ZIPs, temporary files, Python bytecode and raw profiling logs,
JFR recordings and stack tables are not part of this source checkpoint.
Existing local files are preserved. Compact evidence and implementation records
are included; excluded raw evidence may remain available only on this machine.

## Current implementation and evidence boundary

Read `docs/design/CAUSAL_SCIENTIFIC_GENERATION_ARCHITECTURE_2026-10-15.md`,
`docs/implementation/CAUSAL_MIGRATION_LEDGER_2026-10-15.md` and
`docs/implementation/OCCUPIED_ROCK_SOURCE_INTERSECTION_2026-10-18.md`.
M0-M7 remain PARTIAL. The new selected causal program has model and detached
native-storage evidence, but production fill still uses the old V4 heightfield
bridge. Mixed native allocation, natural cross-domain closure, complete world
integration and client acceptance remain open. Historical test counts and
timings are not fresh validation of this checkpoint. No installed JAR, player
save, launcher configuration or engine safety gate is changed by this sync.

## External proposal read

Issue: https://github.com/NKVDS/GeoLab-Scientific-Terrain/issues/1

The two proposal files are preserved on
`docs/generation-checker-architecture-20261018` at `6d8495b`:

- `docs/proposals/GENERATION_CHECKER_ARCHITECTURE_2026-10-18.md`
- `docs/proposals/GENERATION_METHOD_AND_COST_MODEL_2026-10-18.md`

Their specific code mappings describe the historical October 6 tree, not this
October 18 development tree. Do not migrate the new architecture back to old
classes on that basis. The useful next step is to trace one actual production
failure, identify its responsible stage and fix the smallest causal gap. Keep
required UNKNOWN evidence blocking; do not weaken science or runtime safety.
Joint feasibility belongs in construction, with independent checks scoped to
the relevant object and due stage, bounded repairs and coherent accounting.
Measure total cost and accepted actual features, not only individual verifier
counts, local timings or interface migrations. A functional claim requires the
same candidate to reach approved output, actual blocks and same-package reopen.

This sync reads and records the proposal; it does not implement it, close Issue
#1, rerun the historical verification matrix or claim game acceptance.
