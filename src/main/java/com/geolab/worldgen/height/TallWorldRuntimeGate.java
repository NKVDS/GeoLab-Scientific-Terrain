package com.geolab.worldgen.height;

import com.geolab.worldgen.HornPeakDensityFunction;
import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator;
import com.geolab.worldgen.v5.S2WorldLifecycle;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1WorldLifecycle;
import com.geolab.worldgen.v5.V5S1ProductionAdmission;
import com.geolab.worldgen.v6.carrier.V6ChunkGenerator;
import com.geolab.worldgen.v6.carrier.V6ProductionAdmission;
import com.geolab.worldgen.v6.carrier.V6WorldLifecycle;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.storage.WorldData;

import java.util.Map;

/**
 * Last pre-ServerLevel safety boundary for the admitted 8192 recipe.
 *
 * <p>Inspect effective level stems, not world-preset or registry-entry IDs:
 * data packs can use the same bounds under other names, and baking can replace
 * the dimensions originally selected in a creation screen. The tuple itself
 * is not evidence of preset selection or H1b readiness.</p>
 */
public final class TallWorldRuntimeGate {
    private TallWorldRuntimeGate() {
    }

    /** Saved provenance and final effective dimensions must agree before a level is constructed. */
    public static void requireConsistentIdentity(Registry<LevelStem> effectiveDimensions, WorldData data) {
        boolean anyTall = effectiveDimensions.entrySet().stream().anyMatch(e -> hasUnadmittedTallTuple(e.getValue()));
        if (!(data instanceof TallWorldIdentityAccess access)) {
            if (anyTall) throw new IllegalStateException("Scientific world identity adapter is missing");
            return;
        }
        var metadata = access.geolab$tallIdentity();
        if (metadata.isEmpty()) {
            if (anyTall) throw new IllegalStateException("Tall dimensions have no saved scientific creation identity; migration is forbidden");
            return;
        }
        metadata.orElseThrow().requireMatches(TallWorldSpec.scientificBareRock());
        LevelStem overworld = effectiveDimensions.getValue(LevelStem.OVERWORLD);
        if (overworld == null || !overworld.type().is(ResourceKey.create(Registries.DIMENSION_TYPE,
                Identifier.parse("geolab:scientific_tall_overworld")))
                || !ScientificTallCodecBounds.tallTuple(overworld.type().value().minY(), overworld.type().value().height())
                || overworld.type().value().logicalHeight() != TallWorldSpec.HEIGHT
                || !hasAdmittedGenerator(overworld))
            throw new IllegalStateException("Saved scientific recipe differs from effective overworld dimensions");
        if (overworld.generator() instanceof V5S1ChunkGenerator v5 && !V5S1WorldLifecycle.matches(data, v5))
            throw new IllegalStateException("V5 generator differs from its saved scene identity");
        if (overworld.generator() instanceof S2SeededAlpineChunkGenerator s2 && !S2WorldLifecycle.matches(data, s2))
            throw new IllegalStateException("S2 generator differs from its saved creation identity");
        if (overworld.generator() instanceof V6ChunkGenerator v6 && !V6WorldLifecycle.matches(data, v6))
            throw new IllegalStateException("V6 generator differs from its saved creation identity");
        for (var entry : effectiveDimensions.entrySet()) {
            if (!entry.getKey().equals(LevelStem.OVERWORLD) && hasUnadmittedTallTuple(entry.getValue()))
                throw new IllegalStateException("Scientific world identity does not authorize additional tall dimensions");
        }
    }

    private static boolean hasAdmittedGenerator(LevelStem stem) {
        if (stem.generator() instanceof V5S1ChunkGenerator v5) {
            v5.requireScene();
            return v5.getMinY() == TallWorldSpec.MIN_Y && v5.getGenDepth() == TallWorldSpec.HEIGHT;
        }
        if (stem.generator() instanceof S2SeededAlpineChunkGenerator s2) {
            return s2.hasBoundIdentity()
                    && s2.getMinY() == TallWorldSpec.MIN_Y && s2.getGenDepth() == TallWorldSpec.HEIGHT;
        }
        if (stem.generator() instanceof V6ChunkGenerator v6) {
            return v6.hasBoundIdentity()
                    && v6.getMinY() == TallWorldSpec.MIN_Y && v6.getGenDepth() == TallWorldSpec.HEIGHT;
        }
        if (!(stem.generator() instanceof NoiseBasedChunkGenerator noise)) return false;
        requireSupportedGenerationAlgorithms(noise.generatorSettings().value());
        return isAdmittedNoiseSettings(noise.generatorSettings())
                && ScientificTallCodecBounds.tallTuple(noise.generatorSettings().value().noiseSettings().minY(),
                    noise.generatorSettings().value().noiseSettings().height());
    }

