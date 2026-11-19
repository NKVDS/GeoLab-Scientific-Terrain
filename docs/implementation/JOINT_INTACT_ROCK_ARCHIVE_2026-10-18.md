# Saved Joint Intact-Rock Selection

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Date:2026-10-18. Shared intrinsic manifest archive,NOT player-world acceptance.

## Saved Contract And Dispatch

`CausalRockManifestArchive.FORMAT11` explicitly saves the additional intact-rock
product. `Inputs.intactRock` stores independent positive material-compilation
and cube-preparation work caps. Actual product/profile/scope/ternary layer
states,graph admission,scientific limits,geological history and optional whole-
history hydraulic retry policy remain saved inputs,not current defaults.

New explicit factories are `jointCapabilitiesWithIntactRock` and
`jointCapabilityFeedbackWithIntactRock`. Existing `compileCapabilities` and
`compileCapabilityFeedback` dispatch the corresponding REAL source-selected
graph according to saved selection;they do not rebuild a water-only graph and
attach a generic rock fallback. Surface+source runs7 providers,wet+source11.
Failed hydraulic retries still run9 without material preparation. All failed
rounds and the eventual source owner retain one cumulative manifest allowance.

FORMAT11 contains an explicit strict optional-feedback flag and the two source
caps plus exact material/cube/query/column executor versions. Unknown versions,
invalid caps/flags,truncation,trailing bytes and byte-cap excess are refused.
The old19-argument Inputs constructor and all older overloads remain source-
compatible and select no intact capability. FORMAT2-10 keep their encodings and
cannot silently acquire new source authority. FORMAT10 retry0/1/16 byte goldens
were copied and hashed BEFORE production edits;the existing FORMAT10 verifier
now independently checks all three hashes in addition to round trips.

Only intrinsic input is serialized. There is no compiled rock/water program,
geometric observation window,exterior callback,solver,mesh or publication grant
in the archive. Decoding makes no exterior calls. Wrong executor routes reject
before boundary work. Actual runtime support and both geological/primal
exterior witnesses remain fresh obligations;unknown exterior and unsupported
GLOBAL intent cannot be replaced with the laboratory/regional source path.

## Verification And Preserved Failures

Evidence:`../feedback/evidence/CSG-INTACT-ROCK-ARCHIVE-20261018/`.

- `first.log`:exit1/31s. Production compiled;QA selected fixed heights
  `[1100,1571,1572,1700]` and falsely expected positive deposited material there.
- `window-diagnostic.log`:exit1/18s reproduces that exact assertion AFTER
  separately proving original/restored program identity,full source-contact
  records and final-rock geometry equality. Thus this failure was a bad QA
  observation window,not evidence of archive-induced physical change.
- QA now observes19 cells covering1568..1584 plus intact/air. Positive sources
  are still REQUIRED;no science tolerance,physical source,cap or refusal was
  weakened to make the test pass. The four-cell cost fixture was also corrected
  to select actual positive-source heights and assert all claimed categories.
- `focused.log`:exit0/38s,12 actionable(9 executed,3 up-to-date),new11,989 checks,
  cross-JVM writer13/reader15,old FORMAT10 now4,152 including three byte goldens,
  old writer11/reader13,joint query1,780 and original source26,217 pass.
- `final.log`:exit0/23s,7 actionable(4 executed,3 up-to-date),expanded11,996 and
  writer13/reader15. Adds unknown live exterior,GLOBAL intent and byte-cap
  controls. Covers actual source material/orientation,19-cell partial-source/
  phase records,disk rebuild,exact/one-short cumulative caps,late source failure,
  saved retries0/1/16,unknown layers,graph caps,cancellation and concurrency.
- Separate JVMs independently rebuild5 saved variants:surface,wet single-shot,
  retry cap0,retry cap1,and completed three-attempt wet+source. Actual output
  records are compared,not only serialized hashes or recipe strings.
- Frozen99-verifier matrix plus original diagnostic exit0/6m19s;114 actionable
  tasks(110 executed,4 up-to-date). Independent875-file source/config path/hash
  inventory has zero drift. Relative to the preceding874-file epoch,only the
  five expected source/config paths changed. Original rational-bit refusal is
  preserved;bounded diagnostic completes with reason=NONE.

## Performance And Open Gates

The corrected source-query cost subset is `[1100,1568,1569,1700]`,selected from
the actual19-cell positive observations and checked to contain intact source,
positive partial sediment and air. Focused4warmups/8samples median28.9026ms and
22,121,672 cumulative current-thread allocated bytes (program precompiled).
This is a DIFFERENT workload from the preceding unasserted fixed-height subset
(1.25395ms/944,432);do not call the difference a production regression/speedup.
It exposes a serious source-integration cost hidden by the previous cost fixture.
Earlier documentation/index/ledger have been explicitly corrected;old raw logs
and source inventories are preserved,not overwritten.

Dedicated final FORMAT11 rebuild medians:direct7.33545ms/10,000,984 cumulative
thread bytes;three-attempt13.70445ms/19,259,312. Four warmups/eight samples,
inputs predecoded;geology compile and actual history/material/cube preparation
included,query/native/light/FULL/send/client/save/reopen/retained heap excluded.
These are finite LAB fixtures,not natural closure or chunk throughput. Broad
medians:positive-source query27.5384ms/22,121,672 bytes;FORMAT11 direct
7.6641ms/9,999,880 bytes,retry13.20335ms/19,255,384 bytes;separate189-node
FORMAT8 rebuild176.28325ms/196,427,256 bytes. Same exclusions apply;no
equal-output speedup claimed. Positive-source query allocation is a production blocker;
no package/default/JVM/heap/pool change conceals it.

The intrinsic source selection is now saved;complete saved physical/world
components are NOT done. Natural evolving exterior/receiver closure,cross-domain
reconciliation,global stock debits/spatial water-source partition,partial intact
sources/native residuals,grains/weathering/refinement,byte/lifecycle admission and
actual ServerLevel/light/FULL/client/save/reopen remain open. All M0-M7 PARTIAL;
goal ACTIVE.200-250 complete visible interactive fresh chunks/s UNMEASURED/UNMET.
No evidence fixes invisible ground,stale updates,stutter or save OOM. No installed
JAR/default/save/launcher/JVM/heap/pool/assets/desktop/subagent/commit/push changes.
