# Exact Component Basin Water Evidence

Final-source dedicated run:485 independent mathematical controls plus4266
actual finite-history controls, exit0/20s/6 actionable tasks (3 executed,
3 up-to-date). Original single-basin exact head endpoints/stocks match. Actual
history has one basin, not evidence of natural multi-basin closure.

Historical source epochs are retained separately:

- `first-eager.log`: exit0/51s,9 tasks,249 mathematical/4266 actual controls.
- `deferred-intermediate.log`: exit0/37s,6 tasks,391 mathematical/4266 actual.
- `invalid-boundary-fixture.log`: exit1/21s. Synthetic fixture lowered one roof
  but still declared every boundary contact3m; invalid input fixture corrected
  to exact endpoint minima. No product budget/formula/rule was relaxed.
- `dedicated.log`: corrected final source,485 mathematical/4266 actual.
- `broad.log`: full frozen-source predecessor/new matrix, exit0/5m20s,
  85 actionable tasks (81 executed,4 up-to-date), including76 verify tasks
  and the original integration diagnostic.485 mathematical/4266 actual controls
  pass again; original rational-bit refusal is deliberately printed by its
  successful diagnostic, not a failed task. All eight frozen source/build
  hashes reread unchanged after termination; internal JAR also unchanged.

Frozen source SHA256 before broad execution:

| Artifact | SHA256 |
| --- | --- |
| SparseExactBasinStorage.java | 7ad65a147ce2ace45cbb794e361261a54ceae52053293c709ce46cce765f9e21 |
| SparseConservativeBasinWater.java | 08dfb1f931bf896d3a29a19b680d5d96d7d9ff9552541d07d04934e04db6014e |
| SparseExactBasinWaterTest.java | ab07d874069554db072e0f408996eca03da922c541686e5b2ae5098f92b2741a |
| CausalExactBasinWaterTest.java | 819ee67146a4c8261934ea8905a216748c4893a7b3020aa1959a5c7ad2748535 |
| SparseConservativeHydraulicDomain.java | 934242ec5b4891018f43bdee121cf92739dd3bc566a7298b3f2a65dc9f3d0ed9 |
| SparseExactHydraulicTopology.java | e8620c98feda4ba42b6eeb1e96c744711f8a43357a3a62df5856167f89f6fbf0 |
| SparseExactRoofStorageProfile.java | 4d9a41136a99b65e39577a3d1a6b9f85e7313c53e04ed21763206b36e6fd1bab |
| build.gradle | 88d2608bfc15ad4a6bbb07d3dde16f8add0a080706d603f8fb6b6605504d525c |
| first-eager.log | 7190616c070bac6e25b95407138a751d3f634fa29f93e59adaf4fd2fba2e5258 |
| deferred-intermediate.log | 5d40872f58375945c7f0093e2cf150dc4977866760909430ac2aa70fa6713650 |
| invalid-boundary-fixture.log | eafd1e19240da3a0a0265aae2fcf727d24b8e93580d6c96029c1e80de06a7f98 |
| dedicated.log | 495b95182a5ad49798950bb7d101df2f7f55e02317fc25273cad252a0b85ac73 |
| broad.log | af6647b9f7f0fee25a11c942a2f1cce5b7575a0c4e910894c1c170ec9a8786c8 |

Reproduce from authoritative checkout with existing cached Gradle:

```powershell
$verify = @(Select-String `
  -Path docs/feedback/evidence/CSG-SHARED-MARGINAL-SOURCE-20261017/broad.log `
  -Pattern '^> Task :(verify\w+)$' |
  ForEach-Object { $_.Matches[0].Groups[1].Value })
$verify += @('verifySparseExactBasinWater','verifyCausalExactBasinWater',
             'probeConservativeSourceIntegration')
& .\gradlew.bat --offline --no-daemon --no-configuration-cache `
  --no-problems-report --project-cache-dir .gradle-local-5 `
  -x createMinecraftArtifacts -x downloadAssets @verify --console=plain
```

Sandbox wrapper lock failure precedes tests, not a code/build regression.
Subsequent cached offline commands explicitly authorized cache-lock access;
no asset download, global-cache configuration change or dependency repair.
Internal JAR read back unchanged before AND after broad:
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.
Installed immutable playtest.10 is NOT rebuilt/replaced. New scientific and
numerical identities remain unselected/unpersisted; legacy routes unchanged.

Single-basin new solve is ~6.03% slower in same-JVM dedicated samples; this
does not establish production speedup. Retained heap, natural closure, native
light/FULL/render/reopen, long-flight/save-OOM and complete visible interactive
fresh chunks/s are not measured/proved. Full migration remains PARTIAL/ACTIVE.
