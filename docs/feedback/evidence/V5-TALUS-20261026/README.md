# V5 S1 Dry Debris Prototype Evidence

Date: 2026-10-26. Branch `codex/v5-s1-minimal-scene-20261024`; HEAD
`8cf47656ee3d4860bdf0195c42f805ad8063b479`. No branch switch, commit, push,
launcher deployment, GUI game or desktop interaction. All worlds below are
uniquely named isolated test worlds. No player or crashed save was opened.

## Product

`geolab-0.3.8-playtest.17.jar`, SHA-256
`3898254bcb3d2d8e13c636f6b850fc313349dcd95a7a5a19170b72de996a7993`.
Fresh and reopen receipts identify model `v5-s1-gravity-reworked-regolith-history-v7`
and history `ccc8d26bd1ae12ba7effae7c484ef6272fa5eb1bfa1fb33da8790fbd737f02c7`.
Product is an uncalibrated staged prototype, not production acceptance.

## Results

| Evidence | Result | Limit |
|---|---|---|
| `regressions-r2.log` | Landscape236, S1 67482, snow65601, continuation617659, synthetic S2 glacier9; successful | Snow/model uncalibrated; S2 is not S1 integration |
| `shared-regressions.log` | chronology131; history reconstruction; reconstruction work11743250; hydrology182; scalar119164; water transfer120; voxel187; rock provenance11; rock identity12672 | Focused pure engineering checks, not science, MC play or throughput acceptance |
| `playable-gradle.log` | Actual playable fresh/reopen, 9/10 full-height sample chunks; 18874368/20971520 sampled block reads; 86 gravity-altered columns each pass; 16 delayed-IO edits survive reopen; `(64,-48)` EMPTY->FULL | No 64-target exploration pass in this package; `client=false`; no FPS/OOM claim |
| `finite-client-gradle.log` | Actual finite fresh/reopen, 7/8 full-height sample chunks; 14680064/16777216 sampled reads; 86 altered columns each pass; 12 client distribution classes transformed in headless mode | No window, rendered client world, GPU or gameplay |

The 86 column probes read changed vertical block ranges in addition to the
standard full-height chunk samples, so the sample chunk/read totals above are
not total world I/O. Fresh/reopen storage TSV snapshots are included under
`worlds/`. Fresh and latest independent-reopen server logs and receipts are
included separately. Later QA launcher `latest.log` files represent reopen;
uniquely timestamped `.prior` logs represent fresh.

## Regression Failure Preserved

`regressions.log` is the initial failed run: a preexisting fixture supplied a
disconnected diffusion graph. It is retained as failure. The corrected
`regressions-r2.log` uses the supported fixture and passes; the failure was not
overwritten or relabelled.

## Failed Scientific Scope And Limits

S1 executes warm-rainfall history followed by a terminal dry gravity
adjustment. During development, simultaneous rain/gravity retained runoff in
a small fixture and existing C1 rejected unsupported lake hydraulics. That
raw diagnostic was not archived, so it is not reproducible acceptance evidence.
The phase-separated prototype does not implement wet debris/lake coupling,
rockfall source scars, grain sorting, runout or complete Part 1. It explicitly
closes gravity at all external ports. A graph edge condition is not a bound on
all continuum triangle gradients. No authoritative external literature or
field calibration was verified in this batch. See
`../../../v5/S1-TALUS-RELAXATION-2026-10-26.md`.

The playable outer world is still provisional analytic continuation v2. The
feedback OOM is not demonstrated fixed: no long flight, actual frame time,
retained-heap comparison or OOM reproduction was run in this package. Client
rendering and scientific calibration remain unverified. Complete Part 1
acceptance remains 0/79 plus 0/6 supporting deliverables.

## Archived Files

- `regressions.log`, initial negative fixture run.
- `regressions-r2.log`, successful focused generation regression.
- `shared-regressions.log`, successful shared solver/history/water/rock tests.
- `playable-gradle.log`, complete playable world task output.
- `finite-client-gradle.log`, finite world plus headless client class check.
- `worlds/playable-*.properties` and `worlds/finite-*.properties`, exact receipts.
- `worlds/*-section-storage-*.tsv`, fresh/reopen storage snapshots.
- `worlds/*-fresh-server.log` and `worlds/*-reopen-server.log`, retained native server logs.
- `client/headless-client-classes.log`, timestamped native client probe log.
- `source/`, exact relevant production sources used by these checks.
- `product.jar`, exact tested distribution JAR.
- `qa/`, isolated QA mod JARs used only for headless verification.
- `SHA256SUMS.txt`, hashes for every archived evidence file except itself.

The first failed fixture is reproduced in `regressions.log` with stack location
`SparseLandscapeEvolutionTest.talusConservationAndAtomicFailure:348` and
`IllegalArgumentException: Disconnected physical mesh`; it is not hidden by the
passing corrected fixture run.
