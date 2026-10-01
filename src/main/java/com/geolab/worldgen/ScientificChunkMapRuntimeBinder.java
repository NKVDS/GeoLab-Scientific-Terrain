package com.geolab.worldgen;

import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.ScientificPlanningBootstrap;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * ChunkMap-time revision-4 publication boundary, never a V3 fallback. Without
 * a complete production factory no density is bound or approved: the existing
 * revision-4 sampling gate remains closed. Installing a factory is an explicit
 * integration step, not proof that production geometry exists.
 */
public final class ScientificChunkMapRuntimeBinder {
    public enum Status { NOT_SCIENTIFIC, NOT_CONFIGURED, BOUND, ALREADY_BOUND }

    @FunctionalInterface
    public interface PublicationFactory {
        /** Must compile exact geometry and validate/persist the matching lifecycle. */
        ScientificGenerationBridge create(ServerLevel level);
        /** Freeze the same seed-bound native recipe before immutable save provenance is attached. */
        default WorldRecipe recipeForFreshWorld(long seed) {
            throw new IllegalStateException("Installed scientific factory has no fresh native recipe source");
        }
    }

    private static final AtomicReference<PublicationFactory> INSTALLED = new AtomicReference<>();

    private ScientificChunkMapRuntimeBinder() {}

    /** Install a complete production publication factory exactly once. */
    public static void install(PublicationFactory factory) {
        if (factory == null) throw new IllegalArgumentException("Missing scientific publication factory");
        if (!INSTALLED.compareAndSet(null, factory))
            throw new IllegalStateException("Scientific publication factory is already installed");
    }

    /** Creation-time entry; absence still leaves the existing scaffold blocked, never approved. */
    public static WorldRecipe attachFreshPlanning(ScientificPlanningAccess access, long seed) {
        PublicationFactory factory = INSTALLED.get();
        return factory == null ? ScientificPlanningBootstrap.attachFresh(access, seed)
                : ScientificPlanningBootstrap.attachFresh(access, seed, factory.recipeForFreshWorld(seed));
    }

    /** Called after ChunkMap has created its seed-bound RandomState. */
    public static Status bindAfterChunkMap(ServerLevel level, RandomState randomState) {
        if (level == null || randomState == null) throw new IllegalStateException("Missing ChunkMap scientific runtime");
        if (!Level.OVERWORLD.equals(level.dimension())) return Status.NOT_SCIENTIFIC;
        Object data = level.getLevelData();
        if (!(data instanceof TallWorldIdentityAccess identityAccess)) return Status.NOT_SCIENTIFIC;
        var identity = identityAccess.geolab$tallIdentity().orElse(null);
        if (identity == null) return Status.NOT_SCIENTIFIC; // ordinary/legacy worlds untouched
        identity.requireMatches(TallWorldSpec.scientificBareRock());
        PublicationFactory factory = INSTALLED.get();
        if (factory == null) return Status.NOT_CONFIGURED; // no approval, no fallback, no construction crash
        if (!(data instanceof ScientificPlanningAccess planningAccess)
                || planningAccess.geolab$scientificPlanningLifecycle().isEmpty())
            throw new IllegalStateException("Scientific ChunkMap requires saved planning provenance");

        List<HornPeakDensityFunction> densities = findDensities(randomState);
        if (densities.isEmpty())
            throw new IllegalStateException("Scientific ChunkMap requires revision-4 density nodes");
        synchronized (randomState) {
            ScientificGenerationBridge existing = null;
            for (HornPeakDensityFunction density : densities) {
                if (density.generationRevision() != ScientificGenerationBridge.GENERATION_REVISION)
                    throw new IllegalStateException("Scientific ChunkMap cannot bind a legacy density");
                ScientificGenerationBridge bound = density.scientificBridge();
                if (bound == null) density.requireCanBindScientificPublication(level.getSeed());
                if (bound != null) {
                    if (existing != null && existing != bound)
                        throw new IllegalStateException("Scientific router densities have different publications");
                    existing = bound;
                }
            }
            boolean alreadyBound = existing != null && densities.stream().allMatch(d -> d.scientificBridge() != null);
            ScientificGenerationBridge bridge = existing == null ? factory.create(level) : existing;
            if (bridge == null) throw new IllegalStateException("Scientific factory returned no publication");
            bridge.requireWorld(level);
            for (HornPeakDensityFunction density : densities)
                if (density.scientificBridge() == null) bridge.bindDensity(density);
            return alreadyBound ? Status.ALREADY_BOUND : Status.BOUND;
        }
    }

    /** Pinned 26.2 preliminarySurfaceLevel is itself a DensityFunction tree. */
    public static List<HornPeakDensityFunction> findDensities(RandomState state) {
        if (state == null) throw new IllegalArgumentException("Missing random state");
        List<HornPeakDensityFunction> found = new ArrayList<>();
        DensityFunction.Visitor visitor = new DensityFunction.Visitor() {
            @Override public DensityFunction apply(DensityFunction function) {
                if (function instanceof HornPeakDensityFunction horn && !found.contains(horn)) found.add(horn);
                return function;
            }
        };
        state.router().finalDensity().mapAll(visitor);
        state.router().preliminarySurfaceLevel().mapAll(visitor);
        return List.copyOf(found);
    }
}
