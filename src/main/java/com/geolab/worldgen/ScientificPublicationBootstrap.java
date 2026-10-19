package com.geolab.worldgen;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.ScientificBareRockPlan;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.ScientificPlanningBootstrap;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.metre.ApprovedMetreCatalogue;
import com.geolab.worldgen.metre.SpatialMetrePlanCompiler;
import com.geolab.worldgen.metre.MetrePeakRidgeCompiler;
import java.util.List;
import net.minecraft.world.level.WorldGenLevel;

/** Compile exact native geometry and prepare all consumers before promoting fresh provenance. */
public final class ScientificPublicationBootstrap {
    private ScientificPublicationBootstrap() {}

    /** Does not access chunkSource: safe at the existing ChunkMap-construction seam. */
    public static ScientificGenerationBridge compilePublication(WorldGenLevel level,
            ScientificPlanningAccess planningAccess, TallWorldWorldMetadata identity,
            SpatialMetrePlanCompiler.Frozen frozen, List<SpatialMetrePlanCompiler.Geometry> staged,
            ApprovedMetreCatalogue.Settings observationSettings) {
        return compilePublication(level, planningAccess, identity, frozen, staged, observationSettings, List.of());
    }
    public static ScientificGenerationBridge compilePublication(WorldGenLevel level,
            ScientificPlanningAccess planningAccess, TallWorldWorldMetadata identity,
            SpatialMetrePlanCompiler.Frozen frozen, List<SpatialMetrePlanCompiler.Geometry> staged,
            ApprovedMetreCatalogue.Settings observationSettings, List<MetrePeakRidgeCompiler.Result> peakRidges) {
        return compilePublication(level, planningAccess, identity, frozen, staged, observationSettings, peakRidges, null);
    }
    public static ScientificGenerationBridge compilePublication(WorldGenLevel level,
            ScientificPlanningAccess planningAccess, TallWorldWorldMetadata identity,
            SpatialMetrePlanCompiler.Frozen frozen, List<SpatialMetrePlanCompiler.Geometry> staged,
            ApprovedMetreCatalogue.Settings observationSettings, List<MetrePeakRidgeCompiler.Result> peakRidges,
            com.geolab.worldgen.contract.ResolvedRecipe contractRecipe) {
        if (level == null || planningAccess == null || identity == null || frozen == null || staged == null)
            throw new IllegalStateException("Native publication requires the actual world, planning access and spatial geometry");
        frozen.commonEnvironment().orElseThrow(() -> new IllegalStateException("V4 world publication requires its shared regional datum and event graph"));
        Object actualData = level.getLevel().getLevelData();
        if (actualData != planningAccess || !(actualData instanceof TallWorldIdentityAccess identityAccess)
                || !identity.equals(identityAccess.geolab$tallIdentity().orElse(null)))
            throw new IllegalStateException("Publication provenance must come from the actual level data");
        var lifecycle = planningAccess.geolab$scientificPlanningLifecycle().orElseThrow(
                () -> new IllegalStateException("Missing saved native planning provenance"));
        var bridge = preparePublication(level.getSeed(), identity, lifecycle, frozen, staged, observationSettings, peakRidges, contractRecipe);
        if (!lifecycle.equals(planningAccess.geolab$scientificPlanningLifecycle().orElse(null)))
            throw new IllegalStateException("Saved planning changed during native preparation");
        if (lifecycle.state() == ScientificPlanningLifecycle.State.PLANNING)
            planningAccess.geolab$approveScientificPlanning(frozen.world().fingerprint(), bridge.approvalFingerprint());
        bridge.requireWorld(level);
        return bridge;
    }

