package com.geolab.worldgen;

import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.metre.ApprovedMetreCatalogue;
import com.geolab.worldgen.metre.SpatialMetrePlanCompiler;
import com.geolab.worldgen.metre.MetrePeakRidgeCompiler;
import java.util.List;
import java.util.Objects;
import net.minecraft.server.level.ServerLevel;

/** Actual preparation -> immutable recipe -> ChunkMap publication seam.
 * The upstream source must supply real frozen spatial parents and complete
 * candidate geometries. This class supplies no fixed valleys, invented
 * recharge, role booleans or demand-sized material stock, and is not installed
 * until that source exists. No chunkSource access during ChunkMap construction. */
public final class ScientificSpatialPublicationFactory implements ScientificChunkMapRuntimeBinder.PublicationFactory {
    public record Prepared(SpatialMetrePlanCompiler.Frozen frozen,
                           List<SpatialMetrePlanCompiler.Geometry> candidates,
                           ApprovedMetreCatalogue.Settings observations,
                           List<MetrePeakRidgeCompiler.Result> peakRidges) {
        public Prepared(SpatialMetrePlanCompiler.Frozen frozen, List<SpatialMetrePlanCompiler.Geometry> candidates,
                        ApprovedMetreCatalogue.Settings observations) {
            this(frozen, candidates, observations, List.of());
        }
        public Prepared {
            Objects.requireNonNull(frozen, "native spatial parents");
            frozen.commonEnvironment().orElseThrow(() -> new IllegalArgumentException("Production V4 preparation requires the shared regional datum and event context"));
            Objects.requireNonNull(observations, "bounded final observations");
            candidates = List.copyOf(candidates);
            peakRidges = List.copyOf(peakRidges);
            if (candidates.isEmpty()) throw new IllegalArgumentException("Missing native candidate geometries");
            for(var candidate:candidates)if(candidate.lineage()==null||!candidate.lineage().environment().fingerprint()
                    .equals(frozen.commonEnvironment().orElseThrow().fingerprint()))
                throw new IllegalArgumentException("Prepared V4 candidate lacks the frozen common environment");
            for (var context : peakRidges) if (candidates.stream().noneMatch(c -> c.dry().bounds().equals(context.dry().bounds())
                    && c.dry().witness().patchFingerprint().equals(context.dry().witness().patchFingerprint())))
                throw new IllegalArgumentException("Peak/ridge process context is absent from the prepared candidate pool");
        }
    }
    @FunctionalInterface public interface PlanSource {
        /** Deterministic preparation from real native parent evidence; must not consume a live level. */
        Prepared prepare(long seed);
    }
    private final PlanSource source;
    public ScientificSpatialPublicationFactory(PlanSource source) { this.source = Objects.requireNonNull(source); }

    private Prepared prepare(long seed) {
        Prepared plan = Objects.requireNonNull(source.prepare(seed), "native spatial preparation");
        if (plan.frozen().world().selectionRecipe().seed() != seed)
            throw new IllegalStateException("Prepared native recipe belongs to another seed");
        return plan;
    }
    @Override public WorldRecipe recipeForFreshWorld(long seed) { return prepare(seed).frozen().world(); }

    @Override public ScientificGenerationBridge create(ServerLevel level) {
        if (level == null) throw new IllegalArgumentException("Missing native server level");
        Object data = level.getLevelData();
        if (!(data instanceof TallWorldIdentityAccess identity) || !(data instanceof ScientificPlanningAccess planning))
            throw new IllegalStateException("Native publication requires the actual level-data contracts");
        Prepared plan = prepare(level.getSeed());
        return ScientificPublicationBootstrap.compilePublication(level, planning,
                identity.geolab$tallIdentity().orElseThrow(), plan.frozen(), plan.candidates(), plan.observations(), plan.peakRidges());
    }
}
