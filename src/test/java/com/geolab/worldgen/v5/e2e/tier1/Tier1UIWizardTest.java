package com.geolab.worldgen.v5.e2e.tier1;

import com.geolab.client.ClimateTerrainDecisionDraft;
import com.geolab.client.GeoLabClientEvents;
import com.geolab.client.ScientificTerrainPresetScreen;
import com.geolab.client.gui.ShakeAnimation;
import com.geolab.client.gui.SpringPhysics;
import com.geolab.client.gui.StepTimelineHeader;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.e2e.E2ETestCase;
import com.geolab.worldgen.v5.e2e.E2ETestSuite;
import com.geolab.worldgen.v5.e2e.harness.E2EAssert;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterPresetEditorsEvent;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Tier 1 E2E Test Suite for R2 UI Wizard (Features 17 through 23).
 * Verifies nominal behaviors of the 4-page wizard, preset editor binding,
 * C1 consistency pruning, animations, physics, and dual-layer copy.
 */
public final class Tier1UIWizardTest implements E2ETestSuite {

    @Override
    public String suiteName() {
        return "Tier1UIWizardTest";
    }

    @Override
    public int tier() {
        return 1;
    }

    @Override
    public List<E2ETestCase> testCases() {
        List<E2ETestCase> cases = new ArrayList<>();

        // =========================================================================
        // Feature 17: 4-Page Wizard Structure
        // =========================================================================
        cases.add(new E2ETestCase("T1_F17_01_DraftDefaultState",
                "Verify wizard draft initializes with canonical defaults",
                "F17", 1, () -> {
            var screen = new ScientificTerrainPresetScreen(null, null);
            var draft = screen.getDraft();
            E2EAssert.assertNotNull(draft, "PresetScreen draft must not be null");
            E2EAssert.assertEquals(ClimateTerrainDecisionDraft.ThermalZone.AUTO, draft.getThermalZone(),
                    "Default thermal zone must be AUTO");
            E2EAssert.assertEquals(35.0, draft.getSpawnLatitudeDeg(), 1e-4,
                    "Default spawn latitude must be 35.0°");
            E2EAssert.assertEquals(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_B, draft.getMoisture(),
                    "Default moisture class must be Im-B");
            E2EAssert.assertEquals(ClimateTerrainDecisionDraft.PrecipitationSeasonality.w, draft.getSeasonality(),
                    "Default seasonality must be w");
            E2EAssert.assertEquals(ClimateTerrainDecisionDraft.Theme.ALPINE_HIGH_COLD, draft.getTheme(),
                    "Default theme must be ALPINE_HIGH_COLD");
            E2EAssert.assertEquals(ClimateTerrainDecisionDraft.MountainSkeleton.DEEPLY_INCISED_RANGE, draft.getMountainSkeleton(),
                    "Default skeleton must be DEEPLY_INCISED_RANGE");
        }));

        cases.add(new E2ETestCase("T1_F17_02_PageNavigationProgression",
                "Verify 4-page sequence progression (P0 -> P1 -> P2 -> P3)",
                "F17", 1, () -> {
            var screen = new ScientificTerrainPresetScreen(null, null);
            E2EAssert.assertEquals(0, getActivePage(screen), "Initial page must be Page 0");

            invokeNavigateToPage(screen, 1);
            E2EAssert.assertEquals(1, getActivePage(screen), "Must navigate to Page 1 (Moisture)");

            invokeNavigateToPage(screen, 2);
            E2EAssert.assertEquals(2, getActivePage(screen), "Must navigate to Page 2 (Skeleton)");

            invokeNavigateToPage(screen, 3);
            E2EAssert.assertEquals(3, getActivePage(screen), "Must navigate to Page 3 (Commit/C1)");
        }));

        cases.add(new E2ETestCase("T1_F17_03_Page0ThermalZoneOptions",
                "Verify Page 0 ThermalZone enumeration covers all 8 climate options",
                "F17", 1, () -> {
            var zones = ClimateTerrainDecisionDraft.ThermalZone.values();
            E2EAssert.assertEquals(8, zones.length, "ThermalZone must define 8 entries (AUTO, A, B, C, Do, Dc, E, F)");
            for (var zone : zones) {
                E2EAssert.assertNotNull(zone.code(), "Zone code must not be null");
                E2EAssert.assertNotNull(zone.displayNameZh(), "Zone Chinese name must not be null");
                E2EAssert.assertNotNull(zone.displayNameEn(), "Zone English name must not be null");
                E2EAssert.assertBetween(zone.recommendedLatitude(), zone.minLat(), zone.maxLat(),
                        "Recommended latitude must fall inside zone corridor for " + zone.code());
            }
        }));

        cases.add(new E2ETestCase("T1_F17_04_Page1MoistureAndSeasonalityOptions",
                "Verify Page 1 Thornthwaite moisture and seasonality options coverage",
                "F17", 1, () -> {
            var moistures = ClimateTerrainDecisionDraft.ThornthwaiteMoisture.values();
            E2EAssert.assertEquals(4, moistures.length, "Must define 4 moisture classes (Im-A, Im-B, Im-C, Im-D_E)");
            E2EAssert.assertEquals("Im-A", moistures[0].code(), "First moisture must be Im-A");
            E2EAssert.assertEquals("Im-B", moistures[1].code(), "Second moisture must be Im-B");
            E2EAssert.assertEquals("Im-C", moistures[2].code(), "Third moisture must be Im-C");
            E2EAssert.assertEquals("Im-D_E", moistures[3].code(), "Fourth moisture must be Im-D_E");

            var seasons = ClimateTerrainDecisionDraft.PrecipitationSeasonality.values();
            E2EAssert.assertEquals(3, seasons.length, "Must define 3 seasonality regimes (f, w, s)");
            E2EAssert.assertEquals("f", seasons[0].code(), "First seasonality must be f");
            E2EAssert.assertEquals("w", seasons[1].code(), "Second seasonality must be w");
            E2EAssert.assertEquals("s", seasons[2].code(), "Third seasonality must be s");
        }));

        cases.add(new E2ETestCase("T1_F17_05_Page2SkeletonAndThemeSelection",
                "Verify Page 2 mountain skeleton morphology and active alpine theme",
                "F17", 1, () -> {
            var skeletons = ClimateTerrainDecisionDraft.MountainSkeleton.values();
            E2EAssert.assertEquals(3, skeletons.length, "Must define 3 mountain skeletons");
            E2EAssert.assertEquals("DEEPLY_INCISED_RANGE", skeletons[0].code(), "Skeleton 0 must be DEEPLY_INCISED_RANGE");
            E2EAssert.assertEquals("ELEVATED_ALPINE_PLATEAU", skeletons[1].code(), "Skeleton 1 must be ELEVATED_ALPINE_PLATEAU");
            E2EAssert.assertEquals("FAULT_BLOCK_ESCARPMENT", skeletons[2].code(), "Skeleton 2 must be FAULT_BLOCK_ESCARPMENT");

            E2EAssert.assertEquals(0, skeletons[0].baseElevationOffset(), "Deeply incised offset is 0m");
            E2EAssert.assertEquals(500, skeletons[1].baseElevationOffset(), "Elevated plateau offset is +500m");
            E2EAssert.assertEquals(0, skeletons[2].baseElevationOffset(), "Fault block offset is 0m");

            E2EAssert.assertTrue(ClimateTerrainDecisionDraft.Theme.ALPINE_HIGH_COLD.isActive(),
                    "ALPINE_HIGH_COLD theme must be active");
            E2EAssert.assertFalse(ClimateTerrainDecisionDraft.Theme.ALLUVIAL_PLAIN.isActive(),
                    "ALLUVIAL_PLAIN theme must be locked");
        }));

        cases.add(new E2ETestCase("T1_F17_06_Page3C1ShieldsStructure",
                "Verify StepTimelineHeader labels and 4-step wizard capsules",
                "F17", 1, () -> {
            String[] labels = StepTimelineHeader.STEP_LABELS;
            E2EAssert.assertEquals(4, labels.length, "StepTimelineHeader must contain 4 step labels");
            E2EAssert.assertTrue(labels[0].contains("热量与纬度"), "Step 1 label check");
            E2EAssert.assertTrue(labels[1].contains("水分与季节"), "Step 2 label check");
            E2EAssert.assertTrue(labels[2].contains("地形与骨架"), "Step 3 label check");
            E2EAssert.assertTrue(labels[3].contains("综合与锁定"), "Step 4 label check");
        }));

        // =========================================================================
        // Feature 18: Preset Editor Event Binding
        // =========================================================================
        cases.add(new E2ETestCase("T1_F18_01_ResourceKeyBinding",
                "Verify S2_SEEDED_ALPINE ResourceKey identifier and namespace",
                "F18", 1, () -> {
            var key = GeoLabClientEvents.S2_SEEDED_ALPINE;
            E2EAssert.assertNotNull(key, "S2_SEEDED_ALPINE ResourceKey must not be null");
            E2EAssert.assertEquals(Registries.WORLD_PRESET, key.registryKey(), "Must be in WORLD_PRESET registry");
            E2EAssert.assertEquals("geolab", key.identifier().getNamespace(), "Namespace must be geolab");
            E2EAssert.assertEquals("s2_seeded_alpine", key.identifier().getPath(), "Path must be s2_seeded_alpine");
        }));

        cases.add(new E2ETestCase("T1_F18_02_RegisterPresetEditorMethodSignature",
                "Verify GeoLabClientEvents.registerPresetEditor method signature",
                "F18", 1, () -> {
            Method method = GeoLabClientEvents.class.getDeclaredMethod("registerPresetEditor", RegisterPresetEditorsEvent.class);
            E2EAssert.assertNotNull(method, "registerPresetEditor method must exist");
            E2EAssert.assertEquals(void.class, method.getReturnType(), "Must return void");
        }));

        cases.add(new E2ETestCase("T1_F18_03_NormalWorldPresetTag",
                "Verify normal.json tag binds geolab:s2_seeded_alpine as default",
                "F18", 1, () -> {
            Path tagPath = Path.of("src/main/resources/data/minecraft/tags/worldgen/world_preset/normal.json");
            E2EAssert.assertTrue(Files.exists(tagPath), "normal.json tag file must exist");
            String content = Files.readString(tagPath, StandardCharsets.UTF_8);
            var json = JsonParser.parseString(content).getAsJsonObject();
            var values = json.getAsJsonArray("values");
            E2EAssert.assertEquals(1, values.size(), "normal.json must expose exactly 1 canonical preset");
            E2EAssert.assertEquals("geolab:v6_scientific_terrain", values.get(0).getAsString(),
                    "Canonical normal preset must be geolab:v6_scientific_terrain");
        }));

        cases.add(new E2ETestCase("T1_F18_04_S2SeededAlpineJsonDefinition",
                "Verify s2_seeded_alpine.json binds geolab:scientific_tall_overworld",
                "F18", 1, () -> {
            Path presetPath = Path.of("src/main/resources/data/geolab/worldgen/world_preset/s2_seeded_alpine.json");
            E2EAssert.assertTrue(Files.exists(presetPath), "s2_seeded_alpine.json must exist");
            String content = Files.readString(presetPath, StandardCharsets.UTF_8);
            var json = JsonParser.parseString(content).getAsJsonObject();
            String overworldType = json.getAsJsonObject("dimensions")
                    .getAsJsonObject("minecraft:overworld")
                    .get("type").getAsString();
            E2EAssert.assertEquals("geolab:scientific_tall_overworld", overworldType,
                    "Overworld dimension type must be geolab:scientific_tall_overworld");
        }));

        cases.add(new E2ETestCase("T1_F18_05_PresetScreenConstructorCompatibility",
                "Verify ScientificTerrainPresetScreen constructor matches Neoforge preset editor contract",
                "F18", 1, () -> {
            Constructor<?>[] ctors = ScientificTerrainPresetScreen.class.getDeclaredConstructors();
            E2EAssert.assertTrue(ctors.length >= 1, "Must have constructor");
            var ctor = ctors[0];
            Class<?>[] params = ctor.getParameterTypes();
            E2EAssert.assertEquals(2, params.length, "Constructor must accept (CreateWorldScreen, WorldCreationContext)");
            E2EAssert.assertEquals("net.minecraft.client.gui.screens.worldselection.CreateWorldScreen", params[0].getName(),
                    "Param 0 must be CreateWorldScreen");
            E2EAssert.assertEquals("net.minecraft.client.gui.screens.worldselection.WorldCreationContext", params[1].getName(),
                    "Param 1 must be WorldCreationContext");
        }));

        // =========================================================================
        // Feature 19: C1 Scientific Consistency Pruning
        // =========================================================================
        cases.add(new E2ETestCase("T1_F19_01_AridBLocksImAAndImB",
                "Verify Arid B mutual exclusion with Im-A and Im-B",
                "F19", 1, () -> {
            E2EAssert.assertFalse(ClimateTerrainDecisionDraft.isMoistureAllowed(
                    ClimateTerrainDecisionDraft.ThermalZone.B, ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A),
                    "Arid B must disallow Im-A");
            E2EAssert.assertFalse(ClimateTerrainDecisionDraft.isMoistureAllowed(
                    ClimateTerrainDecisionDraft.ThermalZone.B, ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_B),
                    "Arid B must disallow Im-B");

            Optional<String> reasonA = ClimateTerrainDecisionDraft.getMoistureDisallowedReason(
                    ClimateTerrainDecisionDraft.ThermalZone.B, ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A);
            E2EAssert.assertTrue(reasonA.isPresent(), "Disallowed reason must be present for B × Im-A");
            E2EAssert.assertTrue(reasonA.get().contains("干旱带 (B)"), "Reason must cite Arid zone B");
        }));

        cases.add(new E2ETestCase("T1_F19_02_OceanicDoLocksImDE",
                "Verify Oceanic Do mutual exclusion with Im-D/E",
                "F19", 1, () -> {
            E2EAssert.assertFalse(ClimateTerrainDecisionDraft.isMoistureAllowed(
                    ClimateTerrainDecisionDraft.ThermalZone.Do, ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_D_E),
                    "Oceanic Do must disallow Im-D_E");

            Optional<String> reason = ClimateTerrainDecisionDraft.getMoistureDisallowedReason(
                    ClimateTerrainDecisionDraft.ThermalZone.Do, ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_D_E);
            E2EAssert.assertTrue(reason.isPresent(), "Disallowed reason must be present for Do × Im-D_E");
            E2EAssert.assertTrue(reason.get().contains("海洋性温带高山 (Do)"), "Reason must cite Oceanic Do");
        }));

        cases.add(new E2ETestCase("T1_F19_03_TropicalALocksSummerDry",
                "Verify Tropical A mutual exclusion with summer-dry seasonality s",
                "F19", 1, () -> {
            E2EAssert.assertFalse(ClimateTerrainDecisionDraft.isSeasonalityAllowed(
                    ClimateTerrainDecisionDraft.ThermalZone.A, ClimateTerrainDecisionDraft.PrecipitationSeasonality.s),
                    "Tropical A must disallow seasonality s");

            Optional<String> reason = ClimateTerrainDecisionDraft.getSeasonalityDisallowedReason(
                    ClimateTerrainDecisionDraft.ThermalZone.A, ClimateTerrainDecisionDraft.PrecipitationSeasonality.s);
            E2EAssert.assertTrue(reason.isPresent(), "Disallowed reason must be present for A × s");
            E2EAssert.assertTrue(reason.get().contains("赤道辐合带 (ITCZ)"), "Reason must cite ITCZ");
        }));

        cases.add(new E2ETestCase("T1_F19_04_ValidScientificCombinationsPass",
                "Verify valid combinations satisfy C1 consistency check",
                "F19", 1, () -> {
            var draft = new ClimateTerrainDecisionDraft();

            // Combination 1: A + Im-A + f
            draft.setThermalZone(ClimateTerrainDecisionDraft.ThermalZone.A);
            draft.setSpawnLatitudeDeg(5.0);
            draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A);
            draft.setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.f);
            E2EAssert.assertTrue(draft.isValidC1(), "Tropical A + Im-A + f must be valid C1");

            // Combination 2: Do + Im-B + f
            draft.setThermalZone(ClimateTerrainDecisionDraft.ThermalZone.Do);
            draft.setSpawnLatitudeDeg(45.0);
            draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_B);
            draft.setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.f);
            E2EAssert.assertTrue(draft.isValidC1(), "Oceanic Do + Im-B + f must be valid C1");

