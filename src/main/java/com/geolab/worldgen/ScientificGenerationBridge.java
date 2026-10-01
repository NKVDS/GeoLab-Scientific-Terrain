package com.geolab.worldgen;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.metre.NativeMetreColumnSource;
import com.geolab.worldgen.metre.ScientificMetrePublication;
import com.geolab.worldgen.metre.ApprovedMetreCatalogue;
import com.geolab.worldgen.metre.MetrePeakRidgeCompiler;
import com.geolab.worldgen.metre.MetreGenerationEvents;
import com.geolab.worldgen.v3.NearestLandformSearch;
import java.util.function.BooleanSupplier;
import java.util.List;
import net.minecraft.world.level.WorldGenLevel;

/**
 * Revision-4, native-metre generation hand-off. Never derives coverage from
 * legacy site occupancy or auto-approves a legacy bare-rock plan. Only exact
 * finite staged supports in a live complete publication authorize columns.
 * Substrate, funded typed deposit intervals and standing water come from exact
 * approved frozen witnesses; this bridge never invents deposits, fractures, ice or snow.
 */
public final class ScientificGenerationBridge {
    public static final int GENERATION_REVISION = 4;
    private final TallWorldWorldMetadata identity;
    private final ScientificPlanningLifecycle lifecycle;
    private final WorldRecipe world;
    private final String approval;
    private final ScientificMetrePublication publication;
    private final ApprovedMetreCatalogue catalogue;
    private MetreGenerationEvents.Lineage events;

    /** Package-local preparation, before this bridge is exposed to world consumers. */
    void bindEvents(MetreGenerationEvents.Lineage selected) {
        if(events!=null)throw new IllegalStateException("Native publication events already bound");
        events=MetreGenerationEvents.publication(selected,catalogue==null?null:catalogue.eventTree().orElseThrow(),approval);
    }
    public java.util.Optional<MetreGenerationEvents.Lineage> eventTree() {
        publication.requireApproval(approval);
        if(catalogue!=null)catalogue.requireApproval(approval);
        return java.util.Optional.ofNullable(events);
    }

    private ScientificGenerationBridge(TallWorldWorldMetadata identity,
            ScientificPlanningLifecycle lifecycle, WorldRecipe world,
            String approval, ScientificMetrePublication publication, ApprovedMetreCatalogue catalogue) {
        this.identity = identity; this.lifecycle = lifecycle; this.world = world;
        this.approval = approval; this.publication = publication;
        this.catalogue = catalogue;
    }

    public static ScientificGenerationBridge bind(TallWorldWorldMetadata identity,
            ScientificPlanningLifecycle lifecycle, WorldRecipe world,
            ExhibitSelection.Contract contract, ApprovedPlanProvider provider,
            List<NativeMetreColumnSource.Binding> bindings) {
        return bind(identity, lifecycle, world, contract, provider, bindings, null);
    }

    /** Prepare both generation and a bounded final-surface directory before publishing either. */
    public static ScientificGenerationBridge bind(TallWorldWorldMetadata identity,
            ScientificPlanningLifecycle lifecycle, WorldRecipe world,
            ExhibitSelection.Contract contract, ApprovedPlanProvider provider,
            List<NativeMetreColumnSource.Binding> bindings, ApprovedMetreCatalogue.Settings observationSettings) {
        return bind(identity, lifecycle, world, contract, provider, bindings, observationSettings, List.of());
    }
    public static ScientificGenerationBridge bind(TallWorldWorldMetadata identity,
            ScientificPlanningLifecycle lifecycle, WorldRecipe world,
            ExhibitSelection.Contract contract, ApprovedPlanProvider provider,
            List<NativeMetreColumnSource.Binding> bindings, ApprovedMetreCatalogue.Settings observationSettings,
            List<MetrePeakRidgeCompiler.Result> peakRidges) {
        String environment = null;
        for (var binding : bindings) {
            var common = binding.dry().lineage().orElseThrow(() ->
                    new IllegalArgumentException("World V4 bindings require the shared regional datum"));
            if (common.environment().seed() != world.selectionRecipe().seed()
                    || (environment != null && !environment.equals(common.environment().fingerprint())))
                throw new IllegalArgumentException("World V4 bindings mix regional identities or seeds");
            environment = common.environment().fingerprint();
        }
        ScientificMetrePublication publication = ScientificMetrePublication.bind(
                identity, lifecycle, world, contract, provider, bindings);
        if (observationSettings == null && !peakRidges.isEmpty())
            throw new IllegalArgumentException("Native peak/ridge contexts need a bounded observation directory");
        ApprovedMetreCatalogue catalogue = observationSettings == null ? null : publication.observe(observationSettings, peakRidges);
        return new ScientificGenerationBridge(identity, lifecycle, world,
                lifecycle.approvalFingerprint(), publication, catalogue);
    }

