package com.geolab.worldgen.height;

import java.io.ByteArrayInputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Objects;

/**
 * Small save-level identity record for a newly created scientific world.
 * It is not a migration format: a mismatched or legacy world must be rejected.
 */
public record TallWorldWorldMetadata(
        int formatVersion,
        String presetId,
        String recipeFingerprint,
        int minY,
        int height
) {
    public static final int FORMAT_VERSION = 1;

    public TallWorldWorldMetadata {
        if (formatVersion != FORMAT_VERSION) throw new IllegalArgumentException("Unsupported tall-world metadata version");
        if (presetId == null || presetId.isBlank()) throw new IllegalArgumentException("Missing tall-world preset");
        if (recipeFingerprint == null || recipeFingerprint.isBlank())
            throw new IllegalArgumentException("Missing tall-world recipe fingerprint");
        if (height <= 0 || height % 16 != 0) throw new IllegalArgumentException("Invalid tall-world height");
        if (minY % 16 != 0) throw new IllegalArgumentException("Tall-world minY must be section aligned");
        long exclusiveY = (long) minY + height;
        if (exclusiveY > Integer.MAX_VALUE || exclusiveY < Integer.MIN_VALUE)
            throw new IllegalArgumentException("Tall-world metadata exclusive Y overflows int");
    }

    public static TallWorldWorldMetadata from(TallWorldSpec spec) {
        return new TallWorldWorldMetadata(FORMAT_VERSION, spec.presetId(), spec.fingerprint(), spec.minY(), spec.height());
    }

    public void write(DataOutput output) throws IOException {
        output.writeInt(formatVersion);
        output.writeUTF(presetId);
        output.writeUTF(recipeFingerprint);
        output.writeInt(minY);
        output.writeInt(height);
    }

    public static TallWorldWorldMetadata read(DataInput input) throws IOException {
        return new TallWorldWorldMetadata(input.readInt(), input.readUTF(), input.readUTF(), input.readInt(), input.readInt());
    }

    /**
     * Strict framing for an isolated identity-record byte array. This is not
     * Minecraft NBT, chunk storage, or an engine save/reload implementation.
     * The generic read(DataInput) deliberately leaves subsequent fields alone.
     */
    public static TallWorldWorldMetadata decode(byte[] encoded, TallWorldSpec spec) throws IOException {
        Objects.requireNonNull(encoded, "encoded");
        Objects.requireNonNull(spec, "spec");
        DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded));
        TallWorldWorldMetadata metadata = read(input);
        if (input.available() != 0) throw new IOException("Trailing tall-world metadata bytes");
        metadata.requireMatches(spec);
        return metadata;
    }

    public boolean matches(TallWorldSpec spec) {
        return spec != null
                && formatVersion == FORMAT_VERSION
                && Objects.equals(presetId, spec.presetId())
                && Objects.equals(recipeFingerprint, spec.fingerprint())
                && minY == spec.minY()
                && height == spec.height();
    }

    public void requireMatches(TallWorldSpec spec) {
        if (!matches(spec)) {
            throw new IllegalStateException("Scientific tall-world metadata does not match the active recipe");
        }
    }
}
