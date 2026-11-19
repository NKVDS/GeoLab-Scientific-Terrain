# Admitted conservative query and ownership

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: actual selected-program connection and focused scientific/lifecycle/
archive/restart controls pass. Frozen103-verifier matrix passes in7m28s;
883 source/config paths and hashes plus historical artifacts unchanged. M0-M7 PARTIAL;goal
ACTIVE. No installed JAR,save,launcher,JVM,heap,pool or default-model changes.

## Connection

`Program.claimConservativeSourceWindow(session,x,z,firstY,count,limits)` composes
the EXISTING selected stock-roof partition query with component-local linear
ownership. No historical projected strata, point-sampled source, cheaper
scientific model, loosened integration policy or default grain density replaces
the current exact geometry/source observations.

```text
validate coordinates/count/required water capability
  -> reserve wrapper work;allocate cleanup handle BEFORE registration
  -> source-bound nonblocking session admission
       exact existing claim -> SAME handle;NO query;NO fresh partition
       overlap/in-flight/cap/foreign/closed -> refusal;NO query
       vacant window -> transient reserved authority
  -> full current conservativeSourcePartition with remaining shared allowance
  -> claimReserved with remaining shared allowance
  -> finally:noncancellable abandonment of unused preparation authority
```

The query runs outside the session monitor. Concurrent exact or partly
overlapping requests receive `WINDOW_IN_FLIGHT`,not a second solver or a blocked
waiter. This is nonblocking admission,NOT a future-joining cache or a scheduling
policy;callers must not spin on the refusal. Unrelated disjoint windows can
prepare concurrently within the SAME source/window cap.

## Ownership and cancellation

`Session.preparation(window)` allocates a private issuer-bound transient ticket
without registering work. `reserve(sourceFingerprint,ticket,work)` checks exact
source identity,closed status,existing/overlapping claims,in-flight overlap and
combined claimed+pending window admission BEFORE insertion. A ticket is
single-use;reusing an old ticket cannot make stale cleanup authoritative again.
Its mutable `used` bit is accessed only under the issuing session's monitor;
it is NOT part of a completed immutable claim or scientific fingerprint.

The caller already holds cleanup authority when registration linearizes. Thus
even an enclosing `PlanningCancellation.run` post-return checkpoint cannot lose
the ONLY handle needed to abandon registered work. The connected API owns this
handle in `finally`;low-level callers must use the same discipline.

`claimReserved` requires the exact still-live ticket,issuer and canonical
partition window. A direct legacy `claim` cannot steal reserved support.
Successful stock commit removes its ticket while holding the monitor. Failed
budget,scientific query,source mismatch,caller cancellation,exception or Error
does not publish a partition prefix or mutate source balances;finally releases
transient admission without another cancellation checkpoint.

`close` atomically revokes pending admissions as well as uninstalled claims.
An already running solver cannot commit after close. It is NOT forcibly
interrupted by close;its request-local query can continue until returning or
caller cancellation. Global active-task byte admission and revoked-loader
lifecycle therefore remain pending. No claim that pending-count cleanup frees
the already running solver's memory is made.

Stock assignment remains the linearization point. If an OUTER cancellation
scope loses the successful reply afterward,the existing claim remains in the
authoritative snapshot. Retry recovers the SAME claim without recalculation or
duplicate debit. `OwnedOutcome.partition` is intentionally EMPTY on this retry:
it is not a geometry cache or proof that the newly requested accuracy was
executed. Native realization must not treat a claim-only result as a fresh
complete cell/section plan.

## Work and scientific identity

One `limits.cells.maximumWork` covers wrapper/admission,footprint preparation,
finite-water binding,parent+child source integration,reconciliation and stock
commit. Catalog/history compilation happened before this call and is excluded.
Current fresh fixture consumes:

```text
Q = existing direct query work = 437755
C = first local stock claim    =   1570
wrapper + admission           =      5
fresh connected total         = 439330
existing connected retry      =      4
```

