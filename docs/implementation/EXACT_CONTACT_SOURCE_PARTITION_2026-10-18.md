# Direct contact clipping and exact source volume closure

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

2026-10-18 implementation. M0-M7 PARTIAL;goal ACTIVE. Internal observer only;
no installed JAR,world dispatch,default,launcher or player-save changes.

## Implemented path

`CausalJointCapabilityCompiler.Program.requireIntactRock().column(...)
.contactSourcePartition(y, ContactLimits)` binds the SAME selected geological
source and conservative whole-footprint final ROCK occupancy as the historical
closed `sourcePartition`. It does not obtain support from a different program,
recompile an easier history or manufacture natural exterior closure.

New explicit execution identity:
`half-open-source-direct-contact-exact-volume-partition-v2`.
Old closed dyadic v1 remains callable with its old result identity/refusal
policy;old cube observation remains unchanged. The new query is an observer,
not a historical terrain V2 and not a new saved physical history law.

`GeologicalCubeMaterialQuery.Program.halfOpenRegion` certifies exactly
`[minX,maxX) x [minY,maxY) x [minZ,maxZ)`. `RegionProperties.halfOpenDomain`
exposes this contract; it cannot be passed off as a CLOSED-box fact. Raw input
ranges carry upper-end exclusion through direct containment comparisons only.
ALL arithmetic transforms (including seemingly exact subtraction,folds,abs
and hull) produce conservative CLOSED ranges. Thus FP rounding plateaus or
transformed/thermal boundary strips cannot be discarded as zero-measure faces.
The original public closed region/cube paths use closed ranges throughout.

A mixed containment or layer predicate may expose an exact declared cut only
when the relevant axis is still the raw input range. The cut is not a sample,
interpolated boundary or inferred thermal head. Otherwise existing directed
bisection/refinement remains in force. A cut only selects subdivision geometry;
EVERY child must still pass the complete source/material envelope. Reverse-age
intrusions,accommodation,finite heat/contact,source unit/alteration and fabric
remain part of that envelope.

`GeologicalSourcePartition.partitionContacts` splits at those exact finite
binary endpoints,not necessarily a midpoint. Its fallback midpoint may also
have unequal exact binary lengths;both child volumes are evaluated from their
actual endpoints. Failed coordinate/work/bit/leaf/depth admission never yields
an invented source. Depth exhaustion retains every positive unknown box;work
or leaf exhaustion withholds the whole result. An adjacent-double source can
use its inclusive low endpoint as reference if the rounded midpoint hits the
excluded high endpoint. Admission still precedes that material read.

## Exact geometry and constitutive arithmetic

New bounded `ExactRational.boxVolume` uses the EXISTING rational arithmetic
engine to convert each endpoint,subtract in exact arithmetic and multiply exact
lengths. It does NOT convert the already-rounded `max-min` double. New bounded
`ExactRational.sum` admits input count before reading values,checks original
value bit lengths,and accumulates with the same bounded engine. Cancellation
and final result ownership are charged. These generic arithmetic values confer
no geological/source/occupancy authority.

The partition explicitly sums all resolved leaves,all unresolved leaves,and
checks their exact sum equals one cubic metre. Half-open leaves assign shared
faces once;no positive volume is discarded. Per-source solid,pore and mass
continue to use `SparsePartitionedRockMeasure` with exact binary porosity and
density. Original per-leaf bulk bit lengths are now admitted BEFORE arithmetic
identity shortcuts can return an operand unchanged. No rounding/bit cap or
scientific tolerance was relaxed.

Positive capabilities demonstrated by the focused tests:

- A body declared at binary-double endpoints0.2 and0.3 now has three complete
  source leaves after two exact plane splits,with exactly its endpoint
  difference as source bulk. This closes the residual that fixed-depth
  midpoint-only refinement left around the raw faces.
- Widths2^-30 and ONE adjacent-double spacing are not dropped;the same exact
  cuts retain all positive volume. Folded and unfolded cases retain the same
  direct X boundaries when their Y/Z supports are proved.
- An integer layer contact is assigned to the next half-open unit cube without
  leaving an artificial positive boundary strip in the previous one.
