# S2 gravitational snow provenance integration

> **S2 阶段档案（2026-11-13 对齐说明）**：本文为 S2 演进切片，凡与 **[V5 总纲](README.md)** 冲突之处，均以总纲为准。

`S2SpatialGravitationalSnowRedistribution.evaluateWithProvenance` is an optional,
atomic integration of the existing gravitational redistribution result with
`S2TransportedSnowLayerHistory`. The wrapper preserves the existing result and
fingerprint format. Its implementation increment also changed the donor capacity
check to a tolerant upper bound; near-zero capacities still have unresolved
subtraction-roundoff behavior. The successful test uses larger artificial
capacities and does not establish reliability in that extreme regime.

The integration first runs the public production redistribution evaluator on
`S2InheritedRelief`. After a complete result, it reconstructs exactly this source
plan:

```text
climate plan       = caller climate plan
events             = generated redistribution events
source work limit  = completed redistribution source-history operations
```

It then runs a fresh transported-snow provenance evaluation. Completion requires
the fresh provenance source history to equal the authoritative source history in
the redistribution result. A failure, cancellation, invalid limit or exhausted
budget returns no redistribution or provenance component.

## Final-surface analysis path

`S2SpatialGravitationalSnowRedistribution.evaluateOnSurface` accepts a continuous
final-surface elevation sampler and a stable surface identity. Elevations are
sampled at the analysis coordinates as continuous values; this path does not use
the rounded native block top. Both the identity and sampled elevations are bound
into the existing redistribution fingerprint.

This is an analysis API only. It does not wire the sampler into world generation
or change which surface the generator builds.

The v7 adapter uses the same seed-bound chain as the current generator:
inherited relief, rockfall, then runoff. Its slope surface is the continuous
`bedrockY() + coverMetres()`, before native block-height rounding. This is a
frozen terrain surface: snow redistribution does not yet update its geometry.
Only exactly integral world-coordinate samples in the supported domain are
accepted, including the analysis rectangle's exterior neighbour centres.
Fractional coordinates are rejected rather than silently rounded.

The climate/source ledger still stores its inherited-relief bed sample and
caller-prescribed climate surface elevations. Those are distinct from the v7
slope elevations in redistribution geometry. The adapter does not recalculate
climate forcing, establish natural snow cover, or join the optional provenance
wrapper to this new surface. Surface evaluation cost is not included in the
redistribution operation counter; no game-generation performance claim follows.

The concrete entry point is `S2RunoffGravitationalSnowRedistribution.evaluate`.
Its focused test passed 26 checks, including exact continuous v7 sample and
identity agreement, repeatability, coordinate rejection and cancellation.
Report: `work/s2-model/run-jhw4hmmz/results.json` (`passed: true`, read back).
The affected original redistribution test passed 211 checks using the same
compiled classes. No Gradle or Minecraft execution was performed. The sandbox
denied output-directory creation and subsequent class/report reads; the tests
and report read succeeded after approved execution outside that sandbox.

## Cost and limits

The source history runs once inside redistribution and once again inside the
transported-snow evaluator. This deliberate rerun independently validates the
provenance replay rather than trusting a supplied intermediate object.

The redistribution plan's `maximumOperations` and the wrapper's
`maximumProvenanceOperations` are separate caps. They bound their respective
evaluators; neither value is a total runtime or combined-work cap. The provenance
limit must be from 1 through
`S2TransportedSnowLayerHistory.MAXIMUM_PROVENANCE_OPERATIONS`.

## Scientific boundary

The added result reports water-equivalent mass provenance under the transported
snow model's existing homogeneous proportional-withdrawal policy. It introduces
no new formula, unit conversion, gravitational routing rule, snow policy or
physical ice mutation. It does not infer physical snow layers, stratigraphy,
compaction, firn, glacier state, snow age, avalanche dynamics or valley origin.

Its new SHA-256 identity binds a version-specific provenance-wrapper identifier,
the unchanged redistribution fingerprint and the transported-provenance
fingerprint. It does not replace or reinterpret either existing fingerprint.
