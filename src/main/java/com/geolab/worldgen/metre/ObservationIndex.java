package com.geolab.worldgen.metre;

import com.geolab.worldgen.performance.ByteBudgetSingleFlightCache;
import java.util.List;

/** Lazy directory of exact approved columns, never a replacement for live approval. */
public final class ObservationIndex {
    public static final long DIRECTORY_CACHE_BYTES = 128L * 1024 * 1024;
    private final ScientificMetrePublication publication;
    private final String approval;
    private final long approvalEpoch;
    private final ApprovedMetreCatalogue.Settings settings;
    private final List<MetrePeakRidgeCompiler.Result> peakRidges;
    private final ByteBudgetSingleFlightCache<String, ApprovedMetreCatalogue> directory =
            new ByteBudgetSingleFlightCache<>(DIRECTORY_CACHE_BYTES, 1, true, catalogue ->
                    4096L + catalogue.observations().size() * 768L
                            + catalogue.eventTree().map(tree -> tree.nodes().size() * 512L).orElse(0L));

    public ObservationIndex(ScientificMetrePublication publication, String approval,
            ApprovedMetreCatalogue.Settings settings, List<MetrePeakRidgeCompiler.Result> peakRidges,
            List<NativeMetreColumnSource.Binding> bindings) {
        if (publication == null || settings == null || approval == null)
            throw new IllegalArgumentException("Missing exact native observation context");
        this.publication = publication; this.approval = approval; this.settings = settings;
        this.approvalEpoch = publication.approvalEpoch();
        this.peakRidges = List.copyOf(peakRidges);
        long columns = 0;
        for (var binding : bindings)
            columns = Math.addExact(columns, (long) binding.dry().bounds().width() * binding.dry().bounds().depth());
        if (columns > settings.maximumObservedColumns())
            throw new IllegalStateException("Native directory observation budget exhausted; no template targets");
        var fingerprints = new java.util.HashSet<String>();
        for (var context : this.peakRidges) {
            String fingerprint = context.dry().witness().patchFingerprint();
            if (bindings.stream().noneMatch(binding -> binding.dry().bounds().equals(context.dry().bounds())
                    && binding.dry().witness().patchFingerprint().equals(fingerprint)))
                throw new IllegalArgumentException("Peak/ridge context is not a selected native dry geometry");
            if (!fingerprints.add(fingerprint)) throw new IllegalArgumentException("Duplicate native peak/ridge context");
        }
        requireCurrentApproval();
    }

    public ApprovedMetreCatalogue catalogue() {
        long generation = directory.generation();
        requireCurrentApproval();
        var result = directory.get(approval, generation, () -> {
            var prepared = publication.observe(settings, peakRidges);
            requireCurrentApproval();
            return prepared;
        });
        requireCurrentApproval();
        return result;
    }

    private void requireCurrentApproval() {
        try {
            publication.requireApproval(approval);
            if (publication.approvalEpoch() != approvalEpoch)
                throw new IllegalStateException("Native directory belongs to another approval epoch");
        } catch (IllegalStateException revoked) {
            invalidateDerivedCaches();
            throw revoked;
        }
    }

    /** No observation scan or future wait; the publication has its own cascade hook. */
    public void invalidateDerivedCaches() { directory.invalidateAll(); }

    public void requireSearchLabel(String label) {
        requireCurrentApproval();
        if (!ApprovedMetreCatalogue.SUPPORTED_LABELS.contains(label)
                && (peakRidges.isEmpty() || !ApprovedMetreCatalogue.PEAK_RIDGE_LABELS.contains(label)))
            throw new IllegalArgumentException("Native directory has no observation criterion for: " + label);
    }
    public boolean isPrepared() { return directory.size() != 0; }
    public long retainedBytes() { return directory.retainedBytes(); }
}
