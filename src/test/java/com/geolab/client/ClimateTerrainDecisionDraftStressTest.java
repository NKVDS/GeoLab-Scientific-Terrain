package com.geolab.client;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.S2WorldNbt;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

/**
 * Adversarial stress testing harness for Milestone 2:
 * Tests boundary conditions, full combinatorial consistency (288 configurations),
 * auto-fallback state machine robustness, and AUTO deterministic sampling / NBT export.
 */
public final class ClimateTerrainDecisionDraftStressTest {
    private static int assertions = 0;

    public static void main(String[] args) {
        System.out.println("=== Starting Challenger 1 Stress Test Harness ===");
        testLatitudeBoundariesAndClamping();
        testFullCombinatorial288();
        testAutoFallbackStressRandomWalk();
        testDeterministicNbtExportAndDistribution();
        testAutoZoneIdentityConsistencyChallenge();
        System.out.println("=== CHALLENGER_1_STRESS_TEST_OK: " + assertions + " assertions passed! ===");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError("CHALLENGE FAILED: " + message);
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        check(Objects.equals(expected, actual), message + " [expected: " + expected + ", actual: " + actual + "]");
    }

    private static void assertTrue(boolean condition, String message) {
        check(condition, message);
    }

    private static void assertFalse(boolean condition, String message) {
        check(!condition, message);
    }

    // =========================================================================
    // 1. Boundary Value Stress: Latitude Extremes, Clamping, and Rejection
    // =========================================================================
    public static void testLatitudeBoundariesAndClamping() {
        System.out.println("[Test 1] Testing Latitude Boundaries and Clamping...");
        ClimateTerrainDecisionDraft draft = new ClimateTerrainDecisionDraft();

        // Legal extremes
        draft.setSpawnLatitudeDeg(90.0);
        assertEquals(90.0, draft.getSpawnLatitudeDeg(), "Latitude +90.0 must be preserved exactly");
        assertEquals(90000, ClimateTerrainDecisionDraft.calculateEquatorZ(draft.getSpawnLatitudeDeg()), "Equator Z for +90.0 must be +90000");

        draft.setSpawnLatitudeDeg(-90.0);
        assertEquals(-90.0, draft.getSpawnLatitudeDeg(), "Latitude -90.0 must be preserved exactly");
        assertEquals(-90000, ClimateTerrainDecisionDraft.calculateEquatorZ(draft.getSpawnLatitudeDeg()), "Equator Z for -90.0 must be -90000");

        draft.setSpawnLatitudeDeg(0.0);
        assertEquals(0.0, draft.getSpawnLatitudeDeg(), "Latitude 0.0 must be preserved");
        assertEquals(0, ClimateTerrainDecisionDraft.calculateEquatorZ(draft.getSpawnLatitudeDeg()), "Equator Z for 0.0 must be 0");

        draft.setSpawnLatitudeDeg(-0.0);
        assertTrue(draft.getSpawnLatitudeDeg() == 0.0, "Latitude -0.0 should be numerically equal to 0.0");
        assertEquals(0, ClimateTerrainDecisionDraft.calculateEquatorZ(draft.getSpawnLatitudeDeg()), "Equator Z for -0.0 must be 0");

        // Clamping for out-of-bounds
        draft.setSpawnLatitudeDeg(90.0001);
        assertEquals(90.0, draft.getSpawnLatitudeDeg(), "Latitude 90.0001 must clamp to 90.0");

        draft.setSpawnLatitudeDeg(91.0);
        assertEquals(90.0, draft.getSpawnLatitudeDeg(), "Latitude 91.0 must clamp to 90.0");

        draft.setSpawnLatitudeDeg(180.0);
        assertEquals(90.0, draft.getSpawnLatitudeDeg(), "Latitude 180.0 must clamp to 90.0");

        draft.setSpawnLatitudeDeg(1000.0);
        assertEquals(90.0, draft.getSpawnLatitudeDeg(), "Latitude 1000.0 must clamp to 90.0");

        draft.setSpawnLatitudeDeg(-90.0001);
        assertEquals(-90.0, draft.getSpawnLatitudeDeg(), "Latitude -90.0001 must clamp to -90.0");

        draft.setSpawnLatitudeDeg(-91.0);
        assertEquals(-90.0, draft.getSpawnLatitudeDeg(), "Latitude -91.0 must clamp to -90.0");

        draft.setSpawnLatitudeDeg(-180.0);
        assertEquals(-90.0, draft.getSpawnLatitudeDeg(), "Latitude -180.0 must clamp to -90.0");

        draft.setSpawnLatitudeDeg(-1000.0);
        assertEquals(-90.0, draft.getSpawnLatitudeDeg(), "Latitude -1000.0 must clamp to -90.0");

        // Clean rejection of non-finite values (NaN, +Inf, -Inf)
        boolean caughtNan = false;
        try {
            draft.setSpawnLatitudeDeg(Double.NaN);
        } catch (IllegalArgumentException ex) {
            caughtNan = true;
        }
        assertTrue(caughtNan, "setSpawnLatitudeDeg(NaN) must throw IllegalArgumentException");

        boolean caughtPosInf = false;
        try {
            draft.setSpawnLatitudeDeg(Double.POSITIVE_INFINITY);
        } catch (IllegalArgumentException ex) {
            caughtPosInf = true;
        }
        assertTrue(caughtPosInf, "setSpawnLatitudeDeg(+Inf) must throw IllegalArgumentException");

        boolean caughtNegInf = false;
        try {
            draft.setSpawnLatitudeDeg(Double.NEGATIVE_INFINITY);
        } catch (IllegalArgumentException ex) {
            caughtNegInf = true;
        }
        assertTrue(caughtNegInf, "setSpawnLatitudeDeg(-Inf) must throw IllegalArgumentException");

        // Verify PlanetWaveSeed with edge seeds
        long wave1 = ClimateTerrainDecisionDraft.derivePlanetWaveSeed(0L);
        long wave2 = ClimateTerrainDecisionDraft.derivePlanetWaveSeed(Long.MAX_VALUE);
        long wave3 = ClimateTerrainDecisionDraft.derivePlanetWaveSeed(Long.MIN_VALUE);
        long wave4 = ClimateTerrainDecisionDraft.derivePlanetWaveSeed(-1L);
        assertTrue(wave1 != wave2, "PlanetWaveSeed must vary with seed");
        assertTrue(wave3 != wave4, "PlanetWaveSeed must vary with seed");
    }

