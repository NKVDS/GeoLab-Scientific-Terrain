package com.geolab.worldgen.height;

import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/** Strict, versioned identity inside level.dat's Data compound, not a migration. */
public final class TallWorldIdentityNbt {
    public static final String KEY = "geolab:scientific_world";
    private TallWorldIdentityNbt() {}

    public static Optional<TallWorldWorldMetadata> read(CompoundTag levelData) {
        if (!levelData.contains(KEY)) return Optional.empty();
        if (!(levelData.get(KEY) instanceof CompoundTag identity))
            throw new IllegalStateException("Malformed scientific world identity: expected a compound");
        TallWorldWorldMetadata metadata = new TallWorldWorldMetadata(
                integer(identity, "format_version"), string(identity, "preset"),
                string(identity, "recipe_fingerprint"), integer(identity, "min_y"), integer(identity, "height"));
        metadata.requireMatches(TallWorldSpec.scientificBareRock());
        return Optional.of(metadata);
    }

    public static void write(CompoundTag levelData, TallWorldWorldMetadata metadata) {
        metadata.requireMatches(TallWorldSpec.scientificBareRock());
        CompoundTag identity = new CompoundTag();
        identity.putInt("format_version", metadata.formatVersion());
        identity.putString("preset", metadata.presetId());
        identity.putString("recipe_fingerprint", metadata.recipeFingerprint());
        identity.putInt("min_y", metadata.minY());
        identity.putInt("height", metadata.height());
        levelData.put(KEY, identity);
    }

    private static int integer(CompoundTag tag, String name) {
        Tag field = tag.get(name);
        if (!(field instanceof IntTag integer))
            throw new IllegalStateException("Scientific world identity field must be an int: " + name);
        return integer.intValue();
    }

    private static String string(CompoundTag tag, String name) {
        if (!(tag.get(name) instanceof StringTag))
            throw new IllegalStateException("Scientific world identity field must be a string: " + name);
        return tag.getString(name).orElseThrow();
    }
}
