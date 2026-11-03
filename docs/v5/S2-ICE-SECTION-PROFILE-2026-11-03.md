# S2 explicit bedrock section adapter

## Scope

`S2IceSectionProfile` samples the explicit chain
`S2InheritedRelief(seed) -> S2RockfallHistory` into an ordered transverse
bedrock section. This is post-v6 finite dry-release bedrock history built on
inherited relief, **not glacier-carved bedrock**. It asserts no ice coverage,
ice surface, basal resistance, glacial history or paleo-ice reconstruction.

The seed constructor identifies both history versions and the full signed
64-bit seed. An injected `S2RockfallHistory` requires a nonblank identity from
its owner; that identity is caller-supplied provenance, not independently
verified against the inaccessible seed of the injected object.

## Coordinates and bounds

Requests specify a world-metre centre, integer flow vector, positive lateral
half-width and sample spacing. The normalized left perpendicular is
`(-flowZ, flowX) / hypot(flowX, flowZ)`. Samples run from negative to positive
lateral offsets and include the centre. Exactly 3 through 255 odd samples
must span both banks with the requested spacing; nonintegral interval counts
are rejected rather than resampled. The cap also bounds upstream calls to
at most four integer history samples per output sample (1020 calls).

Zero direction, nonfinite dimensions or coordinates, nonpositive dimensions,
world-envelope violations, even/fewer/over-budget samples and world-coordinate
precision collapse are rejected before history evaluation. All world points
remain within +/-30,000,000 metres. Extreme integer direction components are
normalized using floating-point `hypot`, without integer squaring overflow.

The history's public API samples integer world coordinates. Fractional section
points therefore use bilinear interpolation of the four surrounding
**double-precision `bedrockY` values only**, with no `rockTop` rounding,
cover addition or terrain-surface substitution. Integer points retain the
history's exact `bedrockY`.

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
The sandbox attempt failed creating its temporary classes directory with
`PermissionError: [WinError 5]`; the approved retry passed **41 checks** in
`work/s2-model/run-mqd6tq8c/results.json`.

Checks cover deterministic seeded/injected sampling and fingerprints,
coordinate and full-seed provenance, integer unrounded bedrock, independent
diagonal bilinear expectations, explicit mesh parameter forwarding and mesh
refusals, bounds/budget/precision rejection, extreme directions, and the
valid world edge. The pure verifier compiles all registered S2 sources before
running this selected test. Gradle `check` now includes
`verifyS2IceSectionProfile`; the full Gradle/Minecraft suite was not run.
