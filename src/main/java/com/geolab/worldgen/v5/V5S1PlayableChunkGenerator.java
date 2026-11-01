package com.geolab.worldgen.v5;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.lang.ref.WeakReference;
import java.util.Optional;
import net.minecraft.world.level.biome.BiomeSource;

/** V5 S1 generator with a traversable outer-world continuation. */
public final class V5S1PlayableChunkGenerator extends V5S1ChunkGenerator {
    public static final String GENERATION_IDENTITY = "playable/" + V5S1SceneGenerator.MODEL_VERSION
            + "/" + V5S1PlayableContinuation.MODEL_VERSION;
    public static final String FINITE_BEDROCK_GENERATION_IDENTITY = "playable/"
            + V5S1SceneGenerator.FINITE_BEDROCK_MODEL_VERSION + "/" + V5S1PlayableContinuation.MODEL_VERSION;
    public static final String VARIABLE_TRIBUTARY_WIDTH_GENERATION_IDENTITY = "playable/"
            + V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION + "/" + V5S1PlayableContinuation.MODEL_VERSION;
    public static final String SECOND_ORDER_TRIBUTARY_GENERATION_IDENTITY = "playable/"
            + V5S1SceneGenerator.SECOND_ORDER_TRIBUTARY_MODEL_VERSION + "/" + V5S1PlayableContinuation.MODEL_VERSION;
    public static final String CURVED_CENTRAL_TRUNK_GENERATION_IDENTITY = "playable/"
            + V5S1SceneGenerator.CURVED_CENTRAL_TRUNK_MODEL_VERSION + "/" + V5S1PlayableContinuation.MODEL_VERSION;
    public static final String MAIN_TRUNK_PROFILE_GENERATION_IDENTITY = "playable/"
            + V5S1SceneGenerator.MAIN_TRUNK_PROFILE_MODEL_VERSION + "/" + V5S1PlayableContinuation.MODEL_VERSION;
    public static final String HANGING_VALLEY_GENERATION_IDENTITY = "playable/"
            + V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION + "/" + V5S1PlayableContinuation.MODEL_VERSION;
    public static final String VALLEY_FILL_GENERATION_IDENTITY = "playable/"
            + V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION + "/" + V5S1PlayableContinuation.MODEL_VERSION;
    public static final String FINITE_SOURCE_FILL_GENERATION_IDENTITY = "playable/"
            + V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION + "/"
            + V5S1PlayableContinuation.MODEL_VERSION;
    public static final String SHELTERED_SNOW_GENERATION_IDENTITY = "playable/"
            + V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION + "/" + V5S1PlayableContinuation.MODEL_VERSION;
    public static final String HETEROGENEOUS_SNOW_GENERATION_IDENTITY = "playable/"
            + V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION + "/" + V5S1PlayableContinuation.MODEL_VERSION;
    public static final String EXPANDED_DRAINING_GENERATION_IDENTITY = "playable/"
            + V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION + "/" + V5S1PlayableContinuation.MODEL_VERSION;
    public static final MapCodec<V5S1PlayableChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(V5S1PlayableChunkGenerator::getBiomeSource),
            Codec.STRING.fieldOf("model").forGetter(V5S1PlayableChunkGenerator::modelVersion),
            Codec.STRING.fieldOf("continuation").forGetter(g -> V5S1PlayableContinuation.MODEL_VERSION),
            Codec.LONG.optionalFieldOf("seed").forGetter(V5S1PlayableChunkGenerator::savedSeed),
            Codec.STRING.optionalFieldOf("history").forGetter(V5S1PlayableChunkGenerator::savedHistory)
    ).apply(i, V5S1PlayableChunkGenerator::new));

    /*
     * Minecraft asks the same columns through noise, heightmap and base-column
     * queries while completing one chunk. Keep only that small working set per
     * generation thread; the scene remains the sole source of truth.
     */
    private final ThreadLocal<ColumnCache> columnCache = ThreadLocal.withInitial(ColumnCache::new);

    public V5S1PlayableChunkGenerator(BiomeSource biomes, String model, Optional<Long> seed, Optional<String> history) {
        this(biomes, model, V5S1PlayableContinuation.MODEL_VERSION, seed, history);
    }

    public V5S1PlayableChunkGenerator(BiomeSource biomes, String model, String continuation,
                                      Optional<Long> seed, Optional<String> history) {
        super(biomes, model, seed, history);
        if (!V5S1PlayableContinuation.MODEL_VERSION.equals(continuation))
            throw new IllegalArgumentException("Unsupported V5 playable continuation; no automatic migration");
    }

    @Override public boolean isPlayable() { return true; }
    @Override public String generationIdentity() {
        if (V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION.equals(modelVersion()))
            return FINITE_SOURCE_FILL_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION.equals(modelVersion()))
            return SHELTERED_SNOW_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION.equals(modelVersion()))
            return HETEROGENEOUS_SNOW_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION.equals(modelVersion()))
            return EXPANDED_DRAINING_GENERATION_IDENTITY;
        if (isFiniteBedrockLayer()) return FINITE_BEDROCK_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION.equals(modelVersion()))
            return VARIABLE_TRIBUTARY_WIDTH_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.SECOND_ORDER_TRIBUTARY_MODEL_VERSION.equals(modelVersion()))
            return SECOND_ORDER_TRIBUTARY_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.CURVED_CENTRAL_TRUNK_MODEL_VERSION.equals(modelVersion()))
            return CURVED_CENTRAL_TRUNK_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.MAIN_TRUNK_PROFILE_MODEL_VERSION.equals(modelVersion()))
            return MAIN_TRUNK_PROFILE_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION.equals(modelVersion()))
            return HANGING_VALLEY_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION.equals(modelVersion()))
            return VALLEY_FILL_GENERATION_IDENTITY;
        return GENERATION_IDENTITY;
    }

    @Override public Optional<V5S1BlockColumn> column(int x, int z) {
        var scene = requireScene();
        return Optional.of(columnCache.get().get(scene, x, z));
    }

    @Override protected MapCodec<? extends net.minecraft.world.level.chunk.ChunkGenerator> codec() { return CODEC; }

    private static final class ColumnCache {
        // Worker threads may outlive the world and retain a stale ThreadLocal value.
        // The generator owns the scene; this small cache must not retain its history.
        private WeakReference<V5S1Scene> scene;
        private int chunkX;
        private int chunkZ;
        private final V5S1BlockColumn[] columns = new V5S1BlockColumn[16 * 16];
        private final boolean[] present = new boolean[columns.length];

        private V5S1BlockColumn get(V5S1Scene requestedScene, int x, int z) {
            int cx = Math.floorDiv(x, 16);
            int cz = Math.floorDiv(z, 16);
            boolean sceneChanged = scene == null || scene.get() != requestedScene;
            if (sceneChanged || cx != chunkX || cz != chunkZ) {
                if (sceneChanged) scene = new WeakReference<>(requestedScene);
                chunkX = cx;
                chunkZ = cz;
                java.util.Arrays.fill(present, false);
            }
            int index = Math.floorMod(z, 16) * 16 + Math.floorMod(x, 16);
            if (!present[index]) {
                columns[index] = V5S1PlayableContinuation.column(requestedScene, x, z);
                present[index] = true;
            }
            return columns[index];
        }
    }
}
