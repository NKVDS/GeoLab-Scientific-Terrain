# V5 Generation Identity and Outer Reopen Evidence

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

Date: 2026-10-25. Branch: `codex/v5-s1-minimal-scene-20261024`.

## Defect and Reproduction

The finite and playable generators previously shared only the finite scene model, seed and history fingerprint. Neither the playable codec nor the independent level-data identity named the outer continuation algorithm. A finite save could therefore be restored with a playable generator, and changing the outer implementation could silently change newly generated terrain.

The packaged regression `world-20261025-identity-red` reproduced the mode-swap defect before the fix: `V5 identity accepted: finite save cannot become playable`. This failed run is diagnostic evidence, not acceptance.

## Implementation

- Playable codec requires `continuation=v5-s1-provisional-analytic-continuation-v1`; missing and incompatible versions are rejected. Changes to the outer field, seam, snow or lithology require a version bump.
- `level.dat` independently records `geolab:v5_s1_generation`, including finite/playable mode and the relevant model versions. Restore checks this before attaching the archived scene.
- Legacy finite fixtures without the new stamp retain the existing finite identity. Early unstamped playable test worlds are not migrated; they are rejected. Their files remain unchanged by this work.
- The actual transformed `PrimaryLevelData` and registry-dispatch probe now has 50 checks, including both mode swaps, missing/corrupt identities, playable roundtrip and outer-column equality after restore.
- World receipts include mode, generation identity, checked chunk count and the new-chunk position. Gradle validates these fields.
- Playable reopen now generates remote chunk `(64,-48)`, checks all 8192 vertical blocks in each column and its heightmap, and verifies that the new chunk was saved FULL.

## Same-Package Results

Product: `build/libs/geolab-0.3.8-playtest.10.jar`. SHA-256: `a7f4d5f246d9998aaee2b88e2131678d766b2ace634a90c3a70dfc5eb2b92bfe`.

History fingerprint: `8148b2f0f5e1c6cd7cd0d4f145354caf23e1d20c599eeabfb875f1090ba93e6a`.

| Probe | Result | Scope |
|---|---|---|
| Scene | 66926 checks | Pure finite scene and unknown-boundary controls |
| Playable continuation | 3244 checks | Pure deterministic adapter; not scientific acceptance |
| Tall contract / recipe gate | 15 / 9 assertions | Height identity and preset admission |
| Native fresh / reopen | 3 chunks, 6291456 block reads each | Native palette/NBT, not an actual world or client |
| Playable fresh | 50 identity checks; 9 chunks, 18874368 reads | Actual isolated dedicated world |
| Playable separate-JVM reopen | 50 identity checks; 10 chunks, 20971520 reads | Actual world, existing edits and new outer chunk |
| Finite fresh | 50 identity checks; 7 chunks, 14680064 reads | Actual isolated dedicated fixture |
| Finite separate-JVM reopen | 50 identity checks; 8 chunks, 16777216 reads | Actual fixture and new finite chunk |

Playable evidence: `run-v5-s1-world-verification/trials/world-20261025-identity-outer-r3/{fresh,reopen}.properties`. Remote `(64,-48)` was `minecraft:empty` after fresh save and `minecraft:full` after reopen. Both receipts contain the same playable generation identity and product hash.

Finite evidence: `run-v5-s1-world-verification/trials/world-20261025-identity-finite-r1/{fresh,reopen}.properties`. Native evidence is under `run-v5-s1-native-verification`; the prior evidence directory was preserved by the existing task.

`world-20261025-identity-green1` passed the initial identity fix but used the older nearby new-chunk check. The later outer-r3 run is the stronger continuation evidence. The attempted outer-r2 run stopped at QA compilation because `ChunkPos` fields are private in this MC version; the test now uses public coordinate methods. No successful result is attributed to that failed attempt.

## Limits and Remaining Work

This is an identity, loading and storage repair, not completion of Part 1. The outer terrain still uses provisional analytic fields and a finite-edge transition, not shared G1/C1 frozen causal history. Named feature families and deterministic columns do not qualify as scientific landform evidence. The acceptance ledger stays at **0/79 basic items and 0/6 supporting packages**.

The ordinary `minecraft:normal` preset tag now lists only the explicitly labeled V5 S1 playable prototype. The legacy `geolab:scientific_region_terrain` finite S1 route remains available as a development/QA fixture but is not in that ordinary list. This entry cleanup does not make the S1 prototype a comprehensive V5 world: the complete Part 1 content and a client/PCL2 creation route still need implementation and validation without changing saved worlds. The later isolated continuation run and its limits are recorded in [S1 implementation record section 26](S1-IMPLEMENTATION-2026-10-24.md).

Modern positive water remains unsupported at the unclosed boundary: tests explicitly expect `BOUNDARY_UNKNOWN`, not a successful lake or water body. No client, PCL2 installation, visual route, gameplay performance or scientific calibration was tested in this batch. A roughly five-second shutdown-save wait warning occurred in playable fresh runs; saves completed, but no performance acceptance follows from this probe.

All test worlds are newly created disposable fixtures under this worktree. No player saves, launcher preferences or language settings were accessed or changed. No branch switch, commit or push was performed.

## Paleo-Glacier Integration Audit

The separate low-relief S2 fixture does not establish applicability to S1. A new regression executes the actual S1 warm-rainfall prefix, binds the existing S2 ice survey to that exact execution, and confirms `UNKNOWN/SHALLOW_ICE_SUPPORT_EXCEEDED`. `requireComplete()` rejects publication. No solver threshold was relaxed. `verifyV5S2PaleoGlacier` passed with 9 checks; the fixture fingerprint remains `78c4a184dee4a543d2cad147235e82fbfb225ec3f1ff82f63ebb6af67dfa25f9`. An initial test used the wrong exception type; it was corrected to the existing `IllegalArgumentException` rejection helper and rerun successfully.

This test-only change does not alter the packaged product hash above. The next integration requires a physically supported ice domain, climate and boundary evidence, plus meltwater handling; blindly applying the low-slope fixture to S1 is not an implementation path.
