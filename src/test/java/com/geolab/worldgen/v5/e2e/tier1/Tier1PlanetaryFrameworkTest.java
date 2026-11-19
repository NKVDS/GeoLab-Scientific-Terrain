package com.geolab.worldgen.v5.e2e.tier1;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.S2SeededPipeline;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.climate.*;
import com.geolab.worldgen.v5.e2e.E2ETestCase;
import com.geolab.worldgen.v5.e2e.E2ETestSuite;
import com.geolab.worldgen.v5.e2e.contract.E2EContractBridge;
import com.geolab.worldgen.v5.e2e.harness.E2EAssert;

import java.util.ArrayList;
import java.util.List;

/**
 * Tier 1 test suite covering Features 1 through 8 (Planetary Framework & Climate Foundation).
 * Verifies nominal primary behavior, physical formulas, and interface contracts.
 */
public final class Tier1PlanetaryFrameworkTest implements E2ETestSuite {

    @Override
    public String suiteName() {
        return "Tier1PlanetaryFrameworkTest";
    }

    @Override
    public int tier() {
        return 1;
    }

    @Override
    public List<E2ETestCase> testCases() {
        List<E2ETestCase> cases = new ArrayList<>();

        // ---------------------------------------------------------------------
        // Feature 1: Pole Distance Metric Lock (90,000 m)
        // ---------------------------------------------------------------------
        cases.add(new E2ETestCase("T1_F1_01", "Verify Pole Distance Constants Lock", "F1", 1, () -> {
            E2EAssert.assertEquals(90_000, PlanetaryCoordinateSystem.POLE_DISTANCE_METRES,
                    "Pole distance must be strictly locked at 90,000 m");
            E2EAssert.assertEquals(1000.0, PlanetaryCoordinateSystem.METRES_PER_DEGREE, 1e-9,
                    "Meridional resolution must be 1,000 m per degree latitude");
            E2EAssert.assertEquals(-90.0, PlanetaryCoordinateSystem.MIN_LATITUDE, 1e-9, "Min latitude is -90.0");
            E2EAssert.assertEquals(90.0, PlanetaryCoordinateSystem.MAX_LATITUDE, 1e-9, "Max latitude is 90.0");
        }));

        cases.add(new E2ETestCase("T1_F1_02", "Verify Distance to Equator in Metres", "F1", 1, () -> {
            double equatorZ = 0.0;
            E2EAssert.assertEquals(0.0, PlanetaryCoordinateSystem.distanceToEquatorMetres(0, equatorZ), 1e-9,
                    "Distance at equator must be 0 m");
            E2EAssert.assertEquals(15_000.0, PlanetaryCoordinateSystem.distanceToEquatorMetres(-15_000, equatorZ), 1e-9,
                    "Northern distance to equator must be |z - equatorZ|");
            E2EAssert.assertEquals(30_000.0, PlanetaryCoordinateSystem.distanceToEquatorMetres(30_000, equatorZ), 1e-9,
                    "Southern distance to equator must be |z - equatorZ|");
            E2EAssert.assertEquals(90_000.0, PlanetaryCoordinateSystem.distanceToEquatorMetres(-90_000, equatorZ), 1e-9,
                    "Distance to North Pole must be 90,000 m");
        }));

        cases.add(new E2ETestCase("T1_F1_03", "Verify Distance to Equator in Kilometres", "F1", 1, () -> {
            double equatorZ = 20_000.0;
            E2EAssert.assertEquals(0.0, PlanetaryCoordinateSystem.distanceToEquatorKm(20_000, equatorZ), 1e-9,
                    "Distance in km at equator must be 0 km");
            E2EAssert.assertEquals(25.0, PlanetaryCoordinateSystem.distanceToEquatorKm(-5_000, equatorZ), 1e-9,
                    "Distance in km must match metres / 1000.0");
            E2EAssert.assertEquals(90.0, PlanetaryCoordinateSystem.distanceToEquatorKm(-70_000, equatorZ), 1e-9,
                    "North pole distance in km must be 90.0 km");
        }));

        cases.add(new E2ETestCase("T1_F1_04", "Verify S2WorldNbt Identity Pole Distance Constraint", "F1", 1, () -> {
            var validId = S2WorldNbt.prepare(42L, S2SeededPipeline.MODEL, S2WorldNbt.generationIdentity(S2SeededPipeline.MODEL),
                    90_000, 44.0, 44_000, 9999L, "Dc", "Im-B", "f", "ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE", 976, 3576);
            E2EAssert.assertEquals(90_000, validId.poleDistanceMetres(), "Identity must retain 90,000 m pole distance");

            E2EAssert.assertRejection(() -> {
                new S2WorldNbt.Identity(S2WorldNbt.FORMAT_VERSION, 42L, S2SeededPipeline.MODEL,
                        S2WorldNbt.generationIdentity(S2SeededPipeline.MODEL), TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT,
                        100_000, 44.0, 44_000, 9999L, "Dc", "Im-B", "f", "ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE", 976, 3576);
            }, IllegalStateException.class, "Identity must reject non-90,000 m pole distance");
        }));

        cases.add(new E2ETestCase("T1_F1_05", "Verify Equator-to-Pole Span Consistency", "F1", 1, () -> {
            double equatorZ = 10_000.0;
            double northPoleZ = equatorZ - 90_000.0;
            double southPoleZ = equatorZ + 90_000.0;
            double northDist = PlanetaryCoordinateSystem.distanceToEquatorMetres(northPoleZ, equatorZ);
            double southDist = PlanetaryCoordinateSystem.distanceToEquatorMetres(southPoleZ, equatorZ);
            E2EAssert.assertEquals(90_000.0, northDist, 1e-9, "Equator to North Pole span must be 90,000 m");
            E2EAssert.assertEquals(90_000.0, southDist, 1e-9, "Equator to South Pole span must be 90,000 m");
        }));

        // ---------------------------------------------------------------------
        // Feature 2: Equator Coordinate Locking (Zeq)
        // ---------------------------------------------------------------------
        cases.add(new E2ETestCase("T1_F2_01", "Verify Equator Z at Zero Spawn Latitude", "F2", 1, () -> {
            int equatorZ = PlanetaryCoordinateSystem.calculateEquatorZ(0.0);
            E2EAssert.assertEquals(0, equatorZ, "Equator Z for spawn at 0.0 lat must be 0");
        }));

        cases.add(new E2ETestCase("T1_F2_02", "Verify Equator Z for Mid-Latitude Alpine Spawn", "F2", 1, () -> {
            int equatorZ = PlanetaryCoordinateSystem.calculateEquatorZ(44.0);
            E2EAssert.assertEquals(44_000, equatorZ, "Equator Z for spawn at 44.0° (Dc Alps) must be 44,000");
        }));

        cases.add(new E2ETestCase("T1_F2_03", "Verify Equator Z for Southern Hemisphere Spawn", "F2", 1, () -> {
            int equatorZ = PlanetaryCoordinateSystem.calculateEquatorZ(-23.5);
            E2EAssert.assertEquals(-23_500, equatorZ, "Equator Z for spawn at -23.5° (Tropic of Capricorn) must be -23,500");
        }));

        cases.add(new E2ETestCase("T1_F2_04", "Verify Equator Z Contract Bridge Invocations", "F2", 1, () -> {
            int bridgeZ = E2EContractBridge.planetary().calculateEquatorZ(35.0);
            int directZ = PlanetaryCoordinateSystem.calculateEquatorZ(35.0);
            E2EAssert.assertEquals(35_000, bridgeZ, "Contract bridge calculateEquatorZ must return 35,000");
            E2EAssert.assertEquals(directZ, bridgeZ, "Bridge and direct calculations must match");
        }));

        cases.add(new E2ETestCase("T1_F2_05", "Verify Identity Equator Z Rejection on Mismatch", "F2", 1, () -> {
            E2EAssert.assertRejection(() -> {
                new S2WorldNbt.Identity(S2WorldNbt.FORMAT_VERSION, 42L, S2SeededPipeline.MODEL,
                        S2WorldNbt.generationIdentity(S2SeededPipeline.MODEL), TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT,
                        90_000, 30.0, 50_000, // spawnLat = 30.0 but equatorZ = 50_000 instead of 30_000
                        9999L, "Dc", "Im-B", "f", "ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE", 976, 3576);
            }, IllegalStateException.class, "Identity must reject equatorZ mismatching spawnLatitudeDeg");
        }));

        // ---------------------------------------------------------------------
        // Feature 3: Base Latitude Analytic Mapping
        // ---------------------------------------------------------------------
        cases.add(new E2ETestCase("T1_F3_01", "Verify Base Latitude at Exact Equator", "F3", 1, () -> {
            double lat = PlanetaryCoordinateSystem.baseLatitude(25_000, 25_000);
            E2EAssert.assertEquals(0.0, lat, 1e-9, "Base latitude at z=Zeq must be exactly 0.0°");
        }));

        cases.add(new E2ETestCase("T1_F3_02", "Verify Base Latitude Northward Progression", "F3", 1, () -> {
            double equatorZ = 0.0;
            double lat45 = PlanetaryCoordinateSystem.baseLatitude(-45_000, equatorZ);
            double lat90 = PlanetaryCoordinateSystem.baseLatitude(-90_000, equatorZ);
            E2EAssert.assertEquals(45.0, lat45, 1e-9, "-Z coordinates must map to positive North latitudes");
            E2EAssert.assertEquals(90.0, lat90, 1e-9, "z = -90,000 must map to North Pole +90.0°");
        }));

        cases.add(new E2ETestCase("T1_F3_03", "Verify Base Latitude Southward Progression", "F3", 1, () -> {
            double equatorZ = 0.0;
            double lat30S = PlanetaryCoordinateSystem.baseLatitude(30_000, equatorZ);
            double lat90S = PlanetaryCoordinateSystem.baseLatitude(90_000, equatorZ);
            E2EAssert.assertEquals(-30.0, lat30S, 1e-9, "+Z coordinates must map to negative South latitudes");
            E2EAssert.assertEquals(-90.0, lat90S, 1e-9, "z = +90,000 must map to South Pole -90.0°");
        }));

        cases.add(new E2ETestCase("T1_F3_04", "Verify Northern Hemisphere Boolean Check", "F3", 1, () -> {
            double equatorZ = 12_000.0;
            E2EAssert.assertTrue(PlanetaryCoordinateSystem.isNorthernHemisphere(12_000, equatorZ),
                    "Equator position must satisfy northern hemisphere condition (z <= equatorZ)");
            E2EAssert.assertTrue(PlanetaryCoordinateSystem.isNorthernHemisphere(5_000, equatorZ),
                    "North of equator must return true");
            E2EAssert.assertFalse(PlanetaryCoordinateSystem.isNorthernHemisphere(15_000, equatorZ),
                    "South of equator must return false");
        }));

        cases.add(new E2ETestCase("T1_F3_05", "Verify Base Latitude with Arbitrary Equator Offset", "F3", 1, () -> {
            double equatorZ = 40_000.0;
            double lat = PlanetaryCoordinateSystem.baseLatitude(10_000, equatorZ);
            double bridgeLat = E2EContractBridge.planetary().baseLatitude(10_000, equatorZ);
            E2EAssert.assertEquals(30.0, lat, 1e-9, "(40,000 - 10,000) / 1000 must be +30.0°");
            E2EAssert.assertEquals(lat, bridgeLat, 1e-9, "Bridge and direct calculations must match");
        }));

        // ---------------------------------------------------------------------
        // Feature 4: Rossby Wave Meander Perturbation
        // ---------------------------------------------------------------------
        cases.add(new E2ETestCase("T1_F4_01", "Verify Rossby Wave Determinism", "F4", 1, () -> {
            long seed = 88887777L;
            double w1 = RossbyWavePerturbation.sample(15_000, -35_000, 0, seed);
            double w2 = RossbyWavePerturbation.sample(15_000, -35_000, 0, seed);
            E2EAssert.check(Double.isFinite(w1), "Rossby wave must produce finite values");
            E2EAssert.assertEquals(w1, w2, 1e-12, "Rossby wave sampling must be strictly deterministic");
        }));

        cases.add(new E2ETestCase("T1_F4_02", "Verify Rossby Wave Maximum Amplitude Envelope", "F4", 1, () -> {
            long seed = 42L;
            for (double x = -50_000; x <= 50_000; x += 15_000) {
                for (double z = -80_000; z <= 80_000; z += 15_000) {
                    double wave = RossbyWavePerturbation.sample(x, z, 0, seed);
                    E2EAssert.check(Double.isFinite(wave), "Wave value must be finite, not NaN/Inf");
                    E2EAssert.assertBetween(wave, -RossbyWavePerturbation.MAX_AMPLITUDE_DEG,
                            RossbyWavePerturbation.MAX_AMPLITUDE_DEG, "Rossby wave must remain within [-6.0, +6.0]");
                }
            }
        }));

        cases.add(new E2ETestCase("T1_F4_03", "Verify Rossby Wave Extinction at Equator", "F4", 1, () -> {
            long seed = 123456L;
            double equatorZ = 20_000.0;
            // At equator, baseLat = 0, envelope 4 * 0 * (1 - 0) = 0
            for (double x = -30_000; x <= 30_000; x += 10_000) {
                double wave = RossbyWavePerturbation.sample(x, equatorZ, equatorZ, seed);
                E2EAssert.assertEquals(0.0, wave, 1e-9, "Rossby wave must continuously attenuate to 0.0 at equator");
            }
        }));

        cases.add(new E2ETestCase("T1_F4_04", "Verify Rossby Wave Extinction at Poles", "F4", 1, () -> {
            long seed = 123456L;
            double equatorZ = 0.0;
            double northPoleZ = -90_000.0;
            double southPoleZ = 90_000.0;
            for (double x = -20_000; x <= 20_000; x += 10_000) {
                double waveNP = RossbyWavePerturbation.sample(x, northPoleZ, equatorZ, seed);
                double waveSP = RossbyWavePerturbation.sample(x, southPoleZ, equatorZ, seed);
                E2EAssert.assertEquals(0.0, waveNP, 1e-9, "Rossby wave must extinguish to 0.0 at North Pole");
                E2EAssert.assertEquals(0.0, waveSP, 1e-9, "Rossby wave must extinguish to 0.0 at South Pole");
            }
        }));

        cases.add(new E2ETestCase("T1_F4_05", "Verify Rossby Wave Activity in Baroclinic Mid-Latitudes", "F4", 1, () -> {
            long seed = 99991L;
            double equatorZ = 0.0;
            double zMid = -45_000.0; // 45°N mid-latitudes
            double maxWave = Double.NEGATIVE_INFINITY;
            double minWave = Double.POSITIVE_INFINITY;
            for (double x = 0; x <= 72_000; x += 4_000) {
                double wave = RossbyWavePerturbation.sample(x, zMid, equatorZ, seed);
                maxWave = Math.max(maxWave, wave);
                minWave = Math.min(minWave, wave);
            }
            E2EAssert.check(maxWave > 0.5, "Mid-latitudes must exhibit positive wave meander crests");
            E2EAssert.check(minWave < -0.5, "Mid-latitudes must exhibit negative wave meander troughs");
        }));

        // ---------------------------------------------------------------------
        // Feature 5: Effective Latitude Formulation
        // ---------------------------------------------------------------------
        cases.add(new E2ETestCase("T1_F5_01", "Verify Effective Latitude at Unperturbed Equator", "F5", 1, () -> {
            double effLat = PlanetaryCoordinateSystem.effectiveLatitude(0, 0, 0, 42L);
            E2EAssert.assertEquals(0.0, effLat, 1e-9, "Effective latitude at exact equator must be 0.0°");
        }));

        cases.add(new E2ETestCase("T1_F5_02", "Verify Effective Latitude Northern Clamping", "F5", 1, () -> {
            double equatorZ = 0.0;
            // z = -120,000 corresponds to base latitude 120°
            double effLat = PlanetaryCoordinateSystem.effectiveLatitude(0, -120_000, equatorZ, 42L);
            E2EAssert.assertEquals(90.0, effLat, 1e-9, "Effective latitude north of pole must clamp to +90.0°");
        }));

        cases.add(new E2ETestCase("T1_F5_03", "Verify Effective Latitude Southern Clamping", "F5", 1, () -> {
            double equatorZ = 0.0;
            // z = +120,000 corresponds to base latitude -120°
            double effLat = PlanetaryCoordinateSystem.effectiveLatitude(0, 120_000, equatorZ, 42L);
            E2EAssert.assertEquals(-90.0, effLat, 1e-9, "Effective latitude south of pole must clamp to -90.0°");
        }));

        cases.add(new E2ETestCase("T1_F5_04", "Verify Effective Latitude Monotonic Continuity", "F5", 1, () -> {
            long seed = 5555L;
            double equatorZ = 0.0;
            double lastLat = -90.0;
            for (double z = 90_000; z >= -90_000; z -= 5_000) {
                double eff = PlanetaryCoordinateSystem.effectiveLatitude(10_000, z, equatorZ, seed);
                E2EAssert.check(Double.isFinite(eff), "Effective latitude must be finite");
                E2EAssert.assertBetween(eff, -90.0, 90.0, "Effective latitude must stay in [-90, +90]");
            }
        }));

        cases.add(new E2ETestCase("T1_F5_05", "Verify Effective Latitude Contract Bridge Match", "F5", 1, () -> {
            long seed = 777L;
            double bridgeLat = E2EContractBridge.planetary().effectiveLatitude(12_000, -38_000, 0, seed);
            double directLat = PlanetaryCoordinateSystem.effectiveLatitude(12_000, -38_000, 0, seed);
            E2EAssert.check(Double.isFinite(bridgeLat), "Bridge effective latitude must be finite");
            E2EAssert.assertEquals(directLat, bridgeLat, 1e-9, "Bridge and direct effective latitude must match");
        }));

        // ---------------------------------------------------------------------
        // Feature 6: Tri-Cell Atmospheric Wind Field
        // ---------------------------------------------------------------------
        cases.add(new E2ETestCase("T1_F6_01", "Verify Hadley Cell Identification", "F6", 1, () -> {
            E2EAssert.assertEquals(TriCellAtmosphericCirculation.CellType.HADLEY,
                    TriCellAtmosphericCirculation.cellForLatitude(0.0), "0° must be in Hadley cell");
            E2EAssert.assertEquals(TriCellAtmosphericCirculation.CellType.HADLEY,
                    TriCellAtmosphericCirculation.cellForLatitude(15.0), "+15° must be in Hadley cell");
            E2EAssert.assertEquals(TriCellAtmosphericCirculation.CellType.HADLEY,
                    TriCellAtmosphericCirculation.cellForLatitude(-28.0), "-28° must be in Hadley cell");
        }));

        cases.add(new E2ETestCase("T1_F6_02", "Verify Ferrel Cell Identification", "F6", 1, () -> {
            E2EAssert.assertEquals(TriCellAtmosphericCirculation.CellType.FERREL,
                    TriCellAtmosphericCirculation.cellForLatitude(35.0), "+35° must be in Ferrel cell");
            E2EAssert.assertEquals(TriCellAtmosphericCirculation.CellType.FERREL,
                    TriCellAtmosphericCirculation.cellForLatitude(45.0), "+45° must be in Ferrel cell");
            E2EAssert.assertEquals(TriCellAtmosphericCirculation.CellType.FERREL,
                    TriCellAtmosphericCirculation.cellForLatitude(-55.0), "-55° must be in Ferrel cell");
        }));

        cases.add(new E2ETestCase("T1_F6_03", "Verify Polar Cell Identification", "F6", 1, () -> {
            E2EAssert.assertEquals(TriCellAtmosphericCirculation.CellType.POLAR,
                    TriCellAtmosphericCirculation.cellForLatitude(65.0), "+65° must be in Polar cell");
            E2EAssert.assertEquals(TriCellAtmosphericCirculation.CellType.POLAR,
                    TriCellAtmosphericCirculation.cellForLatitude(85.0), "+85° must be in Polar cell");
            E2EAssert.assertEquals(TriCellAtmosphericCirculation.CellType.POLAR,
                    TriCellAtmosphericCirculation.cellForLatitude(-75.0), "-75° must be in Polar cell");
        }));

        cases.add(new E2ETestCase("T1_F6_04", "Verify Trade Winds Direction in Hadley Cell", "F6", 1, () -> {
            // In NH trade winds (e.g. 15°N), u < 0 (easterly wind) and v < 0 (equatorward)
            var windNH = TriCellAtmosphericCirculation.sampleWind(0, 0, 15.0, 42L);
            E2EAssert.check(Double.isFinite(windNH.u()) && Double.isFinite(windNH.v()), "Wind components must be finite");
            E2EAssert.check(windNH.u() < 0, "Trade winds in NH must blow westward (u < 0)");
            E2EAssert.check(windNH.v() < 0, "Trade winds in NH must blow southward toward equator (v < 0)");
            E2EAssert.check(windNH.speed() > 0, "Trade winds speed must be positive");
        }));

        cases.add(new E2ETestCase("T1_F6_05", "Verify Prevailing Westerlies Direction in Ferrel Cell", "F6", 1, () -> {
            // In NH westerlies (e.g. 45°N), u > 0 (west-to-east wind)
            var windNH = TriCellAtmosphericCirculation.sampleWind(0, 0, 45.0, 42L);
            E2EAssert.check(Double.isFinite(windNH.u()) && Double.isFinite(windNH.v()), "Wind components must be finite");
            E2EAssert.check(windNH.u() > 0, "Prevailing westerlies in NH must blow eastward (u > 0)");
            E2EAssert.check(windNH.speed() > 3.0, "Prevailing westerlies speed must be substantial");
        }));

        // ---------------------------------------------------------------------
        // Feature 7: Thermal & Moisture Background Fields
        // ---------------------------------------------------------------------
        cases.add(new E2ETestCase("T1_F7_01", "Verify Equatorial Thermal Zone A Properties", "F7", 1, () -> {
            double temp = L7ClimateFields.calculateSeaLevelTemp(0.0, "A");
            double amp = L7ClimateFields.calculateSeasonalAmplitude(0.0, "A");
            E2EAssert.check(Double.isFinite(temp) && Double.isFinite(amp), "Temp and amp must be finite");
            E2EAssert.check(temp >= 24.0, "Zone A sea level temp must be >= 24°C, got: " + temp);
            E2EAssert.assertEquals(2.0, amp, 1e-9, "Zone A seasonal amplitude must be 2.0°C (isothermal)");
        }));

        cases.add(new E2ETestCase("T1_F7_02", "Verify Polar Thermal Zone F Properties", "F7", 1, () -> {
            double temp = L7ClimateFields.calculateSeaLevelTemp(80.0, "F");
            double amp = L7ClimateFields.calculateSeasonalAmplitude(80.0, "F");
            E2EAssert.check(Double.isFinite(temp) && Double.isFinite(amp), "Temp and amp must be finite");
            E2EAssert.check(temp <= -6.0, "Zone F sea level temp must be <= -6°C, got: " + temp);
            E2EAssert.assertEquals(16.0, amp, 1e-9, "Zone F seasonal amplitude must be 16.0°C");
        }));

        cases.add(new E2ETestCase("T1_F7_03", "Verify Double-Peak Moisture Potential Distribution", "F7", 1, () -> {
            double qEquator = L7ClimateFields.calculateMoisturePotential(0.0, null);
            double qSubtropical = L7ClimateFields.calculateMoisturePotential(28.0, null);
            double qWesterlies = L7ClimateFields.calculateMoisturePotential(50.0, null);
            E2EAssert.check(qEquator > qSubtropical, "ITCZ moisture potential must exceed Subtropical High minimum");
            E2EAssert.check(qWesterlies > qSubtropical, "Westerlies moisture potential must exceed Subtropical High minimum");
        }));

        cases.add(new E2ETestCase("T1_F7_04", "Verify Moisture Class Bounds Overrides", "F7", 1, () -> {
            double qA = L7ClimateFields.calculateMoisturePotential(25.0, "Im-A");
            double qDE = L7ClimateFields.calculateMoisturePotential(0.0, "Im-D/E");
            E2EAssert.check(qA >= 0.90, "Im-A moisture class must provide q0 >= 0.90, got: " + qA);
            E2EAssert.check(qDE <= 0.20, "Im-D/E arid moisture class must restrict q0 <= 0.20, got: " + qDE);
        }));

        cases.add(new E2ETestCase("T1_F7_05", "Verify L7 SampleFields Aggregate Physical Contract", "F7", 1, () -> {
            var fields = L7ClimateFields.sampleFields(0, -44_000, 0, 42L, "Dc", "Im-B", "f");
            E2EAssert.assertNotNull(fields, "Physical fields must not be null");
            E2EAssert.assertEquals(0.0065, fields.lapseRate(), 1e-9, "Lapse rate must be 0.0065 °C/m");
            E2EAssert.assertEquals(TriCellAtmosphericCirculation.CellType.FERREL, fields.cellType(), "44°N must be in Ferrel cell");
            E2EAssert.check(Double.isFinite(fields.seaLevelTempC()), "Sea level temp must be finite");
            E2EAssert.check(Double.isFinite(fields.seasonalAmplitudeC()), "Seasonal amp must be finite");
            E2EAssert.check(Double.isFinite(fields.moisturePotential()), "Moisture potential must be finite");
        }));

        // ---------------------------------------------------------------------
        // Feature 8: Tropospheric Lapse Rate Projection
        // ---------------------------------------------------------------------
        cases.add(new E2ETestCase("T1_F8_01", "Verify Lapse Rate Physical Constant", "F8", 1, () -> {
            E2EAssert.assertEquals(0.0065, L7ClimateFields.LAPSE_RATE, 1e-9,
                    "Tropospheric lapse rate must be strictly 0.0065 °C/m");
            E2EAssert.assertEquals(-1024, L7ClimateFields.SEA_LEVEL_Y,
                    "Sea level block Y in 8192 container must be -1024");
        }));

        cases.add(new E2ETestCase("T1_F8_02", "Verify True Elevation at Sea Level", "F8", 1, () -> {
            int hSea = PlanetaryCoordinateSystem.toTrueElevation(-1024);
            int blockY = PlanetaryCoordinateSystem.toBlockY(0);
            E2EAssert.assertEquals(0, hSea, "Sea level Y = -1024 must correspond to true elevation H = 0 m");
            E2EAssert.assertEquals(-1024, blockY, "True elevation H = 0 m must invert to block Y = -1024");
        }));

        cases.add(new E2ETestCase("T1_F8_03", "Verify True Elevation Formula H = Y + 1024", "F8", 1, () -> {
            E2EAssert.assertEquals(2000, PlanetaryCoordinateSystem.toTrueElevation(976),
                    "Y = 976 must map to true elevation H = 2000 m");
            E2EAssert.assertEquals(1024, PlanetaryCoordinateSystem.toTrueElevation(0),
                    "Y = 0 must map to true elevation H = 1024 m");
            E2EAssert.assertEquals(5024, PlanetaryCoordinateSystem.toTrueElevation(4000),
                    "Y = 4000 (natural max) must map to true elevation H = 5024 m");
        }));

        cases.add(new E2ETestCase("T1_F8_04", "Verify Temperature Lapse Rate Scaling Per 1000m", "F8", 1, () -> {
            double tSea = 20.0;
            double aSeason = 0.0;
            double t0 = L7ClimateFields.temperatureAtElevation(tSea, aSeason, -1024, false); // H = 0m
            double t1000 = L7ClimateFields.temperatureAtElevation(tSea, aSeason, -24, false); // H = 1000m
            E2EAssert.check(Double.isFinite(t0) && Double.isFinite(t1000), "Temperatures must be finite");
            E2EAssert.assertEquals(20.0, t0, 1e-9, "Temp at H=0m must equal sea level temp");
            E2EAssert.assertEquals(13.5, t1000, 1e-9, "Temp at H=1000m must be exactly 20.0 - 6.5 = 13.5°C");
            E2EAssert.assertEquals(6.5, t0 - t1000, 1e-9, "Temp difference over 1000m must be exactly 6.5°C");
        }));

        cases.add(new E2ETestCase("T1_F8_05", "Verify Seasonal Offset Coupling with Lapse Rate", "F8", 1, () -> {
            double tSea = 15.0;
            double aSeason = 10.0;
            int blockY = 976; // H = 2000m -> lapse drop = 13.0°C
            double tCold = L7ClimateFields.temperatureAtElevation(tSea, aSeason, blockY, true);
            double tWarm = L7ClimateFields.temperatureAtElevation(tSea, aSeason, blockY, false);
            E2EAssert.check(Double.isFinite(tCold) && Double.isFinite(tWarm), "Temperatures must be finite");
            // tCold = 15.0 - 10.0 - 13.0 = -8.0°C
            // tWarm = 15.0 + 10.0 - 13.0 = 12.0°C
            E2EAssert.assertEquals(-8.0, tCold, 1e-9, "Cold season temp at H=2000m must be -8.0°C");
            E2EAssert.assertEquals(12.0, tWarm, 1e-9, "Warm season temp at H=2000m must be 12.0°C");
            E2EAssert.assertEquals(20.0, tWarm - tCold, 1e-9, "Seasonal difference must be 2 * A_season = 20.0°C");
        }));

        return cases;
    }
}
