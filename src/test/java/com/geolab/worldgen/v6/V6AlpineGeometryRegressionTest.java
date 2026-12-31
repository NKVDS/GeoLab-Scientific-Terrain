package com.geolab.worldgen.v6;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6DeterministicHash;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.SummitStyle;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.Geometry;
import com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler;
import com.geolab.worldgen.v6.spi.CausalDomainEnvelope;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.EnumSet;
import java.util.Locale;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class V6AlpineGeometryRegressionTest {
    private V6AlpineGeometryRegressionTest() {}

    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("--polar-probe")) {
            verifyPolarTransition();
            return;
        }
        verifyWorkerMemoAndHeightOnlyEquivalence();
        verifyConcurrentAndReentrantSampling();
        verifyOriginalTerrainSnapshot();
        verifyCausalCrownGeometry();
        verifyDiverseCirqueMorphology();
        verifyStructuralCrownErosion();
        verifyFormatSixMainBatchSeamFixture();
        verifySculptedMountainProfile();
        verifyHumanScaleAlpineRelief();
        verifyValleyWallContact();
        verifyRidgeFlanksAndColSaddle();
        verifyBedrockTroughAndRiegelGeometry();
        verifyHangingBenchIceSupplyResponse();
        verifyVisibleReliefAcrossProductionFields();
        verifyNodeScaleContinuityAcrossProductionFields();
        verifyContinuityAcrossWorldGridBoundaries();
        verifyPolarTransition();
        System.out.println("V6_ALPINE_GEOMETRY_REGRESSION_OK");
    }

    private static void verifyPolarTransition() {
        var module = new com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule();
        var registry = new com.geolab.worldgen.v6.spi.V6ModuleRegistry().register(module);
        var identity = new com.geolab.worldgen.v6.core.V6ClimateDraftSpec("DESIGNATED_SYSTEM", module.moduleId(),
                "E", 61.0, "Im-C", "f", "DEEPLY_INCISED_RANGE").resolveIdentity(2026L, registry);
        var fields = new V6GeophysicalFieldSampler(identity,
                module.designatedEnvelopeFor("E", "Im-C", "DEEPLY_INCISED_RANGE"), 0);
        double previous = Double.NaN;
        for (int x = -48; x <= 48; x += 4) {
            var point = TectonicSkeletonExtractor.evaluatePoint(fields, x, 432, Geometry.VALLEY);
            if (Double.isFinite(previous)) check(Math.abs(point.continuousBedrockElevationM() - previous) <= 48.0,
                    "Polar transition exceeds twelve metres per metre");
            previous = point.continuousBedrockElevationM();
        }
        check(Math.abs(height(fields, -16, 432, Geometry.VALLEY) - height(fields, 16, 432, Geometry.VALLEY)) <= 254,
                "Polar transition leaves no room for bounded rock ledges");
    }

    private static void verifyHumanScaleAlpineRelief() {
        var module = new com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule();
        var registry = new V6ModuleRegistry().register(module);
        var draft = new com.geolab.worldgen.v6.core.V6ClimateDraftSpec("DESIGNATED_SYSTEM",
                com.geolab.worldgen.v6.core.V6WorldIdentity.GLACIATED_ALPINE_ID,
                "Dc", 42.5, "Im-B", "w", "DEEPLY_INCISED_RANGE");
        var identity = draft.resolveIdentity(73L, registry, 11);
        var field = new V6GeophysicalFieldSampler(identity,
                module.designatedEnvelopeFor(identity.climateThermalCode(), identity.moistureClass(),
                        identity.mountainSkeleton()), 0);
        var synthesizer = module.createSynthesizer(identity);
        var basinFields = new V6GeophysicalFieldSampler(new com.geolab.worldgen.v6.core.V6ClimateDraftSpec(
                "DESIGNATED_SYSTEM", module.moduleId(), "Dc", 43.0, "Im-C", "w", "DEEPLY_INCISED_RANGE")
                .resolveIdentity(50001L, registry, 11), module.designatedEnvelopeFor("Dc", "Im-C", "DEEPLY_INCISED_RANGE"), 0);
        var basin = TectonicSkeletonExtractor.evaluatePoint(basinFields, 1424, -266, Geometry.VALLEY);
        check(basin.continuousBedrockElevationM() < basin.skeleton().cirqueSpillSillM(),
                "The relict cirque must not be filled by the revised summit");
        // Keep the observed monolith and azimuth fixed even if the automatic viewpoint changes.
        int peakX = 223, peakZ = -303;
        var peak = synthesizer.synthesizeColumn(field, peakX, peakZ, 0);
        check(peak.situationId().endsWith("/tall_narrow_monolith_horn"), "Original horn changed class");
        int peakY = peak.topY();
        int[] nearDrops = new int[8];
        for (int i = 0; i < nearDrops.length; ++i) {
            double angle = i * Math.PI / 4.0;
            int x = peakX + (int) Math.round(32 * Math.cos(angle));
            int z = peakZ + (int) Math.round(32 * Math.sin(angle));
            nearDrops[i] = peakY - synthesizer.synthesizeColumn(field, x, z, 0).topY();
        }
        java.util.Arrays.sort(nearDrops);
        System.out.println("[V6-CROWN-32] " + java.util.Arrays.toString(nearDrops));
        check(nearDrops[0] > 0 && nearDrops[7] < 95 && nearDrops[7] - nearDrops[0] >= 12,
                "The observed peak must have varied, non-vertical flanks around the whole crown");
        int shoulder80 = synthesizer.synthesizeColumn(field, peakX + 80, peakZ, 0).topY();
        int shoulder224 = synthesizer.synthesizeColumn(field, peakX + 224, peakZ, 0).topY();
        int shoulder420 = synthesizer.synthesizeColumn(field, peakX + 420, peakZ, 0).topY();
        int drop80 = peakY - shoulder80;
        int drop224 = peakY - shoulder224;
        int drop420 = peakY - shoulder420;
        System.out.printf(Locale.ROOT,
                "[V6-SILHOUETTE] peak=%d,%d,%d drops_80m=%d drops_224m=%d drops_420m=%d%n",
                peakX, peakY, peakZ, drop80, drop224, drop420);
        check(drop80 > 0 && drop80 <= 180, "The first 80m should form a broad shoulder, not an isolated tower");
        check(drop224 >= 100 && drop224 <= 700, "The 224m mountain flank needs substantial but non-spire relief");
        check(drop420 > drop224 && drop420 <= 1050, "The 420m profile should read as a broad mountain flank");
    }

    private static void verifyValleyWallContact() {
        var fields = productionFields(73L, V6WorldIdentity.FORMAT_VERSION);
        int floor = 0, wall = 0;
        for (int z = -640; z <= 640; z += 8) {
            for (int x = -640; x <= 640; x += 8) {
                var base = TectonicSkeletonExtractor.evaluatePoint(fields, x, z, Geometry.SCULPTED);
                var actual = TectonicSkeletonExtractor.evaluatePoint(fields, x, z, Geometry.VALLEY);
                var skeleton = base.skeleton();
                double delta = actual.continuousBedrockElevationM() - base.continuousBedrockElevationM();
                check(actual.skeleton().equals(skeleton), "Wall detail cannot move the drainage skeleton");
                if (skeleton.troughCrossDistM() <= 0.26 * skeleton.troughHalfWidthM()
                        || skeleton.distToSummitM() <= 160) {
                    equalBits(0, delta, "Valley treatment invaded the stream axis or cirque");
                    floor++;
                } else if (Math.abs(delta) >= 1) wall++;
            }
        }
        check(floor > 500 && wall > 500, "Missing protected valley cores or visible erosion");
        System.out.println("[V6-VALLEY] preserved=" + floor + " changed=" + wall);
    }

    private static void verifyConcurrentAndReentrantSampling() {
        var fields = productionFields(73L, V6WorldIdentity.FORMAT_VERSION);
        long expected = workerFingerprint(fields, 0);
        var workers = Executors.newFixedThreadPool(4);
        try {
            var tasks = new ArrayList<Callable<Long>>();
            for (int i = 0; i < 8; i++) {
                final int worker = i;
                tasks.add(() -> workerFingerprint(fields, worker));
            }
            for (var result : workers.invokeAll(tasks)) {
                check(result.get() == expected, "Parallel worker caches must preserve exact terrain");
            }
        } catch (Exception error) {
            throw new AssertionError("Parallel terrain sampling failed", error);
        } finally {
            workers.shutdownNow();
            try {
                check(workers.awaitTermination(10, TimeUnit.SECONDS), "Terrain workers did not terminate");
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Interrupted while stopping terrain workers", error);
            }
        }

        var reference = new CountingFields(170.0, 37.0, 30.0, 55.0, 40.0, 0.0, 0.1, 3100.0);
        double[] nested = {Double.NaN};
        var reentrant = new CountingFields(170.0, 37.0, 30.0, 55.0, 40.0, 0.0, 0.1, 3100.0) {
            private int queries;

            @Override public Lithology3DSample lithologyAt(int x, int elevation, int z) {
                if (++queries == 7) {
                    nested[0] = height(reference, -2109, 2191, true);
                }
                return super.lithologyAt(x, elevation, z);
            }
        };
        var actual = TectonicSkeletonExtractor.evaluatePoint(reentrant, 99, 114, true);
        var expectedPoint = TectonicSkeletonExtractor.evaluatePoint(reference, 99, 114, true);
        equalBits(expectedPoint.continuousBedrockElevationM(), actual.continuousBedrockElevationM(),
                "Nested field callbacks must not overwrite an in-progress terrain stencil");
        check(expectedPoint.skeleton().equals(actual.skeleton()), "Nested sampling must preserve the full skeleton");
        equalBits(height(reference, -2109, 2191, true), nested[0], "Nested terrain query must complete normally");
    }

    private static long workerFingerprint(FoundationFieldBus fields, int worker) {
        long[] samples = new long[121];
        for (int i = 0; i < samples.length; i++) {
            int index = worker % 2 == 0 ? i : samples.length - 1 - i;
            int x = -1600 + (index % 11) * 319;
            int z = -1600 + (index / 11) * 317;
            if (worker % 3 == 0) {
                TectonicSkeletonExtractor.evaluatePoint(fields, x + 4800, z - 4800, false);
            }
            samples[index] = Double.doubleToLongBits(height(fields, x, z, true));
        }
        long hash = 0L;
        for (long sample : samples) hash = 31L * hash + sample;
        return hash;
    }

    private static void verifyWorkerMemoAndHeightOnlyEquivalence() {
        var bus = new CountingFields(170.0, 37.0, 30.0, 55.0, 40.0, 0.0, 0.1, 3100.0);
        var otherBus = new CountingFields(85.0, 30.0, 30.0, 55.0, 40.0, 0.0, 0.1, 3100.0);
        for (boolean revised : new boolean[]{false, true}) {
            int before = bus.lithologyQueries;
            var full = TectonicSkeletonExtractor.evaluatePoint(bus, 99, 114, revised);
            check(bus.lithologyQueries - before == 19, "A cold stencil samples two rock horizons per nucleus");
            int warm = bus.lithologyQueries;
            equalBits(full.continuousBedrockElevationM(), height(bus, 99, 114, revised),
                    "Height-only and full sampling should use the same geometry");
            height(bus, 103, 114, revised);
            height(bus, 99, 110, revised);
            check(bus.lithologyQueries == warm, "Warm height-only sampling must skip all rock/provenance lookups");

            double[] nucleus = nucleusLocation(0, 0);
            int summitX = (int) Math.round(nucleus[0]);
            int summitZ = (int) Math.round(nucleus[1]);
            double other = height(otherBus, summitX, summitZ, revised);
            check(otherBus.lithologyQueries > 0, "A different field bus with the same seed must resolve its own nuclei");
            if (revised) {
                double strongRockPeak = height(bus, summitX, summitZ, true);
                check(Math.abs(other - strongRockPeak) > 1.0,
                        "Changing rock strength must change revised geometry at the sampled summit");
            }
            height(bus, 4899, 4914, revised); // Same direct-map slots, different coordinates.
            equalBits(full.continuousBedrockElevationM(), height(bus, 99, 114, revised),
                    "Cache replacement and bus switching must preserve exact geometry");
            equalBits(full.continuousBedrockElevationM(), height(bus, 99, 114, revised),
                    "Repeated terrain query must be deterministic");
        }
    }

    private static void verifySculptedMountainProfile() {
        var fields = new CountingFields(170.0, 37.0, 30.0, 55.0, 40.0, 0.0, 0.1, 3100.0);
        double[] nucleus = nucleusLocation(0, 0);
        int summitX = (int) Math.round(nucleus[0]);
        int summitZ = (int) Math.round(nucleus[1]);
        for (int radius : new int[]{0, 24, 80, 224, 420, 560, 640, 700}) {
            int x = summitX + radius;
            double legacy = height(fields, x, summitZ, true);
            var full = TectonicSkeletonExtractor.evaluatePoint(fields, x, summitZ, Geometry.SCULPTED);
            equalBits(full.continuousBedrockElevationM(), height(fields, x, summitZ, Geometry.SCULPTED),
                    "The sculpted slope stencil must match the published bedrock");
            equalBits(legacy, height(fields, x, summitZ, true), "Cache must not mix sculpted and legacy nuclei");
        }

        double v2Peak = height(fields, summitX, summitZ, Geometry.REVISED);
        double v2At80 = height(fields, summitX + 80, summitZ, Geometry.REVISED);
        double v4Peak = height(fields, summitX, summitZ, Geometry.SCULPTED);
        double v4At80 = height(fields, summitX + 80, summitZ, Geometry.SCULPTED);
        double v4At224 = height(fields, summitX + 224, summitZ, Geometry.SCULPTED);
        double drop80v2 = v2Peak - v2At80;
        double drop80v4 = v4Peak - v4At80;
        double drop224v4 = v4Peak - v4At224;
        System.out.printf(Locale.ROOT,
                "[V6-SCULPTED-CROWN] v2_drop80=%.1f v4_drop80=%.1f v4_drop224=%.1f%n",
                drop80v2, drop80v4, drop224v4);
        check(drop80v4 > 0.0 && drop80v4 < drop80v2,
                "Format 4 should broaden the near-summit shoulder without flattening the apex");
        check(drop224v4 >= 40.0 && drop224v4 <= 500.0,
                "Format-4 summit should retain substantial but non-spire relief at 224m");
        check(Geometry.forWorld(productionFields(73L, 4).identity()) == Geometry.SCULPTED,
                "Format 4 must keep the original valley");
        check(Geometry.forWorld(productionFields(73L, 5).identity()) == Geometry.VALLEY,
                "Format 5 must select the valley facets");
        check(Geometry.forWorld(productionFields(73L, 6).identity()) == Geometry.DIVERSE,
                "Format 6 must select the continuous diverse alpine geometry");
    }

    private static void verifyCausalCrownGeometry() {
        var cap = new CountingFields(179.0, 37.0, 9.0, 64.0, -24.0, 0.0, 0.1, 3650.0);
        var monolith = new CountingFields(234.0, 41.0, 29.0, 78.0, 40.0, 0.0, 0.1, 3100.0);
        var stocky = new CountingFields(88.0, 30.0, 29.0, 62.0, 40.0, 0.0, 0.1, 3100.0);
        var asymmetric = new CountingFields(169.0, 36.0, 29.0, 55.0, 40.0, 18.0, 0.80, 2800.0);
        var symmetric = new CountingFields(169.0, 36.0, 29.0, 55.0, 40.0, 0.0, 0.1, 3100.0);
        checkCrownStyle(cap, SummitStyle.BROAD_CAP);
        checkCrownStyle(monolith, SummitStyle.NARROW_MONOLITH);
        checkCrownStyle(stocky, SummitStyle.STOCKY_POLYHEDRAL);
        checkCrownStyle(asymmetric, SummitStyle.ASYMMETRIC);
        checkCrownStyle(symmetric, SummitStyle.SYMMETRIC);

        double capDrop = shoulderDrop(cap);
        double monolithDrop = shoulderDrop(monolith);
        double stockyDrop = shoulderDrop(stocky);
        check(monolithDrop > stockyDrop + 45.0 && stockyDrop > capDrop + 45.0,
                "Narrow, stocky and broad summits need visibly different shoulder drops, got "
                        + monolithDrop + "/" + stockyDrop + "/" + capDrop);

        var center = TectonicSkeletonExtractor.evaluatePoint(asymmetric, 0, 0, true).skeleton();
        int x = (int) Math.round(center.primarySummitX());
        int z = (int) Math.round(center.primarySummitZ());
        // Stay outside the compact cirque hollow so its incision cannot mask opposing crown widths.
        double shoulderContrast = height(asymmetric, x + 160, z, true) - height(asymmetric, x - 160, z, true);
        check(shoulderContrast > 30.0, "Wind-driven incision needs a visibly steeper flank, got " + shoulderContrast);
    }

    private static void checkCrownStyle(FoundationFieldBus fields, SummitStyle expected) {
        var sample = TectonicSkeletonExtractor.evaluatePoint(fields, 0, 0, true);
        check(sample.summitStyle() == expected, "Expected crown style " + expected + ", got " + sample.summitStyle());
    }

    private static void verifyDiverseCirqueMorphology() {
        var fields = new CountingFields(170.0, 37.0, 30.0, 55.0, 40.0, 0.0, 0.1, 3100.0);
        var summit = nucleusLocation(0, 0);
        int summitX = (int) Math.round(summit[0]);
        int summitZ = (int) Math.round(summit[1]);
        var center = TectonicSkeletonExtractor.evaluatePoint(fields, summitX, summitZ, Geometry.DIVERSE);
        check(center.skeleton().cirqueOpeningCount() >= 1 && center.skeleton().cirqueOpeningCount() <= 5,
                "A glaciated summit has a physically bounded number of cirque openings");
        check(center.skeleton().cirqueOuterReachM() >= 300.0 && center.skeleton().cirqueOuterReachM() <= 385.0,
                "Glaciated cirques must extend beyond the former 154m kernel");
        check(center.skeleton().cirqueElongation() > 1.25,
                "Cirque planforms need a continuous elongation control");

        int outerBasinSamples = 0;
        double maxOverdeepening = 0.0;
        double minSectorReach = Double.POSITIVE_INFINITY;
        double maxSectorReach = Double.NEGATIVE_INFINITY;
        double minSectorDepth = Double.POSITIVE_INFINITY;
        double maxSectorDepth = Double.NEGATIVE_INFINITY;
        double minAt300 = 1.0;
        double maxAt300 = 0.0;
        for (int radius : new int[]{240, 300, 360}) {
            for (int direction = 0; direction < 72; direction++) {
                double angle = direction * Math.PI / 36.0;
                int x = summitX + (int) Math.round(radius * Math.cos(angle));
                int z = summitZ + (int) Math.round(radius * Math.sin(angle));
                var profile = TectonicSkeletonExtractor.sampleAt(fields, x, z, Geometry.DIVERSE);
                double affinity = profile.cirqueBowlAffinity();
                if (affinity >= 0.16) outerBasinSamples++;
                if (affinity >= 0.16) maxOverdeepening = Math.max(maxOverdeepening, profile.cirqueOverdeepeningM());
                if (radius == 300 && affinity >= 0.25) {
                    minSectorReach = Math.min(minSectorReach, profile.cirqueOuterReachM());
                    maxSectorReach = Math.max(maxSectorReach, profile.cirqueOuterReachM());
                    minSectorDepth = Math.min(minSectorDepth, profile.cirqueOverdeepeningM());
                    maxSectorDepth = Math.max(maxSectorDepth, profile.cirqueOverdeepeningM());
                }
                if (radius == 300) {
                    minAt300 = Math.min(minAt300, affinity);
                    maxAt300 = Math.max(maxAt300, affinity);
                }
            }
        }
        System.out.printf(Locale.ROOT,
                "[V6-CIRQUE-PROFILE] outer=%d max300=%.3f min300=%.3f depth=%.1f openings=%d reach=%.1f elongation=%.2f%n",
                outerBasinSamples, maxAt300, minAt300, maxOverdeepening,
                center.skeleton().cirqueOpeningCount(), center.skeleton().cirqueOuterReachM(),
                center.skeleton().cirqueElongation());
        check(outerBasinSamples >= 28,
                "Elongated cirque hollows must remain visible hundreds of metres from the summit");
        check(maxOverdeepening >= 18.0,
                "Overdeepening depth must be carried by the local cirque geometry");
        check(maxAt300 - minAt300 >= 0.24,
                "The extended cirque basin must remain strongly asymmetric, not become a circular ring");
        check(maxSectorReach - minSectorReach >= 10.0 && maxSectorDepth - minSectorDepth >= 4.0,
                "Different cirques on one mountain must have distinct reach and excavation depth");

        var facetCounts = new java.util.HashSet<Integer>();
        var openingCounts = new java.util.HashSet<Integer>();
        double minReach = Double.POSITIVE_INFINITY;
        double maxReach = Double.NEGATIVE_INFINITY;
        double firstAxis = Double.NaN;
        double maxAxisDifference = 0.0;
        for (int cellZ = -3; cellZ <= 3; cellZ++) {
            for (int cellX = -3; cellX <= 3; cellX++) {
                double[] location = nucleusLocation(cellX, cellZ);
                var sample = TectonicSkeletonExtractor.evaluatePoint(fields,
                        (int) Math.round(location[0]), (int) Math.round(location[1]), Geometry.DIVERSE).skeleton();
                facetCounts.add(sample.multiCirqueFacetCount());
                openingCounts.add(sample.cirqueOpeningCount());
                minReach = Math.min(minReach, sample.cirqueOuterReachM());
                maxReach = Math.max(maxReach, sample.cirqueOuterReachM());
                if (!Double.isFinite(firstAxis)) firstAxis = sample.cirqueOpeningAzimuthRad();
                double axisDifference = Math.atan2(Math.sin(sample.cirqueOpeningAzimuthRad() - firstAxis),
                        Math.cos(sample.cirqueOpeningAzimuthRad() - firstAxis));
                maxAxisDifference = Math.max(maxAxisDifference, Math.abs(axisDifference));
            }
        }
        check(facetCounts.size() >= 3 && openingCounts.size() >= 2,
                "Nearby peaks must not repeat the same facet and cirque counts");
        check(facetCounts.stream().min(Integer::compareTo).orElseThrow() <= 4
                        && facetCounts.stream().max(Integer::compareTo).orElseThrow() >= 6,
                "One massif should include both narrow multi-face horns and more broadly divided summits: "
                        + facetCounts);
        check(maxReach - minReach >= 20.0 && maxAxisDifference >= 0.30,
                "Nearby cirques need meaningfully different scale and structural orientation");
        check(TectonicSkeletonExtractor.sampleAt(fields, summitX + 300, summitZ, Geometry.VALLEY)
                        .cirqueOuterReachM() == 154.0,
                "Format 5 retains the archived compact cirque support");
        System.out.printf(Locale.ROOT,
                "[V6-DIVERSE-CIRQUES] outer_samples=%d facet_counts=%s openings=%s peak_reach=%.1f..%.1fm sector_reach=%.1f..%.1fm sector_depth=%.1f..%.1fm axis_spread=%.2frad%n",
                outerBasinSamples, facetCounts, openingCounts, minReach, maxReach,
                minSectorReach, maxSectorReach, minSectorDepth, maxSectorDepth, maxAxisDifference);
    }

    private static void verifyStructuralCrownErosion() {
        var formatSix = productionFields(73L, V6WorldIdentity.DIVERSE_ALPINE_GEOMETRY_VERSION);
        var formatSeven = productionFields(73L, V6WorldIdentity.STRUCTURAL_CROWN_EROSION_VERSION);
        var anchor = TectonicSkeletonExtractor.evaluatePoint(formatSix, 0, 0, Geometry.DIVERSE).skeleton();
        int summitX = (int) Math.round(anchor.primarySummitX());
        int summitZ = (int) Math.round(anchor.primarySummitZ());
        int visiblyChangedSamples = 0;
        double maximumChangeM = 0.0;
        for (int radius : new int[]{72, 112, 152, 192, 232}) {
            for (int direction = 0; direction < 36; direction++) {
                double angle = direction * Math.PI / 18.0;
                int x = summitX + (int) Math.round(radius * Math.cos(angle));
                int z = summitZ + (int) Math.round(radius * Math.sin(angle));
                double archived = height(formatSix, x, z, Geometry.DIVERSE);
                double eroded = height(formatSeven, x, z, Geometry.STRUCTURAL);
                double change = Math.abs(eroded - archived);
                check(Double.isFinite(eroded), "Structural crown erosion must remain finite");
                if (change >= 2.0) visiblyChangedSamples++;
                maximumChangeM = Math.max(maximumChangeM, change);
                equalBits(eroded, height(formatSeven, x, z, Geometry.STRUCTURAL),
                        "Structural crown erosion must remain deterministic");
            }
        }
        check(visiblyChangedSamples >= 24 && maximumChangeM >= 5.0,
                "Format 7 must break radial crown terraces with visible, localized fracture relief: changed="
                        + visiblyChangedSamples + " max=" + maximumChangeM);
        for (int direction = 0; direction < 36; direction++) {
            double angle = direction * Math.PI / 18.0;
            int x = summitX + (int) Math.round(144 * Math.cos(angle));
            int z = summitZ + (int) Math.round(144 * Math.sin(angle));
            double center = height(formatSeven, x, z, Geometry.STRUCTURAL);
            double east = height(formatSeven, x + 1, z, Geometry.STRUCTURAL);
            check(Math.abs(center - east) <= 30.0,
                    "Joint-controlled crown relief must remain locally continuous");
        }
        System.out.printf(Locale.ROOT,
                "[V6-STRUCTURAL-CROWN] changed_samples=%d max_change=%.1fm summit=%d,%d%n",
                visiblyChangedSamples, maximumChangeM, summitX, summitZ);
    }

    private static void verifyFormatSixMainBatchSeamFixture() {
        var module = new com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule();
        var registry = new V6ModuleRegistry().register(module);
        var identity = new com.geolab.worldgen.v6.core.V6ClimateDraftSpec("DESIGNATED_SYSTEM", module.moduleId(),
                "Do", 46.5, "Im-A", "f", "ELEVATED_ALPINE_PLATEAU").resolveIdentity(51_338L, registry);
        var preTile = com.geolab.worldgen.v6.prebatch.V6PreChecker.generateAndVerifyTile(identity, registry, -1, -1);
        var domain = com.geolab.worldgen.v6.mainbatch.V6MainGenerator.generateDomainCandidate(
                identity, registry, preTile, -2, -2, 1);
        var northNode = domain.witnessColumnAtNode(21 * com.geolab.worldgen.v6.mainbatch.FrozenSituationDomain.GRID_DIM + 16);
        var southNode = domain.witnessColumnAtNode(22 * com.geolab.worldgen.v6.mainbatch.FrozenSituationDomain.GRID_DIM + 16);
        var audit = com.geolab.worldgen.v6.mainbatch.V6MainChecker.auditDomain(domain, 1);
        check(audit.passed(), "Format 6 must pass the known alpine outlet seam fixture: " + audit.violations());
        check(Math.abs(northNode.bedrockTopY() - southNode.bedrockTopY()) <= 260,
                "The extended cirque must not mask the down-valley outlet incision");
    }

    private static void verifyRidgeFlanksAndColSaddle() {
        var lowDip = new CountingFields(169.0, 36.0, 22.0, 55.0, 40.0, 0.0, 0.9, 3100.0);
        var highDip = new CountingFields(169.0, 36.0, 50.0, 55.0, 40.0, 0.0, 0.9, 3100.0);
        double[] a = nucleusLocation(0, 1);
        double[] b = nucleusLocation(1, 1);
        double vx = b[0] - a[0];
        double vz = b[1] - a[1];
        double length = Math.hypot(vx, vz);
        double nx = -vz / length;
        double nz = vx / length;
        double mx = 0.5 * (a[0] + b[0]);
        double mz = 0.5 * (a[1] + b[1]);
        double lowPositive = heightAt(lowDip, mx + 65 * nx, mz + 65 * nz);
        double lowNegative = heightAt(lowDip, mx - 65 * nx, mz - 65 * nz);
        double highPositive = heightAt(highDip, mx + 65 * nx, mz + 65 * nz);
        double highNegative = heightAt(highDip, mx - 65 * nx, mz - 65 * nz);
        check(Math.abs(lowPositive - lowNegative) < 6.0, "Low-dip fixture needs nearly symmetric ridge flanks");
        check((lowPositive - lowNegative) - (highPositive - highNegative) > 30.0,
                "Thrust and tilted bedding must visibly steepen one structural ridge flank");
        check(Math.abs(highNegative - lowNegative) < 5.0,
                "A structural steep flank should preserve the opposing broad flank");

        int saddle = V6WorldIdentity.toWorldY(heightAt(highDip, mx, mz));
        int quarter = V6WorldIdentity.toWorldY(heightAt(highDip, a[0] + 0.25 * vx, a[1] + 0.25 * vz));
        int threeQuarter = V6WorldIdentity.toWorldY(heightAt(highDip, a[0] + 0.75 * vx, a[1] + 0.75 * vz));
        int positiveValley = V6WorldIdentity.toWorldY(heightAt(highDip, mx + 170 * nx, mz + 170 * nz));
        int negativeValley = V6WorldIdentity.toWorldY(heightAt(highDip, mx - 170 * nx, mz - 170 * nz));
        check(Math.min(quarter, threeQuarter) >= saddle + 100,
                "A col saddle must be a genuine low pass along the ridge axis");
        check(saddle >= Math.max(positiveValley, negativeValley) + 300,
                "A col saddle must remain above both cross-ridge valley approaches");
    }

    private static double[] nucleusLocation(int cellX, int cellZ) {
        long first = V6DeterministicHash.hashCoords(73L ^ 0x9E37_A191L, cellX, cellZ);
        long second = V6DeterministicHash.mix64(first ^ 0x55AA_CC33L);
        return new double[]{
                (cellX + 0.26 + 0.48 * V6DeterministicHash.unitDouble(first)) * 600.0,
                (cellZ + 0.26 + 0.48 * V6DeterministicHash.unitDouble(second)) * 600.0
        };
    }

    private static double heightAt(FoundationFieldBus fields, double x, double z) {
        return height(fields, (int) Math.round(x), (int) Math.round(z), true);
    }

    private static double shoulderDrop(FoundationFieldBus fields) {
        var center = TectonicSkeletonExtractor.evaluatePoint(fields, 0, 0, true).skeleton();
        int x = (int) Math.round(center.primarySummitX());
        int z = (int) Math.round(center.primarySummitZ());
        double shoulders = height(fields, x + 75, z, true) + height(fields, x - 75, z, true)
                + height(fields, x, z + 75, true) + height(fields, x, z - 75, true);
        return height(fields, x, z, true) - shoulders / 4.0;
    }

    private static void verifyBedrockTroughAndRiegelGeometry() {
        var soft = new CountingFields(88.0, 36.0, 29.0, 55.0, 40.0, 0.0, 0.1, 3100.0);
        var hard = new CountingFields(234.0, 36.0, 29.0, 55.0, 40.0, 0.0, 0.1, 3100.0);
        // Cross-section through the midpoint of two opposed glacial massifs for fixture seed 73.
        int[][] section = {{1203, -1604}, {1223, -1603}, {1243, -1603}, {1263, -1602}, {1283, -1602}};
        int[] softBed = new int[section.length];
        int[] hardBed = new int[section.length];
        for (int i = 0; i < section.length; i++) {
            softBed[i] = V6WorldIdentity.toWorldY(height(soft, section[i][0], section[i][1], true));
            hardBed[i] = V6WorldIdentity.toWorldY(height(hard, section[i][0], section[i][1], true));
        }
        check(softBed[2] < softBed[1] && softBed[2] < softBed[3], "U trough needs an excavated central bed");
        int innerRise = (softBed[1] + softBed[3]) / 2 - softBed[2];
        int outerRise = (softBed[0] + softBed[4]) / 2 - softBed[2];
        int hardOuterRise = (hardBed[0] + hardBed[4]) / 2 - hardBed[2];
        check(innerRise > 0 && outerRise >= innerRise * 2.0,
                "U cross-section must flatten toward its axis, got inner/outer=" + innerRise + "/" + outerRise);
        check(hardOuterRise >= outerRise + 10,
                "Resistant valley walls must be visibly steeper in actual rounded bedrock, got "
                        + hardOuterRise + "/" + outerRise);

        var contactRock = new CountingFields(234.0, 36.0, 29.0, 55.0, 40.0, 0.0, 0.1, 3100.0, 190.0);
        int background = V6WorldIdentity.toWorldY(height(hard, -592, -800, true));
        int rockSill = V6WorldIdentity.toWorldY(height(contactRock, -592, -800, true));
        check(rockSill - background >= 30 && rockSill - background <= 40,
                "A resistant contact must produce an actual bounded rock sill, got " + (rockSill - background));

        // Follow the local valley axis through two contact rims and their intervening bedrock basin.
        var repeatedContacts = new CountingFields(234.0, 36.0, 29.0, 55.0, 40.0, 0.0, 0.1, 3100.0) {
            @Override public MagmaIntrusionSample magmaAt(int x, int z) {
                double alongValley = (x + 592) * 0.196900 + (z + 800) * 0.980424;
                double distance = 190.0 + 80.0 * Math.cos(Math.PI * alongValley / 100.0);
                return new MagmaIntrusionSample(0.25, 0.0, 0.0, distance);
            }
        };
        int upstreamRim = V6WorldIdentity.toWorldY(height(repeatedContacts, -604, -859, true));
        int basin = V6WorldIdentity.toWorldY(height(repeatedContacts, -590, -790, true));
        int downstreamRim = V6WorldIdentity.toWorldY(height(repeatedContacts, -584, -761, true));
        check(Math.min(upstreamRim, downstreamRim) >= basin + 15,
                "Repeated resistant contact rims must enclose a real bedrock basin along the valley axis");
        for (int[] rim : new int[][]{{-604, -859}, {-584, -761}}) {
            int raised = V6WorldIdentity.toWorldY(height(repeatedContacts, rim[0], rim[1], true));
            int unmodified = V6WorldIdentity.toWorldY(height(hard, rim[0], rim[1], true));
            check(raised - unmodified >= 35 && raised - unmodified <= 40,
                    "Each contact rim must raise the actual valley bed without an unbounded dam");
        }
    }

    private static void verifyVisibleReliefAcrossProductionFields() {
        long[] seeds = {0L, 73L, 50_001L, 51_338L, 52_675L, 54_012L, 424_242L, Long.MIN_VALUE};
        EnumSet<SummitStyle> styles = EnumSet.noneOf(SummitStyle.class);
        double minObservedRelief = Double.POSITIVE_INFINITY;
        for (long seed : seeds) {
            var fields = productionFields(seed, V6WorldIdentity.FORMAT_VERSION);
            double lowest = Double.POSITIVE_INFINITY;
            double highest = Double.NEGATIVE_INFINITY;
            for (int z = -576; z <= 576; z += 32) {
                for (int x = -576; x <= 576; x += 32) {
                    double elevation = height(fields, x, z, Geometry.DIVERSE);
                    lowest = Math.min(lowest, elevation);
                    highest = Math.max(highest, elevation);
                    if (x % 192 == 0 && z % 192 == 0) {
                        styles.add(TectonicSkeletonExtractor.evaluatePoint(fields, x, z, Geometry.DIVERSE).summitStyle());
                    }
                }
            }
            double relief = highest - lowest;
            minObservedRelief = Math.min(minObservedRelief, relief);
            check(relief >= 575.0, "Insufficient alpine relief within 576m of (0,0), seed=" + seed + ": " + relief);
        }
        check(styles.size() >= 3, "Expected multiple locally visible crown shapes in production fields: " + styles);
        System.out.printf(Locale.ROOT, "[V6] Minimum 1152m sample-window relief across %d seeds: %.1fm; crown styles=%s%n",
                seeds.length, minObservedRelief, styles);
    }

    private static void verifyHangingBenchIceSupplyResponse() {
        var multipleHeadwaters = new CountingFields(169.0, 36.0, 29.0, 55.0, 40.0, 0.0, 0.1, 3100.0);
        var singleHeadwater = new CountingFields(169.0, 36.0, 29.0, 55.0, 40.0, 0.0, 0.1, 3100.0) {
            @Override public double localElaElevationM(int x, int z) {
                return x == 837 && z == -386 ? 3100.0 : 6000.0;
            }
        };
        var confluence = TectonicSkeletonExtractor.evaluatePoint(multipleHeadwaters, 620, -20, true);
        var isolated = TectonicSkeletonExtractor.evaluatePoint(singleHeadwater, 620, -20, true);
        check(confluence.skeleton().hangingDropM() > 30.0 && confluence.skeleton().hangingDropM() <= 80.0,
                "Multiple ice-producing headwaters must support a bounded hanging-tributary height difference");
        equalBits(0.0, isolated.skeleton().hangingDropM(),
                "A single contributing headwater has no tributary/main-stream erosion contrast");
        check(V6WorldIdentity.toWorldY(confluence.continuousBedrockElevationM())
                        >= V6WorldIdentity.toWorldY(isolated.continuousBedrockElevationM()) + 25,
                "The hanging-tributary response must raise actual bedrock at the bench fixture");
    }

    private static long snapshot(boolean revised) {
        var fields = productionFields(73L, revised ? 2 : 1);
        long blockElevationHash = 0L;
        for (int z = -1200; z <= 1200; z += 37) {
            for (int x = -1200; x <= 1200; x += 37) {
                blockElevationHash = 31L * blockElevationHash + V6WorldIdentity.toWorldY(height(fields, x, z, revised));
            }
        }
        return blockElevationHash;
    }

    private static void verifyOriginalTerrainSnapshot() {
        long blockElevationHash = snapshot(false);
        check(snapshot(true) == 0x7fad_6584_7605_6523L, "Revised bedrock differs from the v6.3 archive");
        // Rounded block elevations from the original pre-change V6 jar, independent of platform-specific math ulps.
        check(blockElevationHash == 0xEB7C_46A9_EBC7_DDCFL,
                "Original V6 terrain snapshot changed: " + Long.toUnsignedString(blockElevationHash, 16));
    }

    private static void verifyNodeScaleContinuityAcrossProductionFields() {
        long[] seeds = {0L, 73L, 50_001L, 51_338L, 52_675L, 54_012L, 424_242L, Long.MIN_VALUE};
        for (long seed : seeds) {
            var fields = productionFields(seed, V6WorldIdentity.FORMAT_VERSION);
            for (int z = -1216; z <= 1216; z += 32) {
                for (int x = -1216; x <= 1216; x += 32) {
                    int bed = V6WorldIdentity.toWorldY(height(fields, x, z, Geometry.DIVERSE));
                    int east = V6WorldIdentity.toWorldY(height(fields, x + 32, z, Geometry.DIVERSE));
                    int south = V6WorldIdentity.toWorldY(height(fields, x, z + 32, Geometry.DIVERSE));
                    check(Math.abs(bed - east) <= 260 && Math.abs(bed - south) <= 260,
                            "MainChecker-scale bedrock continuity failed for seed=" + seed + " at " + x + "/" + z
                                    + ": east=" + (east - bed) + ", south=" + (south - bed));
                }
            }
        }
    }

    private static void verifyContinuityAcrossWorldGridBoundaries() {
        var fields = productionFields(81L, V6WorldIdentity.FORMAT_VERSION);
        int[] boundaries = {-2048, -600, -512, 0, 512, 600, 2048};
        for (int boundary : boundaries) {
            for (int offset = -900; offset <= 900; offset += 23) {
                double xStep = height(fields, boundary, offset, Geometry.DIVERSE) - height(fields, boundary - 1, offset, Geometry.DIVERSE);
                double zStep = height(fields, offset, boundary, Geometry.DIVERSE) - height(fields, offset, boundary - 1, Geometry.DIVERSE);
                check(Math.abs(xStep) <= 12.0 && Math.abs(zStep) <= 12.0,
                        "Unexpected one-metre boundary step at " + boundary + "/" + offset + ": " + xStep + "/" + zStep);
            }
        }
    }

    private static V6GeophysicalFieldSampler productionFields(long seed, int version) {
        var identity = new V6WorldIdentity(
                version, V6WorldIdentity.ARCHITECTURE_MAJOR,
                V6WorldIdentity.ScopeMode.DESIGNATED_SYSTEM, V6WorldIdentity.GLACIATED_ALPINE_ID,
                seed, -2048, 8192, -1024, 90_000, 42.5, 42_500,
                V6DeterministicHash.mix64(seed ^ 0x5636_504C_414E_4554L), "Dc", "Im-C", "w",
                "DEEPLY_INCISED_RANGE", 726, 3556, "test");
        var envelope = new CausalDomainEnvelope(
                V6WorldIdentity.GLACIATED_ALPINE_ID, "Dc", 48.0, 62.0,
                2050.0, 3320.0, 1750.0, 4580.0, 3520.0, true);
        return new V6GeophysicalFieldSampler(identity, envelope, 0);
    }

    private static double height(FoundationFieldBus fields, int x, int z, boolean revised) {
        return TectonicSkeletonExtractor.evaluateBedrockElevationOnly(fields, x, z, revised);
    }

    private static double height(FoundationFieldBus fields, int x, int z, Geometry geometry) {
        return TectonicSkeletonExtractor.evaluateBedrockElevationOnly(fields, x, z, geometry);
    }

    private static void equalBits(double expected, double actual, String message) {
        check(Double.doubleToLongBits(expected) == Double.doubleToLongBits(actual),
                message + ": " + expected + " != " + actual);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static class CountingFields implements FoundationFieldBus {
        private final Lithology3DSample rock;
        private final TectonicStressSample stress;
        private final PlanetaryClimateSample climate;
        private final double ela;
        private final double contactDistance;
        private int lithologyQueries;

        CountingFields(
                double strength, double friction, double beddingDip, double jointDip,
                double moisture, double wind, double thrust, double ela
        ) {
            this(strength, friction, beddingDip, jointDip, moisture, wind, thrust, ela, 500.0);
        }

        CountingFields(
                double strength, double friction, double beddingDip, double jointDip,
                double moisture, double wind, double thrust, double ela, double contactDistance
        ) {
            this.rock = new Lithology3DSample(ScientificRockType.GNEISS, strength, friction, -15.0,
                    beddingDip, 0.55, false);
            this.stress = new TectonicStressSample(0.0, 0.55, thrust, 0.2, 0.55, jointDip);
            this.climate = new PlanetaryClimateSample(42.5, 13.0, 10.0, moisture, 1200.0,
                    wind, 0.0, 0.006, ela, "Dc", "Im-C", "w");
            this.ela = ela;
            this.contactDistance = contactDistance;
        }

        @Override public long worldSeed() { return 73L; }
        @Override public CrustSample crustAt(int x, int z) { return new CrustSample(55.0, 2700.0, 0.0, 0.0); }
        @Override public TectonicStressSample stressAt(int x, int z) { return stress; }
        @Override public MagmaIntrusionSample magmaAt(int x, int z) { return new MagmaIntrusionSample(0.25, 0.0, 0.0, contactDistance); }
        @Override public GeothermalSample geothermalAt(int x, int z) { return new GeothermalSample(60.0, false); }
        @Override public Lithology3DSample lithologyAt(int x, int elevation, int z) {
            lithologyQueries++;
            return rock;
        }
        @Override public PlanetaryClimateSample climateAt(int x, int z) { return climate; }
        @Override public double localElaElevationM(int x, int z) { return ela; }
    }
}
