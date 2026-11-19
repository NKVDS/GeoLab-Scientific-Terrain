# Component-local conservative stock ownership

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: explicit selected-program API; focused ownership/archive/restart QA
and final frozen102-verifier matrix plus original diagnostic pass.
M0-M7 remain PARTIAL; goal ACTIVE.
No installed JAR, player save, launcher, JVM, worker or default-model changes.

## Actual connection

`CausalJointCapabilityCompiler.Program.createSedimentOwnershipSession(limits)`
opens `SparseConservativeStockOwnership.Session` against the ACTUAL selected
conservative stock-roof program. It does not substitute historical projected
strata, nor does it retain that upstream program or its solvers. Model:
`component-stock-disjoint-window-linear-ownership-v1`.

The catalog traverses ALL original nodal stock layers, groups by
`(firstAcceptedTransfer, sourceId)`, verifies full event/material identity,
preserves exact solid/mass and inherited input-density residual, and checks
whole-component solid/mass totals. This preparation is not demand-window-only.
The mutable session retains the detached catalog, limits, a private issuer tag
and ONE immutable state. Read snapshots contain no session/program/solver.

`claim` accepts only privately constructed
`SparseConservativeSourcePartition.Partition`. Its parent receipt binds the
selected source-program fingerprint and canonical integer unit footprint.
Vertical support is implicit half-open `[firstY,firstY+count)`; every claim is
therefore a physical spatial parcel, not caller-supplied source numbers.

## Conservation, not endpoint credits

For source k, exact catalog stock S_k and source partition common enclosures I:

```text
rawAssigned_k = sum(I_k for every accepted disjoint window)
assigned_k   = rawAssigned_k intersect [0, S_k]
remaining_k  = [S_k - assigned_k.upper, S_k - assigned_k.lower]
```

Raw bounds remain observable. Negative lower bounds, reversed bounds or
`rawAssigned.lower > S_k` refuse the entire mutation. The upper intersection
uses the original source's proved finite support and disjoint subsets; it is
not a policy to choose one endpoint as material credit. Solid and mass are
reconciled independently with their original stock, not recomputed using one
default density. Assigned and complement remain anticorrelated observations;
endpoints are NOT independently spendable. No integer/native credit is issued.

## Linear lifecycle

- Exact-window retry returns the SAME claim object, even with a different
  valid observer/accuracy. It preserves the original evidence and does not
  silently refine it. Explicit release/reclaim can bind refined evidence.
- Partial overlap, including an alternative subdivision, refuses; adjacent
  windows and different columns can coexist. Canonical sorted windows make
  physical snapshot identity independent of arrival order for the same proofs.
- Issuer tags separate release authority from physical fingerprints. A stale,
  repeated or foreign-session release cannot free inventory. Reclaim preserves
  physical identity for the same proof but creates a new linear handle.
- `claim/release/close` serialize mutations. All checks, rational operations,
  next-state construction and result ownership occur before the final
  cancellation checkpoint and atomic state assignment.
- Assignment is the linearization point. `PlanningCancellation.run` performs
  another checkpoint AFTER the method returns: cancellation there is a lost
  postcommit reply, NOT rollback. Snapshot + idempotent retry recover a claim;
  stale-release detection/idempotent close recover the corresponding mutation.
- `close` invalidates uninstalled claims only. This is NOT an unload protocol
  for already installed native material; native ownership transfer is absent.

Work, source count, window count, cumulative retained source-amount entries and
rational-size admission are bounded. Exact/one-short factory, claim, release,
close and retained-entry tests cover atomic refusal. Four-argument `Limits`
uses a default retained-entry cap of `min(sources*windows,1_000_000)`; the explicit
five-argument constructor declares this cap independently.

This is count/logical-work bounded, NOT proved retained-byte/peak-heap bounded.
Old snapshots can be retained by callers; mutable sessions copy maps and rebuild
all source balances on each mutation. Production byte admission, ownership of
observer results and bounded snapshot lifetime remain required.

## Identity and persistence

The selected source identity includes upstream recipe/execution provenance.
Surface-only and surface+water variants have equal physical source records in
the fixture but distinct source-program fingerprints. They cannot cross-claim
merely because records happen to match. Rebuilding the SAME selected program
independently does accept its bound partition. A second fixture doubles actual
rainfall and verifies changed physical stocks as well as foreign identity.
Existing physical recipe and FORMAT2-11 encodings are unchanged.

FORMAT11 QA derives fresh catalogs from saved inputs in surface, water and
hydraulic-retry variants; then reconstructs a claim from a new query and compares
all stock/amount/balance records and physical identities across disk and separate
writer/reader JVMs. No live issuer/session/claim is serialized or reactivated.
This verifies reproducibility, NOT durable exactly-once debit or world reopen.

