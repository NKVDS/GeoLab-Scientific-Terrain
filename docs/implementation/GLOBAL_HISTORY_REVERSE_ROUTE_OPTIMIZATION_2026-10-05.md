# V1 upstream pruning and surface cache — 2026-10-05

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

This records the implementation and direct-Java checks on
`codex/v4-natural-rebuild-20261005`, based on `78751c7`. It is not a full Gradle,
candidate-JAR, science-calibration or gameplay acceptance report.

## Change and identity

Product/test changes are confined to `GlobalNaturalHistory.java` and its test.
The version is `global-natural-square-cv-fluvial-v1-demand-minimal-3`; v2 is
unchanged. The source, physical recipe, 512 m planning spacing, fixed
50 × 200-year clock and production limits remain unchanged. Final blocks are 1 m.

Q/PASS first require their own contemporary ROUTE and its five geometry states.
Equal/lower neighbours cannot drain strictly downhill into the centre; their
unrelated route stencils are excluded. Surviving candidate routes and actual
upstream supplies still complete before any sum or capacity decision.
Immutable states cache the original expression
`rock + solid / (area * (1 - porosity))`, with the original solid construction
and matching node porosity. Actual repeated input lookups/divisions are removed;
accounting ticks are not deleted while retaining those operations.

Excluded irrelevant route stencils are no longer inspected for malformed
inputs. This narrower dependency/diagnostic contract is explicitly versioned.
Retained operands, finite arithmetic, actual upstreams and transactional UNKNOWN
remain required. Astra's read-only review found no commit-blocking defect;
review is not test evidence.

## Complete finite fixture

Sol fresh-compiled source/test with Java 25: **3,250 checks passed**. An independent
materialized reference checks per-step routes, Q0/Q1/Q2, rock, solid, sink water,
local process amounts and normalized signed face receipts. Additional probes
cover remote material, flat sinks, one-ULP positive slopes, tiny positive rain,
dependency demand, request order and concurrency. The new demand regression
against the separately compiled original solver fails at `NodeKey[x=-2,z=0]`,
after the preceding numeric/reference checks pass: it detects the old dead demand.

| Complete bowl metric | Original `78751c7` | Pruning | Pruning + surface cache |
| --- | ---: | ---: | ---: |
| Stage keys | 23,214 | 17,390 | 17,390 |
| Global nodes | 1,333 | 941 | 941 |
| Faces | 2,544 | 1,776 | 1,776 |
| Logical work | 306,560 | 261,052 | 171,571 |

Combined logical work falls **44.0%**; pruning-only/combined physical fingerprints
match. This is neither a 44% wall-time result nor Minecraft chunk throughput.

The pruning-only/combined physical fingerprint is
`cafffc918e42d82be759ff0d84cadd72d8fb6a5a42f798440cb99686cbae6e0c`.

## Production: still failed

One final-combination run on seed `440088799599254137`, with unchanged clock
and allowances, correctly fails the COMPLETE assertion:

```text
UNKNOWN / WORK_EXHAUSTED
detail: Fixed global node/stage-key/stack allowance exhausted
globalNodes=32831 stageKeys=1999884 faces=64750
logicalWork=20093891 maximumStackDepth=247 elapsedMillis=2914
first-registration physical=1669175 diagnostic=0 receipt=330825
supply zero=13 positive=187326
diffusion zero=419914 active=0
```

The 2,000,000-key allowance includes in-flight work, so the completed-key count
can be lower at exhaustion. Elapsed time is time to failure. Comparisons with
earlier incomplete prefixes are not completed-work performance comparisons.
No budget, physical parameter, clock or production assertion was weakened.

## Fresh consumer/downstream checks

Luna fresh-compiled the solver, `NaturalMetrePlanSource` and four existing test
sources, putting fresh classes first on the classpath. The consumer is rebuilt
because Java inlines its executor-version constant.

| Direct entry point | Result | Scope |
| --- | --- | --- |
| `javac` | exit 0 | specified sources, not a full Gradle build |
| `GlobalHistoryObservationTest` | exit 0; 12,432 checks | shared-observation/native-read fixtures |
| `SharedNaturalRegionCompilerTest` | exit 0; 86 checks | shared-account/compiler fixtures; no native realization |
| `GlobalFinalHydrologyTest` | exit 0; 331 checks | finite inventory, merge/spill and funded-deposition fixtures |
| `NaturalNativeIntegrationTest` | exit 0; 46 checks | bounded 4,096-column diagnostic; no `--full-region`, continuous closure or game test |

The first Java launches had a PowerShell classpath parsing error; corrected
launches passed. Initial/corrected logs, exact commands, version and compiled
source hashes are retained in `build/qa-luna-history-integration-20261005/`.
Luna did not repeat production. Sol's fixture/production runs are separate.
Those runs originally had tool-console output only. The retained
`build/qa-sol-reverse-pruning/transcribed-tool-output-20261005.txt` is explicitly
marked as a transcription, not a newly executed run. It includes exact commands
and the original fixture/production output. Source hashes below were collected
after the run, not captured at compilation time; fresh downstream compilation
records its own source hashes. No product/test edits occurred between them.

Changed-source SHA256:

```text
GlobalNaturalHistory.java
930de4dd2781b065cfb565fe9718a7714d6b679e22352deb3930c250fae429fa
GlobalNaturalHistoryTest.java
19618f4da255ddd51b818bd8a16dc90fac048ae14e35a7fd69e108f7dd82ab24
```

Scratch classes/logs are not committed. Clean checkouts use the existing Gradle
entry points; this round does not establish an updated Gradle task-graph pass.

## Delivery boundary and next action

The full-history dependency footprint remains the blocker. No final natural
material/block/water bridge, all-landform acceptance, DEM validation, installed
natural candidate JAR or view-distance 8/12/32 game test follows from this change.
The older isolated snapshot benchmark remains separate from whole-game speedup.

The next design step is a versioned conservative multiscale feasibility experiment
against a complete independent reference, with actual signed boundary histories,
explicit error criteria, fixed physical clock and conserved resources. Supplied
reference ports validate an operator; they do not provide missing production
boundary authority. Further cache/dead-branch changes alone are not the primary
remedy, and production selection remains blocked.

The next test-only task and its technical review gates are specified in
[the multiscale spike design](GLOBAL_HISTORY_MULTISCALE_SPIKE_DESIGN_2026-10-05.md).
That document records a proposal, not an implemented or validated executor.
