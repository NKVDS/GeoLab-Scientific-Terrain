package com.geolab.worldgen.height.lighting;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;

/**
 * Strict, versioned replacement for the scientific auxiliary-light NBT list.
 *
 * <p>Pinned NeoForge 26.2.0.76 LevelChunkAuxiliaryLightManager.serializeNBT stores
 * pos.asLong() and deserializeNBT uses BlockPos.of(long); that loses block Y
 * above 2047. The outer neoforge:aux_lights field remains a ListTag, containing
 * one explicit envelope. Entries use signed integer X/Y/Z, never packed longs.
 * A nonempty native list in a tall save is ambiguous even when its decoded Y
 * looks ordinary, so it is rejected rather than migrated or guessed.
 *
 * <p>This format is selected by the owner level in the targeted manager Mixin;
 * it is not a global position/NBT replacement. Empty/absent data still means
 * no auxiliary lights. The decoder validates the whole snapshot before a
 * caller replaces any live entries.
 */
public final class ScientificAuxiliaryLightNbt {
    public static final int FORMAT_VERSION = 1;
    public static final String FORMAT_KEY = "geolab:aux_light_format";
    public static final String RECIPE_KEY = "geolab:aux_light_recipe";
    public static final String CHUNK_X_KEY = "geolab:aux_light_chunk_x";
    public static final String CHUNK_Z_KEY = "geolab:aux_light_chunk_z";
    public static final String LIGHTS_KEY = "geolab:aux_light_entries";
    private static final String RESERVED_PREFIX = "geolab:aux_light_";
    private static final String RECIPE = TallWorldSpec.scientificBareRock().fingerprint();
    private static final Set<String> HEADER_KEYS = Set.of(FORMAT_KEY, RECIPE_KEY, CHUNK_X_KEY, CHUNK_Z_KEY, LIGHTS_KEY);
    private static final Set<String> ENTRY_KEYS = Set.of("x", "y", "z", "level");
    private static final int MAX_ENTRIES = 16 * 16 * TallWorldSpec.HEIGHT;

    private ScientificAuxiliaryLightNbt() { }

    /** Returns null for no lights, matching the native serializer's empty-data convention. */
    public static ListTag encode(Map<BlockPos, Byte> lights, ChunkPos owner) {
        Objects.requireNonNull(lights, "lights");
        Objects.requireNonNull(owner, "owner");
        Map<BlockPos, Byte> snapshot = Map.copyOf(lights);
        if (snapshot.isEmpty()) return null;
        if (snapshot.size() > MAX_ENTRIES) throw invalid("Too many lights for one tall chunk");
        List<Map.Entry<BlockPos, Byte>> sorted = new ArrayList<>(snapshot.entrySet());
        sorted.sort(Comparator.comparingInt((Map.Entry<BlockPos, Byte> e) -> e.getKey().getX())
                .thenComparingInt(e -> e.getKey().getY()).thenComparingInt(e -> e.getKey().getZ()));
        ListTag entries = new ListTag();
        for (var entry : sorted) {
            BlockPos pos = entry.getKey();
            validatePosition(pos, owner);
            validateLight(entry.getValue());
            CompoundTag item = new CompoundTag();
            item.putInt("x", pos.getX());
            item.putInt("y", pos.getY());
            item.putInt("z", pos.getZ());
            item.putByte("level", entry.getValue());
            entries.add(item);
        }
        CompoundTag header = new CompoundTag();
        header.putInt(FORMAT_KEY, FORMAT_VERSION);
        header.putString(RECIPE_KEY, RECIPE);
        header.putInt(CHUNK_X_KEY, owner.x());
        header.putInt(CHUNK_Z_KEY, owner.z());
        header.put(LIGHTS_KEY, entries);
        ListTag output = new ListTag();
        output.add(header);
        return output;
    }

    /** Empty native lists are harmless; every nonempty tall list must identify this format. */
    public static Map<BlockPos, Byte> decode(ListTag input, ChunkPos owner) {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(owner, "owner");
        if (input.isEmpty()) return Map.of();
        if (input.size() != 1 || !(input.get(0) instanceof CompoundTag header)
                || !header.keySet().equals(HEADER_KEYS)) {
            throw invalid("Unversioned, mixed, or malformed tall auxiliary-light list; migration is forbidden");
        }
        if (requiredInt(header, FORMAT_KEY) != FORMAT_VERSION) throw invalid("Unsupported auxiliary-light format version");
        if (!(header.get(RECIPE_KEY) instanceof StringTag recipe) || !RECIPE.equals(recipe.value()))
            throw invalid("Auxiliary-light recipe does not match scientific tall world");
        if (requiredInt(header, CHUNK_X_KEY) != owner.x() || requiredInt(header, CHUNK_Z_KEY) != owner.z())
            throw invalid("Auxiliary-light owner chunk mismatch");
        if (!(header.get(LIGHTS_KEY) instanceof ListTag entries)) throw invalid("Missing typed auxiliary-light entries");
        if (entries.size() > MAX_ENTRIES) throw invalid("Too many lights for one tall chunk");
        Map<BlockPos, Byte> decoded = new LinkedHashMap<>();
        for (Tag value : entries) {
            if (!(value instanceof CompoundTag item) || !item.keySet().equals(ENTRY_KEYS))
                throw invalid("Malformed auxiliary-light entry");
            BlockPos pos = new BlockPos(requiredInt(item, "x"), requiredInt(item, "y"), requiredInt(item, "z"));
            validatePosition(pos, owner);
            if (!(item.get("level") instanceof ByteTag light)) throw invalid("Auxiliary-light level is not a byte");
            validateLight(light.value());
            if (decoded.putIfAbsent(pos, light.value()) != null) throw invalid("Duplicate auxiliary-light position");
        }
        return Map.copyOf(decoded);
    }

    /** Ordinary worlds never interpret a scientific envelope as native pos=0 entries. */
    public static void rejectScientificFormatInOrdinary(ListTag input) {
        Objects.requireNonNull(input, "input");
        for (Tag value : input) {
            if (value instanceof CompoundTag entry && entry.keySet().stream().anyMatch(k -> k.startsWith(RESERVED_PREFIX)))
                throw invalid("Scientific auxiliary-light format in a non-scientific world");
        }
    }

    private static int requiredInt(CompoundTag item, String key) {
        if (!(item.get(key) instanceof IntTag value)) throw invalid("Auxiliary-light field must be an int: " + key);
        return value.value();
    }

    private static void validatePosition(BlockPos pos, ChunkPos owner) {
        if (pos.getX() < -30_000_000 || pos.getX() >= 30_000_000
                || pos.getZ() < -30_000_000 || pos.getZ() >= 30_000_000)
            throw invalid("Auxiliary-light horizontal position outside retained world bounds");
        if (pos.getY() < TallWorldSpec.MIN_Y || pos.getY() > TallWorldSpec.MAX_BLOCK_Y)
            throw invalid("Auxiliary-light Y outside scientific build bounds");
        if ((pos.getX() >> 4) != owner.x() || (pos.getZ() >> 4) != owner.z())
            throw invalid("Auxiliary-light entry belongs to another chunk");
    }

    private static void validateLight(byte value) {
        if (value < 1 || value > 15) throw invalid("Auxiliary-light level must be 1..15");
    }

    private static IllegalStateException invalid(String message) {
        return new IllegalStateException(message);
    }
}