    // =========================================================================
    // 2. Full Combinatorial Stress: 8 x 4 x 3 x 3 = 288 Configurations
    // =========================================================================
    public static void testFullCombinatorial288() {
        System.out.println("[Test 2] Testing 288 Combinatorial Configurations...");
        int totalCombinations = 0;
        int validCombinations = 0;
        int invalidCombinations = 0;

        for (ClimateTerrainDecisionDraft.ThermalZone zone : ClimateTerrainDecisionDraft.ThermalZone.values()) {
            for (ClimateTerrainDecisionDraft.ThornthwaiteMoisture moisture : ClimateTerrainDecisionDraft.ThornthwaiteMoisture.values()) {
                for (ClimateTerrainDecisionDraft.PrecipitationSeasonality season : ClimateTerrainDecisionDraft.PrecipitationSeasonality.values()) {
                    for (ClimateTerrainDecisionDraft.MountainSkeleton skeleton : ClimateTerrainDecisionDraft.MountainSkeleton.values()) {
                        totalCombinations++;

                        ClimateTerrainDecisionDraft draft = new ClimateTerrainDecisionDraft();
                        draft.setThermalZone(zone);
                        draft.setMoisture(moisture);
                        draft.setSeasonality(season);
                        draft.setMountainSkeleton(skeleton);
                        draft.setSpawnLatitudeDeg(zone.recommendedLatitude());

                        // Check mutual exclusivity rules
                        boolean expectedMoistureAllowed = true;
                        if (zone == ClimateTerrainDecisionDraft.ThermalZone.B) {
                            if (moisture == ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A
                                    || moisture == ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_B) {
                                expectedMoistureAllowed = false;
                            }
                        } else if (zone == ClimateTerrainDecisionDraft.ThermalZone.Do) {
                            if (moisture == ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_D_E) {
                                expectedMoistureAllowed = false;
                            }
                        }

                        boolean expectedSeasonalityAllowed = true;
                        if (zone == ClimateTerrainDecisionDraft.ThermalZone.A) {
                            if (season == ClimateTerrainDecisionDraft.PrecipitationSeasonality.s) {
                                expectedSeasonalityAllowed = false;
                            }
                        }

                        boolean moistureAllowed = ClimateTerrainDecisionDraft.isMoistureAllowed(zone, moisture);
                        boolean seasonAllowed = ClimateTerrainDecisionDraft.isSeasonalityAllowed(zone, season);

                        assertEquals(expectedMoistureAllowed, moistureAllowed,
                                "isMoistureAllowed mismatch for zone=" + zone + " moisture=" + moisture);
                        assertEquals(expectedSeasonalityAllowed, seasonAllowed,
                                "isSeasonalityAllowed mismatch for zone=" + zone + " season=" + season);

                        boolean expectedValidC1 = expectedMoistureAllowed && expectedSeasonalityAllowed;
                        boolean actualValidC1 = draft.isValidC1();

                        assertEquals(expectedValidC1, actualValidC1,
                                "isValidC1 mismatch for combo: " + zone + " " + moisture + " " + season + " " + skeleton);

                        if (expectedValidC1) {
                            validCombinations++;
                            assertTrue(draft.getC1ViolationReason().isEmpty(), "Valid C1 draft must have empty violation reason");

                            // Elevation matrix checks: must fall strictly within [-1500, 4000]
                            int minY = draft.computeRegionalMinY();
                            int maxY = draft.computeRegionalMaxY();
                            double ela = draft.computeEquilibriumLineAltitude();

                            assertTrue(minY >= TallWorldSpec.NATURAL_MIN_Y,
                                    "minY must be >= " + TallWorldSpec.NATURAL_MIN_Y + ": got " + minY + " for " + zone + " " + skeleton);
                            assertTrue(maxY <= TallWorldSpec.NATURAL_MAX_Y,
                                    "maxY must be <= " + TallWorldSpec.NATURAL_MAX_Y + ": got " + maxY + " for " + zone + " " + skeleton);
                            assertTrue(minY < maxY,
                                    "minY must be strictly less than maxY: [" + minY + ", " + maxY + "]");
                            assertTrue(Double.isFinite(ela) && ela > 0.0,
                                    "ELA must be positive and finite: got " + ela + " for " + zone + " " + moisture + " " + skeleton);
                        } else {
                            invalidCombinations++;
                            assertTrue(draft.getC1ViolationReason().isPresent(),
                                    "Invalid C1 draft must have a violation reason");
                            assertTrue(!draft.getC1ViolationReason().get().isBlank(),
                                    "Violation reason must not be blank");
                        }
                    }
                }
            }
        }

        assertEquals(288, totalCombinations, "Total combinations must be exactly 288");
        assertEquals(249, validCombinations, "Valid combinations must be exactly 249 (288 - 18 - 9 - 12)");
        assertEquals(39, invalidCombinations, "Invalid combinations must be exactly 39 (18 for B + 9 for Do + 12 for A)");
        System.out.println("288 Combinatorial stress passed: 249 valid, 39 invalid correctly rejected.");
    }

