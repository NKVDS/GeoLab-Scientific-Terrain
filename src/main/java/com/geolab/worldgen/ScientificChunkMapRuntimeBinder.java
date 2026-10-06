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
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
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
        /** Profile-aware creation; legacy factories remain source-compatible. */
        default ScientificGenerationBridge create(ServerLevel level, String profile) { return create(level); }
        /** Freeze the same seed-bound native recipe before immutable save provenance is attached. */
        default WorldRecipe recipeForFreshWorld(long seed) {
            throw new IllegalStateException("Installed scientific factory has no fresh native recipe source");
        }
        default WorldRecipe recipeForFreshWorld(long seed, String profile) { return recipeForFreshWorld(seed); }
        default void requireDensityProfile(String profile) {}
        default void preflightNewWorld(long seed, String profile) { recipeForFreshWorld(seed, profile); }
        default void approveFreshPlanning(ScientificPlanningAccess access, long seed) {}
        default void approveFreshPlanning(ScientificPlanningAccess access, long seed, String profile) {
            approveFreshPlanning(access, seed);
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

    /** Read-only planning before the client creates a save. No identity or approval is persisted. */
    public static void preflightNewWorld(long seed, String profile) {
        var options = ScientificGenerationOptions.fromProfile(profile);
        ScientificWorldCreationPolicy.requireCreatable(options);
        if (profileRevision(profile) == 3) return;
        var factory = INSTALLED.get();
        if (factory == null) throw new IllegalStateException("Scientific publication factory is unavailable");
        factory.requireDensityProfile(profile);
        factory.preflightNewWorld(seed, profile);
    }

    /** Creation-time entry; absence still leaves the existing scaffold blocked, never approved. */
    public static WorldRecipe attachFreshPlanning(ScientificPlanningAccess access, long seed) {
        return attachFreshPlanning(access, seed, ScientificGenerationOptions.defaultOptions().profile());
    }

    /** Revision 3 retains tall identity only; V4 planning is never attached to it. */
    public static WorldRecipe attachFreshPlanning(ScientificPlanningAccess access, long seed, String profile) {
        if (profileRevision(profile) == 3) return null;
        PublicationFactory factory = INSTALLED.get();
        if (factory == null) return ScientificPlanningBootstrap.attachFresh(access, seed);
        var recipe = ScientificPlanningBootstrap.attachFresh(access, seed, factory.recipeForFreshWorld(seed, profile));
        factory.approveFreshPlanning(access, seed, profile);
        return recipe;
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
        List<HornPeakDensityFunction> densities = findDensities(randomState);
        if (densities.isEmpty()) return Status.NOT_SCIENTIFIC;
        int revision = densities.getFirst().generationRevision();
        String profile = densities.getFirst().profile();
        for (HornPeakDensityFunction density : densities) {
            if (density.generationRevision() != revision || !density.profile().equals(profile))
                throw new IllegalStateException("Scientific router densities mix generation profiles or revisions");
        }
        if (revision == 3) return Status.NOT_SCIENTIFIC;
        if (revision != ScientificGenerationBridge.GENERATION_REVISION)
            throw new IllegalStateException("Scientific ChunkMap has an unsupported generation revision");
        if (profileRevision(profile) != revision)
            throw new IllegalStateException("Scientific density profile revision differs from its density nodes");
        PublicationFactory factory = INSTALLED.get();
        if (factory == null) return Status.NOT_CONFIGURED; // no approval, no fallback, no construction crash
        if (!(data instanceof ScientificPlanningAccess planningAccess)
                || planningAccess.geolab$scientificPlanningLifecycle().isEmpty())
            throw new IllegalStateException("Scientific ChunkMap requires saved planning provenance");

        synchronized (randomState) {
            ScientificGenerationBridge existing = null;
            for (HornPeakDensityFunction density : densities) {
                factory.requireDensityProfile(density.profile());
                ScientificGenerationBridge bound = density.scientificBridge();
                if (bound == null) density.requireCanBindScientificPublication(level.getSeed());
                if (bound != null) {
                    if (existing != null && existing != bound)
                        throw new IllegalStateException("Scientific router densities have different publications");
                    existing = bound;
                }
            }
            boolean alreadyBound = existing != null && densities.stream().allMatch(d -> d.scientificBridge() != null);
            ScientificGenerationBridge bridge = existing == null ? factory.create(level, profile) : existing;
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

    /** Resolve the selected UI generator's saved profile, retaining legacy presets as equivalent defaults. */
    public static String profileFor(NoiseBasedChunkGenerator generator) {
        if (generator == null) throw new IllegalArgumentException("Missing selected overworld generator");
        List<HornPeakDensityFunction> found = new ArrayList<>();
        DensityFunction.Visitor visitor = new DensityFunction.Visitor() {
            @Override public DensityFunction apply(DensityFunction function) {
                if (function instanceof HornPeakDensityFunction horn && !found.contains(horn)) found.add(horn);
                return function;
            }
        };
        generator.generatorSettings().value().noiseRouter().finalDensity().mapAll(visitor);
        generator.generatorSettings().value().noiseRouter().preliminarySurfaceLevel().mapAll(visitor);
        if (found.isEmpty()) throw new IllegalStateException("Selected scientific settings contain no Horn density");
        HornPeakDensityFunction first = found.getFirst();
        for (HornPeakDensityFunction horn : found) {
            if (horn.generationRevision() != first.generationRevision() || !horn.profile().equals(first.profile()))
                throw new IllegalStateException("Selected scientific settings mix generation profiles or revisions");
        }
        if (first.profile().startsWith(ScientificGenerationOptions.PROFILE_PREFIX)) {
            if (profileRevision(first.profile()) != first.generationRevision())
                throw new IllegalStateException("Selected density profile revision differs from its density nodes");
            return first.profile();
        }
        return new ScientificGenerationOptions(first.generationRevision(),
                java.util.EnumSet.allOf(ScientificGenerationOptions.Module.class)).profile();
    }

    private static int profileRevision(String profile) {
        ScientificGenerationOptions options = ScientificGenerationOptions.fromProfile(profile);
        if (!options.profile().equals(profile))
            throw new IllegalArgumentException("Generation profile is not canonically encoded");
        return options.revision();
    }
}
