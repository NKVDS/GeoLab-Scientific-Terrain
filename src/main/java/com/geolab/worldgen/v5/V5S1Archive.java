package com.geolab.worldgen.v5;

import com.geolab.worldgen.performance.PlanningCancellation;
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

    /** Validated immutable input bytes for one frozen scene; no scene/history is retained. */
    public static final class Prepared {
        private final String sceneFingerprint;
        private final byte[] bytes;

        private Prepared(String sceneFingerprint, byte[] bytes) {
            this.sceneFingerprint = sceneFingerprint;
            this.bytes = bytes;
        }

        public String sceneFingerprint() { return sceneFingerprint; }
        public int sizeBytes() { return bytes.length; }
        /** NBT and other callers may mutate their copy without changing future saves. */
        public byte[] copyBytes() { return bytes.clone(); }
    }

    /** Run the existing scientific/encoding checks once before a world owns the recipe. */
    public static Prepared prepare(V5S1Scene scene) throws IOException {
        byte[] bytes = write(scene);
        if (bytes.length > MAX_BYTES) throw new IOException("V5 archive exceeds admission budget");
        String fingerprint = scene.fingerprint();
        PlanningCancellation.checkpoint();
        return new Prepared(fingerprint, bytes);
    }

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
        return read(bytes, null);
    }

    /** An optional outer generation stamp can reject a foreign model before reconstruction.
     * A matching header is not approval: the actual history must still reproduce its fingerprint. */
    public static V5S1Scene read(byte[] bytes, String expectedModel) throws IOException {
        PlanningCancellation.checkpoint();
        if (bytes.length > MAX_BYTES) throw new IOException("V5 archive exceeds admission budget");
        try (var in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != MAGIC)
                throw new IOException("Incompatible V5 model; use its original version, no migration");
            String model = in.readUTF();
            if (!V5S1SceneGenerator.isSupportedModel(model))
                throw new IOException("Incompatible V5 model; use its original version, no migration");
            if (expectedModel != null && !expectedModel.equals(model))
                throw new IOException("V5 archive model differs from its generation identity; no migration");
            var request = new V5S1SceneRequest(in.readLong(), in.readInt(), in.readInt(), in.readDouble(),
                    in.readDouble(), in.readDouble(), in.readDouble(), in.readInt(), in.readInt());
            String expected = in.readUTF();
            if (!expected.matches("[0-9a-f]{64}"))
                throw new IOException("Invalid V5 archived history fingerprint");
            if (in.available() != 0) throw new IOException("Trailing V5 archive bytes");
            PlanningCancellation.checkpoint();
            var scene = V5S1SceneGenerator.generateModel(model, request);
            if (!scene.fingerprint().equals(expected)) throw new IOException("V5 history reconstruction mismatch");
            PlanningCancellation.checkpoint();
            return scene;
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid V5 archived input", invalid);
        }
    }
}
