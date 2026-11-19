# S2 explicit bedrock section adapter

> **S2 阶段档案（2026-11-13 对齐说明）**：本文为 S2 演进切片，凡与 **[V5 总纲](README.md)** 冲突之处，均以总纲为准。

## Scope

`S2IceSectionProfile` v2 samples `S2InheritedRelief(seed).elevation(double, double)`
directly into an ordered transverse bed section. The inherited field is
uncalibrated and is used only as a hypothetical pre-ice bed. The previous
v1 adapter incorrectly selected post-v6 dry-release `S2RockfallHistory` for
this stage; that later source is no longer the default or injection type.
This is **not glacier-carved bedrock**. It asserts no ice coverage or thickness,
ice surface, basal resistance, glacial history or paleo-ice reconstruction.

The seed constructor identifies the inherited-field version, full signed
64-bit seed and uncalibrated pre-ice hypothesis. An injected
`ContinuousBedSource.elevation(double x, double z)` requires a nonblank
identity. Continuity, chronology and identity remain caller contracts, not
independently verified geological provenance.

## Coordinates and bounds

Requests specify a world-metre centre, integer flow vector, positive lateral
half-width and sample spacing. The normalized left perpendicular is
`(-flowZ, flowX) / hypot(flowX, flowZ)`. Samples run from negative to positive
lateral offsets and include the centre. Exactly 3 through 255 odd samples
must span both banks with the requested spacing; nonintegral interval counts
are rejected rather than resampled. The cap bounds source evaluation to
one continuous call per output sample (255 calls).

Zero direction, nonfinite dimensions or coordinates, nonpositive dimensions,
world-envelope violations, even/fewer/over-budget samples and world-coordinate
precision collapse are rejected before source evaluation. All world points
remain within +/-30,000,000 metres. Extreme integer direction components are
normalized using floating-point `hypot`, without integer squaring overflow.

Fractional section points go directly to the continuous double-precision
source without integer rounding or bilinear interpolation. No cover or later
dry-release history is added. Nonfinite source elevations are rejected.

The immutable result carries ordered `lateralMetres` and `bedMetres`, the
complete request as its coordinate summary, source identity, and SHA-256
fingerprint over the adapter version, source identity, request and sampled
double values.

## Mesh boundary

`toMeshProfile(iceSurface, lockSideWalls, beta, evidence, layers)` forwards
all five caller inputs explicitly and unchanged. It neither chooses a surface
nor fabricates dry banks. `S2IceSectionMesh` retains its existing validation;
a section entirely below a caller-supplied surface still fails dry-bank
validation. No flow, erosion or world-generation admission is added.

## Verification

Targeted command: `python tools/verify_s2_model.py --only S2IceSectionProfileTest`.
The sandbox attempt failed creating `classes` with `PermissionError: [WinError 5]`;
the approved retry passed **55 checks**, recorded in
`work/s2-model/run-cpv8z469/results.json`. Only the profile test was executed.
Checks cover deterministic seeded/injected sampling and fingerprints,
coordinate and full-seed provenance, exact inherited elevations, fractional
continuous-source coordinates and call counts, explicit mesh parameter forwarding and mesh
refusals, bounds/budget/precision rejection, extreme directions, and the
valid world edge. The pure verifier compiles all registered S2 sources before
running this selected test. Gradle `check` now includes
`verifyS2IceSectionProfile`; the full Gradle/Minecraft suite was not run.
