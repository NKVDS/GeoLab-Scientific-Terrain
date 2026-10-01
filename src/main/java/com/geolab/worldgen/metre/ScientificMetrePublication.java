package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import java.util.List;

/**
 * Finite native-metre read gate. A saved marker cannot authorize generation by
 * itself: the live, complete approval and its exact staged columns must agree.
 * Exposes final solid tops plus funded frozen deposit intervals. This is not a
 * chunk generator or proof that the separately realized material/snow blocks exist.
 */
public final class ScientificMetrePublication {
    private final NativeMetreColumnSource source;
    private final WorldRecipe world;
    private final ExhibitSelection.Contract contract;
    private final ApprovedPlanProvider provider;
    private final List<NativeMetreColumnSource.Binding> bindings;

    private ScientificMetrePublication(NativeMetreColumnSource source, WorldRecipe world,
            ExhibitSelection.Contract contract, ApprovedPlanProvider provider, List<NativeMetreColumnSource.Binding> bindings) {
        this.source = source; this.world = world; this.contract = contract; this.provider = provider;
        this.bindings = List.copyOf(bindings);
    }

    public static ScientificMetrePublication bind(TallWorldWorldMetadata identity,
            ScientificPlanningLifecycle lifecycle, WorldRecipe world, ExhibitSelection.Contract contract,
            ApprovedPlanProvider provider, List<NativeMetreColumnSource.Binding> bindings) {
        if (identity == null || lifecycle == null || world == null || contract == null || provider == null)
            throw new IllegalStateException("Native metre publication requires a saved identity and live planning context");
        identity.requireMatches(TallWorldSpec.scientificBareRock());
        if (world.selectionRecipe().minY() != identity.minY()
                || world.selectionRecipe().maxYExclusive() != identity.minY() + identity.height())
            throw new IllegalStateException("Native metre planning envelope differs from the saved world");
        var read = provider.consume(world, contract);
        if (read.status() != ApprovedPlanProvider.ReadStatus.APPROVED)
            throw new IllegalStateException("Native metre publication blocked: " + read.status() + " " + read.detail());
        String approval = read.plan().orElseThrow().approvalFingerprint();
        lifecycle.requireUsable(world.fingerprint(), approval);
        NativeMetreColumnSource source = NativeMetreColumnSource.bind(world, contract, provider, bindings);
        if (!approval.equals(source.approvalFingerprint()))
            throw new IllegalStateException("Native metre source and saved approval differ");
        return new ScientificMetrePublication(source, world, contract, provider, bindings);
    }

    /** Validate event metadata against the same live approval as the column readers. */
    public void requireApproval(String expected) {
        var read = provider.consume(world, contract);
        if (read.status() != ApprovedPlanProvider.ReadStatus.APPROVED
                || !read.plan().orElseThrow().approvalFingerprint().equals(expected))
            throw new IllegalStateException("Native publication event approval is unavailable or changed");
    }

    public NativeMetreColumnSource.Column column(int x, int z) {
        return source.column(x, z);
    }

    /** Survey the exact live column publication, including final deposited tops. */
    public ApprovedMetreCatalogue observe(ApprovedMetreCatalogue.Settings settings) {
        return ApprovedMetreCatalogue.bind(world, contract, provider, bindings, settings);
    }
    public ApprovedMetreCatalogue observe(ApprovedMetreCatalogue.Settings settings,
            List<MetrePeakRidgeCompiler.Result> peakRidges) {
        return ApprovedMetreCatalogue.bind(world, contract, provider, bindings, settings, peakRidges);
    }
}
