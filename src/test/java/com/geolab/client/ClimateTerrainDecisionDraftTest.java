package com.geolab.client;

import com.geolab.client.gui.ShakeAnimation;
import com.geolab.worldgen.v5.S2WorldNbt;
import java.util.Objects;

/**
 * Unit verification suite for ClimateTerrainDecisionDraft and C1 Consistency Gate.
 * Runs independently without requiring external JUnit jars.
 */
public final class ClimateTerrainDecisionDraftTest {
    private static int assertionCount = 0;

    public static void main(String[] args) {
        testC1Rule1AridBRejectsPerhumidAndHumid();
        testC1Rule2OceanicDoRejectsArid();
        testC1Rule3TropicalARejectsSummerDry();
        testAutoFallbackLogic();
        testSection4ElevationMatrixMapping();
        testToIdentityDeterminism();
        testShakeAnimationDamping();
        System.out.println("CLIMATE_TERRAIN_DECISION_DRAFT_TEST_OK: all " + assertionCount + " assertions passed successfully!");
    }

    private static void check(boolean condition, String message) {
        assertionCount++;
        if (!condition) {
            throw new AssertionError("Assertion failed: " + message);
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        check(Objects.equals(expected, actual), message + " (expected: " + expected + ", got: " + actual + ")");
    }

    private static void assertTrue(boolean condition, String message) {
        check(condition, message);
    }

    private static void assertFalse(boolean condition, String message) {
        check(!condition, message);
    }

    /**
     * C1 Rule 1: Arid B cannot pair with Im-A (Perhumid) or Im-B (Humid)
     */
    public static void testC1Rule1AridBRejectsPerhumidAndHumid() {
        assertFalse(ClimateTerrainDecisionDraft.isMoistureAllowed(
                ClimateTerrainDecisionDraft.ThermalZone.B,
                ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A
        ), "Arid B must reject Perhumid Im-A");

        assertFalse(ClimateTerrainDecisionDraft.isMoistureAllowed(
                ClimateTerrainDecisionDraft.ThermalZone.B,
                ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_B
        ), "Arid B must reject Humid Im-B");

        assertTrue(ClimateTerrainDecisionDraft.isMoistureAllowed(
                ClimateTerrainDecisionDraft.ThermalZone.B,
                ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_C
        ), "Arid B must allow Subhumid Im-C");

        assertTrue(ClimateTerrainDecisionDraft.isMoistureAllowed(
                ClimateTerrainDecisionDraft.ThermalZone.B,
                ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_D_E
        ), "Arid B must allow Arid Im-D_E");

        assertTrue(ClimateTerrainDecisionDraft.getMoistureDisallowedReason(
                ClimateTerrainDecisionDraft.ThermalZone.B,
                ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A
        ).isPresent(), "Disallowed reason must explain natural physical mutual exclusivity");
    }

    /**
     * C1 Rule 2: Oceanic Do cannot pair with Im-D/E (Semiarid-Arid)
     */
    public static void testC1Rule2OceanicDoRejectsArid() {
        assertFalse(ClimateTerrainDecisionDraft.isMoistureAllowed(
                ClimateTerrainDecisionDraft.ThermalZone.Do,
                ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_D_E
        ), "Oceanic Do must reject Arid Im-D_E");

        assertTrue(ClimateTerrainDecisionDraft.isMoistureAllowed(
                ClimateTerrainDecisionDraft.ThermalZone.Do,
                ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A
        ), "Oceanic Do must allow Perhumid Im-A");

        assertTrue(ClimateTerrainDecisionDraft.isMoistureAllowed(
                ClimateTerrainDecisionDraft.ThermalZone.Do,
                ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_B
        ), "Oceanic Do must allow Humid Im-B");

        assertTrue(ClimateTerrainDecisionDraft.isMoistureAllowed(
                ClimateTerrainDecisionDraft.ThermalZone.Do,
                ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_C
        ), "Oceanic Do must allow Subhumid Im-C");
    }

    /**
     * C1 Rule 3: Tropical A cannot pair with summer-dry s
     */
    public static void testC1Rule3TropicalARejectsSummerDry() {
        assertFalse(ClimateTerrainDecisionDraft.isSeasonalityAllowed(
                ClimateTerrainDecisionDraft.ThermalZone.A,
                ClimateTerrainDecisionDraft.PrecipitationSeasonality.s
        ), "Tropical A must reject summer-dry seasonality s");

        assertTrue(ClimateTerrainDecisionDraft.isSeasonalityAllowed(
                ClimateTerrainDecisionDraft.ThermalZone.A,
                ClimateTerrainDecisionDraft.PrecipitationSeasonality.f
        ), "Tropical A must allow year-round precipitation f");

        assertTrue(ClimateTerrainDecisionDraft.isSeasonalityAllowed(
                ClimateTerrainDecisionDraft.ThermalZone.A,
                ClimateTerrainDecisionDraft.PrecipitationSeasonality.w
        ), "Tropical A must allow winter-dry seasonality w");
    }

    /**
     * Auto-fallback resets incompatible downstream moisture & seasonality on zone change
     */
    public static void testAutoFallbackLogic() {
        ClimateTerrainDecisionDraft draft = new ClimateTerrainDecisionDraft();

        // Start with Continental temperate Dc + Perhumid Im-A (valid)
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.Dc);
        draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A);
        assertTrue(draft.isValidC1(), "Dc + Im-A must be valid");

