package com.geolab.worldgen;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.ScientificBareRockPlan;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.ScientificPlanningBootstrap;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.metre.NativeMetreColumnSource;
import com.geolab.worldgen.metre.SpatialMetrePlanCompiler;
import net.minecraft.world.level.WorldGenLevel;
import java.util.List;

/** Production revision-4 bootstrap: compile, approve, bind; never falls back to V3. */
public final class ScientificPublicationBootstrap {
    private ScientificPublicationBootstrap() {}

    /** Compile a complete bounded publication and attach it before first density sampling. */
    public static ScientificGenerationBridge compileApproveAndBind(WorldGenLevel level,
            TallWorldWorldMetadata savedIdentity, ScientificPlanningLifecycle savedLifecycle,
            SpatialMetrePlanCompiler.Frozen frozen, List<SpatialMetrePlanCompiler.Geometry> staged,
            HornPeakDensityFunction density) {
        if (level == null || savedIdentity == null || savedLifecycle == null || frozen == null || staged == null || density == null)
            throw new IllegalStateException("Revision-4 publication requires live world, saved planning, frozen spatial plan and density");
        savedIdentity.requireMatches(TallWorldSpec.scientificBareRock());
        if (!savedLifecycle.usable())
            throw new IllegalStateException("Revision-4 publication requires an approved saved planning lifecycle");
        if (level.getSeed() != frozen.world().selectionRecipe().seed())
            throw new IllegalStateException("Spatial publication seed differs from the live world seed");
        if (frozen.world().selectionRecipe().minY() != savedIdentity.minY()
                || frozen.world().selectionRecipe().maxYExclusive() != savedIdentity.minY() + savedIdentity.height())
            throw new IllegalStateException("Spatial publication envelope differs from saved scientific identity");
        rejectLegacyRecipe(frozen.world());
        SpatialMetrePlanCompiler.Compilation compilation = frozen.compile(List.copyOf(staged));
        if (compilation.result().status() != ExhibitSelection.Status.FEASIBLE_FOR_POOL)
            throw new IllegalStateException("Revision-4 spatial publication blocked: " + compilation.result().status() + " " + compilation.result().detail());
        if (!savedLifecycle.matchesRecipe(compilation.world().fingerprint()))
            throw new IllegalStateException("Saved planning lifecycle does not identify this native-metre recipe");
        ApprovedPlanProvider.Read read = compilation.provider().consume(compilation.world(), compilation.contract());
        if (read.status() != ApprovedPlanProvider.ReadStatus.APPROVED)
            throw new IllegalStateException("Revision-4 spatial approval blocked: " + read.status() + " " + read.detail());
        if (!savedLifecycle.matchesApproval(read.plan().orElseThrow().approvalFingerprint()))
            throw new IllegalStateException("Saved planning lifecycle approval differs from native-metre publication");
        List<NativeMetreColumnSource.Binding> bindings = compilation.bindings();
        if (bindings.isEmpty()) throw new IllegalStateException("Approved spatial publication has no bounded supports");
        ScientificGenerationBridge bridge = ScientificGenerationBridge.bindForWorld(level, compilation.world(), compilation.contract(), compilation.provider(), bindings);
        bridge.bindDensity(density);
        return bridge;
    }

    /**
     * Fresh-world variant: promote the immutable PLANNING marker only after
     * exact candidate compilation and approval, then bind the live density.
     */
    public static ScientificGenerationBridge compileApproveAndBindFresh(WorldGenLevel level,
            ScientificPlanningAccess planningAccess, TallWorldWorldMetadata savedIdentity,
            ScientificPlanningLifecycle savedLifecycle, SpatialMetrePlanCompiler.Frozen frozen,
            List<SpatialMetrePlanCompiler.Geometry> staged, HornPeakDensityFunction density) {
        if (level == null || planningAccess == null || savedIdentity == null || savedLifecycle == null
                || frozen == null || staged == null || density == null)
            throw new IllegalStateException("Revision-4 publication requires live world, saved planning, frozen spatial plan and density");
        if (!savedLifecycle.matchesRecipe(frozen.world().fingerprint())
                || savedLifecycle.state() != ScientificPlanningLifecycle.State.PLANNING)
            throw new IllegalStateException("Fresh revision-4 publication requires matching PLANNING provenance");
        if (!savedLifecycle.approvalFingerprint().equals(ScientificPlanningBootstrap.pendingApproval(frozen.world())))
            throw new IllegalStateException("Fresh revision-4 publication requires the pending approval marker");
        savedIdentity.requireMatches(TallWorldSpec.scientificBareRock());
        if (level.getSeed() != frozen.world().selectionRecipe().seed())
            throw new IllegalStateException("Spatial publication seed differs from the live world seed");
        if (frozen.world().selectionRecipe().minY() != savedIdentity.minY()
                || frozen.world().selectionRecipe().maxYExclusive() != savedIdentity.minY() + savedIdentity.height())
            throw new IllegalStateException("Spatial publication envelope differs from saved scientific identity");
        rejectLegacyRecipe(frozen.world());
        SpatialMetrePlanCompiler.Compilation compilation = frozen.compile(List.copyOf(staged));
        if (compilation.result().status() != ExhibitSelection.Status.FEASIBLE_FOR_POOL)
            throw new IllegalStateException("Revision-4 spatial publication blocked: " + compilation.result().status() + " " + compilation.result().detail());
        ApprovedPlanProvider.Read read = compilation.provider().consume(compilation.world(), compilation.contract());
        if (read.status() != ApprovedPlanProvider.ReadStatus.APPROVED)
            throw new IllegalStateException("Revision-4 spatial approval blocked: " + read.status() + " " + read.detail());
        String approval = read.plan().orElseThrow().approvalFingerprint();
        planningAccess.geolab$approveScientificPlanning(compilation.world().fingerprint(), approval);
        List<NativeMetreColumnSource.Binding> bindings = compilation.bindings();
        if (bindings.isEmpty()) throw new IllegalStateException("Approved spatial publication has no bounded supports");
        ScientificGenerationBridge bridge = ScientificGenerationBridge.bindForWorld(level, compilation.world(), compilation.contract(), compilation.provider(), bindings);
        bridge.bindDensity(density);
        return bridge;
    }

    private static void rejectLegacyRecipe(WorldRecipe world) {
        String algorithm = world.algorithmVersion();
        if (ScientificBareRockPlan.VERSION.equals(algorithm) || algorithm.contains("scientific-terrain-v3") || algorithm.contains("bare-rock-phase1"))
            throw new IllegalStateException("Revision-4 publication cannot consume the legacy V3 scientific recipe");
    }
}
