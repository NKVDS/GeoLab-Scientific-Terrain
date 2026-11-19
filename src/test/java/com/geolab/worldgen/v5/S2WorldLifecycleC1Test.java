package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;

public final class S2WorldLifecycleC1Test {
    private static int checks;

    public static void main(String[] args) {
        testValidC1Passes();
        testAridBRejectsHumidMoisture();
        testOceanicDoRejectsAridMoisture();
        testPoleDistanceViolation();
        System.out.println("S2WorldLifecycleC1Test passed: " + checks + " checks");
    }

    private static void testValidC1Passes() {
        String model = S2SeededPipeline.MODEL;
        String genId = S2WorldNbt.generationIdentity(model);

        var validId = S2WorldNbt.prepare(42L, model, genId,
                90_000, 45.0, 45_000, 12345L,
                "Dc", "Im-B", "f",
                "ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE",
                976, 3576);

        S2WorldLifecycle.validateC1(validId);
        checks++;
    }

    private static void testAridBRejectsHumidMoisture() {
        String model = S2SeededPipeline.MODEL;
        String genId = S2WorldNbt.generationIdentity(model);

        var aridWithImA = S2WorldNbt.prepare(42L, model, genId,
                90_000, 25.0, 25_000, 12345L,
                "B", "Im-A", "w",
                "ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE",
                1576, 3926);

        try {
            S2WorldLifecycle.validateC1(aridWithImA);
            throw new AssertionError("Arid B with Im-A passed C1 gate");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("C1 violation"), "c1 violation message");
        }

        var aridWithImB = S2WorldNbt.prepare(42L, model, genId,
                90_000, 25.0, 25_000, 12345L,
                "B", "Im-B", "w",
                "ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE",
                1576, 3926);

        try {
            S2WorldLifecycle.validateC1(aridWithImB);
            throw new AssertionError("Arid B with Im-B passed C1 gate");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("C1 violation"), "c1 violation message");
        }
    }

    private static void testOceanicDoRejectsAridMoisture() {
        String model = S2SeededPipeline.MODEL;
        String genId = S2WorldNbt.generationIdentity(model);

        var oceanicWithArid = S2WorldNbt.prepare(42L, model, genId,
                90_000, 50.0, 50_000, 12345L,
                "Do", "Im-D_E", "f",
                "ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE",
                576, 3276);

        try {
            S2WorldLifecycle.validateC1(oceanicWithArid);
            throw new AssertionError("Oceanic Do with Im-D_E passed C1 gate");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("C1 violation"), "c1 violation message");
        }
    }

    private static void testPoleDistanceViolation() {
        // Direct instantiation
        String model = S2SeededPipeline.MODEL;
        String genId = S2WorldNbt.generationIdentity(model);

        try {
            new S2WorldNbt.Identity(S2WorldNbt.FORMAT_VERSION, 42L, model, genId,
                    TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT, 80_000, 45.0, 45_000, 1L,
                    "Dc", "Im-B", "f", "ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE", 976, 3576);
            throw new AssertionError("Invalid pole distance passed constructor");
        } catch (IllegalStateException expected) {
            checks++;
        }
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError(msg);
    }
}
