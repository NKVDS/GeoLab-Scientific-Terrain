# S18 post-failure reworking scenario and evidence

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

## Current .28 source promotion (2026-10-30)

The default generator now executes the four phases below under model
`v5-s1-post-failure-fluvial-reworking-history-v15`, source version
`0.3.8-playtest.28`. `generatePostFailureReworking` and
`planPostFailureReworking` remain compatibility aliases for the default path.
The initial physical mesh and parameters are retained. The facet solver is
not enabled; the frozen v14 fixture serves the rejected experiment only.
The 10% window remains an uncalibrated engineering scenario, not a measured
100-year alpine rate. A new world is required: v14 archives are strictly
refused, with `.27` retained for existing v14 worlds.

The parent observed the focused pure suite pass in 56 seconds: reworking 27,
scene 68,598, weak-band failure 73,425, transport 69,342, facet no-go 10,
tributaries 14, inherited weak band 59,190, witness 1,844, observation 136,
snow 65,601 and playable continuation 622,779 checks. The v15 scene fingerprint
is `2a39482c74c38f45adc12d8521a79c7868c7240fdfbdeb0644665bd78ba63037`.
Identity promotion changes the fingerprint from the historical candidate below;
the measured solid/water accounting and integer control differences listed
there are retained in this run. The witness has 17 sites (12 uplift, 1
unchanged, 4 lower), with 92 retention omissions: a conservative lower bound,
not proof of complete retention or sediment source mixing.

Both actual east-crossing water outlet edges are supported, with the other 62
exterior containment checks retained; this does not claim visible streams or
ponds. The `.28` candidate JAR is built and checked: SHA-256
`53EA829AD163FAE9844571819F03B15BBB6FF5AF8849F4E7EE1DDDD1B74D32E7`,
5,232,012 bytes; `verify_candidate_jar` passed with 2,443 classes and 65 JSON
files. The transformed client-class probe passed with actual Sodium `0.9.2` +
Iris `1.11.4` and the absent-mod control in about 20 seconds each, without a
window. Same-package isolated real-world fresh/save/independent-JVM reopen,
passive source-tracer and 4 reworking native-site controls passed; 16 saved
edits were read back. The tracer retains its explicit well-mixed assumption,
`voxel_exclusive=false` and 2,697 projection omissions. Its QA empty-stock
subprecision fix did not change production tolerances; failed a/b trials remain
diagnostic only. Detached native-NBT fresh/reopen passed separately in 31s
(`actual_world=false`), after the combined invocation refused an old isolated
JAR following the successful world task. `.28` is installed in the original
PCL2 instance and its SHA readback matches; old `.27` is backed up and other
mods/settings hashes are unchanged. Use a new seed73 world with the V5 S1
playable preset; reworking source `/tp @s -67 1137 -128`, receiver
`/tp @s -18 1091 -121`. The observed 5.002s save stall remains unresolved.
No GUI/FPS/shaders/long-flight OOM proof is claimed;
full acceptance remains 0/79 basic and 0/6 supporting.
Current release status is tracked in [PLAYTEST-28](PLAYTEST-28-2026-10-30.md).

## Historical pre-promotion candidate evidence (2026-10-30)

The remainder records the earlier opt-in candidate and its dated 25-check run.
Its default-v14, no-package and no-promotion statements describe that historical
state, not the current `.28` source.

This opt-in candidate uses the existing `SparseLandscapeEvolution` operators.
`V5S1SceneGenerator.generatePostFailureReworking(request)` executes it;
`planPostFailureReworking(request)` exposes its immutable plan. Default
`generate(request)`, the v14 model version and the installed playtest.27 path
remain unchanged. The candidate context identifies itself as
`v5-s1-post-failure-fluvial-reworking-candidate-v1`.

## Chronology

| Interval | Duration | Rain multiplier | Processes |
| --- | --- | --- | --- |
| Warm prefix | 0.9 x request duration | 1 | Stream erosion, hillslope diffusion, regolith production |
| Dry failure | 1 | 0 | Talus relaxation, bedrock slope failure |
| Post-failure warm reworking | 0.1 x request duration | 1 | Stream erosion, hillslope diffusion |
| Final dry settlement | 1 | 0 | Talus relaxation |

