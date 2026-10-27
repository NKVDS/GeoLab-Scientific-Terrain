# V5 TALUS 2026-10-27 evidence

Branch: `codex/v5-s1-minimal-scene-20261024`  
HEAD: `8cf47656ee3d4860bdf0195c42f805ad8063b479`

This archive records the bounded V5 S1 content prerequisite and the `.17`
headless exploration rerun. No windowed game, desktop control, or player save
was used in this round.

## Final regression

The authoritative combined regression is `content-combined-regression-final.log`:

```text
verifyV5S1DebrisFeatureWitness
V5_S1_DEBRIS_WITNESS_OK checks=7 candidates=69 corridors=9 talus_transfers=1324

verifyV5S1Scene
V5_S1_SCENE_OK checks=67482

verifyV5S1PlayableContinuation
V5_S1_PLAYABLE_CONTINUATION_OK checks=622779 ... hard_boundary=false

BUILD SUCCESSFUL
```

The final debris witness fingerprint is
`78d6458376d63c14d55dae17cb63300713505cf835adebfcd7068833dc7bfd93`.
The witness reuses existing `TALUS` transfers and only records bounded
transport/deposition corridors and wall-foot candidates. It does not implement
new collapse physics, detached boulder trajectories, debris cones, or a full
runout model. S27 remains candidate/partial.

`content-combined-regression.log` is an intermediate development log. It is
retained for failure history, but it contains temporary `DEBUG_NODE` and
`DEBUG_MAP` lines and must not be used as final verification evidence.

## Exploration limits

`RUN.md` and the fresh/reopen receipts document a real headless dedicated-server
run over 64 targets and 8 batches. No out-of-memory occurred in that bounded
run, but the fresh heap peak approached 2 GiB and server-lag warnings occurred.
This does not prove client FPS, client retained-heap behavior, or resolution of
the reported windowed-client OOM. Full V5 acceptance remains `0/79` and `0/6`.

## Source snapshot

The `source/` directory contains the final witness source, focused regression
test, and the Gradle task registration used for this slice. `SHA256SUMS.txt`
covers the archived files, including this final regression log and source
snapshot.