## Evidence and corrected test assumptions

Directory: `../feedback/evidence/CSG-COMPONENT-STOCK-OWNERSHIP-20261018/`.

- `focused.log`: sandbox refused the existing Gradle wrapper lock; no compile.
- `focused-cache-access.log`: preserved failure at a cancellation test which
  incorrectly demanded rollback at the OUTER post-return checkpoint.
- `focused-cancellation-contract.log`: preserved failed NEW assertion that
  surface-only selection had the same source fingerprint; actual identity binds
  selected recipe despite equal physical source records.
- `focused-source-identity.log`: exit0/17s; 8,545 checks before later cap tests.
- `ownership-archive-controls.log`: preserved failed retained-entry-cap fixture;
  its second window was empty air and legally added zero source entries.
- `ownership-positive-cap-controls.log`: exit0/48s; 8,165 ownership checks,
  archive12,055, separate-JVM writer24/reader26. The second cap fixture now
  ASSERTS actual positive source entries. Fewer aggregate checks result from
  replacing the earlier different-column fixture with a different actual source
  set, not removal of conservation/lifecycle assertions.

Independent BigInteger fractions reconstruct every catalog stock, every raw
claim sum and each anticorrelated complement. Tests check all-pairs disjointness,
arrival order, concurrent duplicate/conflicting claims, immutable snapshots,
private claim constructors, detached object graphs, refined-observer retry,
precommit cancellation and postcommit reply loss. No scientific precision,
rational limit or required physical process was relaxed to obtain a pass.

## Performance and remaining migration

Focused sample: four warmups/eight measured iterations, history and source
partition PRECOMPILED. Catalog median approximately0.250ms/310,608 cumulative
thread bytes; first two-cell claim approximately0.227ms/225,496 bytes. These
measure the additional ownership operation, NOT history or source integration,
native writes/light/FULL/client/save/reopen or retained heap. No paired speedup
is claimed. The separate earlier four-cell+parent source partition cost was
26.63725ms/18,063,708 bytes; this ownership step does not remove that blocker.

Canonical WORLD/component identity, single live registry, native installation
transfer/debit, durable save/reopen and cross-component shared-source closure
are NOT connected. Separate sessions intentionally can claim the same source;
the test explicitly prevents interpreting this as a world uniqueness proof.
Water forcing provenance, mixed-source interfaces/native residuals, grain,
weathering/refinement and natural exterior/receiver closure remain obligations.
No `globalStockSpent`, `worldRegistryBound`, `nativeMaterialAllocated`,
`naturalPhysicalClosureProved` or `publicationAuthorized` capability is granted.

Full migration and actual200-250 complete interactive visible fresh chunks/s
remain UNMEASURED/UNMET. Invisible ground, stale firework updates, severe stutter
and save OOM are NOT shown fixed. The module is a prerequisite for accountable
realization, not a replacement for complete native/world integration.

## Final frozen verification

Exit0/7m16s;102 distinct preregistered verifiers plus original source diagnostic;
117 actionable tasks,113 executed/4 up-to-date. Ownership8,165,column partition
11,086,archive12,055,separate-JVM writer24/reader26 checks pass. Independent
enumeration after terminal completion matches all882 source/config paths AND
hashes. Scope exclusions are preserved;this is not an all-assets/worktree audit.
Historical internal JAR and three old FORMAT10 goldens match both before/after
this run and the previous verified epoch. No package was rebuilt or installed.

Original unbounded-observer diagnostic still refuses
`RATIONAL_BITS_EXHAUSTED` at group125;bounded original-policy observer succeeds
`reason=NONE work=2654591`. No tolerance or bit-cap relaxation.
`verification-summary.json` records complete measurements/check lines/hashes;
broad log SHA256:
`b2b66d44576ad3c8f170e5186837ea0a06540d51cdd762b748c950e8152094ed`.

| Final JVM observation | Median ms | Cumulative thread bytes |
| --- | ---: | ---: |
| Whole-component catalog | 0.2458 | 310,608 |
| First two-cell claim | 0.213 | 225,496 |
| Separate four-child+parent source/pool partition | 26.2558 | 18,063,716 |
| Small FORMAT11 direct rebuild | 7.69295 | 9,926,864 |
| Small FORMAT11 three-attempt rebuild | 13.0171 | 19,152,096 |
| Separate189-node FORMAT8 rebuild | 177.08575 | 196,154,080 |

These are different scoped operations,not a paired speedup or chunk/s test.
The source-partition measurement includes footprint/bind/integration/reconcile,
history precompiled. Archive costs include geology/history/saved-input selected
compilation,not query/native/client. Every route excludes light/FULL/client/
save/reopen/retained heap. High source-integration and reconstruction allocation
remain production blockers;passing ownership QA does not close them.
