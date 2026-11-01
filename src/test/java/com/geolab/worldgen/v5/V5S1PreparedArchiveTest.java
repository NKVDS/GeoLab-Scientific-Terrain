package com.geolab.worldgen.v5;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Modifier;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Frozen input serialization and ownership controls; no NBT, engine, or save-performance claim. */
public final class V5S1PreparedArchiveTest {
    private static int checks;
    private V5S1PreparedArchiveTest() {}

    public static void main(String[] args) throws Exception {
        String[] models = {V5S1SceneGenerator.MODEL_VERSION,
                V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION,
                V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION};
        // Captured using the original validating encoder before Prepared was implemented.
        String[] goldens = {"4030a1b55e0202d87cef31a763a97e99128dc63ddece35e7237cec76488b6c8e",
                "45a76a4047c966eb9a4b8acd54a4cf71024bb5f6caab458be5843ae736c941de",
                "c70b45fcc9817548347d0f57ba3eb2f45713a4b3cc9125eb5017872c7993d509"};
        V5S1Scene latest = null, previous = null;
        for (int i = 0; i < models.length; i++) {
            var scene = V5S1SceneGenerator.generateModel(models[i], V5S1SceneRequest.defaultScene(73));
            byte[] reference = V5S1Archive.write(scene);
            check(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(reference)).equals(goldens[i]),
                    "pre-change archive golden remains identical for " + models[i]);
            var prepared = V5S1Archive.prepare(scene);
            check(prepared.sceneFingerprint().equals(scene.fingerprint()), "prepared input binds its scene");
            check(prepared.sizeBytes() == reference.length && prepared.sizeBytes() <= V5S1Archive.MAX_BYTES,
                    "prepared recipe keeps the existing bounded wire size");
            byte[] first = prepared.copyBytes(), second = prepared.copyBytes();
            check(first != second && Arrays.equals(reference, first) && Arrays.equals(reference, second),
                    "independent output arrays preserve the old wire format");
            first[0] ^= 0x7f;
            Arrays.fill(second, (byte) 0);
            check(Arrays.equals(reference, prepared.copyBytes()), "mutated output cannot poison a later save");
            reference[reference.length - 1] ^= 1;
            check(!Arrays.equals(reference, prepared.copyBytes()), "direct-encoder output is not prepared backing storage");
            var restored = V5S1Archive.read(prepared.copyBytes());
            check(restored.fingerprint().equals(scene.fingerprint())
                            && restored.history().fingerprint().equals(scene.history().fingerprint())
                            && restored.snow().fingerprint().equals(scene.snow().fingerprint()),
                    "prepared bytes reconstruct the actual scene, history and snow");
            previous = latest;
            latest = scene;
        }

        var scene = latest;
        var columns = new ArrayList<>(scene.columns());
        var original = columns.getFirst();
        columns.set(0, new V5S1Scene.Column(original.x(), original.z(), original.initialElevationMetres(),
                original.bedrockElevationMetres() - 1, original.sedimentThicknessMetres()));
        var tampered = new V5S1Scene(scene.request(), columns, scene.history(), scene.reconstruction(), scene.snow());
        rejected(() -> V5S1Archive.prepare(tampered), "prepared input must not bypass C1 for tampered columns");
        var foreignSnow = new V5S1Scene(scene.request(), scene.columns(), scene.history(), scene.reconstruction(), previous.snow());
        rejected(() -> V5S1Archive.prepare(foreignSnow), "prepared input must not accept foreign model snow");

        var polls = new AtomicInteger();
        var baseline = PlanningCancellation.run(() -> { polls.incrementAndGet(); return false; }, () -> uncheckedPrepare(scene));
        check(polls.get() > 2, "preparation reaches bounded scientific and final cancellation checks");
        int cancelAt = polls.get() - 1; // Last checkpoint inside prepare, before the outer scope's final check.
        var cancelledPolls = new AtomicInteger();
        var published = new AtomicReference<V5S1Archive.Prepared>();
        boolean cancelled = false;
        try {
            PlanningCancellation.run(() -> cancelledPolls.incrementAndGet() >= cancelAt, () -> {
                var ready = uncheckedPrepare(scene);
                published.set(ready);
                return ready;
            });
        } catch (PlanningCancellation.Cancelled expected) { cancelled = true; }
        check(cancelled && published.get() == null, "late cancellation exposes no prepared recipe");
        check(Arrays.equals(baseline.copyBytes(), V5S1Archive.prepare(scene).copyBytes()),
                "cancelled preparation leaves deterministic retry unchanged");

        check(V5S1Archive.Prepared.class.getConstructors().length == 0, "only the validating factory constructs prepared inputs");
        for (var field : V5S1Archive.Prepared.class.getDeclaredFields()) {
            if (field.isSynthetic() || Modifier.isStatic(field.getModifiers())) continue;
            check(Modifier.isPrivate(field.getModifiers()) && Modifier.isFinal(field.getModifiers())
                            && (field.getType() == String.class || field.getType() == byte[].class),
                    "carrier owns only private final bytes/identity, not scene/history/solver");
        }
        System.out.println("V5_S1_PREPARED_ARCHIVE_OK checks=" + checks
                + " models=3 historical_wire_goldens=true native_world=false save_performance=false");
    }

    private static V5S1Archive.Prepared uncheckedPrepare(V5S1Scene scene) {
        try { return V5S1Archive.prepare(scene); }
        catch (IOException invalid) { throw new UncheckedIOException(invalid); }
    }

    @FunctionalInterface private interface Action { void run() throws Exception; }
    private static void rejected(Action action, String reason) throws Exception {
        try { action.run(); }
        catch (IllegalArgumentException | IllegalStateException expected) { checks++; return; }
        throw new AssertionError(reason);
    }
    private static void check(boolean condition, String reason) {
        checks++;
        if (!condition) throw new AssertionError(reason);
    }
}
