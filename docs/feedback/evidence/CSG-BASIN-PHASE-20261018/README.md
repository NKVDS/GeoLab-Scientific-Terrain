# Original-Face Basin Phase Evidence

- `invalid-duplicate-fixture.log`: exit1/31s. Synthetic duplicate fixture used
  an absent ID; valid foreign-face gate fired before expected duplicate gate.
  Corrected to duplicate a real ID, preserving both product rejection rules.
- `dedicated.log`: corrected final-source exit0/28s,8 actionable tasks
  (5 executed,3 up-to-date).361 independent multi-pool flood/polygon controls,
  8413 actual finite-history/source checks plus old54/12093 phase controls.
- `broad.log`: frozen-source predecessor/new matrix exit0/6m4s,87 actionable
  tasks (83 executed,4 up-to-date):78 distinct verify tasks plus the diagnostic
  and build/helper tasks. All eight frozen source hashes and internal JAR hash
  read back unchanged after completion. No gameplay or universal speedup claim.

Frozen source SHA256 before broad:

| Artifact | SHA256 |
| --- | --- |
| SparseConservativeBasinPhaseFootprint.java | c2909e70b97d26c0963aab6acd1a1862f1af806dd3e05ca3d8957f19fb4af41a |
| SparseConservativeSedimentStratigraphy.java | 6f6450c0dd844951e93e1cb6209a85ff2a7d1f8e736da53ff9d42477883742eb |
| SparseSedimentSlabIntegrator.java | 4f6b9b39c7a3a70984a8c843d33e080349a6555bf414a0e68090c954659ea49c |
| SparseConservativeBasinWater.java | a837967c017c710bf26054ac896bf1c7d31a25a8c196c7d8ed76718c9ddef696 |
| SparseBasinPhaseFootprintTest.java | 6a9fe9493e734e4e15066a914a627b2d4a79b6cdd018678952499b438a4680a0 |
| CausalBasinPhaseFootprintTest.java | caaab3eef9fb6805bb8fbed681fddeb116dc383a00019d33db04b3815a14b057 |
| SparseConservativePhaseFootprintTest.java | 2309eae6b66ddd8014a46ba44ba3114b3d6b9d711cdf0dad6dfb91cc15a212dc |
| build.gradle | 6e375626f9db83e9563a8758b5e518146582581aa66806b3f21a7f8431e4707f |
| invalid-duplicate-fixture.log | b5523a6edfca6015702eae6cb8cfbe5c563f584da833e76818750eac5073d2e6 |
| dedicated.log | 2cc3529877e8c847cffb7c7e9fb9347db071bbe0b1e1ef453df71bb48ab617e0 |
| broad.log | 5a5ac66227571e394577c158c71025095a45fe188a4631f5eb6130a4433fe400 |

```powershell
$verify = @(Select-String `
  -Path docs/feedback/evidence/CSG-EXACT-BASIN-WATER-20261017/broad.log `
  -Pattern '^> Task :(verify\w+)$' |
  ForEach-Object { $_.Matches[0].Groups[1].Value })
$verify += @('verifySparseBasinPhaseFootprint','verifyCausalBasinPhaseFootprint',
             'probeConservativeSourceIntegration')
& .\gradlew.bat --offline --no-daemon --no-configuration-cache `
  --no-problems-report --project-cache-dir .gradle-local-5 `
  -x createMinecraftArtifacts -x downloadAssets @verify --console=plain
```

Initial sandbox wrapper-cache lock failure precedes compilation. Subsequent
commands explicitly authorized cached offline Gradle access, not asset download,
cache reconfiguration, dependency repair, launcher or installation changes.
Internal JAR read back unchanged during broad:
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.

The diagnostic deliberately prints the preserved original
`RATIONAL_BITS_EXHAUSTED` counterexample and stack, then verifies the bounded
route completes within unchanged policy. This is an expected negative control,
not a failed Gradle task. Broad-run timings remain separate from dedicated
samples; do not pool the two JVM runs.

No retained-heap/upstream/finite-solve/native/light/FULL/client acceptance.
Single-basin per-pool geometry ~5.70% slower than old single-pool observer in
same-JVM dedicated samples. Source query still allocates~17MB. Full migration
and200-250 complete interactive visible fresh chunks/s remain unachieved.