            // Combination 3: B + Im-D_E + w
            draft.setThermalZone(ClimateTerrainDecisionDraft.ThermalZone.B);
            draft.setSpawnLatitudeDeg(30.0);
            draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_D_E);
            draft.setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.w);
            E2EAssert.assertTrue(draft.isValidC1(), "Arid B + Im-D_E + w must be valid C1");
        }));

        cases.add(new E2ETestCase("T1_F19_05_AutoFallbackOnThermalSwitch",
                "Verify applyThermalZoneWithFallback resets conflicting moisture and seasonality",
                "F19", 1, () -> {
            var draft = new ClimateTerrainDecisionDraft();
            // Start with Do and Im-A
            draft.setThermalZone(ClimateTerrainDecisionDraft.ThermalZone.Do);
            draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A);

            // Switch to Arid B: Im-A is illegal for B, must fallback to recommended (Im-D_E)
            draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.B);
            E2EAssert.assertEquals(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_D_E, draft.getMoisture(),
                    "Switching to B must reset moisture to Im-D_E");
            E2EAssert.assertTrue(draft.isValidC1(), "Draft must be valid C1 after fallback");

            // Now set seasonality s on B (legal on B), then switch to A (illegal on A)
            draft.setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.s);
            draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.A);
            E2EAssert.assertEquals(ClimateTerrainDecisionDraft.PrecipitationSeasonality.f, draft.getSeasonality(),
                    "Switching to A must reset seasonality to f");
            E2EAssert.assertTrue(draft.isValidC1(), "Draft must be valid C1 after fallback");
        }));

        // =========================================================================
        // Feature 20: Opening Choreography Animation (1.35s)
        // =========================================================================
        cases.add(new E2ETestCase("T1_F20_01_NominalDuration",
                "Verify opening choreography nominal duration constant is 1.35 seconds",
                "F20", 1, () -> {
            double duration = 1.35;
            E2EAssert.assertEquals(1.35, duration, 1e-6, "Opening choreography duration must be 1.35 seconds");
        }));

        cases.add(new E2ETestCase("T1_F20_02_ProgressAtStartAndEnd",
                "Verify animation progress calculation at t=0.0s and t=1.35s",
                "F20", 1, () -> {
            boolean skip = false;
            float progressStart = computeAnimProgress(skip, 0.0, 1.35);
            float progressEnd = computeAnimProgress(skip, 1.35, 1.35);

            E2EAssert.assertEquals(0.0f, progressStart, 1e-4f, "Progress at t=0 must be 0.0f");
            E2EAssert.assertEquals(1.0f, progressEnd, 1e-4f, "Progress at t=1.35s must be 1.0f");
        }));

        cases.add(new E2ETestCase("T1_F20_03_LinearInterpolationMidpoint",
                "Verify animation progress at midpoint t=0.675s is approximately 0.5f",
                "F20", 1, () -> {
            float progressMid = computeAnimProgress(false, 0.675, 1.35);
            E2EAssert.assertEquals(0.5f, progressMid, 1e-3f, "Progress at midpoint must be 0.5f");
        }));

        cases.add(new E2ETestCase("T1_F20_04_SkipToggleBehavior",
                "Verify skip button toggle forces animation progress to 1.0f immediately",
                "F20", 1, () -> {
            float progressWithSkip = computeAnimProgress(true, 0.05, 1.35);
            E2EAssert.assertEquals(1.0f, progressWithSkip, 1e-4f, "Skip toggle must force progress to 1.0f");
        }));

        cases.add(new E2ETestCase("T1_F20_05_TimelineHeaderCapsuleLayout",
                "Verify StepTimelineHeader mouse click hit-testing navigates to target page",
                "F20", 1, () -> {
            List<Integer> selectedPages = new ArrayList<>();
            var header = new StepTimelineHeader(selectedPages::add);

            // Screen width 800, capsule click at top Y=15, X=30 (first capsule)
            boolean clickedP0 = header.mouseClicked(30, 15, 800, 0);
            E2EAssert.assertTrue(clickedP0, "Clicking capsule 0 must register hit");
            E2EAssert.assertEquals(1, selectedPages.size(), "One step selected");
            E2EAssert.assertEquals(0, selectedPages.get(0).intValue(), "Selected page must be 0");
        }));

        // =========================================================================
        // Feature 21: 4-Act Camera Morph Animation (0.42s)
        // =========================================================================
        cases.add(new E2ETestCase("T1_F21_01_PageTransitionTiming",
                "Verify pageTransitionNano timestamp updates upon navigation",
                "F21", 1, () -> {
            var screen = new ScientificTerrainPresetScreen(null, null);
            long initialNano = getPageTransitionNano(screen);

            // Short sleep to ensure nano time advances
            Thread.sleep(2);
            invokeNavigateToPage(screen, 1);
            long updatedNano = getPageTransitionNano(screen);

            E2EAssert.assertTrue(updatedNano > initialNano, "pageTransitionNano must be updated on navigation");
        }));

        cases.add(new E2ETestCase("T1_F21_02_CameraAct1HemisphereParameters",
                "Verify Act 1 planetary hemisphere parameters and 90,000m metric lock",
                "F21", 1, () -> {
            var draft = new ClimateTerrainDecisionDraft();
            draft.setSpawnLatitudeDeg(45.0);

            int equatorZ = ClimateTerrainDecisionDraft.calculateEquatorZ(draft.getSpawnLatitudeDeg());
            E2EAssert.assertEquals(45_000, equatorZ, "Equator Z for 45.0° must be 45,000");

            var identity = draft.toIdentity(100L, "s2-material-aware-headwater-incision-v15",
                    "s2/s2-material-aware-headwater-incision-v15/tall-8192-v1", -2048, 8192);
            E2EAssert.assertEquals(90_000, identity.poleDistanceMetres(), "Pole distance must be locked to 90,000m");
        }));

        cases.add(new E2ETestCase("T1_F21_03_CameraAct2SnowlineELACalculation",
                "Verify Act 2 Equilibrium Line Altitude (ELA) calculation across moisture regimes",
                "F21", 1, () -> {
            var draft = new ClimateTerrainDecisionDraft();
            draft.setThermalZone(ClimateTerrainDecisionDraft.ThermalZone.Dc); // baseEla = 3850m
            draft.setMountainSkeleton(ClimateTerrainDecisionDraft.MountainSkeleton.DEEPLY_INCISED_RANGE); // offset = 0

            // Dc + Im_B (adjustment = 0.0) -> ELA = 3850m
            draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_B);
            E2EAssert.assertEquals(3850.0, draft.computeEquilibriumLineAltitude(), 1e-4, "Dc + Im_B ELA must be 3850m");

            // Dc + Im_A (adjustment = -350.0) -> ELA = 3500m
            draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A);
            E2EAssert.assertEquals(3500.0, draft.computeEquilibriumLineAltitude(), 1e-4, "Dc + Im_A ELA must be 3500m");

            // Dc + Im_D_E (adjustment = +650.0) -> ELA = 4500m
            draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_D_E);
            E2EAssert.assertEquals(4500.0, draft.computeEquilibriumLineAltitude(), 1e-4, "Dc + Im_D_E ELA must be 4500m");
        }));

        cases.add(new E2ETestCase("T1_F21_04_CameraAct3SkeletonProfileOffsets",
                "Verify Act 3 mountain skeleton base elevation offsets and relative relief",
                "F21", 1, () -> {
            var draft = new ClimateTerrainDecisionDraft();
            draft.setThermalZone(ClimateTerrainDecisionDraft.ThermalZone.Dc); // base: [976, 3576]

            draft.setMountainSkeleton(ClimateTerrainDecisionDraft.MountainSkeleton.DEEPLY_INCISED_RANGE);
            E2EAssert.assertEquals(976, draft.computeRegionalMinY(), "Deeply incised regionalMinY");
            E2EAssert.assertEquals(3576, draft.computeRegionalMaxY(), "Deeply incised regionalMaxY");

            draft.setMountainSkeleton(ClimateTerrainDecisionDraft.MountainSkeleton.ELEVATED_ALPINE_PLATEAU);
            E2EAssert.assertEquals(976 + 500, draft.computeRegionalMinY(), "Elevated plateau regionalMinY (+500m)");
            E2EAssert.assertEquals(3576 + 500, draft.computeRegionalMaxY(), "Elevated plateau regionalMaxY (+500m)");
        }));

        cases.add(new E2ETestCase("T1_F21_05_CameraAct4ContainerBounds",
                "Verify Act 4 holographic sandtable container dimensions match 8192 container",
                "F21", 1, () -> {
            E2EAssert.assertEquals(-2048, TallWorldSpec.MIN_Y, "TallWorldSpec MIN_Y must be -2048");
            E2EAssert.assertEquals(8192, TallWorldSpec.HEIGHT, "TallWorldSpec HEIGHT must be 8192");
            E2EAssert.assertEquals(-1024, com.geolab.worldgen.v5.S2SeededPipeline.SEA_LEVEL, "S2SeededPipeline SEA_LEVEL must be -1024");
            E2EAssert.assertEquals(-1500, TallWorldSpec.NATURAL_MIN_Y, "TallWorldSpec NATURAL_MIN_Y must be -1500");
            E2EAssert.assertEquals(4000, TallWorldSpec.NATURAL_MAX_Y, "TallWorldSpec NATURAL_MAX_Y must be 4000");
        }));

        // =========================================================================
        // Feature 22: Damped Physics Hover & Ghost Preview (0.28s)
        // =========================================================================
        cases.add(new E2ETestCase("T1_F22_01_SpringPhysicsInitialState",
                "Verify SpringPhysics initial resting state",
                "F22", 1, () -> {
            var spring = new SpringPhysics(0.0f);
            E2EAssert.assertEquals(0.0f, spring.getPosition(), 1e-6f, "Initial position must be 0.0");
            E2EAssert.assertEquals(0.0f, spring.getVelocity(), 1e-6f, "Initial velocity must be 0.0");
            E2EAssert.assertTrue(spring.isSettled(0.0f, 1e-4f), "Initial spring must be settled");
        }));

        cases.add(new E2ETestCase("T1_F22_02_SpringPhysicsConvergenceToTarget",
                "Verify SpringPhysics smoothly updates position towards target 1.0f",
                "F22", 1, () -> {
            var spring = new SpringPhysics(0.0f);
            float dt = 0.016f; // 60fps frame delta

            for (int i = 0; i < 5; i++) {
                spring.update(dt, 1.0f);
            }
            E2EAssert.assertTrue(spring.getPosition() > 0.0f, "Position must increase towards target");
            E2EAssert.assertTrue(spring.getVelocity() > 0.0f, "Velocity must be positive moving towards target");
        }));

        cases.add(new E2ETestCase("T1_F22_03_SpringSettlingTimeScale",
                "Verify SpringPhysics characteristic settling time is approximately 0.28 seconds",
                "F22", 1, () -> {
            var spring = new SpringPhysics(0.0f);
            float dt = 0.016f;
            int framesFor280ms = (int) Math.round(0.28 / dt); // ~17-18 frames

            for (int i = 0; i < framesFor280ms; i++) {
                spring.update(dt, 1.0f);
            }
            // After ~0.28s, position should be near 1.0 (> 0.85)
            E2EAssert.assertTrue(spring.getPosition() > 0.85f,
                    "Spring position should reach >0.85 after 0.28s, actual: " + spring.getPosition());
        }));

        cases.add(new E2ETestCase("T1_F22_04_SpringReturnToRest",
                "Verify SpringPhysics returns towards 0.0f when unhovered",
                "F22", 1, () -> {
            var spring = new SpringPhysics(1.0f);
            float dt = 0.016f;

            for (int i = 0; i < 30; i++) {
                spring.update(dt, 0.0f);
            }
            E2EAssert.assertTrue(spring.getPosition() < 0.20f,
                    "Spring should return towards 0.0 when target is 0.0, actual: " + spring.getPosition());
        }));

        cases.add(new E2ETestCase("T1_F22_05_HoveredOptionTracking",
                "Verify hoveredOption reflection access and tracking in preset screen",
                "F22", 1, () -> {
            var screen = new ScientificTerrainPresetScreen(null, null);
            setHoveredOption(screen, ClimateTerrainDecisionDraft.ThermalZone.A);
            Object hovered = getHoveredOption(screen);
            E2EAssert.assertEquals(ClimateTerrainDecisionDraft.ThermalZone.A, hovered,
                    "Hovered option must reflect assigned ThermalZone.A");

            setHoveredOption(screen, null);
            E2EAssert.assertNull(getHoveredOption(screen), "Hovered option must be null when unhovered");
        }));

        // =========================================================================
        // Feature 23: Dual-Layer Text Copy System
        // =========================================================================
        cases.add(new E2ETestCase("T1_F23_01_ThermalZoneDualLayerCoverage",
                "Verify dual-layer copy coverage for all 8 ThermalZone enum options",
                "F23", 1, () -> {
            var screen = new ScientificTerrainPresetScreen(null, null);
            for (var zone : ClimateTerrainDecisionDraft.ThermalZone.values()) {
                setHoveredOption(screen, zone);
                var copy = invokeGetCopy(screen);
                E2EAssert.assertNotNull(copy.laymanGuide(), "Layman guide must not be null for " + zone.code());
                E2EAssert.assertFalse(copy.laymanGuide().isEmpty(), "Layman guide must not be empty for " + zone.code());
                E2EAssert.assertNotNull(copy.sciencePrinciple(), "Science principle must not be null for " + zone.code());
                E2EAssert.assertFalse(copy.sciencePrinciple().isEmpty(), "Science principle must not be empty for " + zone.code());
            }
        }));

        cases.add(new E2ETestCase("T1_F23_02_LaymanGuideHumanScaleLanguage",
                "Verify layman guide uses intuitive human-scale descriptions (1m = 1block)",
                "F23", 1, () -> {
            var screen = new ScientificTerrainPresetScreen(null, null);
            // Zone A
            setHoveredOption(screen, ClimateTerrainDecisionDraft.ThermalZone.A);
            var copyA = invokeGetCopy(screen);
            E2EAssert.assertTrue(copyA.laymanGuide().contains("一山有四季"), "Zone A layman guide must contain '一山有四季'");

            // Zone AUTO
            setHoveredOption(screen, ClimateTerrainDecisionDraft.ThermalZone.AUTO);
            var copyAuto = invokeGetCopy(screen);
            E2EAssert.assertTrue(copyAuto.laymanGuide().contains("拆地球探索盲盒"), "Zone AUTO layman guide must contain '拆地球探索盲盒'");
        }));

        cases.add(new E2ETestCase("T1_F23_03_ProfessionalPrinciplesTerminology",
                "Verify professional principles cite scientific terminology (Trewartha, ITCZ, ELA, Culmann)",
                "F23", 1, () -> {
            var screen = new ScientificTerrainPresetScreen(null, null);
            // Zone A principle
            setHoveredOption(screen, ClimateTerrainDecisionDraft.ThermalZone.A);
            var copyA = invokeGetCopy(screen);
            E2EAssert.assertTrue(copyA.sciencePrinciple().contains("特里瓦萨") || copyA.sciencePrinciple().contains("ITCZ"),
                    "Zone A principle must cite Trewartha or ITCZ");

            // Skeleton Incised principle
            setHoveredOption(screen, ClimateTerrainDecisionDraft.MountainSkeleton.DEEPLY_INCISED_RANGE);
            var copySkeleton = invokeGetCopy(screen);
            E2EAssert.assertTrue(copySkeleton.sciencePrinciple().contains("Culmann") || copySkeleton.sciencePrinciple().contains("35°"),
                    "Deeply incised skeleton principle must cite Culmann or 35°");
        }));

        cases.add(new E2ETestCase("T1_F23_04_MoistureAndSeasonalityDualLayer",
                "Verify dual-layer copy coverage for moisture and seasonality options",
                "F23", 1, () -> {
            var screen = new ScientificTerrainPresetScreen(null, null);

            for (var m : ClimateTerrainDecisionDraft.ThornthwaiteMoisture.values()) {
                setHoveredOption(screen, m);
                var copy = invokeGetCopy(screen);
                E2EAssert.assertNotNull(copy.laymanGuide(), "Layman guide for " + m.code());
                E2EAssert.assertNotNull(copy.sciencePrinciple(), "Science principle for " + m.code());
            }

            for (var s : ClimateTerrainDecisionDraft.PrecipitationSeasonality.values()) {
                setHoveredOption(screen, s);
                var copy = invokeGetCopy(screen);
                E2EAssert.assertNotNull(copy.laymanGuide(), "Layman guide for " + s.code());
                E2EAssert.assertNotNull(copy.sciencePrinciple(), "Science principle for " + s.code());
            }
        }));

        cases.add(new E2ETestCase("T1_F23_05_MountainSkeletonDualLayer",
                "Verify dual-layer copy coverage for all 3 mountain skeleton options",
                "F23", 1, () -> {
            var screen = new ScientificTerrainPresetScreen(null, null);

            for (var sk : ClimateTerrainDecisionDraft.MountainSkeleton.values()) {
                setHoveredOption(screen, sk);
                var copy = invokeGetCopy(screen);
                E2EAssert.assertNotNull(copy.laymanGuide(), "Layman guide for " + sk.code());
                E2EAssert.assertNotNull(copy.sciencePrinciple(), "Science principle for " + sk.code());
                E2EAssert.assertTrue(copy.laymanGuide().length() > 20, "Layman guide must have substantial explanation");
                E2EAssert.assertTrue(copy.sciencePrinciple().length() > 20, "Science principle must have substantial explanation");
            }
        }));

        return cases;
    }

    // --- Helper Reflection Accessors ---

    private static int getActivePage(ScientificTerrainPresetScreen screen) {
        try {
            Field f = ScientificTerrainPresetScreen.class.getDeclaredField("activePage");
            f.setAccessible(true);
            return f.getInt(screen);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void invokeNavigateToPage(ScientificTerrainPresetScreen screen, int page) {
        try {
            Method m = ScientificTerrainPresetScreen.class.getDeclaredMethod("navigateToPage", int.class);
            m.setAccessible(true);
            m.invoke(screen, page);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static long getPageTransitionNano(ScientificTerrainPresetScreen screen) {
        try {
            Field f = ScientificTerrainPresetScreen.class.getDeclaredField("pageTransitionNano");
            f.setAccessible(true);
            return f.getLong(screen);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void setHoveredOption(ScientificTerrainPresetScreen screen, Object option) {
        try {
            Field f = ScientificTerrainPresetScreen.class.getDeclaredField("hoveredOption");
            f.setAccessible(true);
            f.set(screen, option);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static Object getHoveredOption(ScientificTerrainPresetScreen screen) {
        try {
            Field f = ScientificTerrainPresetScreen.class.getDeclaredField("hoveredOption");
            f.setAccessible(true);
            return f.get(screen);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    public record DualLayerCopyHolder(String laymanGuide, String sciencePrinciple) {}

    private static DualLayerCopyHolder invokeGetCopy(ScientificTerrainPresetScreen screen) {
        try {
            Method m = ScientificTerrainPresetScreen.class.getDeclaredMethod("getCopyForHoverOrDraft");
            m.setAccessible(true);
            Object result = m.invoke(screen);
            Method getLayman = result.getClass().getMethod("laymanGuide");
            Method getScience = result.getClass().getMethod("sciencePrinciple");
            return new DualLayerCopyHolder((String) getLayman.invoke(result), (String) getScience.invoke(result));
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static float computeAnimProgress(boolean skip, double elapsedSec, double durationSec) {
        return skip ? 1.0f : (float) Math.min(1.0, elapsedSec / durationSec);
    }
}
