package com.geolab.worldgen.v5;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Small versioned input archive; reconstruction must reproduce the frozen result. */
public final class V5S1Archive {
    public static final int MAX_BYTES = 4096;
    private static final int MAGIC = 0x47563531;
    private V5S1Archive() {}

    public static byte[] write(V5S1Scene scene) throws IOException {
            V5S1Checks.requireC1(scene, scene.history().context().parentId());
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            var r = scene.request();
            out.writeInt(MAGIC); out.writeUTF(scene.history().context().parentId());
            out.writeLong(r.seed()); out.writeInt(r.width()); out.writeInt(r.depth());
            out.writeDouble(r.cellSizeMetres()); out.writeDouble(r.baseElevationMetres());
            out.writeDouble(r.rainfallMetresPerYear()); out.writeDouble(r.durationYears());
            out.writeInt(r.outletX()); out.writeInt(r.outletZ()); out.writeUTF(scene.fingerprint());
        }
        return bytes.toByteArray();
    }

    public static V5S1Scene read(byte[] bytes) throws IOException {
        if (bytes.length > MAX_BYTES) throw new IOException("V5 archive exceeds admission budget");
        try (var in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != MAGIC)
                throw new IOException("Incompatible V5 model; use its original version, no migration");
            String model = in.readUTF();
            if (!V5S1SceneGenerator.isSupportedModel(model))
                throw new IOException("Incompatible V5 model; use its original version, no migration");
            var request = new V5S1SceneRequest(in.readLong(), in.readInt(), in.readInt(), in.readDouble(),
                    in.readDouble(), in.readDouble(), in.readDouble(), in.readInt(), in.readInt());
            String expected = in.readUTF();
            if (in.available() != 0) throw new IOException("Trailing V5 archive bytes");
            var scene = V5S1SceneGenerator.generateModel(model, request);
            if (!scene.fingerprint().equals(expected)) throw new IOException("V5 history reconstruction mismatch");
            return scene;
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid V5 archived input", invalid);
        }
    }
}
