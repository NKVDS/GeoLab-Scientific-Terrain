# Certified intact-rock portions in conservative mixed cells

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: explicit causal query implemented; focused scientific/archive checks
pass. Final frozen matrix is recorded below when complete. NOT native
quantization, production dispatch, natural closure or a new player package.

## Previous blocker and proof

`CausalConservativeJointColumnQuery` supplied exact substrate volume but only
resolved intact sources for complete substrate cubes. A cut cell therefore had
`MIXED_ROCK_SOURCE` even when the entire geological source cube had provably
constant unit/origin/lithology/constitutive properties.

The explicit `Program.conservativeJointCellsWithIntactPortions(...)` now combines:

1. The privately constructed joint owner, whose actual history provider feeds
   both evolved stock-roof geometry and intact geological source preparation.
2. The SAME exact substrate volume from the water/sediment contact query.
3. `GeologicalCubeMaterialQuery`'s conservative WHOLE-cube source-property proof.
   A source boundary, unknown history or insufficient allowance is not converted
   to a centre sample, whole-column density, default rock or invented material.
4. Bounded exact constitutive arithmetic for that subset.

If a full source cube is homogeneous, any subset has those same constitutive
properties. Shape integration is therefore needed only for its exact occupied
volume, NOT repeated material classification inside that subset. The proof is
sufficient, not necessary: heterogeneous enclosing cubes can still contain a
homogeneous substrate subset; those cases remain UNKNOWN here and need actual
geological-interface clipping/refinement later.

`IntactPortion` has a private constructor. It binds program, footprint, source
query, source-cube coordinates and immutable measured amounts. Returned results
retain no parent program, footprint, solver, source reader or scratch owner.
Every requested cell and all new material components use the existing common
work/component admission, including final result ownership and cancellation.

## Numerical and compatibility contract

`SparseHomogeneousRockMeasure.MODEL`:
`homogeneous-cube-subset-exact-porosity-density-v1`.

For certified bulk `b`, declared binary porosity `p` and grain density `rho`:

```text
solid = b * (1 - p)
pore  = b * p
mass  = solid * rho
solid + pore = b                  [exact rational equality]
```

All operations use bounded canonical rationals; subnormal positive bulk is not
rounded to zero. This observer evaluates the constitutive law using exact binary
INPUTS. It is NOT bitwise identical to multiplying the legacy rounded doubles
`Properties.solidFraction()`/`massPerBulkCubicMetreKg()`. Neither those legacy
properties nor existing cube outputs are changed. This distinction is explicit
in the numerical model and separate cut-source executor identity:
`joint-selected-stock-roof-certified-cut-rock-portions-v1`.

The existing default scaled joint v3 and unscaled reference v2 keep their
identities, source records, legacy rock masses and obligations. These are query
executor identifiers, NOT the historical V2/V3/V4 terrain models. Physical graph
compilation/selection and FORMAT2-11 encodings do not change. Saved FORMAT11
inputs can rebuild the actual physical owner and then execute this explicitly
selected observer; the observer is not silently persisted as a new default.

## Authority limits

Only the resolved local intact SOURCE obligation can disappear. A mixed cell
retains `MIXED_NATIVE_REPRESENTATION`; any sediment still requires native source
allocation and grain evidence. The legacy whole-rock carrier/material adapter
does not turn into a mixed-block adapter. Sediment does not inherit intact
fabric. The reference normal/envelope survives, but a folded continuous normal
is not claimed constant. No mineral/fabric integration inside a heterogeneous
cube is invented.

The standalone arithmetic measure does NOT prove occupancy. The private joint
receipt supplies the occupancy/source binding. Neither object is a global stock
debit, whole-history rock-mass closure, native voxel, fluid-volume proof, natural
boundary certificate or publication approval. Repeated/overlapping queries
remain observations, not independently spendable credits.

## Evidence and preserved failures

Directory:`../feedback/evidence/CSG-CUT-ROCK-PORTIONS-20261018/`.

- `focused.log`:local sandbox denied existing global Gradle wrapper lock access;
  no compiler/test executed. The rerun used approved existing cache access,
  offline with both Minecraft artifact/asset tasks excluded.
- `focused-cache-access.log`:initial complete positive QA,archive and separate
  writer/reader JVMs pass;exit0/50s,joint5,981/archive12,007/cross-JVM15+17 checks.
