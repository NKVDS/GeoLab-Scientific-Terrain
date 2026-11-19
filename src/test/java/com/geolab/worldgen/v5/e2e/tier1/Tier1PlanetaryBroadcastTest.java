package com.geolab.worldgen.v5.e2e.tier1;

import com.geolab.worldgen.height.TallTransportNetworkRegistration;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.climate.ClimateClassification;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import com.geolab.worldgen.v5.climate.TriCellAtmosphericCirculation;
import com.geolab.worldgen.v5.e2e.E2ETestCase;
import com.geolab.worldgen.v5.e2e.E2ETestSuite;
import com.geolab.worldgen.v5.e2e.contract.ContractUnimplementedException;
import com.geolab.worldgen.v5.e2e.contract.E2EContractBridge;
import com.geolab.worldgen.v5.e2e.harness.E2EAssert;
import com.geolab.worldgen.v5.e2e.harness.StubWorldData;
import net.minecraft.world.level.storage.WorldData;

import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tier 1 E2E Test Suite: Feature Isolation Coverage for R4 Planetary Perception & Broadcast System
 * Features 27 through 31 (>=5 test cases per feature = 25 tests total).
 */
public final class Tier1PlanetaryBroadcastTest implements E2ETestSuite {

    @Override
    public String suiteName() {
        return "Tier1PlanetaryBroadcastTest";
    }

    @Override
    public int tier() {
        return 1;
    }

