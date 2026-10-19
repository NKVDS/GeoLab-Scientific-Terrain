# Primal Stream Routing Evidence

- `original-counterexample.log`: old executed multi-basin history refuses
  `SADDLE_RECEIVER_UNRESOLVED`; first failed expectation, exit1/21s.
- `original-localized.log`: same refusal with original retained node/region
  positions, exit1/18s. Valid scientific refusal, not bypassed by the candidate.
- `test-api-compile-failure.log`: test-only API mismatches, exit1/23s.
- `invalid-one-step-assumption.log`: actual strong history takes adaptive
  substeps; false test precondition, exit1/21s. Strong case retained; separate
  actual one-step control added for the independent per-source epoch oracle.
- `dedicated.log`: corrected production candidate exit0/48s/8 actionable tasks
  (6 executed,2 up-to-date),4263 new checks plus old controls. Dedicated cost
  samples belong ONLY to this run. Two subsequent negative controls change
  final test source, not production or benchmark formulas.
- `broad.log`:exit0/6m13s,79 distinct verification tasks plus preserved diagnostic;
  88 actionable tasks (85 executed,3 up-to-date),4265 new checks. Seven frozen
  source/build hashes and unchanged internal JAR verified at completion. Frozen
  sources below describe this final broad run, not earlier failed test files.
  Original bit-cap refusal is an expected diagnostic control; broad-JVM cost
  samples are not pooled with the dedicated run.

| Artifact | SHA256 |
| --- | --- |
| SparseLandscapeEvolution.java | 105914c5bc44084cc9818139e8074f0197cf0e6bb07178fb369b71e6fce7997f |
| NaturalSparseParentPlan.java | f98f7779088d221104e8ecdfbe9b89ffa947fe88333e579ed8bfce8c1919fc13 |
| SparseHistoryReconstruction.java | b7f60d23dd63d60c591975e73ef7fb31094d37df8cbcd2292484d451b13a8701 |
| CausalRockComponentCompiler.java | f6a18d6dc0cbf7378eea59077fc6f36a23c871667c3611c315c6fc502b8ac0bc |
| CausalRockEvolutionCompiler.java | 3220be396f3bc7d1387c81e24b5435c4c3b34c621acd10422f5c8850a89e1ad2 |
| CausalMultiBasinHistoryTest.java | 46cc1feacf8b9f65853d0c44425fefa3870d256b115bf441d35c31687b697ef9 |
| build.gradle | 903dca0cbb974b5c8cc94261a8e878713f942850986bb70a9fc633e19d1f3163 |
| original-counterexample.log | 8c189929f18f89065bb77dc5d46b708bc59dd5a2c6cadee0299f180a124b068b |
| original-localized.log | f1f6e5b6af8130dc953dbaba471107bbd639014fe11e98d35341cf08966529b5 |
| test-api-compile-failure.log | a214297befd6de76875cc9e809291891e5cadc2f4d5b6a847307063a02de479a |
| invalid-one-step-assumption.log | 5043cb5aef8dc5bbdc00339406589df1929d153c11644a537cdb032a12a2cb5b |
| dedicated.log | 99d21f8b936d9ab86911926ea136abcb5eb7d4e443d688df44583869854580df |
| broad.log | 636b03f8a952bb69fd7c8b2ee4cb361392af7b7a4aadb66cc1cd3d5cc430b5b1 |

```powershell
$verify = @(Select-String -Path docs/feedback/evidence/CSG-BASIN-PHASE-20261018/broad.log `
  -Pattern '^> Task :(verify\w+)$' | ForEach-Object { $_.Matches[0].Groups[1].Value })
$verify += @('verifyCausalMultiBasinHistory','probeConservativeSourceIntegration')
& .\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets @verify --console=plain
```

Initial sandbox wrapper lock access denied preceded compilation. Re-execution
explicitly authorized cached offline Gradle, not asset/dependency downloads.
Unrebuilt internal JAR before broad:
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.

Actual two-pool FINITE LAB history is not natural evolving closure. Dedicated
samplewise total197.988ms/216710424 cumulative thread bytes, NOT retained heap,
per-chunk cost, full gameplay throughput or demonstrated acceleration. Natural
closure, new-model persistence/dispatch/native/lifecycle/real-client acceptance
remain open. No installed JAR/save/launcher/assets/default changes.