- Actual CURRENT selected folded/cooling history retains mudstone,hornfels
  contact and intrusive body. The body has FULL exact1/8m3 allocation in the
  observed unit cube. The thermal numerical strip remains positive/unknown;
  this is NOT whole-cube total mass completion.
- Ordered older/younger bodies preserve accommodation/overprint identities.
  Folded layer and thermal fronts retain unproved strips rather than using
  half-open topology to bypass numerical bounds.

## Verification epoch

Evidence:`../feedback/evidence/CSG-CONTACT-SOURCE-20261018/`.
Focused `focused-source-origin.log`:exit0/19s,9 actionable tasks,
6 executed/3 up-to-date. New contact163,508,old source1,116,819,current selected
109,old cube1,431,038 and material74,210 checks pass. Final additional extreme
coordinate/unknown-support/empty-sum cases are covered by the later frozen
matrix,not retrospectively by this earlier log.

Independent checks use exact BigDecimal ENDPOINT differences,per-source
constitutive oracles,full original-history material queries on admitted
half-open domains,pairwise non-overlap,request containment and exact sum-to-one.
Excluded high faces are explicitly shown to differ and are NOT included in
the oracle's source claim. Exact/one-short budgets,leaf/depth caps,positive
subnormal arithmetic,precision refusal,cancellation/retry and concurrency are
covered. Frozen106-verifier/original diagnostic exit0/6m54s,121 actionable
tasks(119 executed,2 up-to-date);registered/executed verifier sets match.
Final contact163,564,current selected109,old source1,116,819 and old cube
1,431,038 checks pass. Native bootstrap exit0/1m19s,10 actionable tasks
(4 executed,6 up-to-date);selected168,050/historical joint180,519 checks pass.
Native tests preserve heterogeneous-cell refusal:they do NOT realize the new
contact partition as mixed native blocks. ALL966 source/config paths AND
hashes match before/after;historical playtest.10 JAR and3 FORMAT10 goldens
unchanged. See `verification-summary.json` and final inventories in the epoch.

Internal,NOT installed candidate:`build/libs/geolab-0.3.8-csg-contact-20261018.jar`,
SHA256 `c91f693e75bef757c3241b530c01c8d5a62bf10a701d2dbcdbc5dd08d9627b61`.
Broad log SHA256:
`eeaa6973d83b486fecb6aebcf327331337c2573c0827de6a4daa1d64c1afa156`;
native log SHA256:
`e5e26fd7548d478eccbc1b62bb69293a47b988d898c8caf33a1f43ff274c7ef9`.

Preserved initial failure:`focused-initial.log` rejected a NEW two-dike fixture
whose origin string incorrectly used `/cooled` instead of required
`/emplaced-and-cooled`. Only the fixture source identity was corrected;the
historical scientific validator was not weakened.

## Performance and unfinished migration

Initial focused current-selected contact query plus constitutive arithmetic:
8 samples after4 warmups,ONE complex whole-rock cube,precompiled history/column:
ns `[489700,539700,543400,466300,516800,438500,432500,508500]`;
cumulative thread bytes602,448;partition logical work3946.
Final frozen broad samples:
ns `[835600,579100,456700,556200,481900,485400,463500,452400]`;
median0.48365ms,median602,448 cumulative thread bytes,work3946.
Raw thread-byte samples and scope are retained in `cost-summary.json`.
Old closed query is separately measured but has a DIFFERENT source admission
result,so no equivalent-optimization speedup claim is made. Neither result is
a complete-chunk rate. Per-cell allocation remains a production problem.

These observations exclude upstream planning,native writing,light/FULL,
publication,client rendering/flight,GC/retained heap and player save/reopen.
No fix for invisible ground,stale fireworks,serious stutter or save OOM is
proved by these tests.200-250 complete visible fresh chunks/s is UNMEASURED
and NOT achieved.

Still required:general curved/thermal/accommodation numerical integration and
source-correlated residual closure,partial occupied-substrate intersection,
native mixed-source/phase quantization and durable attribution,sediment grains
and transient physics,global component/stock debits,whole-history spatial mass,
natural exterior inflow/receiver/leakage closure,world executor dispatch,
byte/lifecycle admission and selected ServerLevel/light/FULL/render/save/reopen.