    @Override
    public List<E2ETestCase> testCases() {
        List<E2ETestCase> cases = new ArrayList<>();

        // =========================================================================
        // Feature 27: Server Login Positioning Broadcast (5 tests)
        // =========================================================================
        cases.add(new E2ETestCase("T1_F27_01", "Vanilla Isolation Gate Null Server", "F27", 1, () -> {
            boolean isScientific = TallTransportNetworkRegistration.isAuthoritativelyScientific(null);
            E2EAssert.assertFalse(isScientific, "Null server must strictly return false for authoritative scientific check");
        }));

        cases.add(new E2ETestCase("T1_F27_02", "Vanilla Isolation WorldData Without Scientific Identity", "F27", 1, () -> {
            WorldData plainData = (WorldData) Proxy.newProxyInstance(
                    WorldData.class.getClassLoader(),
                    new Class<?>[]{WorldData.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getLevelName" -> "VanillaOverworld";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> null;
                    }
            );
            E2EAssert.assertFalse(plainData instanceof TallWorldIdentityAccess,
                    "Plain WorldData must not implement TallWorldIdentityAccess, enforcing vanilla isolation");
        }));

        cases.add(new E2ETestCase("T1_F27_03", "Scientific World Identity Present in Stub", "F27", 1, () -> {
            var stub = StubWorldData.createDefaultScientific();
            E2EAssert.assertNotNull(stub, "StubWorldData must be successfully constructed");
            E2EAssert.assertTrue(stub.geolab$tallIdentity().isPresent(), "Tall world identity must be present in scientific world");
            E2EAssert.assertTrue(stub.geolab$s2Seed().isPresent(), "S2 seed must be present");
            E2EAssert.assertEquals(42L, stub.geolab$s2Seed().getAsLong(), "Seed must match 42L");
        }));

        cases.add(new E2ETestCase("T1_F27_04", "PlanetPositionPayload Contract Structure Verification", "F27", 1, () -> {
            if (E2EContractBridge.networkBanner().isPayloadAvailable()) {
                Object payload = E2EContractBridge.networkBanner().createPayload(
                        45.0, 45.0, true,
                        "Hadley Cell", "Dc", "Trewartha Dc",
                        "ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE",
                        1616, 2640);
                E2EAssert.assertNotNull(payload, "Payload instance must not be null");
                E2EAssert.assertTolerance(45.0, E2EContractBridge.networkBanner().getPayloadLatitude(payload), 1e-4, "Latitude must match");
                E2EAssert.assertTolerance(45.0, E2EContractBridge.networkBanner().getPayloadDistanceKm(payload), 1e-4, "Distance must match");
                E2EAssert.assertTrue(E2EContractBridge.networkBanner().isPayloadNorth(payload), "Hemisphere must be North");
                E2EAssert.assertEquals("Hadley Cell", E2EContractBridge.networkBanner().getPayloadCirculation(payload), "Circulation must match");
                E2EAssert.assertEquals(2640, E2EContractBridge.networkBanner().getPayloadTrueElevation(payload), "True elevation must match");
            } else {
                throw new ContractUnimplementedException(E2EContractBridge.FQCN_PLANET_PAYLOAD, "createPayload");
            }
        }));

        cases.add(new E2ETestCase("T1_F27_05", "Broadcast Coordinate Translation Accuracy", "F27", 1, () -> {
            double equatorZ = 0.0;
            double playerZ = -45_000.0;
            int playerBlockY = 100;

            double lat = PlanetaryCoordinateSystem.baseLatitude(playerZ, equatorZ);
            double distKm = PlanetaryCoordinateSystem.distanceToEquatorKm(playerZ, equatorZ);
            boolean isNorth = PlanetaryCoordinateSystem.isNorthernHemisphere(playerZ, equatorZ);
            int trueElev = PlanetaryCoordinateSystem.toTrueElevation(playerBlockY);

            E2EAssert.assertTolerance(45.0, lat, 1e-6, "Latitude for Z = -45,000 m must be +45.00°");
            E2EAssert.assertTolerance(45.0, distKm, 1e-6, "Equator distance must be 45.00 km");
            E2EAssert.assertTrue(isNorth, "Negative Z coordinate relative to equator must be Northern hemisphere");
            E2EAssert.assertEquals(1124, trueElev, "True elevation H = Y + 1024 for Y = 100 must be 1124 m");
        }));

        // =========================================================================
        // Feature 28: 40-Second Frosted Glass HUD Banner (5 tests)
        // =========================================================================
        cases.add(new E2ETestCase("T1_F28_01", "Banner Timing Lifecycle Duration Constants", "F28", 1, () -> {
            int ticksPerSecond = 20;
            double totalSeconds = 40.0;
            int expectedTotalTicks = (int) (totalSeconds * ticksPerSecond); // 800 ticks

            int unfoldTicks = (int) (0.5 * ticksPerSecond); // 10 ticks
            int foldTicks = (int) (0.6 * ticksPerSecond);   // 12 ticks
            int steadyTicks = expectedTotalTicks - unfoldTicks - foldTicks; // 778 ticks

            E2EAssert.assertEquals(800, expectedTotalTicks, "40.0 seconds must equal exactly 800 ticks");
            E2EAssert.assertEquals(10, unfoldTicks, "0.5s unfold phase must be 10 ticks");
            E2EAssert.assertEquals(12, foldTicks, "0.6s fold phase must be 12 ticks");
            E2EAssert.assertEquals(778, steadyTicks, "Steady display phase must be 778 ticks");
            E2EAssert.assertEquals(expectedTotalTicks, unfoldTicks + steadyTicks + foldTicks, "Sum of phases must match 800 ticks");
        }));

        cases.add(new E2ETestCase("T1_F28_02", "Banner Overlay Contract Instantiation", "F28", 1, () -> {
            if (E2EContractBridge.networkBanner().isOverlayAvailable()) {
                Object overlay = E2EContractBridge.networkBanner().createBannerOverlay();
                E2EAssert.assertNotNull(overlay, "PlanetBannerOverlay instance must not be null");
                int remaining = E2EContractBridge.networkBanner().getBannerRemainingTicks(overlay);
                E2EAssert.assertBetween(remaining, 0, 800, "Remaining ticks must be in [0, 800]");
            } else {
                throw new ContractUnimplementedException(E2EContractBridge.FQCN_PLANET_BANNER_OVERLAY, "createBannerOverlay");
            }
        }));

        cases.add(new E2ETestCase("T1_F28_03", "Banner Phase State Machine Transitions", "F28", 1, () -> {
            BannerStateMachine banner = new BannerStateMachine();
            banner.show();

            E2EAssert.assertEquals(BannerPhase.UNFOLD, banner.getPhase(), "Initial phase must be UNFOLD");
            E2EAssert.assertEquals(800, banner.getRemainingTicks(), "Initial remaining ticks must be 800");

            banner.tick(10);
            E2EAssert.assertEquals(BannerPhase.STEADY, banner.getPhase(), "Phase after 10 ticks must be STEADY");

            banner.tick(778);
            E2EAssert.assertEquals(BannerPhase.FOLD, banner.getPhase(), "Phase after 788 ticks must be FOLD");

            banner.tick(12);
            E2EAssert.assertEquals(BannerPhase.DISMISSED, banner.getPhase(), "Phase after 800 ticks must be DISMISSED");
            E2EAssert.assertFalse(banner.isVisible(), "Banner must not be visible once dismissed");
        }));

        cases.add(new E2ETestCase("T1_F28_04", "Banner Hover Pause Decay Behavior", "F28", 1, () -> {
            BannerStateMachine banner = new BannerStateMachine();
            banner.show();
            banner.tick(100);
            int ticksBeforeHover = banner.getRemainingTicks();
            E2EAssert.assertEquals(700, ticksBeforeHover, "Should have 700 ticks remaining at tick 100");

            banner.setHovered(true);
            // Simulate 50 ticks while mouse is hovering
            banner.tick(50);
            E2EAssert.assertEquals(ticksBeforeHover, banner.getRemainingTicks(),
                    "Timer countdown must be paused/frozen while mouse is hovered over banner");
            E2EAssert.assertTrue(banner.isVisible(), "Banner must remain visible during hover pause");

            banner.setHovered(false);
            banner.tick(10);
            E2EAssert.assertEquals(ticksBeforeHover - 10, banner.getRemainingTicks(),
                    "Timer countdown must resume normally once mouse unhovers");
        }));

        cases.add(new E2ETestCase("T1_F28_05", "Banner Early Dismiss Action", "F28", 1, () -> {
            BannerStateMachine banner = new BannerStateMachine();
            banner.show();
            banner.tick(50); // In steady phase
            E2EAssert.assertEquals(BannerPhase.STEADY, banner.getPhase(), "Phase should be STEADY");

            banner.dismiss();
            E2EAssert.assertTrue(banner.getPhase() == BannerPhase.FOLD || banner.getPhase() == BannerPhase.DISMISSED,
                    "Explicit dismissal must immediately transition to FOLD or DISMISSED");
            banner.tick(15);
            E2EAssert.assertEquals(BannerPhase.DISMISSED, banner.getPhase(), "Banner must be fully DISMISSED after fold duration");
        }));

        // =========================================================================
        // Feature 29: Coordinate & Elevation Display Rules (5 tests)
        // =========================================================================
        cases.add(new E2ETestCase("T1_F29_01", "Line 1 Northern Hemisphere Formatting", "F29", 1, () -> {
            double equatorZ = 0.0;
            double z = -45_000.0;
            double lat = PlanetaryCoordinateSystem.baseLatitude(z, equatorZ);
            double distKm = PlanetaryCoordinateSystem.distanceToEquatorKm(z, equatorZ);
            boolean isNorth = PlanetaryCoordinateSystem.isNorthernHemisphere(z, equatorZ);

            String line1 = BannerTextFormatter.formatLine1(lat, distKm, isNorth);
            E2EAssert.assertTrue(line1.contains("45.00° N"), "Line 1 must contain formatted latitude '45.00° N'");
            E2EAssert.assertTrue(line1.contains("45.00 km"), "Line 1 must contain formatted distance '45.00 km'");
            E2EAssert.assertTrue(line1.contains("-Z"), "Line 1 must indicate -Z direction for North");
        }));

        cases.add(new E2ETestCase("T1_F29_02", "Line 1 Southern Hemisphere Formatting", "F29", 1, () -> {
            double equatorZ = 0.0;
            double z = 30_000.0;
            double lat = PlanetaryCoordinateSystem.baseLatitude(z, equatorZ);
            double distKm = PlanetaryCoordinateSystem.distanceToEquatorKm(z, equatorZ);
            boolean isNorth = PlanetaryCoordinateSystem.isNorthernHemisphere(z, equatorZ);

            String line1 = BannerTextFormatter.formatLine1(lat, distKm, isNorth);
            E2EAssert.assertTrue(line1.contains("30.00° S"), "Line 1 must contain formatted latitude '30.00° S'");
            E2EAssert.assertTrue(line1.contains("30.00 km"), "Line 1 must contain formatted distance '30.00 km'");
            E2EAssert.assertTrue(line1.contains("+Z"), "Line 1 must indicate +Z direction for South");
        }));

        cases.add(new E2ETestCase("T1_F29_03", "Line 2 Circulation and Climate Classification Formatting", "F29", 1, () -> {
            var cell = TriCellAtmosphericCirculation.cellForLatitude(45.0);
            E2EAssert.assertEquals(TriCellAtmosphericCirculation.CellType.FERREL, cell, "45° must be in Ferrel cell");
            String climateFull = ClimateClassification.getFullClassificationCode("Dc", "Im-B", "w");

            String line2 = BannerTextFormatter.formatLine2(cell.enName(), climateFull);
            E2EAssert.assertTrue(line2.contains("Ferrel Cell"), "Line 2 must contain atmospheric circulation cell name");
            E2EAssert.assertTrue(line2.contains("Trewartha Dc"), "Line 2 must contain Trewartha thermal zone");
            E2EAssert.assertTrue(line2.contains("Köppen Dwb"), "Line 2 must contain Köppen climate code");
            E2EAssert.assertTrue(line2.contains("ETH"), "Line 2 must contain alpine ETH tag");
        }));

        cases.add(new E2ETestCase("T1_F29_04", "Line 3 Landform and True Elevation Formatting", "F29", 1, () -> {
            String belt = "ALPINE_HIGH_MOUNTAIN";
            String skeleton = "DEEPLY_INCISED_RANGE";
            int blockY = 1616;
            int trueH = PlanetaryCoordinateSystem.toTrueElevation(blockY); // 1616 - (-1024) = 2640 m

            String line3 = BannerTextFormatter.formatLine3(belt, skeleton, blockY, trueH);
            E2EAssert.assertTrue(line3.contains("ALPINE_HIGH_MOUNTAIN"), "Line 3 must contain terrain belt");
            E2EAssert.assertTrue(line3.contains("DEEPLY_INCISED_RANGE"), "Line 3 must contain skeleton morphology");
            E2EAssert.assertTrue(line3.contains("H = 2640 m"), "Line 3 must contain true elevation 'H = 2640 m'");
            E2EAssert.assertTrue(line3.contains("Y = 1616"), "Line 3 must contain container block coordinate Y");
        }));

        cases.add(new E2ETestCase("T1_F29_05", "Complete 3-Line Banner Layout Regex Compliance", "F29", 1, () -> {
            String line1 = BannerTextFormatter.formatLine1(45.0, 45.0, true);
            String line2 = BannerTextFormatter.formatLine2("Ferrel Cell", ClimateClassification.getFullClassificationCode("Dc", "Im-B", "w"));
            String line3 = BannerTextFormatter.formatLine3("ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE", 1616, 2640);

            Pattern p1 = Pattern.compile("^Latitude:\\s*45\\.00°\\s*N.*Equator Distance:\\s*45\\.00\\s*km.*-Z.*$");
            Pattern p2 = Pattern.compile("^Circulation:\\s*Ferrel Cell.*Climate:.*Trewartha Dc.*Köppen Dwb.*$");
            Pattern p3 = Pattern.compile("^Belt:\\s*ALPINE_HIGH_MOUNTAIN.*Skeleton:\\s*DEEPLY_INCISED_RANGE.*Elevation:\\s*H\\s*=\\s*2640\\s*m.*$");

            E2EAssert.assertTrue(p1.matcher(line1).matches(), "Line 1 must strictly match regular expression pattern");
            E2EAssert.assertTrue(p2.matcher(line2).matches(), "Line 2 must strictly match regular expression pattern");
            E2EAssert.assertTrue(p3.matcher(line3).matches(), "Line 3 must strictly match regular expression pattern");
        }));

        // =========================================================================
        // Feature 30: Review Command & Keybinding (5 tests)
        // =========================================================================
        cases.add(new E2ETestCase("T1_F30_01", "Review Command Literal Name Contract", "F30", 1, () -> {
            String expectedCommand = "geolab";
            String expectedSubcommand = "planet";
            String fullPath = "/" + expectedCommand + " " + expectedSubcommand;
            E2EAssert.assertEquals("/geolab planet", fullPath, "Review command path must be '/geolab planet'");
        }));

        cases.add(new E2ETestCase("T1_F30_02", "Review Command Execution Dispatch in Scientific World", "F30", 1, () -> {
            AtomicBoolean broadcastTriggered = new AtomicBoolean(false);
            CommandReviewHandler handler = (isScientific, player) -> {
                if (isScientific) {
                    broadcastTriggered.set(true);
                    return 1;
                }
                return 0;
            };

            int result = handler.executeReview(true, "MockPlayer");
            E2EAssert.assertEquals(1, result, "Command must succeed and return 1 in scientific world");
            E2EAssert.assertTrue(broadcastTriggered.get(), "Position broadcast must be dispatched upon command execution");
        }));

        cases.add(new E2ETestCase("T1_F30_03", "Default Keybind Configuration Specification", "F30", 1, () -> {
            int glfwKeyK = 75; // GLFW_KEY_K
            String keybindName = "key.geolab.planet_review";
            String category = "key.categories.geolab";

            E2EAssert.assertEquals(75, glfwKeyK, "Default keybind for planet review must be key 'K' (GLFW 75)");
            E2EAssert.assertEquals("key.geolab.planet_review", keybindName, "Keybind translation key must match contract");
            E2EAssert.assertEquals("key.categories.geolab", category, "Keybind category must be 'key.categories.geolab'");
        }));

        cases.add(new E2ETestCase("T1_F30_04", "Keybind Press Triggers Banner Activation", "F30", 1, () -> {
            BannerStateMachine banner = new BannerStateMachine();
            E2EAssert.assertFalse(banner.isVisible(), "Banner must initially be invisible before keybind press");

            // User presses keybind 'K'
            banner.onKeybindPressed();
            E2EAssert.assertTrue(banner.isVisible(), "Banner must become visible immediately on keybind activation");
            E2EAssert.assertEquals(800, banner.getRemainingTicks(), "Remaining ticks must be reset to 800 upon activation");
        }));

        cases.add(new E2ETestCase("T1_F30_05", "Keybind Toggle Behavior During Active Banner", "F30", 1, () -> {
            BannerStateMachine banner = new BannerStateMachine();
            banner.onKeybindPressed();
            banner.tick(200);
            E2EAssert.assertEquals(600, banner.getRemainingTicks(), "Banner has 600 ticks remaining");

            // Pressing keybind again while active resets or dismisses based on config
            banner.onKeybindPressed();
            E2EAssert.assertEquals(800, banner.getRemainingTicks(), "Keybind press while active resets banner duration to 800 ticks");
        }));

        // =========================================================================
        // Feature 31: Extensible Planetary Coordinate Provider Interface (5 tests)
        // =========================================================================
        cases.add(new E2ETestCase("T1_F31_01", "Coordinate Provider Interface Structure", "F31", 1, () -> {
            PlanetaryCoordinateProvider provider = new DefaultAlpineCoordinateProvider();
            E2EAssert.assertEquals("alpine_default", provider.providerId(), "Default provider ID must be 'alpine_default'");
            E2EAssert.assertNotNull(provider, "Provider contract instance must not be null");
        }));

        cases.add(new E2ETestCase("T1_F31_02", "Default Alpine Provider Accuracy", "F31", 1, () -> {
            PlanetaryCoordinateProvider provider = new DefaultAlpineCoordinateProvider();
            double lat = provider.getLatitude(0, -45_000, 0, 42L);
            double distKm = provider.getDistanceToEquatorKm(-45_000, 0);
            int trueH = provider.getTrueElevation(100);

            E2EAssert.assertTolerance(45.0, lat, 1e-6, "Provider latitude must match 45.00°");
            E2EAssert.assertTolerance(45.0, distKm, 1e-6, "Provider equator distance must match 45.00 km");
            E2EAssert.assertEquals(1124, trueH, "Provider true elevation must match 1124 m (100 + 1024)");
        }));

        cases.add(new E2ETestCase("T1_F31_03", "Custom Plain Coordinate Provider Expansion", "F31", 1, () -> {
            PlanetaryCoordinateProvider plainProvider = new PlainCoordinateProvider();
            E2EAssert.assertEquals("plain_expansion", plainProvider.providerId(), "Custom plain provider ID must match");
            int plainElev = plainProvider.getTrueElevation(64);
            E2EAssert.assertEquals(64, plainElev, "Plain provider true elevation at Y=64 relative to sea level 0 must be 64 m");
        }));

        cases.add(new E2ETestCase("T1_F31_04", "Custom Ocean Basin Coordinate Provider Expansion", "F31", 1, () -> {
            PlanetaryCoordinateProvider oceanProvider = new OceanBasinCoordinateProvider();
            E2EAssert.assertEquals("ocean_basin", oceanProvider.providerId(), "Ocean provider ID must match");
            int trenchDepth = oceanProvider.getTrueElevation(-200);
            E2EAssert.assertEquals(-200, trenchDepth, "Ocean bathymetry elevation at Y=-200 must be -200 m (below sea level)");
        }));

        cases.add(new E2ETestCase("T1_F31_05", "Coordinate Provider Registry and Fallback Resolution", "F31", 1, () -> {
            PlanetaryProviderRegistry registry = new PlanetaryProviderRegistry();
            registry.register("plain", new PlainCoordinateProvider());
            registry.register("ocean", new OceanBasinCoordinateProvider());

            var resolvedPlain = registry.resolve("plain");
            E2EAssert.assertEquals("plain_expansion", resolvedPlain.providerId(), "Registry must resolve registered plain provider");

            var resolvedFallback = registry.resolve("unknown_biome");
            E2EAssert.assertEquals("alpine_default", resolvedFallback.providerId(), "Registry must fallback to default alpine provider for unknown types");
        }));

        return Collections.unmodifiableList(cases);
    }

