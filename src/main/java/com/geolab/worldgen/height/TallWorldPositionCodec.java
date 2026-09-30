package com.geolab.worldgen.height;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;

/**
 * Versioned, fixed-width position codec for the GeoLab tall-world protocol.
 *
 * <p>This is an H1a codec contract, not a replacement for Minecraft packet
 * wiring yet. H1b must route every high-world block-position packet through
 * this boundary and reject peers that do not advertise the same version and
 * recipe fingerprint.</p>
 */
public final class TallWorldPositionCodec {
    // v2 adds bounded full-height chunk reception and split-packet scope wiring.
    // v1 peers must not enter PLAY just because their XYZ representation matches.
    public static final int VERSION = 2;
    public static final int BYTES = Integer.BYTES * 3;

    private TallWorldPositionCodec() {
    }

    public static void write(DataOutput output, GeoBlockKey position) throws IOException {
        output.writeInt(position.x());
        output.writeInt(position.y());
        output.writeInt(position.z());
    }

    public static GeoBlockKey read(DataInput input) throws IOException {
        try {
            return new GeoBlockKey(input.readInt(), input.readInt(), input.readInt());
        } catch (EOFException eof) {
            throw new IOException("Truncated tall-world block position", eof);
        }
    }

    public static byte[] encode(GeoBlockKey position) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(BYTES);
            write(new DataOutputStream(bytes), position);
            return bytes.toByteArray();
        } catch (IOException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public static GeoBlockKey decode(byte[] bytes) {
        if (bytes == null || bytes.length != BYTES)
            throw new IllegalArgumentException("Tall-world position must contain exactly " + BYTES + " bytes");
        try {
            return read(new DataInputStream(new ByteArrayInputStream(bytes)));
        } catch (IOException invalid) {
            throw new IllegalArgumentException("Invalid tall-world position", invalid);
        }
    }
}
