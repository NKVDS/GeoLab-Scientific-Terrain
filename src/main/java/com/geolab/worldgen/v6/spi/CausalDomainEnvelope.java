package com.geolab.worldgen.v6.spi;

/**
 * Mode-A (Designated Landform System Mode) causal geophysical subspace envelope.
 *
 * <p>When a player explicitly requests a single landform system (e.g. {@code geolab:glaciated_alpine}),
 * Pre-Batch anchors crustal thickness and Airy isostatic base elevation inside this valid scientific
 * envelope for the active thermal zone so the world neither violates the player's command by
 * generating unrelated oceans/deserts nor violates earth science by placing glaciers on thin lowland crust.</p>
 */
public record CausalDomainEnvelope(
        String moduleId,
        String thermalCode,
        double minCrustThicknessKm,
        double maxCrustThicknessKm,
        double minIsostaticBaseM,
        double maxIsostaticBaseM,
        double minValleyFloorM,
        double maxSummitEnvelopeM,
        double targetElaM,
        boolean requiresSufficientReliefAboveEla
) {
    public CausalDomainEnvelope {
        if (minCrustThicknessKm <= 0.0 || maxCrustThicknessKm < minCrustThicknessKm) {
            throw new IllegalArgumentException("Invalid crustal thickness envelope");
        }
        if (maxIsostaticBaseM < minIsostaticBaseM || maxSummitEnvelopeM <= minValleyFloorM) {
            throw new IllegalArgumentException("Invalid elevation envelope");
        }
    }
}
