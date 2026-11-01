package com.geolab.worldgen.v5;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Real bounded archive decoding; rejected frames never start the actual history executor. */
public final class V5S1ArchivePreflightTest {
    private static final int MAGIC = 0x47563531;
    private static int checks;
    private V5S1ArchivePreflightTest() {}

    public static void main(String[] args) throws Exception {
        var request = V5S1SceneRequest.defaultScene(73);
        String model = V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION;
        var scene = V5S1SceneGenerator.generateModel(model, request);
        byte[] authentic = V5S1Archive.write(scene);
        check(Arrays.equals(authentic, frame(MAGIC, model, request, scene.fingerprint(), request.width())),
                "independent frame writer reproduces the existing archive layout");
        var plain = V5S1Archive.read(authentic);
        var hinted = V5S1Archive.read(authentic, model);
        check(plain.fingerprint().equals(scene.fingerprint()) && hinted.fingerprint().equals(plain.fingerprint())
                        && hinted.history().fingerprint().equals(scene.history().fingerprint())
                        && hinted.snow().fingerprint().equals(scene.snow().fingerprint()),
                "old reader and matching-model reader reconstruct the actual v33 scene");

        for (int length = 0; length < authentic.length; length++) {
            byte[] truncated = Arrays.copyOf(authentic, length);
            refusesBeforeGeneration(() -> V5S1Archive.read(truncated, model), "truncation " + length);
        }
        for (String fingerprint : List.of("", "0".repeat(63), scene.fingerprint() + "0",
                scene.fingerprint().toUpperCase(java.util.Locale.ROOT), "G" + scene.fingerprint().substring(1),
                "é" + scene.fingerprint().substring(1))) {
            var malformed = frame(MAGIC, model, request, fingerprint, request.width());
            refusesBeforeGeneration(() -> V5S1Archive.read(malformed, model), "fingerprint syntax " + fingerprint.length());
        }
        byte[] trailing = Arrays.copyOf(authentic, authentic.length + 1);
        refusesBeforeGeneration(() -> V5S1Archive.read(trailing, model), "trailing byte");
        refusesBeforeGeneration(() -> V5S1Archive.read(new byte[V5S1Archive.MAX_BYTES + 1]), "oversized archive");
        refusesBeforeGeneration(() -> V5S1Archive.read(
                frame(MAGIC ^ 1, model, request, scene.fingerprint(), request.width())), "foreign magic");
        refusesBeforeGeneration(() -> V5S1Archive.read(
                frame(MAGIC, "v5-unsupported-model", request, scene.fingerprint(), request.width())), "unsupported model");
        refusesBeforeGeneration(() -> V5S1Archive.read(
                frame(MAGIC, model, request, scene.fingerprint(), 1)), "invalid bounded request");
        refusesBeforeGeneration(() -> V5S1Archive.read(authentic, V5S1SceneGenerator.MODEL_VERSION), "foreign outer model");
        refusesBeforeGeneration(() -> V5S1Archive.read(authentic, "v5-unsupported-model"), "unsupported outer model");

        // Well-formed fingerprints must still be independently checked by executing the real history.
        var reconstructed = new AtomicBoolean();
        byte[] wrong = frame(MAGIC, model, request, "0".repeat(64), request.width());
        IOException mismatch = PlanningCancellation.run(() -> {
            if (!reconstructed.get() && insideGeneration()) reconstructed.set(true);
            return false;
        }, () -> readFailure(() -> V5S1Archive.read(wrong, model)));
        check(reconstructed.get() && mismatch != null
                        && mismatch.getMessage().equals("V5 history reconstruction mismatch"),
                "syntactically valid false fingerprint executes and fails the actual reconstruction check");

        var entered = new AtomicBoolean();
        var published = new AtomicReference<V5S1Scene>();
        boolean cancelled = false;
        try {
            PlanningCancellation.run(() -> {
                if (insideGeneration()) { entered.set(true); return true; }
                return false;
            }, () -> {
                try {
                    var restored = V5S1Archive.read(authentic, model);
                    published.set(restored);
                    return restored;
                } catch (IOException invalid) { throw new UncheckedIOException(invalid); }
            });
        } catch (PlanningCancellation.Cancelled expected) { cancelled = true; }
        check(cancelled && entered.get() && published.get() == null,
                "cancellation in reconstruction propagates and exposes no restored scene");
        var polls = new AtomicInteger();
        var completed = PlanningCancellation.run(() -> { polls.incrementAndGet(); return false; },
                () -> readUnchecked(authentic, model));
        int cancelAt = polls.get() - 1; // Last archive checkpoint, before the outer scope's final check.
        var latePolls = new AtomicInteger();
        published.set(null);
        boolean lateCancelled = false;
        try {
            PlanningCancellation.run(() -> latePolls.incrementAndGet() >= cancelAt, () -> {
                var restored = readUnchecked(authentic, model);
                published.set(restored);
                return restored;
            });
        } catch (PlanningCancellation.Cancelled expected) { lateCancelled = true; }
        check(completed.fingerprint().equals(scene.fingerprint()) && lateCancelled && published.get() == null,
                "final archive cancellation withholds even an already reconstructed matching scene");
        check(V5S1Archive.read(authentic, model).fingerprint().equals(scene.fingerprint()),
                "cancelled decode can retry the unchanged authentic archive");
        System.out.println("V5_S1_ARCHIVE_PREFLIGHT_OK checks=" + checks + " truncations=" + authentic.length
                + " actual_v33=true native_world=false valid_hashes_still_reconstruct=true");
    }

    @FunctionalInterface private interface Read { V5S1Scene run() throws IOException; }

    private static V5S1Scene readUnchecked(byte[] bytes, String model) {
        try { return V5S1Archive.read(bytes, model); }
        catch (IOException invalid) { throw new UncheckedIOException(invalid); }
    }

    private static void refusesBeforeGeneration(Read action, String reason) {
        var entered = new AtomicBoolean();
        IOException refused = PlanningCancellation.run(() -> {
            if (insideGeneration()) { entered.set(true); return true; }
            return false;
        }, () -> readFailure(action));
        check(refused != null && !entered.get(), reason + " must refuse before executing history");
    }

    private static IOException readFailure(Read action) {
        try { action.run(); return null; }
        catch (IOException expected) { return expected; }
    }

    private static boolean insideGeneration() {
        return StackWalker.getInstance().walk(frames -> frames.anyMatch(frame ->
                frame.getClassName().equals(V5S1SceneGenerator.class.getName())
                        && frame.getMethodName().equals("generateModel")));
    }

    private static byte[] frame(int magic, String model, V5S1SceneRequest r, String fingerprint, int width) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeInt(magic); out.writeUTF(model);
            out.writeLong(r.seed()); out.writeInt(width); out.writeInt(r.depth());
            out.writeDouble(r.cellSizeMetres()); out.writeDouble(r.baseElevationMetres());
            out.writeDouble(r.rainfallMetresPerYear()); out.writeDouble(r.durationYears());
            out.writeInt(r.outletX()); out.writeInt(r.outletZ()); out.writeUTF(fingerprint);
        }
        return bytes.toByteArray();
    }

    private static void check(boolean condition, String reason) {
        checks++;
        if (!condition) throw new AssertionError(reason);
    }
}
