package com.geolab.worldgen.height;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Objects;

/**
 * Boundary for section persistence in a scientific tall world.
 *
 * <p>Section Y is intentionally an {@code int}; it must never be narrowed to
 * the vanilla section-tag byte. This describes a storage contract, not a
 * replacement for Minecraft's NBT implementation.</p>
 */
public interface TallWorldSectionStorageAdapter {
    int FORMAT_VERSION = 1;

    TallWorldSpec spec();

    void write(DataOutput output, SectionData section) throws IOException;

    SectionData read(DataInput input) throws IOException;

    /** Bounds for block payloads only; not the additional light-only halo. */
    default void requireSectionY(int sectionY) {
        if (!TallWorldSectionBounds.containsSectionY(spec(), sectionY)) {
            throw new IllegalArgumentException("Section Y outside tall-world bounds: " + sectionY);
        }
    }

    /** A real light-storage implementation must preserve these two extra rows. */
    default void requireLightSectionY(int sectionY) {
        if (!TallWorldSectionBounds.containsLightSectionY(spec(), sectionY)) {
            throw new IllegalArgumentException("Light section Y outside tall-world bounds: " + sectionY);
        }
    }

    record SectionData(int sectionY, byte[] payload, byte[] blockLight, byte[] skyLight) {
        public SectionData {
            if (payload == null) throw new NullPointerException("payload");
            if (blockLight == null) throw new NullPointerException("blockLight");
            if (skyLight == null) throw new NullPointerException("skyLight");
            payload = payload.clone();
            blockLight = blockLight.clone();
            skyLight = skyLight.clone();
        }

        @Override
        public byte[] payload() { return payload.clone(); }

        @Override
        public byte[] blockLight() { return blockLight.clone(); }

        @Override
        public byte[] skyLight() { return skyLight.clone(); }

        public static SectionData of(int sectionY, byte[] payload) {
            return new SectionData(sectionY, payload, new byte[0], new byte[0]);
        }
    }

    static void writeBytes(DataOutput output, byte[] bytes) throws IOException {
        Objects.requireNonNull(bytes, "bytes");
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    static byte[] readBytes(DataInput input) throws IOException {
        int length = input.readInt();
        if (length < 0) throw new IOException("Negative section payload length");
        byte[] bytes = new byte[length];
        input.readFully(bytes);
        return bytes;
    }
}
