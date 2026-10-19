# Primal Routing Archive Evidence

- `wrapper-lock-refusal.log`: sandbox wrapper lock denial before compilation.
- `legacy-baseline.log`: pre-edit FORMAT2-5 encodings,exit0/20s/5 actionable
  tasks (2 executed,3 up-to-date).
- `test-api-compile-failure.log`: source receipt accessor,test compile exit1/23s.
- `test-refusal-expectation-failure.log`: stock-trace code incorrectly expected
  the absolute-height law's code,exit1/21s. Only test expectation corrected.
- `dedicated.log`:exit0/34s/8 actionable tasks (5 executed,3 up-to-date),4311
  archive,5 writer/8 reader and4265 actual-history checks.
- `broad.log`:exit0/6m23s,81 distinct verify tasks plus diagnostic,91 actionable
  tasks (87 executed,4 up-to-date). Nine frozen source/build hashes and unchanged
  internal JAR checked after completion. Original bit-cap diagnostic refusal
  is expected; broad-JVM timings not pooled with dedicated samples.

Frozen source/build hashes:

| Artifact | SHA256 |
| --- | --- |
| CausalRockManifestArchive.java | 12bc8670fa1a08849767fa03c1bbda9bc3eaa98d61682f530ffc79d72f0916c7 |
| CausalPrimalManifestArchiveTest.java | dcc6a693ad37b87389199ab635ea9027bea4a063e63264844b98be2455de47d5 |
| build.gradle | 162d6505d25b9daabc7129066269871b15c16bf7522c4b6d74751941b72d7814 |
| SparseLandscapeEvolution.java | 105914c5bc44084cc9818139e8074f0197cf0e6bb07178fb369b71e6fce7997f |
| NaturalSparseParentPlan.java | f98f7779088d221104e8ecdfbe9b89ffa947fe88333e579ed8bfce8c1919fc13 |
| SparseHistoryReconstruction.java | b7f60d23dd63d60c591975e73ef7fb31094d37df8cbcd2292484d451b13a8701 |
| CausalRockComponentCompiler.java | f6a18d6dc0cbf7378eea59077fc6f36a23c871667c3611c315c6fc502b8ac0bc |
| CausalRockEvolutionCompiler.java | 3220be396f3bc7d1387c81e24b5435c4c3b34c621acd10422f5c8850a89e1ad2 |
| CausalMultiBasinHistoryTest.java | 46cc1feacf8b9f65853d0c44425fefa3870d256b115bf441d35c31687b697ef9 |
| wrapper-lock-refusal.log | 5683bf3dec3ce41f5f74e653414bacef4807a62d82255e73266483fbdf512335 |
| legacy-baseline.log | 33f91c635c5a2b51763f8b39e274a5d08a0ebe6a0fce96be17b3a9db000ac80f |
| test-api-compile-failure.log | 4f6350a440d9b8f0994d0bdcd633cebc86a36813c3a956817d0f36959f4f6714 |
| test-refusal-expectation-failure.log | 88fc2890273bbce62adc069463ff46cf2b647a361adebc78d19430b35228b912 |
| dedicated.log | 189414131ddc5778833f6aafa8e7da754d9e7916c05f7bc6c3846ee5473f32f1 |
| broad.log | d81fba8c88f808ebb9523da8a6b1459b8e213a82f7f19da9416aed6ef04eeb01 |

Pre-edit golden encodings, fixed into compatibility test:

| Format | Bytes | SHA256 |
| --- | --- | --- |
| 2 | 2967 | 48d0ed7218098597d02352297b4af925099394c7a3833c76bc256a72ff07e5d9 |
| 3 | 3055 | ea631cc8d4afe039e6f737c6c27131a48339da52e689cf2c7c26f9617ff59a6b |
| 4 | 3173 | 0fa685d99385bc201f3a7039fb5d4d969ab21ba3a7c059726ab6ac88c0e57ebc |
| 5 | 3191 | c5d81d439198ea0ed7490fabaef18b8ae0a92898ce2cd4d7dd4ba891d5a15c7a |

```powershell
$verify = @(Select-String -LiteralPath docs/feedback/evidence/CSG-PRIMAL-ROUTING-20261018/broad.log `
  -Pattern '^> Task :(verify\w+)$' | ForEach-Object { $_.Matches[0].Groups[1].Value })
$verify += @('verifyCausalPrimalManifestArchive','verifyCausalPrimalManifestArchiveCrossJvm','probeConservativeSourceIntegration')
& .\gradlew.bat --offline --no-daemon --no-configuration-cache --no-problems-report `
  --project-cache-dir .gradle-local-5 -x createMinecraftArtifacts -x downloadAssets @verify --console=plain
```

Decoded inputs have no exterior/world authority. Conservative water observers
are explicitly invoked, not persisted selection. Dedicated actual-history total
median194.2368ms/216960560 cumulative thread bytes is not retained heap or full
chunk throughput. No speedup claim. No installation; unrebuilt internal JAR:
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.
M0-M7/full migration partial; real-client goals unmeasured/unachieved.