    // =========================================================================
    // 3. Auto-Fallback Stress Testing: Random Walk & Targeted Transitions
    // =========================================================================
    public static void testAutoFallbackStressRandomWalk() {
        System.out.println("[Test 3] Testing Auto-Fallback Stress Random Walk (100,000 steps)...");
        ClimateTerrainDecisionDraft draft = new ClimateTerrainDecisionDraft();
        Random rng = new Random(424242L);

        ClimateTerrainDecisionDraft.ThermalZone[] zones = ClimateTerrainDecisionDraft.ThermalZone.values();
        ClimateTerrainDecisionDraft.ThornthwaiteMoisture[] moistures = ClimateTerrainDecisionDraft.ThornthwaiteMoisture.values();
        ClimateTerrainDecisionDraft.PrecipitationSeasonality[] seasons = ClimateTerrainDecisionDraft.PrecipitationSeasonality.values();

        // 100,000 random transition steps
        for (int i = 0; i < 100_000; i++) {
            ClimateTerrainDecisionDraft.ThermalZone targetZone = zones[rng.nextInt(zones.length)];

            // Adversarially perturb moisture and seasonality before zone transition
            if (rng.nextBoolean()) {
                draft.setMoisture(moistures[rng.nextInt(moistures.length)]);
            }
            if (rng.nextBoolean()) {
                draft.setSeasonality(seasons[rng.nextInt(seasons.length)]);
            }
            if (rng.nextBoolean()) {
                double randomLat = -90.0 + (180.0 * rng.nextDouble());
                draft.setSpawnLatitudeDeg(randomLat);
            }

            // Perform transition with fallback
            draft.applyThermalZoneWithFallback(targetZone);

            // POST-CONDITION INVARIANTS:
            assertEquals(targetZone, draft.getThermalZone(), "Thermal zone must be updated to target");
            assertTrue(draft.isValidC1(), "Draft must be 100% C1 valid after applyThermalZoneWithFallback at step " + i);
            assertTrue(ClimateTerrainDecisionDraft.isMoistureAllowed(targetZone, draft.getMoisture()),
                    "Moisture must be allowed for zone " + targetZone + ": got " + draft.getMoisture());
            assertTrue(ClimateTerrainDecisionDraft.isSeasonalityAllowed(targetZone, draft.getSeasonality()),
                    "Seasonality must be allowed for zone " + targetZone + ": got " + draft.getSeasonality());

            if (targetZone != ClimateTerrainDecisionDraft.ThermalZone.AUTO) {
                assertTrue(targetZone.isLatitudeWithin(draft.getSpawnLatitudeDeg()),
                        "Latitude must be within zone corridor for " + targetZone + ": got " + draft.getSpawnLatitudeDeg());
            }
        }

        // Targeted adversarial transitions
        // 1. Dc -> B with Im_A: must fallback to B's recommended Im_D_E
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.Dc);
        draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A);
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.B);
        assertEquals(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_D_E, draft.getMoisture(),
                "Moisture must fallback to Im_D_E when transitioning to B");

        // 2. Dc -> B with Im_B: must fallback to B's recommended Im_D_E
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.Dc);
        draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_B);
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.B);
        assertEquals(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_D_E, draft.getMoisture(),
                "Moisture must fallback to Im_D_E when transitioning to B");

        // 3. C -> Do with Im_D_E: must fallback to Do's recommended Im_B
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.C);
        draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_D_E);
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.Do);
        assertEquals(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_B, draft.getMoisture(),
                "Moisture must fallback to Im_B when transitioning to Do");

        // 4. C -> A with s: must fallback to A's recommended f
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.C);
        draft.setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.s);
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.A);
        assertEquals(ClimateTerrainDecisionDraft.PrecipitationSeasonality.f, draft.getSeasonality(),
                "Seasonality must fallback to f when transitioning to A");

        System.out.println("Auto-fallback 100,000 steps and targeted transitions verified.");
    }

    // =========================================================================
    // 4. Determinism & NBT Contract: AUTO Sampling Distribution & Identity Record
    // =========================================================================
    public static void testDeterministicNbtExportAndDistribution() {
        System.out.println("[Test 4] Testing Determinism and NBT Contract...");
        Map<ClimateTerrainDecisionDraft.ThermalZone, Integer> histogram = new EnumMap<>(ClimateTerrainDecisionDraft.ThermalZone.class);

        int sampleCount = 20_000;
        for (int i = 0; i < sampleCount; i++) {
            long seed = 1_000_000L + (long) i * 7919L;

            // Determinism: calling twice with same seed must yield same zone
            ClimateTerrainDecisionDraft.ThermalZone z1 = ClimateTerrainDecisionDraft.sampleDeterministicZone(seed);
            ClimateTerrainDecisionDraft.ThermalZone z2 = ClimateTerrainDecisionDraft.sampleDeterministicZone(seed);
            assertEquals(z1, z2, "sampleDeterministicZone must be strictly deterministic for seed " + seed);

            // Candidate zone must not be AUTO
            assertTrue(z1 != ClimateTerrainDecisionDraft.ThermalZone.AUTO, "Sampled zone must not be AUTO");

            histogram.put(z1, histogram.getOrDefault(z1, 0) + 1);
        }

        // Check that all 7 candidates are covered
        ClimateTerrainDecisionDraft.ThermalZone[] expectedCandidates = {
            ClimateTerrainDecisionDraft.ThermalZone.A,
            ClimateTerrainDecisionDraft.ThermalZone.B,
            ClimateTerrainDecisionDraft.ThermalZone.C,
            ClimateTerrainDecisionDraft.ThermalZone.Do,
            ClimateTerrainDecisionDraft.ThermalZone.Dc,
            ClimateTerrainDecisionDraft.ThermalZone.E,
            ClimateTerrainDecisionDraft.ThermalZone.F
        };

        for (ClimateTerrainDecisionDraft.ThermalZone candidate : expectedCandidates) {
            int count = histogram.getOrDefault(candidate, 0);
            assertTrue(count > 0, "Candidate " + candidate + " must be generated by AUTO sampling (got " + count + ")");
            // Expected uniform count is 20,000 / 7 ≈ 2857. Check reasonable distribution [2000, 3500].
            assertTrue(count >= 2000 && count <= 3600,
                    "Distribution for " + candidate + " should be approximately uniform: got " + count);
        }

        // Test explicit zone toIdentity stability
        ClimateTerrainDecisionDraft draft = new ClimateTerrainDecisionDraft();
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.Do);
        draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A);
        draft.setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.f);
        draft.setMountainSkeleton(ClimateTerrainDecisionDraft.MountainSkeleton.FAULT_BLOCK_ESCARPMENT);

        long seed = 987654321L;
        String model = "s2-material-aware-headwater-incision-v15";
        String genId = "s2/s2-material-aware-headwater-incision-v15/tall-8192-v1";

        S2WorldNbt.Identity id1 = draft.toIdentity(seed, model, genId, -2048, 8192);
        S2WorldNbt.Identity id2 = draft.toIdentity(seed, model, genId, -2048, 8192);

        assertEquals(id1, id2, "toIdentity must produce identical record for same inputs");
        assertEquals("Do", id1.climateThermalCode(), "Thermal code must match");
        assertEquals("Im-A", id1.moistureClass(), "Moisture class must match");
        assertEquals("f", id1.seasonCode(), "Season code must match");
        assertEquals("FAULT_BLOCK_ESCARPMENT", id1.landformSkeleton(), "Skeleton must match");
        assertEquals(draft.computeRegionalMinY(), id1.regionalMinY(), "Regional minY must match");
        assertEquals(draft.computeRegionalMaxY(), id1.regionalMaxY(), "Regional maxY must match");

        System.out.println("Determinism and distribution checks passed.");
    }

    // =========================================================================
    // 5. Adversarial Challenge: AUTO Mode Identity Export Integrity
    // =========================================================================
    public static void testAutoZoneIdentityConsistencyChallenge() {
        System.out.println("[Test 5] Adversarial Challenge: AUTO Mode Identity Export Integrity...");

        String model = "s2-material-aware-headwater-incision-v15";
        String genId = "s2/s2-material-aware-headwater-incision-v15/tall-8192-v1";

        // Find a seed where sampleDeterministicZone(seed) == B
        long seedForB = -1;
        for (long s = 0; s < 1000; s++) {
            if (ClimateTerrainDecisionDraft.sampleDeterministicZone(s) == ClimateTerrainDecisionDraft.ThermalZone.B) {
                seedForB = s;
                break;
            }
        }
        assertTrue(seedForB != -1, "Should find a seed resolving to B");

        // Scenario A: Fresh draft (default: zone=AUTO, moisture=Im_B)
        ClimateTerrainDecisionDraft defaultDraft = new ClimateTerrainDecisionDraft();
        assertEquals(ClimateTerrainDecisionDraft.ThermalZone.AUTO, defaultDraft.getThermalZone(), "Default zone must be AUTO");
        assertEquals(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_B, defaultDraft.getMoisture(), "Default moisture must be Im_B");
        assertTrue(defaultDraft.isValidC1(), "Default draft isValidC1() must be true");

        S2WorldNbt.Identity identityFromDefault = defaultDraft.toIdentity(seedForB, model, genId, -2048, 8192);
        System.out.println("Default AUTO draft exported with seed " + seedForB + " produced identity:");
        System.out.println("  thermalCode: " + identityFromDefault.climateThermalCode());
        System.out.println("  moistureClass: " + identityFromDefault.moistureClass());

        // Check if the exported Identity contains (B, Im-B)
        boolean hasIncompatibleBWithImB = "B".equals(identityFromDefault.climateThermalCode())
                && "Im-B".equals(identityFromDefault.moistureClass());
        if (hasIncompatibleBWithImB) {
            System.out.println(">>> FINDING OBSERVATION: In AUTO mode, seed resolving to Zone B exports moistureClass=Im-B without applying C1 fallback to resolved zone!");
        }

        // Scenario B: User selects moisture=Im_A in AUTO mode, seed resolves to B
        ClimateTerrainDecisionDraft autoWithImADraft = new ClimateTerrainDecisionDraft();
        autoWithImADraft.setThermalZone(ClimateTerrainDecisionDraft.ThermalZone.AUTO);
        autoWithImADraft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A);
        assertTrue(autoWithImADraft.isValidC1(), "AUTO + Im-A is permitted by draft isValidC1()");

        S2WorldNbt.Identity identityFromImA = autoWithImADraft.toIdentity(seedForB, model, genId, -2048, 8192);
        System.out.println("AUTO + Im-A draft exported with seed " + seedForB + " produced identity:");
        System.out.println("  thermalCode: " + identityFromImA.climateThermalCode());
        System.out.println("  moistureClass: " + identityFromImA.moistureClass());

        // Find a seed where sampleDeterministicZone(seed) == Do
        long seedForDo = -1;
        for (long s = 0; s < 1000; s++) {
            if (ClimateTerrainDecisionDraft.sampleDeterministicZone(s) == ClimateTerrainDecisionDraft.ThermalZone.Do) {
                seedForDo = s;
                break;
            }
        }
        assertTrue(seedForDo != -1, "Should find a seed resolving to Do");

        // Scenario C: User selects moisture=Im_D_E in AUTO mode, seed resolves to Do
        ClimateTerrainDecisionDraft autoWithAridDraft = new ClimateTerrainDecisionDraft();
        autoWithAridDraft.setThermalZone(ClimateTerrainDecisionDraft.ThermalZone.AUTO);
        autoWithAridDraft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_D_E);
        assertTrue(autoWithAridDraft.isValidC1(), "AUTO + Im-D_E is permitted by draft isValidC1()");

        S2WorldNbt.Identity identityFromArid = autoWithAridDraft.toIdentity(seedForDo, model, genId, -2048, 8192);
        System.out.println("AUTO + Im-D_E draft exported with seed " + seedForDo + " produced identity:");
        System.out.println("  thermalCode: " + identityFromArid.climateThermalCode());
        System.out.println("  moistureClass: " + identityFromArid.moistureClass());

        // Find a seed where sampleDeterministicZone(seed) == A
        long seedForA = -1;
        for (long s = 0; s < 1000; s++) {
            if (ClimateTerrainDecisionDraft.sampleDeterministicZone(s) == ClimateTerrainDecisionDraft.ThermalZone.A) {
                seedForA = s;
                break;
            }
        }
        assertTrue(seedForA != -1, "Should find a seed resolving to A");

        // Scenario D: User selects season=s in AUTO mode, seed resolves to A
        ClimateTerrainDecisionDraft autoWithSDraft = new ClimateTerrainDecisionDraft();
        autoWithSDraft.setThermalZone(ClimateTerrainDecisionDraft.ThermalZone.AUTO);
        autoWithSDraft.setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.s);
        assertTrue(autoWithSDraft.isValidC1(), "AUTO + s is permitted by draft isValidC1()");

        S2WorldNbt.Identity identityFromS = autoWithSDraft.toIdentity(seedForA, model, genId, -2048, 8192);
        System.out.println("AUTO + s draft exported with seed " + seedForA + " produced identity:");
        System.out.println("  thermalCode: " + identityFromS.climateThermalCode());
        System.out.println("  seasonCode: " + identityFromS.seasonCode());

        System.out.println("AUTO mode identity investigation completed.");
    }
}
