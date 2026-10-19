# CSG Selected Conservative Water Evidence

Source epoch: FORMAT7 selected conservative stock-roof water and default-OFF
rock-object identity reuse. These are QA migration results, not gameplay gates.

- `rock-identity-dedicated-20261018.log`: original failed invalid empty-process
  fixture; scientific empty-process refusal preserved.
- `rock-identity-dedicated-corrected-20261018.log`: corrected fixture, exit0/43s,
  12,672 equivalence checks. The initial candidate was then default ON.
- `selected-conservative-water-dedicated-20261018.log`: exit0/1m7s; cache default
  OFF verified, first selected-water84,504 checks and cross-JVM6/9 controls.
- `selected-conservative-water-final-dedicated-20261018.log`: exit0/55s;
  selected-water84,528, final snapshot/negative-limit/fallback controls,
  FORMAT6 4,312 checks and both selected/primal cross-JVM controls.
- `sources-before.json`: 790 SHA256 records, all main/test Java sources,
  build.gradle, gradle.properties and the unchanged internal JAR, captured
  before the full regression. These include existing unrelated dirty sources.
- `sources-after.json`: all790 hashes independently recomputed after terminal
  completion; zero source/build/internal-artifact drift.
- `broad.log`: exit0/7m2s,84 distinct verification tasks plus the existing source
  integration diagnostic;95 actionable tasks(91 executed,4 up-to-date).
  SHA256 `2d912a15552719720e22bcf15cae79907229e10486b1379157bfaaa293d77f3f`.
  Selected-water84,528 checks and cross-JVM6/9 re-pass in this matrix.

The diagnostic intentionally preserves the original `RATIONAL_BITS_EXHAUSTED`
stack trace and separately completes the explicit bounded-source observer with
`reason=NONE`. It is not an unexpected Gradle failure, a relaxed bit cap or
permission to use the old failing source algorithm in production. Broad JVM
performance samples are not pooled with the dedicated benchmark.

Internal historical JAR remains UNREBUILT at
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`;
it does not contain this new migration source. No installation was performed.

Commands use existing Gradle cache, offline/no-daemon/no-configuration-cache/
no-problems-report, `.gradle-local-5`, and explicitly exclude
`createMinecraftArtifacts`/`downloadAssets`. No dependencies/assets downloaded.

Scope/interpretation: see
[implementation record](../../../implementation/SELECTED_CONSERVATIVE_WATER_2026-10-18.md).
Raw per-JVM performance samples must not be pooled or converted to chunk/s.