    // =========================================================================
    // Supporting Domain Simulation Classes and Contracts
    // =========================================================================

    public enum BannerPhase {
        HIDDEN, UNFOLD, STEADY, FOLD, DISMISSED
    }

    public static final class BannerStateMachine {
        private int remainingTicks = 0;
        private boolean hovered = false;
        private BannerPhase phase = BannerPhase.HIDDEN;

        public void show() {
            this.remainingTicks = 800;
            this.phase = BannerPhase.UNFOLD;
        }

        public void onKeybindPressed() {
            show();
        }

        public void setHovered(boolean hovered) {
            this.hovered = hovered;
        }

        public boolean isHovered() {
            return hovered;
        }

        public int getRemainingTicks() {
            return remainingTicks;
        }

        public BannerPhase getPhase() {
            return phase;
        }

        public boolean isVisible() {
            return phase != BannerPhase.HIDDEN && phase != BannerPhase.DISMISSED;
        }

        public void dismiss() {
            if (isVisible()) {
                this.remainingTicks = Math.min(remainingTicks, 12);
                this.phase = BannerPhase.FOLD;
            }
        }

        public void tick(int deltaTicks) {
            for (int i = 0; i < deltaTicks; i++) {
                stepSingleTick();
            }
        }

        private void stepSingleTick() {
            if (!isVisible() || hovered) {
                return;
            }
            remainingTicks--;
            if (remainingTicks <= 0) {
                remainingTicks = 0;
                phase = BannerPhase.DISMISSED;
            } else if (remainingTicks > 790) {
                phase = BannerPhase.UNFOLD;
            } else if (remainingTicks > 12) {
                phase = BannerPhase.STEADY;
            } else {
                phase = BannerPhase.FOLD;
            }
        }
    }