        // Switch upstream zone to Arid B: Im-A is invalid for B -> auto-fallback to recommended Im_D_E
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.B);
        assertEquals(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_D_E, draft.getMoisture(),
                "Moisture must automatically fall back to B's recommended Im_D_E");
        assertTrue(draft.isValidC1(), "Draft must remain valid after auto-fallback");

        // Set seasonality to s while in zone C (valid)
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.C);
        draft.setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.s);
        assertTrue(draft.isValidC1(), "C + s must be valid");

        // Switch to Tropical A: s is invalid for A -> auto-fallback to recommended f
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.A);
        assertEquals(ClimateTerrainDecisionDraft.PrecipitationSeasonality.f, draft.getSeasonality(),
                "Seasonality must automatically fall back to A's recommended f");
        assertTrue(draft.isValidC1(), "Draft must remain valid after auto-fallback");
    }

    /**
     * Section 4 Elevation matrix produces bounds within tall world natural envelope [-1500, 4000]
     */
    public static void testSection4ElevationMatrixMapping() {
        ClimateTerrainDecisionDraft draft = new ClimateTerrainDecisionDraft();

        for (ClimateTerrainDecisionDraft.ThermalZone zone : ClimateTerrainDecisionDraft.ThermalZone.values()) {
            draft.applyThermalZoneWithFallback(zone);

            for (ClimateTerrainDecisionDraft.MountainSkeleton skeleton : ClimateTerrainDecisionDraft.MountainSkeleton.values()) {
                draft.setMountainSkeleton(skeleton);

                int minY = draft.computeRegionalMinY();
                int maxY = draft.computeRegionalMaxY();
                double ela = draft.computeEquilibriumLineAltitude();

                assertTrue(minY >= -1500, "Regional minY must be >= -1500 for " + zone + " " + skeleton + ": got " + minY);
                assertTrue(maxY <= 4000, "Regional maxY must be <= 4000 for " + zone + " " + skeleton + ": got " + maxY);
                assertTrue(minY < maxY, "Regional minY must be strictly less than maxY: [" + minY + ", " + maxY + "]");
                assertTrue(ela > 0, "ELA must be positive: " + ela);
            }
        }

        // Test plateau elevation offset (+500m)
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.Dc);
        draft.setMountainSkeleton(ClimateTerrainDecisionDraft.MountainSkeleton.DEEPLY_INCISED_RANGE);
        int baseMinY = draft.computeRegionalMinY();

        draft.setMountainSkeleton(ClimateTerrainDecisionDraft.MountainSkeleton.ELEVATED_ALPINE_PLATEAU);
        int plateauMinY = draft.computeRegionalMinY();
        assertEquals(baseMinY + 500, plateauMinY, "Plateau must shift regional minY by +500m");
    }

    /**
     * toIdentity exports deterministic parameters matching S2WorldNbt specification
     */
    public static void testToIdentityDeterminism() {
        ClimateTerrainDecisionDraft draft = new ClimateTerrainDecisionDraft();
        draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.Dc);
        draft.setSpawnLatitudeDeg(42.5);
        draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_C);
        draft.setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.w);
        draft.setMountainSkeleton(ClimateTerrainDecisionDraft.MountainSkeleton.DEEPLY_INCISED_RANGE);

        long seed = 123456789L;
        String model = "s2-material-aware-headwater-incision-v15";
        String genId = "s2/s2-material-aware-headwater-incision-v15/tall-8192-v1";

        S2WorldNbt.Identity identity = draft.toIdentity(seed, model, genId, -2048, 8192);

        check(identity != null, "Identity must not be null");
        assertEquals(seed, identity.seed(), "Seed must match");
        assertEquals(model, identity.model(), "Model must match");
        assertEquals(genId, identity.generationIdentity(), "Generation identity must match");
        assertEquals(-2048, identity.minY(), "MinY must match");
        assertEquals(8192, identity.height(), "Height must match");
        assertEquals(90_000, identity.poleDistanceMetres(), "Pole distance must match 90,000m");
        assertEquals(42.5, identity.spawnLatitudeDeg(), "Spawn latitude must match");
        assertEquals(42500, identity.equatorZ(), "Equator Z must match round(1000 * 42.5)");
        assertEquals("Dc", identity.climateThermalCode(), "Thermal code must match");
        assertEquals("Im-C", identity.moistureClass(), "Moisture class must match");
        assertEquals("w", identity.seasonCode(), "Season code must match");
        assertEquals("ALPINE_HIGH_MOUNTAIN", identity.terrainBelt(), "Terrain belt must match");
        assertEquals("DEEPLY_INCISED_RANGE", identity.landformSkeleton(), "Skeleton must match");
        assertEquals(draft.computeRegionalMinY(), identity.regionalMinY(), "Regional minY must match");
        assertEquals(draft.computeRegionalMaxY(), identity.regionalMaxY(), "Regional maxY must match");

        // AUTO mode deterministic sampling
        ClimateTerrainDecisionDraft autoDraft = new ClimateTerrainDecisionDraft();
        autoDraft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.AUTO);
        S2WorldNbt.Identity autoIdentity1 = autoDraft.toIdentity(seed, model, genId, -2048, 8192);
        S2WorldNbt.Identity autoIdentity2 = autoDraft.toIdentity(seed, model, genId, -2048, 8192);

        assertEquals(autoIdentity1.climateThermalCode(), autoIdentity2.climateThermalCode(), "AUTO zone sampling must be deterministic for same seed");
        assertEquals(autoIdentity1.equatorZ(), autoIdentity2.equatorZ(), "AUTO equatorZ must be deterministic for same seed");
    }

    /**
     * Damped sine shake animation correctly computes decay and displacement
     */
    public static void testShakeAnimationDamping() {
        ShakeAnimation anim = new ShakeAnimation();
        anim.trigger(0.0);

        assertTrue(anim.isActive(0.05), "Animation should be active at 50ms");
        assertTrue(anim.isActive(0.25), "Animation should be active at 250ms");
        assertFalse(anim.isActive(0.35), "Animation should be inactive after 300ms");

        int peakOffset = anim.getPixelOffset(0.015);
        assertTrue(Math.abs(peakOffset) >= 2, "Offset should be near peak at 15ms: got " + peakOffset);

        int endOffset = anim.getPixelOffset(0.35);
        assertEquals(0, endOffset, "Offset after duration must be 0");
    }
}
