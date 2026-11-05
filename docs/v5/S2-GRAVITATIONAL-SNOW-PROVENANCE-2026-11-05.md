# S2 gravitational snow provenance integration

`S2SpatialGravitationalSnowRedistribution.evaluateWithProvenance` is an optional,
atomic integration of the existing gravitational redistribution result with
`S2TransportedSnowLayerHistory`. The existing evaluator, result, formulas and
fingerprint remain unchanged.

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