The 10% age window is an **uncalibrated scenario assumption**, not a measured
post-failure age or a calibrated alpine rate. The two dry one-year labels retain
the existing quasi-static event convention; they do not establish physical
failure or settling timescales. Total wet duration and rainfall remain the
request duration and its original rainfall budget. Production acts only in the
90% warm prefix. The candidate does not use the experimental facet solver.

All inherited node elevations, lithology, weak-band strengths, stream and
sediment coefficients, regolith/talus/failure parameters, boundary modes,
resource limits and tolerances are retained. Only context identity and the
explicit chronology differ. The candidate's terminal state passes the same
material, water, column, reconstruction and graph-stability checks through
`V5S1Checks.requireC1PostFailureReworking`; the default v14 C1 path rejects it.

## Focused evidence

`V5S1PostFailureReworkingTest` uses default request seed 73. Its explicit old
two-epoch control uses the identical candidate mesh and 90% warm prefix, then
the existing dry failure epoch. The candidate's first two full epoch records
and their transfer ledger equal that control exactly. The test also checks the
candidate mesh against v14 physical nodes and edges, the allowed post-failure
transfer kinds, the dry talus-only settlement, C1/C2 and integer solid output.

The final Gradle focused run passed 25 checks. A second control disables only
`STREAM_EROSION` in the post-failure epoch, keeping its 100-year duration,
rainfall multiplier 1, hillslope diffusion and final dry settlement. The first
two executed epoch records remain exactly identical. That disabled epoch has
no bedrock detachment, sediment entrainment, stream transport or boundary solid
export; enabling the stream process produces the positive ledger entries and
signed integer differences below. This separates the fluvial operator effect
from changes caused by hillslope diffusion alone.

| Observation | Result |
| --- | --- |
| Solver nodes | 545 |
| Integer solid columns changed versus failure prefix | 2,927 |
| Post-failure transfers | 13,285 |
| Integer surfaceY at least 1 block lower versus stream-disabled control | 1,006 |
| Integer surfaceY at least 1 block higher versus stream-disabled control | 1,544 |
| Integer bedrockTopY at least 1 block lower versus stream-disabled control | 1,114 |
| Post-failure sediment entrainment | 2,270.7209558985696 m3 |
| Post-failure summed stream edge transport | 163.2374222698268 m3 |
| Post-failure bedrock detachment | 1,119.1725505618087 m3 |
| Post-failure boundary sediment export | 15.80781573624355 m3 |
| Final total bedrock debit | 58,517.66549385821 m3 |
| Final deposited sediment | 58,350.7191080416 m3 |
| Final sediment export | 166.9463858165234 m3 |
| Solid residual | 8.208189683500677e-11 m3 |
| Water residual | -7.078051567077637e-8 m3 |

Scene fingerprint:
`52d980ed9719a76a2cbe51fb9d1e12021a6931080a80e2cb0f3afc2d90175c5d`.

`verifyV5S1PostFailureReworking verifyV5S1Scene verifyV5S1WeakBandFailure`
passed together with `--no-configuration-cache`, `BUILD SUCCESSFUL in 40s`.
The existing default scene passed 68,596 checks with fingerprint
`e447093db4e0e9b88fd0e4a44939548af076c5976937dee38fde66cc106485ad`;
the existing weak-band failure test passed 73,306 checks. Full focused output:
`build/s18-reworking-focused-tests-r3.log`. No JAR build or runtime task ran.

This is bounded solver and frozen-column evidence for one request. It does not
prove that changed columns are field-calibrated landforms, that released debris
has a resolved grain mixture, that entrained/exported sediment specifically
originates in the failure rather than warm-prefix regolith, or that every
request completes. Stream-edge transport is a sum of transfers, not a unique
sediment inventory. Resource exhaustion still refuses publication through
`history.requireComplete()`.

Integer differences are quantized output observations; crossing a block-height
threshold does not establish a continuous elevation change of at least 1 m.

No default generator, archive format, final-water adapter, Minecraft runtime,
installed JAR or save is switched to the candidate. Its production promotion,
compatible save identity, broader seed/request coverage and in-game appearance
remain outside this candidate implementation.