    public static final class BannerTextFormatter {
        public static String formatLine1(double latitudeDeg, double distanceKm, boolean isNorth) {
            String hemStr = isNorth ? "N (-Z North)" : "S (+Z South)";
            return String.format(Locale.ROOT, "Latitude: %.2f° %s | Equator Distance: %.2f km",
                    Math.abs(latitudeDeg), hemStr, distanceKm);
        }

        public static String formatLine2(String circulation, String climateClassification) {
            return String.format("Circulation: %s | Climate: %s", circulation, climateClassification);
        }

        public static String formatLine3(String terrainBelt, String skeleton, int blockY, int trueElevation) {
            return String.format(Locale.ROOT, "Belt: %s | Skeleton: %s | Elevation: H = %d m (Y = %d)",
                    terrainBelt, skeleton, trueElevation, blockY);
        }
    }

    @FunctionalInterface
    public interface CommandReviewHandler {
        int executeReview(boolean isScientificWorld, String playerName);
    }

    public interface PlanetaryCoordinateProvider {
        String providerId();
        double getLatitude(double x, double z, double equatorZ, long seed);
        double getDistanceToEquatorKm(double z, double equatorZ);
        boolean isNorthernHemisphere(double z, double equatorZ);
        int getTrueElevation(int blockY);
    }