    /** Bind from the actual server world and its saved provenance markers. */
    public static ScientificGenerationBridge bindForWorld(WorldGenLevel level,
            WorldRecipe world, ExhibitSelection.Contract contract,
            ApprovedPlanProvider provider, List<NativeMetreColumnSource.Binding> bindings) {
        if (level == null) throw new IllegalArgumentException("Missing scientific generation world");
        WorldContext context = worldContext(level);
        ScientificGenerationBridge bridge = bind(context.identity(), context.lifecycle(),
                world, contract, provider, bindings);
        bridge.requireSeed(level.getSeed());
        return bridge;
    }

    /** Attach this already-validated publication to the revision-4 density. */
    public void bindDensity(HornPeakDensityFunction density) {
        if (density == null) throw new IllegalArgumentException("Missing scientific density");
        density.bindScientificPublication(this);
    }

    public void requireSeed(long seed) {
        if (world.selectionRecipe().seed() != seed)
            throw new IllegalStateException("Scientific publication belongs to another world seed");
    }

    /** A publication cannot authorize material writes into an ordinary or old save. */
    public void requireWorld(TallWorldWorldMetadata actualIdentity,
                             ScientificPlanningLifecycle actualLifecycle) {
        if (actualIdentity == null || !identity.equals(actualIdentity))
            throw new IllegalStateException("Scientific generation requires the exact saved tall-world identity");
        actualIdentity.requireMatches(TallWorldSpec.scientificBareRock());
        if (actualLifecycle == null || !lifecycle.equals(actualLifecycle))
            throw new IllegalStateException("Scientific generation requires the active saved planning lifecycle");
        actualLifecycle.requireUsable(world.fingerprint(), approval);
    }

    /** Validate the live save markers immediately before a worldgen read. */
    public void requireWorld(WorldGenLevel level) {
        if (level == null) throw new IllegalStateException("Scientific generation world is missing");
        WorldContext context = worldContext(level);
        requireWorld(context.identity(), context.lifecycle());
        requireSeed(level.getSeed());
    }

    /** No cache here: publication readers recheck provider revocation on every read. */
    public NativeMetreColumnSource.Column column(int x, int z) {
        NativeMetreColumnSource.Column column = publication.column(x, z);
        if (!approval.equals(column.approvalFingerprint()))
            throw new IllegalStateException("Scientific generation approval changed");
        if (column.waterFirstAirY().isPresent()
                && column.waterFirstAirY().getAsInt() > world.selectionRecipe().maxYExclusive())
            throw new IllegalStateException("Approved standing water exceeds the scientific recipe envelope");
        return column;
    }

    public NearestLandformSearch.Result search(NearestLandformSearch.Query query, BooleanSupplier cancelled) {
        if (catalogue == null)
            throw new IllegalStateException("Native publication has no bounded observation directory; no legacy search fallback");
        catalogue.requireApproval(approval);
        return catalogue.search(query, cancelled);
    }

    public int defaultSearchRadius(double x, double z, int maximumRadius) {
        return defaultSearchRadius(x,z,maximumRadius,"geolab:summit");
    }
    public int defaultSearchRadius(double x, double z, int maximumRadius, String label) {
        if (catalogue == null) throw new IllegalStateException("Native publication has no observation directory");
        catalogue.requireApproval(approval);
        return catalogue.defaultRadius(x, z, maximumRadius, label);
    }

    public void requireSearchLabel(String label) {
        if (catalogue == null) throw new IllegalStateException("Native publication has no observation directory");
        catalogue.requireApproval(approval);
        catalogue.requireSearchLabel(label);
    }

    public List<ApprovedMetreCatalogue.Observation> observations() {
        if (catalogue == null) throw new IllegalStateException("Native publication has no observation directory");
        catalogue.requireApproval(approval);
        return catalogue.observations();
    }

    private static WorldContext worldContext(WorldGenLevel level) {
        Object data = level.getLevel().getLevelData();
        if (!(data instanceof TallWorldIdentityAccess identityAccess)
                || !(data instanceof ScientificPlanningAccess planningAccess))
            throw new IllegalStateException("Scientific generation requires the saved tall-world identity and planning lifecycle");
        TallWorldWorldMetadata identity = identityAccess.geolab$tallIdentity().orElseThrow(
                () -> new IllegalStateException("Scientific generation requires a saved tall-world identity"));
        ScientificPlanningLifecycle lifecycle = planningAccess.geolab$scientificPlanningLifecycle().orElseThrow(
                () -> new IllegalStateException("Scientific generation requires a saved planning lifecycle"));
        return new WorldContext(identity, lifecycle);
    }

    private record WorldContext(TallWorldWorldMetadata identity,
                                ScientificPlanningLifecycle lifecycle) {}
}
