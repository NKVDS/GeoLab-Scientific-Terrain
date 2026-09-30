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

    private ScientificGenerationBridge(TallWorldWorldMetadata identity,
            ScientificPlanningLifecycle lifecycle, WorldRecipe world,
            String approval, ScientificMetrePublication publication) {
        this.identity = identity; this.lifecycle = lifecycle; this.world = world;
        this.approval = approval; this.publication = publication;
    }

    public static ScientificGenerationBridge bind(TallWorldWorldMetadata identity,
            ScientificPlanningLifecycle lifecycle, WorldRecipe world,
            ExhibitSelection.Contract contract, ApprovedPlanProvider provider,
            List<NativeMetreColumnSource.Binding> bindings) {
        ScientificMetrePublication publication = ScientificMetrePublication.bind(
                identity, lifecycle, world, contract, provider, bindings);
        return new ScientificGenerationBridge(identity, lifecycle, world,
                lifecycle.approvalFingerprint(), publication);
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