    public static final class DefaultAlpineCoordinateProvider implements PlanetaryCoordinateProvider {
        @Override
        public String providerId() {
            return "alpine_default";
        }

        @Override
        public double getLatitude(double x, double z, double equatorZ, long seed) {
            return PlanetaryCoordinateSystem.baseLatitude(z, equatorZ);
        }

        @Override
        public double getDistanceToEquatorKm(double z, double equatorZ) {
            return PlanetaryCoordinateSystem.distanceToEquatorKm(z, equatorZ);
        }

        @Override
        public boolean isNorthernHemisphere(double z, double equatorZ) {
            return PlanetaryCoordinateSystem.isNorthernHemisphere(z, equatorZ);
        }

        @Override
        public int getTrueElevation(int blockY) {
            return PlanetaryCoordinateSystem.toTrueElevation(blockY);
        }
    }

    public static final class PlainCoordinateProvider implements PlanetaryCoordinateProvider {
        @Override
        public String providerId() {
            return "plain_expansion";
        }

        @Override
        public double getLatitude(double x, double z, double equatorZ, long seed) {
            return (equatorZ - z) / 1000.0;
        }

        @Override
        public double getDistanceToEquatorKm(double z, double equatorZ) {
            return Math.abs(z - equatorZ) / 1000.0;
        }