- `focused-final.log`:NEW negative fixture erroneously queried X=5 outside the
  solved X[-48,-16] support. `SUPPORT_UNKNOWN` was correct;exit1/21s retained.
- `focused-verified.log`:NEW X[-16,16] laboratory touched an unresolved hydraulic
  boundary. `ALLOCATION_BOUNDARY_UNKNOWN` was correct;exit1/21s retained. No fake
  water wall, clipping relaxation, budget increase or weakened oracle added.
- `focused-boundary.log`:negative fixture instead compiles an actual0.125m dike
  INSIDE the already-bounded laboratory, with explicit opening/swept volumes.
  Dense original-history points prove centre and interior lithology differ.
  Positive partial substrate and whole rock complete; hidden-dike cuts remain
  source-unresolved;unsourced depth remains UNKNOWN. Joint5,987/archive12,007,
  cross-JVM15+17 checks pass;exit0/42s.
- Final source epoch adds the exact component-cap control, ensuring the new
  intact component is not admitted free beside the sediment component cap.
  `source-broad-before.json` independently enumerates877 source/config files;
  `verification-tasks.json` fixes the existing100-verifier matrix.

Positive actual three-epoch history proves two cut-substrate cells and one whole
rock cell. Independent BigDecimal/BigInteger constitutive oracle checks all
exact quantities; dense full-history points check complete enclosing source
cubes. Empty/whole/one-third/subnormal bulk, rational-bit refusal, exact and
one-short work, reverse/duplicate requests, cancellation/retry, concurrent
readers and retained-owner traversal are covered. Archive snapshots compare
actual material/normal/quantity/obligation records after disk read and across
separate JVMs,not just wrapper hashes.

## Performance and unfinished migration

Focused boundary run, same-JVM four warmup/eight alternating pairs:
old four-cell query19.5231ms/15,799,752 cumulative thread bytes/work408,914;
additional-cut-source query19.6010ms/15,858,200 bytes/work409,077.
The new product computes MORE evidence;this is not an equal-work acceleration
comparison. Includes footprint/source preparation,finite binding,source
integration and actual rock query;history precompiled. Native/light/FULL/client,
save/reopen and retained heap are excluded. Allocated bytes are NOT live heap.

Roughly16MB/four observed cells is still a production performance blocker. Do
not wire this as an unconstrained per-block default or extrapolate chunks/s.
The larger source-integral experiment still takes about0.5s/236MB per96x96m
partial-height observation. No200-250 complete visible fresh chunks/s evidence.

Next required native work remains:geological interfaces within heterogeneous
cut cells,disjoint conservative source partitions/global debits,spatial water
source partition,grain/packing evidence,canonical mixed-block quantization and
non-spendable residuals. Natural evolving boundaries/cross-domain closure,
whole-history spatial rock mass,complete saved components/world dispatch,
byte/retained-memory/unload lifecycle and actual ServerLevel/light/FULL/client/
save/reopen gates are still open. All M0-M7 PARTIAL;goal ACTIVE. Eight rocks and
orientation/face mapping are not replaced;no player-package changes.

## Final Frozen Matrix

Completed exit0/7m13s:100 distinct requested verifiers plus the original bounded
integration diagnostic;115 actionable tasks,113 executed/2 up-to-date.
Independent main/test Java/JSON/properties/TOML plus three root build-config
enumeration matches all877 pre-run paths AND hashes. Original rational-bit
refusal remains;bounded diagnostic completes with `reason=NONE`.
The three historical FORMAT10 golden files and the historical internal JAR are
unchanged. See `verification-summary.json` and both frozen inventories.
Initial post-run enumeration included77 pre-existing out-of-scope QA/binary
files;no source drift was found after applying the original inventory scope.

New joint5,992/archive12,007/separate-JVM writer15+reader17 checks pass.
Final four-cell paired median19.7283ms/15,819,208 cumulative thread bytes versus
19.81495ms/15,877,656 bytes with cut-source evidence;work408,914/409,077.
This is additional scientific work,NOT an acceleration result or native/game
acceptance. Broad log SHA256:
`c2a1612f36018c027477c84b2548c87f9f978222f7b225e40b26575a83311b97`.
