package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.MetreGenerationEvents;
import com.geolab.worldgen.metre.SpatialMetreMaterialLedger;
import com.geolab.worldgen.metre.SpatialMetrePlanCompiler;
import com.geolab.worldgen.metre.StagedMetreHydrology;
import com.geolab.worldgen.metre.StagedMetrePatch;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable physical witness attached by a native batch entry point.
 *
 * <p>The producer id is provenance only.  It is deliberately ignored by the
 * final classifier: a batch cannot turn a requested name into a landform.
 * The classifier consumes the measured one metre geometry and the executed
 * event stages below.  This keeps the event graph and the final shape tied to
 * the same candidate identity.</p>
 */
public record NaturalLandformWitness(String producerId, String geometryFingerprint,
                                     MetreGenerationEvents.Lineage lineage,
                                     long changedColumns, long wetColumns,
                                     long depositedColumns, double reliefMetres,
                                     String evidenceFingerprint) {
    public NaturalLandformWitness {
        text(producerId); text(geometryFingerprint); text(evidenceFingerprint);
        Objects.requireNonNull(lineage, "executed lineage");
        if (changedColumns < 0 || wetColumns < 0 || depositedColumns < 0
                || !Double.isFinite(reliefMetres) || reliefMetres < 0)
            throw new IllegalArgumentException("Invalid measured landform witness");
    }

    /** Measure the exact final dry/material/water objects supplied to a candidate. */
    public static NaturalLandformWitness capture(String producerId, StagedMetrePatch dry,
            StagedMetreHydrology water, SpatialMetreMaterialLedger materials,
            MetreGenerationEvents.Lineage lineage) {
        Objects.requireNonNull(dry); Objects.requireNonNull(materials); Objects.requireNonNull(lineage);
        if (!materials.binds(dry)) throw new IllegalArgumentException("Witness materials do not bind final dry geometry");
        if (water != null && !water.witness().dryFingerprint().equals(dry.witness().patchFingerprint()))
            throw new IllegalArgumentException("Witness water does not bind final dry geometry");
        var b = dry.bounds(); long changed = 0, wet = 0, deposited = 0;
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (int z = b.minZ(); z < b.minZ() + b.depth(); z++) for (int x = b.minX(); x < b.minX() + b.width(); x++) {
            double surface = materials.finalSurfaceY(dry, x, z);
            min = Math.min(min, surface); max = Math.max(max, surface);
            if (Double.compare(surface, dry.stagedHostHeight(x, z)) != 0) changed++;
            if (Math.floor(surface) > Math.floor(dry.stagedHeight(x, z))) deposited++;
            if (water != null && water.stagedColumn(x, z).waterFirstAirY().isPresent()) wet++;
        }
        String geometry = geometryFingerprint(dry, water, materials);
        String evidence = NaturalDigests.digest("natural-landform-witness-v1", producerId,
                geometry, lineage.fingerprint(), Long.toString(changed), Long.toString(wet),
                Long.toString(deposited), Double.toString(max - min));
        return new NaturalLandformWitness(producerId, geometry, lineage, changed, wet,
                deposited, max - min, evidence);
    }

    public Set<MetreGenerationEvents.Stage> stages() {
        var result = EnumSet.noneOf(MetreGenerationEvents.Stage.class);
        lineage.nodes().forEach(node -> result.add(node.stage()));
        return Set.copyOf(result);
    }

    public boolean has(MetreGenerationEvents.Stage... stages) {
        var observed = stages();
        for (var stage : stages) if (!observed.contains(stage)) return false;
        return true;
    }

    public static String geometryFingerprint(StagedMetrePatch dry, StagedMetreHydrology water,
                                             SpatialMetreMaterialLedger materials) {
        return NaturalDigests.digest("natural-final-geometry-v1", dry.witness().patchFingerprint(),
                materials.fingerprint(), water == null ? "dry" : water.witness().fingerprint());
    }

    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing landform witness identity");
    }
}