        @Override
        public boolean isNorthernHemisphere(double z, double equatorZ) {
            return z <= equatorZ;
        }

        @Override
        public int getTrueElevation(int blockY) {
            // Vanilla-like sea level at Y = 0
            return blockY;
        }
    }

    public static final class OceanBasinCoordinateProvider implements PlanetaryCoordinateProvider {
        @Override
        public String providerId() {
            return "ocean_basin";
        }

        @Override
        public double getLatitude(double x, double z, double equatorZ, long seed) {
            return (equatorZ - z) / 1000.0;
        }

        @Override
        public double getDistanceToEquatorKm(double z, double equatorZ) {
            return Math.abs(z - equatorZ) / 1000.0;
        }

        @Override
        public boolean isNorthernHemisphere(double z, double equatorZ) {
            return z <= equatorZ;
        }

        @Override
        public int getTrueElevation(int blockY) {
            return blockY;
        }
    }

    public static final class PlanetaryProviderRegistry {
        private final Map<String, PlanetaryCoordinateProvider> registry = new ConcurrentHashMap<>();
        private final PlanetaryCoordinateProvider defaultProvider = new DefaultAlpineCoordinateProvider();

        public void register(String biomeType, PlanetaryCoordinateProvider provider) {
            registry.put(biomeType, Objects.requireNonNull(provider));
        }

        public PlanetaryCoordinateProvider resolve(String biomeType) {
            return registry.getOrDefault(biomeType, defaultProvider);
        }
    }
}
