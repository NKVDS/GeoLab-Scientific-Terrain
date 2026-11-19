# Current conservative column source/pool partition

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: explicit selected-owner API and frozen scientific/archive matrix pass.
Migration M0-M7 remain PARTIAL;goal ACTIVE.
No installed JAR,save,launcher,heap,worker or production default changes.

## Connection repaired

`Program.conservativeSourcePartition(x,z,firstY,count,limits)` now supplies one
privately constructed `CausalConservativeColumnPartition.Partition` from the
ACTUAL dependency-selected history and conservative stock roof. It does not
call `SparseSedimentSourcePartition`,whose observations use the historical
spatial-strata contact/projection model. The new numerical observer is explicit:

`joint-selected-stock-roof-disjoint-column-partition-v1` ->
`same-stock-roof-contiguous-source-pool-partition-v1`.

Execution:validate native/source coordinates and count -> reserve work ->
prepare one exact unit horizontal footprint -> bind actual finite basin
allocation -> jointly observe one independent parent `[firstY,firstY+count)`
and ALL implicit half-open unit slabs -> reconcile exact geometry,per-epoch
bulk,per-source solid/mass bounds and correlated pool endpoints -> freeze.

No caller-supplied public Slice/Batch can be promoted to a partition. The
natural compiler takes a privately constructed bound query owner;the causal
wrapper binds its result to the actual selected graph and coordinate. Returned
results retain detached receipts only,not program/domain/forest/allocation/
footprint/solver/callback/source reader or mutable scratch. Queries,cancellation,
reconciliation,result ownership and final commit use ONE work allowance.

## Proof and limits

For each exact phase amount,including BOTH water and anticorrelated air
endpoints:sum of children equals the independently integrated parent exactly.
The same equality holds per depositional epoch's exact bulk and per pool's
low/high water endpoint. Source identities include epoch/accepted transfer,
source ID and the original geological material;sediment acquires no intact
fabric or default density.

Every sediment source and the total retain parent P,allocated child-sum A,
residual `[P.lower-A.upper,P.upper-A.lower]` and their common enclosure. Residual
must contain zero and its width must fit the ONE original aggregate accuracy.
The wrapper reserves stricter per-observation widths using
`nextDown(aggregate/(count+1))`;underflow refuses. Integration depth,terms and
rational size caps are unchanged. Exact/one-short work and exact/one-short
distinct source caps are tested. Zero-width intersection is not used to erase
uncertainty or mint exact stock.

Pool original finite inventory and head correlation IDs survive independently
of geometric endpoint observations. Outside-window bounds are
`[originalStock-parent.upperWater,originalStock-parent.lowerWater]`. A full
support with an uncertain head can straddle zero;its negative lower endpoint
is a bound on uncertainty,NOT negative physical water,and is not clamped into
a spendable residual. Separate/merged/dry/subnormal pools are covered.

This proves a DISJOINT CONTINUOUS OBSERVATION WINDOW,not global stock ownership
or an entire native parent. Overlapping windows/retries are observations and
cannot be independently spent. Spatial water FORCING-source provenance is NOT
resolved by proving geometric pool partitions. Intact-rock portions/interface
clipping,grain/packing/weathering,native mixed-material quantization and global
stock debits remain separate required work. No publication or natural closure
flag is granted. Required obligations in the existing joint cell query are
unchanged. This is a native-realization prerequisite,not native completion.

## Compatibility and persistence

Current default joint v3,reference v2 and explicit cut-rock query retain their
identities and outputs. These are query versions,not historic terrain V2/V3/V4.
Physical selected-program identities and FORMAT2-11 encodings are unchanged.
FORMAT11 archive QA reconstructs actual surface/water/retry variants,then
compares every new source/layer/pool/balance/phase record,not merely hashes,
after disk read and in separate writer/reader JVMs. The explicit observer is
not silently installed as a saved default. Eight-rock/face/orientation behavior
is not replaced by this arithmetic adapter.

## Focused evidence

Directory:`../feedback/evidence/CSG-CONSERVATIVE-COLUMN-PARTITION-20261018/`.

- `focused.log`:sandbox refused pre-existing global wrapper lock access;no
  compiler or test ran. Approved reruns use existing caches offline and exclude
  `createMinecraftArtifacts` AND `downloadAssets`.
