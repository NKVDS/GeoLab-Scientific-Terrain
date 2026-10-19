# Sediment Strata Evidence

2026-10-17. [Implementation and acceptance boundaries](../../../implementation/SEDIMENT_STRATIGRAPHY_MIGRATION_2026-10-17.md).

All builds offline, using existing MC26.2/NeoForge26.2.0.76 artifacts, isolated
QA only. No client assets downloaded or installed package replaced.

## Source Epochs

| Log | Outcome | Meaning |
| --- | --- | --- |
| `sediment-stratigraphy-first-20261017.log` | exit0/26s | initial nodal v1,229 checks |
| `sediment-stratigraphy-causal-first-20261017.log` | failed test compilation | missing integration-meter arguments; preserved |
| `sediment-stratigraphy-causal-oracle-20261017.log` | exit0/26s | corrected causal v1,257 checks; old archive/restart regressions |
| `sediment-stratigraphy-decimal-20261017.log` | failed negative control | chosen transport did not distinguish buried-first erosion; no production relaxation |
| `sediment-stratigraphy-decimal-layers-20261017.log` | exit0/14s | test transport .01 -> .0001,327 checks;24 differing negative-control observations |
| `sediment-stratigraphy-native-final-20261017.log` | exit0/3m/49 tasks | v1 broad/native332/4156 checks; no shared strata route yet |
| `sediment-stratigraphy-shared-first-20261017.log` | exit0/52s | v1 shared path5884 checks, old format2/restart regressions |
| `sediment-stratigraphy-archive-first-20261017.log` | failed assertion | entire-record equality wrongly assumes GeologicalHistory value equality |
| `sediment-stratigraphy-archive-canonical-20261017.log` | exit0/32s | canonical input/actual rebuilt results,format3 v1 and distinct-JVM parity |
| `sediment-stratigraphy-coeval-20261017.log` | exit0/34s/10 tasks | v2 coeval receiver law,365/4158/5886/3853/4 checks |
| `sediment-stratigraphy-shared-native-final-20261017.log` | exit0/3m12s/53 tasks | final v2 broad/native source epoch; 365 strata,4158 evolution,5886 shared component,3853 archive,4 cross-JVM assertions |

Do not pool timings, class counts or artifact hashes across these source epochs.
All eleven terminal raw logs have been copied and hash-compared.

## Prior v1 Terminal Identity

The49-task v1 broad log SHA256:
`83fd02108e8492cae2f75b57c4d85b9bf198f0e526c3a85c61fe57d6d0308527`.
Its internal product SHA256:
`1b109b08f55cb3a6dd6f659ba4074470feb2ef056d5f9caa60c933b3dd2376a1`,
matching its native launch marker. That JAR is NOT the final v2 source artifact
or installed immutable playtest.10. Its absolute compile median12.63465ms is
not a v2 measurement and not a speedup baseline for changed science.

## Scope

DECIMAL128/negative-control evidence is independent parcel arithmetic, not
an independent scientific calibration. Native bootstrapped section/light/Anvil
fixtures do not create a ServerLevel, run FULL, or reopen/render a player world.
Format3 input reconstruction still requires explicit live exterior evidence;
the QA expected-results sidecar is not saved publication authority. Thread
allocation is not retained heap or GC-pause/frame-time evidence.

Nine final-source and eleven archived terminal-log [hashes](HASHES.md) were
read back and compared. The current internal product was rebuilt by the broad
run and its native launch marker matches: `geolab-0.3.8-playtest.10.jar`,
SHA256 `1e47cacedcea454dc7e3cefd177bbf27a3fded6f5efdb39b8fba10507d6ea74c`,
4,260,770 bytes,20 stratigraphy classes,zero test/QA payload. This is an
internal artifact with old `.10` metadata, not the installed immutable package.

Final broad v2 absolute compile samples10.7888..14.3643ms, median13.82145ms;
thread allocations16,160,560..16,450,600 bytes, median16,317,720 bytes. Same
85-node96x96m fixture/three warmups/eight samples as the focused test. This is
not a paired speedup test; geology precompiled, native/light/FULL/client and
retained heap excluded. The focused epoch median14.1193ms is separately listed
in the implementation document, not pooled with this run.

Existing detached four-section batch regression also passed in the same broad
run: reference median11.5537ms, batch4.27915ms; reference39,997,744 and batch
13,713,288 median current-thread allocated bytes. Includes joint preparation
and native writes, excludes history planning/light/FULL/client/retained heap.
The batch still allocates13.71MB and is NOT a production throughput result.

The first artifact screen used an overbroad `*Probe` name check and flagged
existing MAIN runtime probes. Source-set-aware readback checked328 nonproduct
Java class prefixes (test and six isolated QA sets), including inner classes:
zero leaked classes/config. No main runtime probes were removed to hide that
checker error. Final-source/hash/link/diff validation and no remaining Java/
Gradle processes confirmed after terminal build completion.
