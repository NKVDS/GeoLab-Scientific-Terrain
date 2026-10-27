package com.geolab.worldgen.v5;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.world.level.biome.BiomeSource;

/** V5 S1 generator with a traversable outer-world continuation. */
public final class V5S1PlayableChunkGenerator extends V5S1ChunkGenerator {
    public static final String GENERATION_IDENTITY = "playable/" + V5S1SceneGenerator.MODEL_VERSION
            + "/" + V5S1PlayableContinuation.MODEL_VERSION;
    public static final MapCodec<V5S1PlayableChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(V5S1PlayableChunkGenerator::getBiomeSource),
            Codec.STRING.fieldOf("model").forGetter(g -> V5S1SceneGenerator.MODEL_VERSION),
            Codec.STRING.fieldOf("continuation").forGetter(g -> V5S1PlayableContinuation.MODEL_VERSION),
            Codec.LONG.optionalFieldOf("seed").forGetter(V5S1PlayableChunkGenerator::savedSeed),
            Codec.STRING.optionalFieldOf("history").forGetter(V5S1PlayableChunkGenerator::savedHistory)
    ).apply(i, V5S1PlayableChunkGenerator::new));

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
    @Override public String generationIdentity() { return GENERATION_IDENTITY; }

    @Override public Optional<V5S1BlockColumn> column(int x, int z) {
        return Optional.of(V5S1PlayableContinuation.column(requireScene(), x, z));
    }

    @Override protected MapCodec<? extends net.minecraft.world.level.chunk.ChunkGenerator> codec() { return CODEC; }
}
