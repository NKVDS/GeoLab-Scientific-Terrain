package com.geolab.worldgen.v5;

import java.io.IOException;
import java.util.Optional;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;

/** Bounded level.dat recipe; present-but-invalid is never treated as an ordinary save. */
public final class V5S1WorldNbt {
    public static final String KEY = "geolab:v5_s1_scene";
    public static final String GENERATION_KEY = "geolab:v5_s1_generation";
    private V5S1WorldNbt() {}

    public static String requireGenerationIdentity(String identity) {
        if (!V5S1ChunkGenerator.GENERATION_IDENTITY.equals(identity)
                && !V5S1PlayableChunkGenerator.GENERATION_IDENTITY.equals(identity)
                && !V5S1ChunkGenerator.VARIABLE_TRIBUTARY_WIDTH_GENERATION_IDENTITY.equals(identity)
                && !V5S1PlayableChunkGenerator.VARIABLE_TRIBUTARY_WIDTH_GENERATION_IDENTITY.equals(identity)
                && !V5S1ChunkGenerator.SECOND_ORDER_TRIBUTARY_GENERATION_IDENTITY.equals(identity)
                && !V5S1PlayableChunkGenerator.SECOND_ORDER_TRIBUTARY_GENERATION_IDENTITY.equals(identity)
                && !V5S1ChunkGenerator.CURVED_CENTRAL_TRUNK_GENERATION_IDENTITY.equals(identity)
                && !V5S1PlayableChunkGenerator.CURVED_CENTRAL_TRUNK_GENERATION_IDENTITY.equals(identity)
                && !V5S1ChunkGenerator.MAIN_TRUNK_PROFILE_GENERATION_IDENTITY.equals(identity)
                && !V5S1PlayableChunkGenerator.MAIN_TRUNK_PROFILE_GENERATION_IDENTITY.equals(identity)
                && !V5S1ChunkGenerator.HANGING_VALLEY_GENERATION_IDENTITY.equals(identity)
                && !V5S1PlayableChunkGenerator.HANGING_VALLEY_GENERATION_IDENTITY.equals(identity)
                && !V5S1ChunkGenerator.VALLEY_FILL_GENERATION_IDENTITY.equals(identity)
                && !V5S1PlayableChunkGenerator.VALLEY_FILL_GENERATION_IDENTITY.equals(identity)
                && !V5S1ChunkGenerator.FINITE_SOURCE_FILL_GENERATION_IDENTITY.equals(identity)
                && !V5S1PlayableChunkGenerator.FINITE_SOURCE_FILL_GENERATION_IDENTITY.equals(identity)
                && !V5S1ChunkGenerator.SHELTERED_SNOW_GENERATION_IDENTITY.equals(identity)
                && !V5S1PlayableChunkGenerator.SHELTERED_SNOW_GENERATION_IDENTITY.equals(identity)
                && !V5S1ChunkGenerator.HETEROGENEOUS_SNOW_GENERATION_IDENTITY.equals(identity)
                && !V5S1PlayableChunkGenerator.HETEROGENEOUS_SNOW_GENERATION_IDENTITY.equals(identity)
                && !V5S1ChunkGenerator.EXPANDED_DRAINING_GENERATION_IDENTITY.equals(identity)
                && !V5S1PlayableChunkGenerator.EXPANDED_DRAINING_GENERATION_IDENTITY.equals(identity)
                && !("finite/" + V5S1SceneGenerator.FINITE_BEDROCK_MODEL_VERSION).equals(identity)
                && !V5S1PlayableChunkGenerator.FINITE_BEDROCK_GENERATION_IDENTITY.equals(identity))
            throw new IllegalStateException("V5 generation identity is incompatible; no migration");
        return identity;
    }

    public static Optional<String> readGenerationIdentity(CompoundTag data) {
        if (!data.contains(GENERATION_KEY)) return Optional.empty();
        if (!data.contains(KEY)) throw new IllegalStateException("V5 generation identity lacks its scene");
        return Optional.of(requireGenerationIdentity(data.getString(GENERATION_KEY).orElseThrow(
                () -> new IllegalStateException("V5 generation identity must be a string"))));
    }

    public static Optional<V5S1Scene> read(CompoundTag data) {
        // Reject corrupt/orphan mode stamps before any potentially expensive history rebuild.
        var generation = readGenerationIdentity(data);
        if (!data.contains(KEY)) return Optional.empty();
        if (!(data.get(KEY) instanceof ByteArrayTag bytes))
            throw new IllegalStateException("V5 scene identity must be a byte array");
        try {
            // Only declared finite/model or playable/model/continuation stamps reach here.
            // Legacy unstamped scenes retain the original reconstruction path.
            String expectedModel = generation.map(identity -> identity.split("/", 3)[1]).orElse(null);
            return Optional.of(V5S1Archive.read(bytes.getAsByteArray(), expectedModel));
        } catch (IOException invalid) {
            throw new IllegalStateException("V5 scene identity is incompatible or corrupt; no migration", invalid);
        }
    }

    public static void write(CompoundTag data, V5S1Scene scene) {
        writePrepared(data, prepare(scene));
    }

    /** Prepared once by the immutable world owner, before creation/restore commits. */
    public static V5S1Archive.Prepared prepare(V5S1Scene scene) {
        try {
            return V5S1Archive.prepare(scene);
        } catch (IOException invalid) {
            throw new IllegalStateException("Cannot save V5 scene identity", invalid);
        }
    }

    /** NBT receives its own array; a saved tag cannot mutate the owner's recipe. */
    public static void writePrepared(CompoundTag data, V5S1Archive.Prepared prepared) {
        data.putByteArray(KEY, prepared.copyBytes());
    }
}