    /**
     * Pinned 26.2 NoiseBasedAquifer caches centers with BlockPos.asLong, then
     * decodes Y for distances and fluid sampling. That path is not tall-safe.
     * A data pack replacing the canonical settings ID must not re-enable it.
     * Check the raw record field, not isAquifersEnabled(): a debug switch may
     * temporarily suppress execution without making the saved recipe safe.
     */
    public static void requireSupportedGenerationAlgorithms(NoiseGeneratorSettings settings) {
        if (settings.aquifersEnabled()) {
            throw new IllegalStateException("Scientific tall recipe cannot enable unadapted vanilla aquifers");
        }
    }

    static boolean isAdmittedNoiseSettings(Holder<NoiseGeneratorSettings> holder) {
        ResourceKey<NoiseGeneratorSettings> canonical = ResourceKey.create(Registries.NOISE_SETTINGS,
                Identifier.parse("geolab:scientific_tall_bare_rock"));
        if (holder.is(canonical)) return true;
        return holder.unwrapKey().isEmpty() && hasConsistentSeededHornProfile(holder.value());
    }

    private static boolean hasConsistentSeededHornProfile(NoiseGeneratorSettings settings) {
        java.util.List<HornPeakDensityFunction> horns = new java.util.ArrayList<>();
        DensityFunction.Visitor visitor = new DensityFunction.Visitor() {
            @Override public DensityFunction apply(DensityFunction function) {
                if (function instanceof HornPeakDensityFunction horn && !horns.contains(horn)) horns.add(horn);
                return function;
            }
        };
        settings.noiseRouter().finalDensity().mapAll(visitor);
        settings.noiseRouter().preliminarySurfaceLevel().mapAll(visitor);
        if (horns.isEmpty()) return false;
        String profile = horns.getFirst().profile();
        int revision = horns.getFirst().generationRevision();
        if (!profile.startsWith(ScientificGenerationOptions.PROFILE_PREFIX)) return false;
        try {
            ScientificGenerationOptions options = ScientificGenerationOptions.fromProfile(profile);
            if (options.revision() != revision || !options.profile().equals(profile)) return false;
        } catch (IllegalArgumentException malformed) {
            return false;
        }
        for (HornPeakDensityFunction horn : horns) {
            if (!profile.equals(horn.profile()) || revision != horn.generationRevision()) return false;
        }
        return true;
    }

    /** Also exposed for QA using real decoded LevelStem values. */
    public static boolean hasUnadmittedTallTuple(LevelStem stem) {
        var dimension = stem.type().value();
        if (ScientificTallCodecBounds.tallTuple(dimension.minY(), dimension.height())) return true;
        if (stem.generator() instanceof V5S1ChunkGenerator generator)
            return ScientificTallCodecBounds.tallTuple(generator.getMinY(), generator.getGenDepth());
        if (stem.generator() instanceof S2SeededAlpineChunkGenerator generator)
            return ScientificTallCodecBounds.tallTuple(generator.getMinY(), generator.getGenDepth());
        if (stem.generator() instanceof V6ChunkGenerator generator)
            return ScientificTallCodecBounds.tallTuple(generator.getMinY(), generator.getGenDepth());
        if (stem.generator() instanceof NoiseBasedChunkGenerator generator) {
            NoiseSettings noise = generator.generatorSettings().value().noiseSettings();
            return ScientificTallCodecBounds.tallTuple(noise.minY(), noise.height());
        }
        return false;
    }

    /** Only the canonical overworld can consume the admitted recipe. Identity is checked first. */
    public static void requireNoUnadmittedTallWorld(Registry<LevelStem> effectiveDimensions) {
        for (Map.Entry<ResourceKey<LevelStem>, LevelStem> entry : effectiveDimensions.entrySet()) {
            if (hasUnadmittedTallTuple(entry.getValue())) {
                LevelStem stem = entry.getValue();
                ResourceKey<net.minecraft.world.level.dimension.DimensionType> dimensionKey = ResourceKey.create(
                        Registries.DIMENSION_TYPE, Identifier.parse("geolab:scientific_tall_overworld"));
                if (!entry.getKey().equals(LevelStem.OVERWORLD)
                        || !stem.type().is(dimensionKey)
                        || !ScientificTallCodecBounds.tallTuple(stem.type().value().minY(), stem.type().value().height())
                        || stem.type().value().logicalHeight() != TallWorldSpec.HEIGHT
                        || !hasAdmittedGenerator(stem)
                        || !(stem.generator() instanceof V6ChunkGenerator
                            ? V6ProductionAdmission.capabilities().h1bReady()
                            : (stem.generator() instanceof V5S1ChunkGenerator
                                    || stem.generator() instanceof S2SeededAlpineChunkGenerator)
                                ? V5S1ProductionAdmission.capabilities().h1bReady()
                                : TallWorldProductionAdmission.capabilities().h1bReady())) {
                    throw new IllegalStateException("Scientific 8192 world cannot instantiate before H1b admission: "
                            + entry.getKey().identifier());
                }
            }
        }
    }
}