Exact combined allowance succeeds;one-short final commit refuses without a
stock mutation or retained pending ticket. Result/cleanup work is admitted
before mutation. No cancellable budget charge follows successful stock commit.
Native/source coordinate and cell-count validation precedes the retry path;
required water is not fabricated by a cached ownership handle.

All parent/child phase quantities,source solid/mass balances,layer/pool records,
original finite water and head correlations match the independent direct query
EXACTLY. The same privately constructed partition still backs each claim.
Selected recipe,physical program and FORMAT2-11 identities/encodings are
unchanged. This is an ownership consumer,not another terrain V2/V3/V4 model.

## Evidence

Directory:`../feedback/evidence/CSG-OWNED-CONSERVATIVE-WINDOW-20261018/`.

Final `broad.log`:exit0,118 actionable tasks,114 executed/4 up-to-date. All103
preregistered verifiers executed with no task-set difference;original refusal
diagnostic and original-policy bounded probe retained. Independent before/after
inventories match all883 source/config paths and hashes;historical internal JAR
and three FORMAT10 goldens unchanged. `verification-summary.json` records the
reconciliation. Log SHA256:
`06cd5668d4f8cb159c1fe0f666ba67e4f21c4bfccaa991066c3ff2b9f6a7d469`.

- `focused.log`: sandbox denied existing global Gradle wrapper lock;no compile.
- `focused-cache-access.log`: exit0/38s;initial connected90 and existing
  ownership8,165 checks. Native assets/artifact tasks excluded,offline cache.
- `admission-cleanup-controls.log`: exit0/36s;connected101,ownership8,165,
  current partition11,086 checks after preallocated single-use tickets and
  explicit revocation/exception/Error controls.
- `archive-connected-controls.log`: exit0/29s;connected101,archive12,066,
  separate-JVM writer26/reader28 checks. FORMAT11 rebuild executes the connected
  query/admission/commit,compares actual phase/source records to direct query,
  then confirms retry executes no query. No live tickets/claims are serialized.

Tests execute actual positive multiepoch sediment,not air-only placeholders.
They cover exact/one-short total and retry allowance,known overlap and foreign
refusal before query,uncovered support cleanup,private ticket issuer/stale/reuse,
combined pending+claimed cap,post-registration lost-reply cleanup,precommit
start/reservation/query/final cancellation,postcommit claim recovery,close
during query,exception/Error cleanup and actual concurrent duplicate/overlap
demand with exactly ONE integration and ONE claim.

## Performance scope

Four warmups/eight samples;retry paths alternate in one JVM;history and source
catalog PRECOMPILED. Final focused control medians approximately:

| Operation | ms | Cumulative thread bytes |
| --- | ---: | ---: |
| Fresh two-cell query+claim | 24.02715 | 17,653,344 |
| Reference retry:query again,then same existing claim | 23.84345 | 17,427,712 |
| Connected retry:same existing claim,NO query | 0.01105 | 360 |

This is a measured DUPLICATE-DEMAND shortcut for the same already owned parcel.
It does not reduce the first source integration's cost. No full-chunk,FULL,
light,render,save/reopen,retained heap or cold-world speedup follows from these
numbers. It does not accelerate unique fresh flight demand by this ratio.

## Remaining required work

World identity/canonical component registry,overlapping expanded-support source
reconciliation,installed/durable ownership transfer and byte/active-task/unload
lifecycle remain absent. Query-only receipts and local sessions cannot grant
global stock spend. Mixed material interfaces,grain/packing/native residuals,
water forcing provenance,natural history/exterior/receiver closure and actual
saved-world dispatch/native/client acceptance remain open. No publication or
natural/native/global authority flag is changed. All eight rocks/orientation/
top-side texture obligations remain;no new appearance fallback is introduced.

200-250 complete interactive visible fresh chunks/s remains UNMEASURED/UNMET.
Invisible ground,stale firework updates,severe stutter/save OOM are NOT proven
fixed. Full migration cannot be completed by this local connection alone.