- `focused-cache-access.log`:exit0/35s;new10,837 checks. Four actual windows
  include positive sediment/water,deep whole substrate and high air;36 and8
  actual sediment source components. Frozen880 listed source/config hashes
  match before/after.
- `controls.log`:exit0/30s;new10,837,natural pool444,archive12,018 checks;
  independent JVM writer17/reader19. Natural fixtures use independently flooded
  rational polygon integration;synthetic fixtures are not natural-history
  approval. Frozen880 listed hashes match before/after.
- Final epoch adds adjacent-window geometry/pool equality,per-source interval
  overlap,exact component cap and deliberately unresolved post-query aggregate
  precision controls. Full matrix uses the final frozen inventory,not either
  earlier focused snapshot.

Actual selected-history oracle checks noncompiled original per-slab source
geometry/intervals. BigDecimal-exact binary inputs and independent BigInteger
fraction sums check every phase and source endpoint. Cancellation near start,
middle and final commit,A-B-A,concurrent demand,immutable collections and
reflection ownership traversal are tested. No failed scientific fixture was
accepted through a relaxed allowance or fabricated boundary.

## Performance

Focused controls four children `[1568,1572)` plus one independent parent,
four warmups/eight samples:
`ns=[26518300,26174500,26178300,25610200,25134500,24897100,25238900,25469200]`;
approximately25.54ms and18.08MB cumulative thread allocation;work446,362.
Preparation,finite binding,source integration and reconciliation included;
upstream history already compiled. Native/light/FULL/client/save/reopen and
retained heap excluded. Allocated bytes are not live heap. This is additional
proof work,NOT an equal-work acceleration experiment or chunks/s result.

The expensive per-slab exact source observer remains a production blocker;
do not promote it to unconstrained per-block production or hide its cost behind
larger heap/pools.200-250 complete interactive visible fresh chunks/s remains
UNMEASURED/UNMET. Invisible terrain,stale firework updates,severe stutter/save
OOM have NOT been shown fixed by this local migration.

## Final frozen matrix

Completed exit0/7m04s:101 distinct requested verifiers plus the original source
integration diagnostic;116 actionable tasks,113 executed/3 up-to-date.
New actual-history11,086,natural pool444,archive12,018 and separate-JVM17/19
checks pass. Final independent enumeration matches all880 BEFORE paths and
hashes. Scope is main/test Java,JSON,properties,TOML plus three root build
config files;other QA source sets and binary assets are outside that inventory.

Original source diagnostic still refuses `RATIONAL_BITS_EXHAUSTED` at group125;
bounded original-policy diagnostic completes `reason=NONE`,work2,654,591.
Three old FORMAT10 goldens and historical internal JAR hashes match the previous
verified epoch. `verification-summary.json` retains costs and hashes;full log:
SHA256`caedc7b25a8669f3b2395cfcee4691551e621ca14d1b34948d945a079b094932`.

Final cost medians,not cross-route speedup comparisons:

| Observation | ms | Cumulative thread bytes | Scope |
| --- | ---: | ---: | --- |
| Current four-cell source/pool partition plus independent parent | 26.63725 | 18,063,708 | Includes footprint/bind/sources/reconciliation;history precompiled |
| FORMAT11 direct rebuild | 7.6831 | 9,920,080 | Small saved actual component;includes geological compilation |
| FORMAT11 hydraulic-retry rebuild | 13.28375 | 19,124,720 | Same documented retry fixture |
| Separate189-node FORMAT8 rebuild | 183.21335 | 196,155,408 | Larger history,not directly comparable to the small variants |

All exclude native/light/FULL/client/save/reopen/retained heap. Passing this
matrix does NOT close migration or production performance gates.

## Next physical connection

Canonical whole-support stock ownership/debits must compose these observations
without allowing duplicate windows to spend again. Geometric pool partitions
must retain forcing provenance and cross-domain closure;source intervals and
unresolved material/grain interfaces cannot become exact integer block credit.
Mixed native quantization must account for every source and signed/uncertain
representation residual before section output. Natural boundaries and complete
saved world dispatch/lifecycle/ServerLevel/light/FULL/render/save/reopen gates
remain open;M0-M7 cannot be completed by this receipt alone.
