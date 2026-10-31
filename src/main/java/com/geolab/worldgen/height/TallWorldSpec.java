package com.geolab.worldgen.height;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Versioned contract for the scientific-region tall-world experiment.
 *
 * <p>This class deliberately does not pretend to change Minecraft's engine
 * height. It gives every later consumer one immutable specification and makes
 * it impossible to silently enable the 8192-block recipe for another preset.
 * The engine adapter must prove its coordinate, storage, network and render
 * capabilities before it may consume this contract.</p>
 */
public record TallWorldSpec(
        String presetId,
        int minY,
        int height,
        int logicalHeight,
        int naturalMinY,
        int naturalMaxY,
        int topConstructionReserve
) {
    public static final String SCIENTIFIC_REGION_PRESET = "geolab:scientific_region_terrain";
    /** Explicit PCL2/client preset for the continuous V5 S1 development world. */
    public static final String SCIENTIFIC_REGION_PLAYABLE_PRESET = "geolab:scientific_region_terrain_playable";
    /** Explicit opt-in F07 candidate; it shares the tall-world envelope but has a distinct V5 identity. */
    public static final String SCIENTIFIC_REGION_FINITE_BEDROCK_PRESET =
            "geolab:scientific_region_terrain_playable_finite_bedrock";
    public static final int MIN_Y = -2048;
    public static final int HEIGHT = 8192;
    public static final int MAX_BLOCK_Y = MIN_Y + HEIGHT - 1;
    public static final int NATURAL_MIN_Y = -1500;
    public static final int NATURAL_MAX_Y = 4000;
    public static final int TOP_CONSTRUCTION_RESERVE = MAX_BLOCK_Y - NATURAL_MAX_Y;

    /**
     * Resolve the tall-world recipe from a world-preset selection.
     *
     * <p>The selection is deliberately the input to this method rather than
     * an implicit global flag. A normal/legacy world therefore cannot obtain
     * the 8192-block contract by merely loading GeoLab or by reusing the
     * scientific generator profile.</p>
     */
    public static TallWorldSpec forPreset(String selectedPresetId) {
        if (!isScientificRegionPreset(selectedPresetId)) {
            throw new IllegalArgumentException(
                    "Tall-world recipe requires the scientific-region terrain preset");
        }
        return new TallWorldSpec(
                SCIENTIFIC_REGION_PRESET,
                MIN_Y,
                HEIGHT,
                HEIGHT,
                NATURAL_MIN_Y,
                NATURAL_MAX_Y,
                TOP_CONSTRUCTION_RESERVE
        );
    }

    /** Canonical recipe entry point retained for package-level contract tests. */
    public static TallWorldSpec scientificBareRock() {
        return forPreset(SCIENTIFIC_REGION_PRESET);
    }

    public TallWorldSpec {
        if (presetId == null || presetId.isBlank()) throw new IllegalArgumentException("Missing tall-world preset");
        if (!SCIENTIFIC_REGION_PRESET.equals(presetId))
            throw new IllegalArgumentException("8192 tall-world recipe is restricted to the scientific-region preset");
        if (height <= 0 || logicalHeight <= 0 || logicalHeight > height) throw new IllegalArgumentException("Invalid tall-world height");
        if (minY % 16 != 0 || height % 16 != 0) throw new IllegalArgumentException("Tall-world bounds must be section aligned");
        // The exclusive bound must fit int, not just the last block.
        long exclusiveY = (long) minY + height;
        if (exclusiveY > Integer.MAX_VALUE || exclusiveY < Integer.MIN_VALUE)
            throw new IllegalArgumentException("Tall-world exclusive Y overflows int");
        int maxBlockY = (int) exclusiveY - 1;
        if (naturalMinY < minY || naturalMaxY > maxBlockY || naturalMinY > naturalMaxY)
            throw new IllegalArgumentException("Natural envelope is outside tall-world bounds");
        if (topConstructionReserve < 0 || topConstructionReserve != maxBlockY - naturalMaxY)
            throw new IllegalArgumentException("Construction reserve does not match natural envelope");
    }

    public int maxBlockY() {
        return minY + height - 1;
    }

    public int maxYExclusive() {
        return minY + height;
    }

    public boolean appliesToScientificRegionPreset() {
        return SCIENTIFIC_REGION_PRESET.equals(presetId);
    }

    public static boolean isScientificRegionPreset(String selectedPresetId) {
        return SCIENTIFIC_REGION_PRESET.equals(selectedPresetId)
                || SCIENTIFIC_REGION_PLAYABLE_PRESET.equals(selectedPresetId)
                || SCIENTIFIC_REGION_FINITE_BEDROCK_PRESET.equals(selectedPresetId);
    }

    public boolean containsBlockY(int y) {
        return y >= minY && y <= maxBlockY();
    }

    public boolean containsNaturalY(int y) {
        return y >= naturalMinY && y <= naturalMaxY;
    }

    /** Full-coordinate key for the high-world adapter; never a vanilla packed long. */
    public ExtendedBlockKey extendedKey(int x, int y, int z) {
        if (!containsBlockY(y)) throw new IllegalArgumentException("Y outside tall-world bounds: " + y);
        return new ExtendedBlockKey(x, y, z);
    }

    /** Stable recipe identity shared by server, client and saved-world metadata. */
    public String fingerprint() {
        String canonical = presetId + "|minY=" + minY + "|height=" + height
                + "|logicalHeight=" + logicalHeight + "|natural=" + naturalMinY + ":" + naturalMaxY
                + "|reserve=" + topConstructionReserve;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(digest.length * 2);
            for (byte value : digest) out.append(String.format("%02x", value & 0xff));
            return out.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public record ExtendedBlockKey(int x, int y, int z) {
        public ExtendedBlockKey {
            // The record intentionally keeps all three coordinates as ints.
            // Do not add a long packing helper here: vanilla's 12-bit Y key is
            // exactly the alias this adapter must keep out of tall-world code.
        }
    }
}
