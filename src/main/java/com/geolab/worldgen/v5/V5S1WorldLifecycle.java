package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldCapabilities;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.WorldData;

/** Exact V5 admission only; no V4 planner, compatibility stamp, or tall-engine bypass. */
public final class V5S1WorldLifecycle {
    private V5S1WorldLifecycle() {}

    public static void attachFresh(V5S1ChunkGenerator generator, WorldData data, long seed) {
        prepareFresh(generator, seed, V5S1ProductionAdmission.capabilities())
                .commit(generator, data, seed, V5S1ProductionAdmission.capabilities());
    }

    /** Detached work only: cancellation or changed UI settings cannot stamp world data. */
    public static Prepared prepareFresh(V5S1ChunkGenerator generator, long seed, TallWorldCapabilities capabilities) {
        if (generator.hasEncodedIdentity() || generator.isPrepared())
            throw new IllegalStateException("V5 creation requires an unbound generator");
        requireBiome(generator);
        TallWorldAdmission.requireCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                TallWorldSpec.scientificBareRock(), capabilities, false);
        return new Prepared(generator, V5S1SceneGenerator.generateModel(generator.modelVersion(),
                V5S1SceneGenerator.defaultRequestForModel(generator.modelVersion(), seed)));
    }

    public record Prepared(V5S1ChunkGenerator generator, V5S1Scene scene) {
        public void commit(V5S1ChunkGenerator actualGenerator, WorldData data, long seed,
                           TallWorldCapabilities capabilities) {
            if (actualGenerator != generator || scene.request().seed() != seed
                    || !scene.request().equals(V5S1SceneGenerator.defaultRequestForModel(generator.modelVersion(), seed)))
                throw new IllegalStateException("V5 seed or generator changed during preparation");
            if (!(data instanceof TallWorldIdentityAccess tall) || !(data instanceof V5S1WorldAccess v5)
                    || tall.geolab$readFromSave() || tall.geolab$tallIdentity().isPresent()
                    || v5.geolab$v5Scene().isPresent() || generator.hasEncodedIdentity() || generator.isPrepared()
                    || data instanceof ScientificPlanningAccess old && old.geolab$scientificPlanningLifecycle().isPresent())
                throw new IllegalStateException("V5 creation requires fresh, unidentified, unplanned world data");
            requireBiome(generator);
            TallWorldAdmission.requireCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                    TallWorldSpec.scientificBareRock(), capabilities, false);
            V5S1Checks.requireC1(scene, generator.modelVersion());
            String generation = generator.generationIdentity();
            generator.acceptFresh(scene, () -> v5.geolab$commitFreshV5World(scene, generation, capabilities));
        }
    }

    /** Called before ServerLevel construction, including separate-JVM reopen. */
    public static void beforeLevels(Registry<LevelStem> dimensions, WorldData data, long seed) {
        var overworld = dimensions.getValue(LevelStem.OVERWORLD);
        var saved = data instanceof V5S1WorldAccess v5 ? v5.geolab$v5Scene() : java.util.Optional.<V5S1Scene>empty();
        if (overworld == null || !(overworld.generator() instanceof V5S1ChunkGenerator generator)) {
            if (saved.isPresent()) throw new IllegalStateException("V5 identity cannot load with another generator");
            return;
        }
        if (!(data instanceof TallWorldIdentityAccess tall) || tall.geolab$tallIdentity().isEmpty()
                || saved.isEmpty() || data instanceof ScientificPlanningAccess old
                    && old.geolab$scientificPlanningLifecycle().isPresent())
            throw new IllegalStateException("V5 generator requires its independent saved creation identity");
        requireBiome(generator);
        if (!((V5S1WorldAccess) data).geolab$v5GenerationIdentity().orElseThrow()
                .equals(generator.generationIdentity()))
            throw new IllegalStateException("V5 saved generation mode/version differs from generator; no migration");
        var frozen = saved.orElseThrow();
        if (tall.geolab$readFromSave()) generator.restore(frozen, seed);
        if (frozen.request().seed() != seed || !matches(data, generator))
            throw new IllegalStateException("V5 generator, world seed and archived history disagree");
    }

    public static boolean matches(WorldData data, V5S1ChunkGenerator generator) {
        if (!(data instanceof V5S1WorldAccess access) || access.geolab$v5Scene().isEmpty()) return false;
        if (!access.geolab$v5GenerationIdentity().filter(generator.generationIdentity()::equals).isPresent()) return false;
        var archived = access.geolab$v5Scene().orElseThrow();
        var active = generator.requireScene();
        var expected = V5S1SceneGenerator.defaultRequestForModel(generator.modelVersion(), active.request().seed());
        return archived.request().equals(expected) && active.request().equals(expected)
                && archived.fingerprint().equals(active.fingerprint());
    }

    private static void requireBiome(V5S1ChunkGenerator generator) {
        var biomes = generator.getBiomeSource().possibleBiomes();
        if (!(generator.getBiomeSource() instanceof FixedBiomeSource) || biomes.size() != 1
                || !biomes.iterator().next().unwrapKey().orElseThrow().identifier().toString().equals("geolab:alpine_bare_rock"))
            throw new IllegalStateException("V5 S1 requires its reviewed static alpine bare-rock biome");
    }
}
