package com.geolab.worldgen.height;

import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/** Strict optional planning provenance stored beside the tall-world identity. */
public final class ScientificPlanningLifecycleNbt {
    public static final String KEY = "geolab:scientific_planning";
    public static final int FORMAT_VERSION = 1;

    private ScientificPlanningLifecycleNbt() {}

    /**
     * Reads the marker, if present. A present marker always requires a valid
     * tall-world envelope; ordinary worlds cannot carry planning provenance.
     */
    public static Optional<ScientificPlanningLifecycle> read(
            CompoundTag levelData, TallWorldWorldMetadata envelope) {
        if (!levelData.contains(KEY)) return Optional.empty();
        if (envelope == null)
            throw new IllegalStateException("Scientific planning marker requires a tall-world identity");
        try {
            envelope.requireMatches(TallWorldSpec.scientificBareRock());
        } catch (IllegalStateException | IllegalArgumentException invalidEnvelope) {
            throw new IllegalStateException("Scientific planning marker requires the canonical tall-world identity",
                    invalidEnvelope);
        }
        if (!(levelData.get(KEY) instanceof CompoundTag planning))
            throw new IllegalStateException("Malformed scientific planning marker: expected a compound");

        int formatVersion = integer(planning, "format_version");
        if (formatVersion != FORMAT_VERSION)
            throw new IllegalStateException("Unsupported scientific planning marker version");
        ScientificPlanningLifecycle lifecycle;
        try {
            lifecycle = new ScientificPlanningLifecycle(
                    formatVersion,
                    string(planning, "recipe_fingerprint"),
                    string(planning, "approval_fingerprint"),
                    ScientificPlanningLifecycle.State.valueOf(string(planning, "state")));
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("Malformed scientific planning lifecycle", invalid);
        }

        final TallWorldWorldMetadata savedEnvelope;
        try {
            savedEnvelope = new TallWorldWorldMetadata(
                    integer(planning, "tall_format_version"),
                    string(planning, "tall_preset"),
                    string(planning, "tall_recipe_fingerprint"),
                    integer(planning, "tall_min_y"),
                    integer(planning, "tall_height"));
        } catch (IllegalArgumentException invalidEnvelope) {
            throw new IllegalStateException("Malformed scientific planning marker tall-world identity",
                    invalidEnvelope);
        }
        if (!savedEnvelope.equals(envelope))
            throw new IllegalStateException("Scientific planning marker does not match the tall-world identity");
        requirePlanningRecipeDiffers(envelope, lifecycle);
        return Optional.of(lifecycle);
    }

    public static void write(CompoundTag levelData, TallWorldWorldMetadata envelope,
            ScientificPlanningLifecycle lifecycle) {
        if (envelope == null) throw new IllegalArgumentException("Missing tall-world identity");
        if (lifecycle == null) throw new IllegalArgumentException("Missing scientific planning lifecycle");
        envelope.requireMatches(TallWorldSpec.scientificBareRock());
        requirePlanningRecipeDiffers(envelope, lifecycle);

        CompoundTag planning = new CompoundTag();
        planning.putInt("format_version", FORMAT_VERSION);
        planning.putString("state", lifecycle.state().name());
        planning.putString("recipe_fingerprint", lifecycle.recipeFingerprint());
        planning.putString("approval_fingerprint", lifecycle.approvalFingerprint());
        planning.putInt("tall_format_version", envelope.formatVersion());
        planning.putString("tall_preset", envelope.presetId());
        planning.putString("tall_recipe_fingerprint", envelope.recipeFingerprint());
        planning.putInt("tall_min_y", envelope.minY());
        planning.putInt("tall_height", envelope.height());
        levelData.put(KEY, planning);
    }

    public static void requirePlanningRecipeDiffers(TallWorldWorldMetadata envelope,
            ScientificPlanningLifecycle lifecycle) {
        if (lifecycle.recipeFingerprint().equals(envelope.recipeFingerprint()))
            throw new IllegalStateException("Scientific planning fingerprint must differ from the tall-world recipe fingerprint");
    }

    private static int integer(CompoundTag tag, String name) {
        Tag field = tag.get(name);
        if (!(field instanceof IntTag integer))
            throw new IllegalStateException("Scientific planning marker field must be an int: " + name);
        return integer.intValue();
    }

    private static String string(CompoundTag tag, String name) {
        if (!(tag.get(name) instanceof StringTag))
            throw new IllegalStateException("Scientific planning marker field must be a string: " + name);
        return tag.getString(name).orElseThrow();
    }
}
