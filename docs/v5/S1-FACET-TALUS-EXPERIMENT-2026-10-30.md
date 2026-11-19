# S1 Facet Talus Experiments: No-Go

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

Baseline date: 2026-10-30 (Asia/Shanghai). Developer experiment record only;
not a release, terrain increment or acceptance result. Part 1 remains 0/79,
supporting 0/6. The v1 baseline and subsequent bounded v2/v3 attempts are
distinguished below; none is production approved.

## Contract And Decision

The optional `SparseTalusRelaxation` triangle overload, baseline
`FACET_VERSION = sparse-dry-talus-pl-facet-v1`, tests the actual P1
(piecewise-linear) triangle gradient rather than only graph-edge slopes.
The legacy edge-only solver remains `sparse-dry-talus-relaxation-v1`.
Production `.27`, model `v5-s1-weak-band-cohesion-inherited-tributaries-history-v14`,
continues to use the legacy solver with slope 0.7, tolerance 1e-7 m and
256 sweeps; these inputs and the production chain were unchanged.

The bounded facet fixtures pass, but the coupled default seed-73 scene
exhausts 256 sweeps and returns `UNKNOWN / STEP_EXHAUSTED`. The terminal
dry trial accepts zero steps and zero years, restores its pre-trial geometry
and inventory, and publishes no terminal transfer ledger. The accepted warm
prefix and its solid/water accounting remain intact. A passing no-go test
proves honest refusal and rollback, not successful facet terrain generation.

**Decision: do not ship `.28` from this baseline.** Do not weaken tolerance,
increase the sweep budget or mint sediment supply to conceal this failure.
Candidate v2 was pending at that baseline checkpoint. Its later result and
the current v3 source are recorded below, rather than replacing the v1 evidence.

## Subsequent Bounded Attempts

Version `sparse-dry-talus-pl-facet-v2` enumerates at most seven nonempty
subsets of the three eligible pair directions. It recomputes stock, endpoint
and canonical-prefix limits, replays clamped executed volumes and ranks the
actual P1-gradient reduction. A 32-ULP ranking tie preserves equally effective
coupled candidates; it does not change the physical stopping tolerance.
The added nearly-level unequal-area fixture resolves in one sweep, including
a rotated case. The focused suite passed 103 checks. The actual default scene
nevertheless returned `UNKNOWN / TIME_STEP_UNRESOLVED`: no improving candidate
could execute at the available inventory resolution. This was not convergence.

Independent review then found that an empty eligible-direction list could
mislabel a supercritical, partially covered face as resolved. Current
`sparse-dry-talus-pl-facet-v3` distinguishes an unfunded bare face from a
funded downhill face having no admissible gradient descent. The latter is
explicitly unresolved. The new counterexample and rounded finite-supply case
require the exact refusal diagnostic and verify that reduced trial gradients
do not imply accepted terrain. Publication rolls back geometry, inventory and
transfers. The focused natural suite passed 111 checks and the landscape
evolution suite passed 363; physical inputs and resource limits are unchanged.

The actual default seed-73 v3 scene also refuses with
`TIME_STEP_UNRESOLVED`, detail
`Funded downhill talus facet has no admissible gradient descent`.
Its 10-check coupled regression confirms the identical accepted warm prefix,
zero accepted terminal steps/time, full terminal rollback and closed accepted
prefix budgets. A passing refusal test is not a terrain-content pass.
The production scene retains the exact v14 history fingerprint below.

**Current decision: keep the optional facet solver experimental.** Do not
replace the installed `.27` package or publish `.28` for this attempt.
Resolving the partially covered, coupled-face discretization is a larger
solver task; further traversal, tolerance and source-supply tweaks are not
authorized remedies for this recorded failure. No new visible terrain was
delivered by these experiments.

After the final v3 audit fix, the coupled refusal, production scene, debris
witness/observation, snow and playable-continuation tasks passed together
(`BUILD SUCCESSFUL`, 24s). The scene retained 68,593 checks and the exact
v14 history. Earlier in this batch the inherited-band/tributary/material/
failure regressions and `compileMaterialsQaJava` also passed. Full `check`,
new packaged-world tests and GUI playtesting were not run for this unshipped
experiment. The installed `.27` SHA-256 remained
`AE7E0E7A6CF6F05E17B7BD14BCCAC8FE70C2188E7B55363A153D535C7CD8144C`.

## Verification Snapshot

The baseline Gradle run completed `BUILD SUCCESSFUL` in 1m28s:

| Task / evidence | Baseline result |
|---|---|
| `verifySparseTalusFacetRelaxation` | 75 checks |
| `verifyV5S1FacetTalusExperiment` | 10 checks; `production_unchanged=true`, `experimental_no_go=true` |
| `verifySparseLandscapeEvolution` | 363 checks |
| `verifyV5S1Scene` | 68,593 checks; exact production history fingerprint below |
| Weak-band, tributaries, material, failure, witness, observation, snow and playable regressions | Passed |
| `compileMaterialsQaJava` | Passed |

Production history fingerprint:
`e447093db4e0e9b88fd0e4a44939548af076c5976937dee38fde66cc106485ad`.
The initial request named nonexistent `compileMaterialsSectionQaJava` and
was rejected before execution; the corrected task was `compileMaterialsQaJava`.
Focused reproduction commands (not a verbatim full-run transcript):

```powershell
.\gradlew.bat --no-configuration-cache verifySparseTalusFacetRelaxation verifyV5S1FacetTalusExperiment verifySparseLandscapeEvolution verifyV5S1Scene compileMaterialsQaJava
```

Sources: [solver](../../src/main/java/com/geolab/worldgen/natural/SparseTalusRelaxation.java),
[facet fixtures](../../src/test/java/com/geolab/worldgen/natural/SparseTalusFacetRelaxationTest.java),
[coupled refusal test](../../src/test/java/com/geolab/worldgen/v5/V5S1FacetTalusTest.java),
[task definitions](../../build.gradle), and [legacy contract](S1-TALUS-RELAXATION-2026-10-26.md).
No literature or physical calibration was verified. No GUI, morphology, FPS,
long-flight or OOM acceptance is claimed. No release bump or package was made.
