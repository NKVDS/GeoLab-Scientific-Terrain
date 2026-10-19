# Shared Height-Marginal Source Evidence

All runs offline with cached dependencies; createMinecraftArtifacts and
downloadAssets excluded. No production default, deployment or player changes.

- `shared-marginal-first-20261017.log`: initial source epoch, exit0/1m34s.
  Both mathematical routes662 checks; actual shared history2943. Shared
  full-support query completes; duplicated easy-path selectors still allocate
  more on the small fixture. Historical candidate, not final-source evidence.
- `shared-marginal-no-repeat-20261017.log`: revised source epoch,
  exit0/1m58s,8 actionable tasks (6 executed,2 up-to-date). Both mathematical
  routes662; bounded history1836; shared history2944. Full and small costs are
  alternating same-JVM pairs, not cross-run ratios. Original failed query
  still refuses with original work898756. New shared query work2073041;
  phase join2116291. Full query835ms/~218MB remains a production blocker.
- `broad.log`: frozen-source full predecessor/shared matrix, exit0/7m26s,
  83 actionable tasks (79 executed,4 up-to-date). All74 verify tasks and the
  original integration diagnostic completed. All seven frozen source/build
  hashes below were reread unchanged after termination. The original diagnostic
  deliberately prints its retained RATIONAL_BITS_EXHAUSTED refusal/stack trace;
  its bounded control completes and the task/build pass, not an uncaught failure.

Frozen source SHA256 before broad execution:

| Artifact | SHA256 |
| --- | --- |
| SparseSedimentSlabIntegrator.java | c4a8a32f41bf08ee6121200c5c5dfdcd5af478a2bb3713863d9a71968091c1f7 |
| SparseConservativeSedimentStratigraphy.java | c01a1fd8afb40fea86b4598e92608f40859138267ec679c567129e3b5122f0ca |
| SparseConservativePhaseFootprint.java | dddfefda424d2c90bb6e0ed544aceafad8df73a5f7994999e8902dbc70dd1a9c |
| SparseSedimentBoundedMomentTest.java | 30ad2b6a04b802e9d9606e65298b82a0b47e6d92f3600826a3f943e081037229 |
| CausalConservativeBoundedMomentTest.java | 6279dadc5cf4a36352ac3157a1cb23551eff2f4c067cb94d82295cfdaff8102f |
| SparseConservativeSourceIntegrationProbe.java | 54788da079bb2d574e3461bb5197c3916f5f6560923376fc6cebcf9f3f2050d8 |
| build.gradle | d492c73ef1820411412123e25b03c79fe9e628b8290ed1f5de60f40f21b1e338 |
| shared-marginal-first-20261017.log | d6e6538cc1285e03dfec2a92fc22fe01ce07378f558c3505af1e46b635211ba5 |
| shared-marginal-no-repeat-20261017.log | 37dffc141238dd3c960f901866a141a5a25102c727202fb974961912a1859d08 |
| broad.log | 373cb8089fcd2711aead7345677677ae51578f2ee6e94d04c1768cc29b783023 |

From the authoritative checkout, reconstruct the same70 predecessor verify
tasks from their archived log (task lists independently compared equal):

```powershell
$verify = @(Select-String `
  -Path docs/feedback/evidence/CSG-CONSERVATIVE-PHASE-FOOTPRINT-20261017/broad.log `
  -Pattern '^> Task :(verify\w+)$' |
  ForEach-Object { $_.Matches[0].Groups[1].Value })
$verify += @(
  'verifySparseSedimentBoundedMoments',
  'verifyCausalConservativeBoundedMoments',
  'verifySparseSedimentSharedMoments',
  'verifyCausalConservativeSharedMoments',
  'probeConservativeSourceIntegration'
)
& .\gradlew.bat --offline --no-daemon --no-configuration-cache `
  --no-problems-report --project-cache-dir .gradle-local-5 `
  -x createMinecraftArtifacts -x downloadAssets @verify --console=plain
```

Cached Gradle wrapper lock needs permission outside the workspace sandbox;
this is not an asset download or dependency repair. No global-cache settings
are modified. Internal JAR SHA256 independently read back unchanged:
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.

This is actual finite-history and numerical-kernel evidence, NOT natural
hydraulic closure, retained heap/GC/frame tails, native/light/FULL/client or
complete visible interactive fresh chunks/s acceptance. Installed/internal JAR
is not rebuilt or deployed by these tests.
