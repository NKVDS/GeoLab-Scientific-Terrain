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

    private ScientificMetrePublication(NativeMetreColumnSource source) {
        this.source = source;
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
        return new ScientificMetrePublication(source);
    }

    public NativeMetreColumnSource.Column column(int x, int z) {
        return source.column(x, z);
    }
}
