package com.geolab.worldgen.height;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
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
                || !(overworld.generator() instanceof NoiseBasedChunkGenerator noise)
                || !noise.generatorSettings().is(ResourceKey.create(Registries.NOISE_SETTINGS,
                    Identifier.parse("geolab:scientific_tall_bare_rock")))
                || !ScientificTallCodecBounds.tallTuple(noise.generatorSettings().value().noiseSettings().minY(),
                    noise.generatorSettings().value().noiseSettings().height()))
            throw new IllegalStateException("Saved scientific recipe differs from effective overworld dimensions");
        requireSupportedGenerationAlgorithms(noise.generatorSettings().value());
        for (var entry : effectiveDimensions.entrySet()) {
            if (!entry.getKey().equals(LevelStem.OVERWORLD) && hasUnadmittedTallTuple(entry.getValue()))
                throw new IllegalStateException("Scientific world identity does not authorize additional tall dimensions");
        }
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

    /** Also exposed for QA using real decoded LevelStem values. */
    public static boolean hasUnadmittedTallTuple(LevelStem stem) {
        var dimension = stem.type().value();
        if (ScientificTallCodecBounds.tallTuple(dimension.minY(), dimension.height())) return true;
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
                ResourceKey<NoiseGeneratorSettings> noiseKey = ResourceKey.create(
                        Registries.NOISE_SETTINGS, Identifier.parse("geolab:scientific_tall_bare_rock"));
                if (!entry.getKey().equals(LevelStem.OVERWORLD)
                        || !stem.type().is(dimensionKey)
                        || !ScientificTallCodecBounds.tallTuple(stem.type().value().minY(), stem.type().value().height())
                        || stem.type().value().logicalHeight() != TallWorldSpec.HEIGHT
                        || !(stem.generator() instanceof NoiseBasedChunkGenerator generator)
                        || !generator.generatorSettings().is(noiseKey)
                        || !ScientificTallCodecBounds.tallTuple(generator.generatorSettings().value().noiseSettings().minY(),
                                generator.generatorSettings().value().noiseSettings().height())
                        || !TallWorldProductionAdmission.capabilities().h1bReady()) {
                    throw new IllegalStateException("Scientific 8192 world cannot instantiate before H1b admission: "
                            + entry.getKey().identifier());
                }
                requireSupportedGenerationAlgorithms(generator.generatorSettings().value());
            }
        }
    }
}
