package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.v3.MaterialLedger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bridges frozen one-metre erosion samples to the existing material ledger
 * and exhibit solver. Supply is a measured removal, independent of candidate
 * demand. Overlapping support is rejected, even if given different source
 * names or patch fingerprints. No stochastic credit or demand-sized top-up.
 *
 * This inventory belongs to the frozen substrate stage. The caller must bind
 * the referenced geometry into the approved plan and explicitly account for
 * subsequent alterations/exports; it is not a certificate of final blocks.
 */
public final class MetreErosionInventory {
    public record Source(String id, StagedMetrePatch patch) {
        public Source {
            if (id == null || id.isBlank() || patch == null)
                throw new IllegalArgumentException("Measured erosion source required");
        }
        public ExhibitSelection.Resource resource() {
            return new ExhibitSelection.Resource(id + "/" + patch.witness().patchFingerprint(),
                    ExhibitSelection.Unit.SOLID_ROCK_VOLUME);
        }
        public long solidCubicMetres() { return patch.witness().removedCubicMetres(); }
        public String geometryRelation() { return patch.geometryRelation(); }
    }
    private final List<Source> sources;
    private final Map<ExhibitSelection.Resource, Long> supplies;

    public MetreErosionInventory(List<Source> input) {
        if (input == null || input.isEmpty() || input.stream().anyMatch(java.util.Objects::isNull))
            throw new IllegalArgumentException("Missing source geometry");
        List<Source> sorted = new ArrayList<>(input);
        sorted.sort(Comparator.comparing(Source::id));
        Map<ExhibitSelection.Resource, Long> credits = new LinkedHashMap<>();
        for (int i = 0; i < sorted.size(); i++) {
            Source s = sorted.get(i);
            if (s.solidCubicMetres() < 0 || s.patch.witness().columns() != (long) s.patch.bounds().width() * s.patch.bounds().depth())
                throw new IllegalArgumentException("Incomplete one-block erosion witness");
            for (int j = 0; j < i; j++) {
                Source prior = sorted.get(j);
                if (prior.id.equals(s.id) || overlap(prior.patch.bounds(), s.patch.bounds()))
                    throw new IllegalArgumentException("Material source counted twice: " + s.id);
            }
            credits.put(s.resource(), s.solidCubicMetres());
        }
        sources = List.copyOf(sorted); supplies = Map.copyOf(credits);
    }
    public List<Source> sources() { return sources; }
    public Map<ExhibitSelection.Resource, Long> supplies() { return supplies; }
    public MaterialLedger ledger() {
        MaterialLedger ledger = new MaterialLedger();
        for (Source source : sources) ledger.credit(new MaterialLedger.Source(source.resource().sourceId(),
                "one_metre_quantized_erosion", source.solidCubicMetres()));
        return ledger;
    }
    /** Exact decimal conversion rounds debit up, never inventing a fraction of solid stock. */
    public static long solidDebit(long bulkCubicMetres, double voidFraction) {
        if (bulkCubicMetres < 0 || !Double.isFinite(voidFraction) || voidFraction < 0 || voidFraction >= .8)
            throw new IllegalArgumentException("Invalid deposit volume/porosity");
        return java.math.BigDecimal.valueOf(bulkCubicMetres)
                .multiply(java.math.BigDecimal.ONE.subtract(java.math.BigDecimal.valueOf(voidFraction)))
                .setScale(0, java.math.RoundingMode.CEILING).longValueExact();
    }
    private static boolean overlap(StagedMetrePatch.Bounds a, StagedMetrePatch.Bounds b) {
        return a.minX() < (long) b.minX() + b.width() && b.minX() < (long) a.minX() + a.width()
                && a.minZ() < (long) b.minZ() + b.depth() && b.minZ() < (long) a.minZ() + a.depth();
    }
}