    /** All exact geometry/directory checks, also usable before the first metadata save. */
    public static ScientificGenerationBridge preparePublication(long seed, TallWorldWorldMetadata identity,
            ScientificPlanningLifecycle lifecycle, SpatialMetrePlanCompiler.Frozen frozen,
            List<SpatialMetrePlanCompiler.Geometry> staged, ApprovedMetreCatalogue.Settings observationSettings,
            List<MetrePeakRidgeCompiler.Result> peakRidges) {
        return preparePublication(seed, identity, lifecycle, frozen, staged, observationSettings, peakRidges, null);
    }
    public static ScientificGenerationBridge preparePublication(long seed, TallWorldWorldMetadata identity,
            ScientificPlanningLifecycle lifecycle, SpatialMetrePlanCompiler.Frozen frozen,
            List<SpatialMetrePlanCompiler.Geometry> staged, ApprovedMetreCatalogue.Settings observationSettings,
            List<MetrePeakRidgeCompiler.Result> peakRidges, com.geolab.worldgen.contract.ResolvedRecipe contractRecipe) {
        frozen.commonEnvironment().orElseThrow(() -> new IllegalStateException("V4 publication requires shared regional evidence"));
        identity.requireMatches(TallWorldSpec.scientificBareRock());
        WorldRecipe world = frozen.world();
        if (seed != world.selectionRecipe().seed()
                || world.selectionRecipe().minY() != identity.minY()
                || world.selectionRecipe().maxYExclusive() != identity.minY() + identity.height())
            throw new IllegalStateException("Native recipe differs from the actual world seed or envelope");
        rejectLegacyRecipe(world);
        if (!lifecycle.matchesRecipe(world.fingerprint()) || lifecycle.state() == ScientificPlanningLifecycle.State.REVOKED)
            throw new IllegalStateException("Saved planning does not identify this live native recipe");
        boolean fresh = lifecycle.state() == ScientificPlanningLifecycle.State.PLANNING;
        if (fresh && !lifecycle.approvalFingerprint().equals(ScientificPlanningBootstrap.pendingApproval(world)))
            throw new IllegalStateException("Fresh native publication requires its exact pending marker");

        var compilation = frozen.compile(List.copyOf(staged));
        for (var context : peakRidges) if (staged.stream().noneMatch(c -> c.dry().bounds().equals(context.dry().bounds())
                && c.dry().witness().patchFingerprint().equals(context.dry().witness().patchFingerprint())))
            throw new IllegalArgumentException("Peak/ridge context is not part of the exact candidate pool");
        if (compilation.result().status() != ExhibitSelection.Status.FEASIBLE_FOR_POOL)
            throw new IllegalStateException("Native spatial publication blocked: " + compilation.result().status() + " " + compilation.result().detail());
        var read = compilation.provider().consume(world, compilation.contract());
        String approval = read.plan().orElseThrow(
                () -> new IllegalStateException("Native approval unavailable: " + read.status())).approvalFingerprint();
        var active = fresh ? ScientificPlanningLifecycle.approved(world.fingerprint(), approval) : lifecycle;
        active.requireUsable(world.fingerprint(), approval);

        // Validate source/deposit/water bindings and the whole directory FIRST.
        // A failed preparation cannot leave an APPROVED save marker.
        var bridge = ScientificGenerationBridge.bind(identity, active, world, compilation.contract(),
                compilation.provider(), compilation.bindings(), observationSettings,
                peakRidges.stream().filter(context -> compilation.bindings().stream().anyMatch(b ->
                        b.dry().bounds().equals(context.dry().bounds()) && b.dry().witness().patchFingerprint()
                                .equals(context.dry().witness().patchFingerprint()))).toList());
        compilation.eventTree().ifPresent(bridge::bindEvents);
        if (contractRecipe != null) bridge.bindFrozenTerrainPlan(
                ApprovedTerrainContract.fromRegionalCompilation(contractRecipe, frozen, compilation, approval));
        return bridge;
    }

    /** Existing explicit approved-world entry, retained for callers with a known density. */
    public static ScientificGenerationBridge compileApproveAndBind(WorldGenLevel level,
            TallWorldWorldMetadata identity, ScientificPlanningLifecycle lifecycle,
            SpatialMetrePlanCompiler.Frozen frozen, List<SpatialMetrePlanCompiler.Geometry> staged,
            HornPeakDensityFunction density) {
        if (lifecycle == null || !lifecycle.usable()) throw new IllegalStateException("Expected approved native provenance");
        return bindKnownDensity(level, requireAccess(level, lifecycle), identity, frozen, staged, density);
    }

    public static ScientificGenerationBridge compileApproveAndBindFresh(WorldGenLevel level,
            ScientificPlanningAccess access, TallWorldWorldMetadata identity, ScientificPlanningLifecycle lifecycle,
            SpatialMetrePlanCompiler.Frozen frozen, List<SpatialMetrePlanCompiler.Geometry> staged,
            HornPeakDensityFunction density) {
        if (lifecycle == null || lifecycle.state() != ScientificPlanningLifecycle.State.PLANNING
                || access != requireAccess(level, lifecycle))
            throw new IllegalStateException("Expected actual fresh native provenance");
        return bindKnownDensity(level, access, identity, frozen, staged, density);
    }

    private static ScientificGenerationBridge bindKnownDensity(WorldGenLevel level, ScientificPlanningAccess access,
            TallWorldWorldMetadata identity, SpatialMetrePlanCompiler.Frozen frozen,
            List<SpatialMetrePlanCompiler.Geometry> staged, HornPeakDensityFunction density) {
        if (level == null || density == null) throw new IllegalStateException("Missing live native density");
        synchronized (density) {
            density.requireCanBindScientificPublication(level.getSeed());
            var bridge = compilePublication(level, access, identity, frozen, staged, null);
            bridge.bindDensity(density);
            return bridge;
        }
    }
    private static ScientificPlanningAccess requireAccess(WorldGenLevel level, ScientificPlanningLifecycle expected) {
        if (level == null || !(level.getLevel().getLevelData() instanceof ScientificPlanningAccess access)
                || !expected.equals(access.geolab$scientificPlanningLifecycle().orElse(null)))
            throw new IllegalStateException("Planning lifecycle is not the actual world provenance");
        return access;
    }
    private static void rejectLegacyRecipe(WorldRecipe world) {
        String algorithm = world.algorithmVersion();
        if (ScientificBareRockPlan.VERSION.equals(algorithm) || algorithm.contains("scientific-terrain-v3")
                || algorithm.contains("bare-rock-phase1"))
            throw new IllegalStateException("Native publication cannot consume the legacy V3 recipe");
    }
}
