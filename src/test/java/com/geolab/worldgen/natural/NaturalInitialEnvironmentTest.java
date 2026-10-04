package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.metre.MetreRegionalEnvironment;
import com.geolab.worldgen.natural.GlobalNaturalHistory.NodeKey;
import com.geolab.worldgen.natural.NaturalInitialEnvironment.Parameters;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Initial geological proposal tests; no marine reservoir or water approval. */
public final class NaturalInitialEnvironmentTest {
    private static final long SEED = 440088799599254137L;
    private static int checks;
    private record Coordinate(double x, double z) {}

    public static void main(String[] args) throws Exception {
        frozenIdentityAndValidation();
        independentProvinceReference();
        unchangedRockClimateAndRandomStreams();
        coordinateOrderAndConcurrency();
        analyticContinuityAndScale();
        globalPhysicalSourceAdapter();
        actualSeededTopographicEvidence();
        System.out.println("NATURAL_INITIAL_ENVIRONMENT_TEST_OK checks=" + checks
                + " uncalibrated_proposal=true marine_connectivity_solved=false water_published=false");
    }

    private static void frozenIdentityAndValidation() {
        var proposal = Parameters.proposal();
        var a = new NaturalInitialEnvironment(SEED);
        var b = new NaturalInitialEnvironment(SEED, proposal);
        check(a.parameters().equals(proposal) && a.fingerprint().equals(b.fingerprint()), "immutable proposal parameters have one canonical source identity");
        check(a.fingerprint().equals("80e07dc474d2e4996401a0126123d873943b01c256800c02aa0468a3f4e79c5e")
                && proposal.fingerprint().equals("6239f3fa6f68d00ede172c2db6ab68b089fbe7cdbfffb870a7302e51f21d8098"),
                "versioned geological proposal and parameters retain their frozen golden identities");
        check(!a.fingerprint().equals(new NaturalInitialEnvironment(SEED + 1).fingerprint()), "geological seed is fingerprinted");
        check(!a.fingerprint().equals(a.inheritedHostFingerprint()), "new signed environment never masquerades as the old mountain host");
        check(a.inheritedHostFingerprint().equals(new NaturalTerrainField(SEED, true).fingerprint()), "old host version and identity remain unchanged");
        check(a.limitation().contains("Uncalibrated") && a.limitation().contains("no tectonic history"), "proposal never claims calibration or executed tectonics");
        check(NaturalInitialEnvironment.SEA_LEVEL_Y_METRES == -1024 && NaturalInitialEnvironment.METRES_PER_BLOCK == 1, "approved sea datum and native metre scale retained");
        for (int changed = 0; changed < 12; changed++) {
            double[] values = {65_536, 16_384, .15, 16_384, .30, .46, .60, .78, -400, -50, -10, 300};
            values[changed] += changed == 2 ? .01 : changed >= 4 && changed <= 7 ? .01 : changed <= 3 ? 1024 : 1;
            var p = parameters(values);
            var alternative = new NaturalInitialEnvironment(SEED, p);
            check(!alternative.fingerprint().equals(a.fingerprint()) && !p.fingerprint().equals(proposal.fingerprint()), "every geological parameter is frozen into identity");
            check(alternative.inheritedHostFingerprint().equals(a.inheritedHostFingerprint()), "changing geology cannot reseed inherited material or climate");
        }
        rejects(() -> new Parameters(16, 16_384, .15, 16_384, .30, .46, .60, .78, -400, -50, -10, 300), "metre-scale province templates rejected");
        rejects(() -> new Parameters(65_536, 16_384, .15, 16_384, .30, .65, .60, .78, -400, -50, -10, 300), "overlapping unordered province ramps rejected");
        rejects(() -> new Parameters(65_536, 16_384, .15, 16_384, .30, .46, .60, .78, -477, -50, -10, 300), "abyssal ground below the natural envelope rejected");
        rejects(() -> new Parameters(65_536, 16_384, .15, 16_384, .30, .46, .60, .78, -400, 1, -10, 300), "candidate marine prior remains sub-sea");
        rejects(() -> new Parameters(65_536, 16_384, Double.NaN, 16_384, .30, .46, .60, .78, -400, -50, -10, 300), "nonfinite geological parameters rejected");
        rejects(() -> a.height(Double.NaN, 0), "nonfinite global height address rejected");
        rejects(() -> a.at(Double.POSITIVE_INFINITY, 0), "nonfinite shared fields address rejected");
        rejects(() -> a.sample(0x1.0p53, 0), "one-metre address resolution is not silently lost");
        System.out.println("INITIAL_ENVIRONMENT_IDENTITY fingerprint=" + a.fingerprint() + " parameters=" + proposal.fingerprint()
                + " inherited_host=" + a.inheritedHostFingerprint());
    }

    private static void independentProvinceReference() {
        var environment = new NaturalInitialEnvironment(SEED);
        var inherited = new NaturalTerrainField(SEED, true);
        var p = environment.parameters();
        for (int i = 0; i < 12_000; i++) {
            double x = signedCoordinate(i, 11), z = signedCoordinate(i, 29);
            var sample = environment.sample(x, z);
            double score = (1 - p.detailWeight()) * referenceNoise(SEED, x, z, p.provinceSpacingMetres(), 0x46d7d0c7ddf3aef1L)
                    + p.detailWeight() * referenceNoise(SEED, x, z, p.detailSpacingMetres(), 0x258b1070d7f42347L);
            double low = referenceRamp(score, p.lowlandStart(), p.lowlandFull()), marine = referenceRamp(score, p.marineStart(), p.marineFull());
            double lowY = p.minimumLowlandRelativeMetres() + (p.maximumLowlandRelativeMetres() - p.minimumLowlandRelativeMetres())
                    * referenceNoise(SEED, x, z, p.reliefSpacingMetres(), 0x327803b276eae8bdL);
            double marineY = p.minimumMarineRelativeMetres() + (p.maximumMarineRelativeMetres() - p.minimumMarineRelativeMetres())
                    * referenceNoise(SEED, x, z, p.reliefSpacingMetres(), 0x69d4fcf91630b585L);
            double oldY = inherited.height(x, z) + 1024;
            double expected = -1024 + (1 - low) * oldY + (low - marine) * lowY + marine * marineY;
            close(sample.subsidencePotential(), score, 2e-14, "independent tensor interpolation matches signed province potential");
            close(sample.groundYMetres(), expected, 5e-10, "independent convex elevation proposal matches exactly within rounding");
            check(sample.mountainFraction() >= 0 && sample.lowlandFraction() >= 0 && sample.shallowMarineFraction() >= 0, "ground mixture never extrapolates province priors");
            close(sample.mountainFraction() + sample.lowlandFraction() + sample.shallowMarineFraction(), 1, 2e-15, "province fractions partition one ground input");
            check(sample.groundYMetres() >= TallWorldSpec.NATURAL_MIN_Y && sample.groundYMetres() <= TallWorldSpec.NATURAL_MAX_Y, "signed initial ground remains in natural Y envelope without clamping");
            check(sample.marineRelativeAltitudeMetres() >= -400 && sample.marineRelativeAltitudeMetres() <= -50
                    && sample.lowlandRelativeAltitudeMetres() >= -10 && sample.lowlandRelativeAltitudeMetres() <= 300, "bounded candidate priors keep their explicit relative-datum units");
        }
    }

    private static void unchangedRockClimateAndRandomStreams() {
        var a = new NaturalInitialEnvironment(SEED);
        var b = new NaturalInitialEnvironment(SEED, new Parameters(32_768, 8192, .25, 8192, .30, .46, .60, .78, -300, -25, 0, 250));
        var inherited = new NaturalTerrainField(SEED, true);
        int unchangedMountains = 0, modifiedGround = 0;
        for (int i = 0; i < 1500; i++) {
            double x = signedCoordinate(i, 3), z = signedCoordinate(i, 71);
            var old = inherited.at(x, z); var first = a.at(x, z); var other = b.at(x, z);
            check(withGround(old, first.groundAltitudeMetres()).equals(first), "all rock/ice/climate controls preserve old independent stream values");
            check(withGround(first, other.groundAltitudeMetres()).equals(other), "changing geological priors does not resample material or rainfall");
            var sample = a.sample(x, z);
            if (sample.mountainFraction() == 1) {
                close(a.height(x, z), inherited.height(x, z), 0, "full mountain provinces preserve the inherited C2 ground, not a global shift");
                unchangedMountains++;
            }
            if (a.height(x, z) != inherited.height(x, z)) modifiedGround++;
        }
        check(unchangedMountains > 10 && modifiedGround > 100, "proposal contains both unchanged mountains and genuinely distinct signed provinces");
    }

    private static void coordinateOrderAndConcurrency() throws Exception {
        var environment = new NaturalInitialEnvironment(SEED);
        var coordinates = new ArrayList<Coordinate>();
        for (int z : new int[] {-1025, -513, -1, 0, 511, 512, 1023})
            for (int x : new int[] {-1025, -513, -1, 0, 511, 512, 1023}) coordinates.add(new Coordinate(x, z));
        coordinates.add(new Coordinate(Integer.MIN_VALUE, Integer.MAX_VALUE));
        coordinates.add(new Coordinate(Integer.MAX_VALUE, Integer.MIN_VALUE));
        var expected = coordinates.stream().map(c -> environment.sample(c.x(), c.z())).toList();
        var controls = coordinates.stream().map(c -> environment.at(c.x(), c.z())).toList();
        for (int i = 0; i < 512; i++) environment.at(65_536.0 * i, -131_072.0 * i);
        for (int i = coordinates.size() - 1; i >= 0; i--) {
            var c = coordinates.get(i);
            check(environment.sample(c.x(), c.z()).equals(expected.get(i)) && environment.at(c.x(), c.z()).equals(controls.get(i)), "reverse requests and inherited-cache eviction cannot change metre-coordinate facts");
        }
        var cold = new NaturalInitialEnvironment(SEED);
        Collections.reverse(coordinates);
        for (var coordinate : coordinates) check(cold.sample(coordinate.x(), coordinate.z()).equals(environment.sample(coordinate.x(), coordinate.z())), "cold independent request uses identical signed global addresses");
        check(environment.sample(-0.0, -0.0).equals(environment.sample(0, 0)), "signed zero cannot salt a global province");
        var pool = Executors.newFixedThreadPool(4);
        try {
            var jobs = new ArrayList<java.util.concurrent.Callable<Boolean>>();
            for (int worker = 0; worker < 4; worker++) jobs.add(() -> {
                for (var coordinate : coordinates) if (!cold.at(coordinate.x(), coordinate.z()).equals(environment.at(coordinate.x(), coordinate.z()))) return false;
                return true;
            });
            for (var job : pool.invokeAll(jobs)) check(job.get(), "concurrent shared source reads preserve deterministic physical input");
        } finally {
            pool.shutdown(); check(pool.awaitTermination(10, TimeUnit.SECONDS), "concurrent test workers stopped");
        }
    }

    private static void analyticContinuityAndScale() {
        var environment = new NaturalInitialEnvironment(SEED);
        for (int i = 0; i < 500; i++) {
            double x = signedCoordinate(i, 23), z = signedCoordinate(i, 53), h = .25;
            var gradient = environment.gradient(x, z);
            double dx = (environment.height(x + h, z) - environment.height(x - h, z)) / (2 * h);
            double dz = (environment.height(x, z + h) - environment.height(x, z - h)) / (2 * h);
            close(gradient.x(), dx, 2e-7, "analytic signed-environment x gradient matches independent finite differences");
            close(gradient.z(), dz, 2e-7, "analytic signed-environment z gradient matches independent finite differences");
        }
        for (int spacing : new int[] {16_384, 65_536}) for (int join = -6; join <= 6; join++) {
            double x = (double) join * spacing, z = 1234.125 + join * 71, epsilon = .01;
            double value = environment.height(x, z), left = environment.height(x - epsilon, z), right = environment.height(x + epsilon, z);
            var middleGradient = environment.gradient(x, z); var leftGradient = environment.gradient(x - epsilon, z); var rightGradient = environment.gradient(x + epsilon, z);
            close(left, value - epsilon * middleGradient.x(), 1e-7, "C2 province join has no left height jump");
            close(right, value + epsilon * middleGradient.x(), 1e-7, "C2 province join has no right height jump");
            close(leftGradient.x(), rightGradient.x(), 1e-5, "C2 province join has no gradient discontinuity");
            double leftCurvature = (middleGradient.x() - leftGradient.x()) / epsilon;
            double rightCurvature = (rightGradient.x() - middleGradient.x()) / epsilon;
            close(leftCurvature, rightCurvature, 2e-7, "C2 province join has matching one-sided second derivative");
            double below = environment.height(z, x - epsilon), above = environment.height(z, x + epsilon);
            var zGradient = environment.gradient(z, x);
            var belowGradient = environment.gradient(z, x - epsilon);
            var aboveGradient = environment.gradient(z, x + epsilon);
            close(below, environment.height(z, x) - epsilon * zGradient.z(), 1e-7, "C2 signed z join has no lower height jump");
            close(above, environment.height(z, x) + epsilon * zGradient.z(), 1e-7, "C2 signed z join has no upper height jump");
            close((zGradient.z() - belowGradient.z()) / epsilon, (aboveGradient.z() - zGradient.z()) / epsilon,
                    2e-7, "C2 signed z join has matching one-sided second derivative");
        }
        var p = environment.parameters();
        for (double threshold : new double[] {p.lowlandStart(), p.lowlandFull(), p.marineStart(), p.marineFull()}) {
            Coordinate transition = thresholdCrossing(environment, threshold);
            double x = transition.x(), z = transition.z(), h = .01;
            var middle = environment.gradient(x, z);
            var before = environment.gradient(x - h, z);
            var after = environment.gradient(x + h, z);
            close(environment.height(x + h, z) - environment.height(x - h, z), 2 * h * middle.x(), 1e-7,
                    "province mixture saturation transition has no height jump");
            close(before.x(), after.x(), 1e-5, "province mixture saturation transition has no gradient jump");
            close((middle.x() - before.x()) / h, (after.x() - middle.x()) / h, 2e-7,
                    "province mixture saturation transition retains matching second derivatives");
        }
        double near = 0, distant = 0;
        for (int i = 0; i < 1000; i++) {
            double x = signedCoordinate(i, 5), z = signedCoordinate(i, 37);
            double score = environment.sample(x, z).subsidencePotential();
            near += Math.abs(environment.sample(x + 256, z).subsidencePotential() - score);
            distant += Math.abs(environment.sample(x + 65_536, z).subsidencePotential() - score);
        }
        check(near > 0 && near * 20 < distant, "signed provinces are kilometre-correlated fields, not isolated iid low sites");
        System.out.println("INITIAL_ENVIRONMENT_CORRELATION mean_abs_delta_256m=" + near / 1000 + " mean_abs_delta_65536m=" + distant / 1000);
    }

    private static void globalPhysicalSourceAdapter() {
        var environment = new NaturalInitialEnvironment(SEED);
        var parameters = new SparseLandscapeEvolution.Parameters(.03, 2e-7, .001, .001);
        var source = environment.source(256, parameters, .5);
        check(source.hostFingerprint().equals(environment.fingerprint()) && source.spacingMetres() == 256, "global physical source declares the signed host and exact square-CV spacing");
        for (var key : List.of(new NodeKey(-5, -3), new NodeKey(0, 0), new NodeKey(256, -512))) {
            double x = key.xMetres(256), z = key.zMetres(256); var facts = source.node(key); var control = environment.at(x, z);
            close(facts.bedrockYMetres(), environment.height(x, z), 0, "source samples the real signed initial ground at the canonical cell centre");
            close(facts.rainfallMetresPerYear(), control.precipitationMetresPerSecond() * SparseLandscapeEvolution.SECONDS_PER_YEAR, 0, "source rainfall comes from the same shared climate input");
            check(facts.sedimentBulkThicknessMetres() == 0 && facts.porosity() == 0 && facts.runoffFraction() == .5
                    && facts.parameters().equals(parameters), "bare rock is an explicit full initial proposal, not zero-as-missing forcing");
            check(source.initialStoredWaterCubicMetres(key) == 0, "below-sea threshold never auto-fills a marine reservoir");
        }
        var identity = new NaturalSparseParentPlan.Identity(SEED, NaturalMetrePlanSource.MODEL_ID, "initial-geology-adapter-test", environment.fingerprint(), 0);
        var history = new GlobalNaturalHistory(identity, source, GlobalNaturalHistory.Recipe.production(256));
        check(history.recipe().spacingMetres() == 256 && !history.parentFingerprint().isBlank(), "source compiles into the real global history interface without a synthetic boundary adapter");
        rejects(() -> new GlobalNaturalHistory(identity, source, GlobalNaturalHistory.Recipe.production(128)), "history rejects source scale mismatch");
        rejects(() -> new GlobalNaturalHistory(new NaturalSparseParentPlan.Identity(SEED, NaturalMetrePlanSource.MODEL_ID,
                "old-host", environment.inheritedHostFingerprint(), 0), source, GlobalNaturalHistory.Recipe.production(256)), "signed geological source cannot execute under the legacy host identity");
        check(!source.fingerprint().equals(environment.source(128, parameters, .5).fingerprint())
                && !source.fingerprint().equals(environment.source(256, parameters, .7).fingerprint()), "consumed physical adapter recipe isolates state identity");
        rejects(() -> environment.source(1, parameters, .5), "invalid physical source lattice rejected");
        rejects(() -> environment.source(256, parameters, Double.NaN), "missing runoff cannot become zero");
        rejects(() -> source.node(new NodeKey(Long.MAX_VALUE, 0)), "physical source rejects unresolvable global coordinates");
    }

    private static void actualSeededTopographicEvidence() {
        var environment = new NaturalInitialEnvironment(SEED);
        int side = 257, step = 4096, minimum = -522_240;
        var heights = new double[side * side]; var below = new boolean[side * side]; var visited = new boolean[side * side];
        int subSea = 0, fullMountain = 0, fullMarine = 0, lowland = 0, positiveSinks = 0, closedComponents = 0, largestComponent = 0;
        double minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        Coordinate marinePatch = null, inlandSink = null;
        long start = System.nanoTime();
        var p = environment.parameters();
        double potentialPerAxisBound = 1.875 * ((1 - p.detailWeight()) / p.provinceSpacingMetres() + p.detailWeight() / p.detailSpacingMetres());
        double patchMargin = 2 * 512 * potentialPerAxisBound;
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            int at = z * side + x; double wx = minimum + (double) x * step, wz = minimum + (double) z * step;
            var sample = environment.sample(wx, wz); heights[at] = sample.groundYMetres(); below[at] = sample.belowSeaDatum();
            if (below[at]) subSea++; if (sample.mountainFraction() == 1) fullMountain++;
            if (sample.shallowMarineFraction() == 1) fullMarine++; if (sample.lowlandFraction() == 1) lowland++;
            if (marinePatch == null && sample.subsidencePotential() > p.marineFull() + patchMargin) marinePatch = new Coordinate(wx, wz);
            minY = Math.min(minY, heights[at]); maxY = Math.max(maxY, heights[at]);
        }
        for (int z = 1; z < side - 1; z++) for (int x = 1; x < side - 1; x++) {
            int at = z * side + x;
            if (heights[at] > -1024 && heights[at] < heights[at - 1] && heights[at] < heights[at + 1]
                    && heights[at] < heights[at - side] && heights[at] < heights[at + side]) {
                positiveSinks++;
                if (inlandSink == null) inlandSink = new Coordinate(minimum + (double) x * step, minimum + (double) z * step);
            }
        }
        for (int index = 0; index < below.length; index++) if (below[index] && !visited[index]) {
            var queue = new ArrayDeque<Integer>(); queue.add(index); visited[index] = true; int count = 0; boolean edge = false;
            while (!queue.isEmpty()) {
                int at = queue.removeFirst(), x = at % side, z = at / side; count++;
                edge |= x == 0 || z == 0 || x == side - 1 || z == side - 1;
                for (int other : new int[] {x > 0 ? at - 1 : -1, x < side - 1 ? at + 1 : -1,
                        z > 0 ? at - side : -1, z < side - 1 ? at + side : -1})
                    if (other >= 0 && below[other] && !visited[other]) { visited[other] = true; queue.addLast(other); }
            }
            if (!edge) closedComponents++; largestComponent = Math.max(largestComponent, count);
        }
        check(subSea > 100 && fullMarine > 100 && fullMountain > 100 && lowland > 100, "actual seed has signed marine-capable ground, lowlands and preserved mountain provinces");
        check(largestComponent > 100 && closedComponents > 0 && positiveSinks > 0, "bounded survey distinguishes extended low ground and enclosed/inland basin candidates without filling either");
        check(marinePatch != null && inlandSink != null, "actual seed supplies connected-ground and inland-sink witnesses");
        // The global potential derivative bound certifies this whole 1 km box
        // stays in the full marine-ground prior, without inferring ocean water.
        for (int z = -512; z <= 512; z += 64) for (int x = -512; x <= 512; x += 64) {
            var sample = environment.sample(marinePatch.x() + x, marinePatch.z() + z);
            check(sample.shallowMarineFraction() == 1 && sample.groundYMetres() < -1024,
                    "derivative-bounded connected box is wet-capable ground, not marine occupancy");
        }
        var source = environment.source(4096, new SparseLandscapeEvolution.Parameters(.03, 2e-7, .001, .001), .5);
        var inlandKey = new NodeKey((long) Math.floor(inlandSink.x() / 4096), (long) Math.floor(inlandSink.z() / 4096));
        double inlandY = source.node(inlandKey).surfaceYMetres();
        check(inlandY > -1024 && GlobalNaturalHistory.neighbours(inlandKey).stream()
                .allMatch(neighbour -> source.node(neighbour).surfaceYMetres() > inlandY),
                "actual global source contains a strict inland dry-graph sink above the sea datum");
        check(source.initialStoredWaterCubicMetres(inlandKey) == 0, "surveyed inland basin is not automatically supplied by the sea");
        var marineKey = new NodeKey((long) Math.floor(marinePatch.x() / 4096), (long) Math.floor(marinePatch.z() / 4096));
        check(source.node(marineKey).surfaceYMetres() < -1024 && source.initialStoredWaterCubicMetres(marineKey) == 0,
                "even actual connected below-sea ground receives no fabricated marine inventory");
        var identity = new NaturalSparseParentPlan.Identity(SEED, NaturalMetrePlanSource.MODEL_ID,
                "real-initial-geology-dry-single-step-adapter-test", environment.fingerprint(), 0);
        var oneStep = new GlobalNaturalHistory.Recipe("adapter-test-only-not-production-history", 4096,
                List.of(new GlobalNaturalHistory.Epoch("dry-adapter-probe", 1, 1, true, true)),
                1, .03, 2e-7, 0, 0, 10_000, .2, 1e-9);
        var probe = new GlobalNaturalHistory(identity, source, oneStep).evaluate(List.of(inlandKey),
                new GlobalNaturalHistory.Limits(65_536, 500_000, 262_144, 10_000_000, 65_536, 30_000));
        check(probe.status() == GlobalNaturalHistory.Status.COMPLETE, "actual signed physical source executes a dry one-step adapter probe: "
                + probe.reason() + ": " + probe.detail());
        check(probe.initialNodes().get(inlandKey).bedrockYMetres() == inlandY && probe.finalNodes().containsKey(inlandKey),
                "actual signed host facts reach the executed history without legacy host substitution");
        System.out.println("INITIAL_ENVIRONMENT_EXECUTABLE_ADAPTER status=" + probe.status()
                + " global_nodes=" + probe.work().globalNodes() + " stage_keys=" + probe.work().stageKeys()
                + " logical_work=" + probe.work().logicalWork() + " elapsed_ms=" + probe.work().elapsedMillis()
                + " test_clock_years=1 production_history_test=false marine_process_test=false");
        check(minY >= -1500 && maxY <= 4000 && minY < -1024 && maxY > -424, "actual signed environment retains full approved Y envelope and metre relief");
        System.out.println("INITIAL_ENVIRONMENT_ACTUAL_SEED seed=" + SEED + " samples=" + heights.length + " survey_step_m=" + step
                + " min_y=" + minY + " max_y=" + maxY + " below_sea_samples=" + subSea
                + " full_marine_ground=" + fullMarine + " full_lowland=" + lowland + " full_mountain=" + fullMountain
                + " largest_sampled_low_component=" + largestComponent + " enclosed_sampled_low_components=" + closedComponents
                + " positive_sampled_sinks=" + positiveSinks + " connected_ground_box_centre=" + marinePatch
                + " connected_ground_box_width_m=1024 box_potential=" + environment.sample(marinePatch.x(), marinePatch.z()).subsidencePotential()
                + " box_max_potential_decrease=" + patchMargin + " full_marine_threshold=" + p.marineFull()
                + " inland_sampled_sink=" + inlandSink + " inland_sink_y=" + inlandY
                + " elapsed_ms=" + (System.nanoTime() - start) / 1_000_000
                + " sampled_connectivity_only=true marine_water_authority=false");
    }

    private static Parameters parameters(double[] p) {
        return new Parameters((int) p[0], (int) p[1], p[2], (int) p[3], p[4], p[5], p[6], p[7], p[8], p[9], p[10], p[11]);
    }
    private static Coordinate thresholdCrossing(NaturalInitialEnvironment environment, double threshold) {
        for (double z : new double[] {-271_337.125, 1357.125, 287_971.125}) {
            double left = -1_048_576, leftValue = environment.sample(left, z).subsidencePotential() - threshold;
            for (double right = left + 8192; right <= 1_048_576; right += 8192) {
                double rightValue = environment.sample(right, z).subsidencePotential() - threshold;
                if (leftValue * rightValue < 0) {
                    double lo = left, hi = right;
                    for (int i = 0; i < 50; i++) {
                        double middle = (lo + hi) / 2;
                        double value = environment.sample(middle, z).subsidencePotential() - threshold;
                        if (value * leftValue >= 0) lo = middle; else hi = middle;
                    }
                    return new Coordinate((lo + hi) / 2, z);
                }
                left = right; leftValue = rightValue;
            }
        }
        throw new AssertionError("actual source must cross each tested province mixture threshold");
    }
    private static MetreRegionalEnvironment.Control withGround(MetreRegionalEnvironment.Control c, double height) {
        return new MetreRegionalEnvironment.Control(height, c.rockResistance(), c.jointDensity(), c.jointStrike(), c.permeability(),
                c.lateralContrast(), c.ancientIce(), c.temperatureAtSeaLevelC(), c.lapseCPerMetre(), c.precipitationMetresPerSecond(), c.snowSupply(), c.windAxis());
    }
    private static double signedCoordinate(int i, int salt) { return Math.floorMod(hash(i * 1009L + salt), 1_048_577) - 524_288 + .125; }
    private static double referenceNoise(long seed, double x, double z, int spacing, long stream) {
        long ix = (long) Math.floor(x / spacing), iz = (long) Math.floor(z / spacing);
        double a = x / spacing - ix, b = z / spacing - iz;
        double sx = 6 * Math.pow(a, 5) - 15 * Math.pow(a, 4) + 10 * Math.pow(a, 3);
        double sz = 6 * Math.pow(b, 5) - 15 * Math.pow(b, 4) + 10 * Math.pow(b, 3);
        double total = 0;
        for (int dz = 0; dz < 2; dz++) for (int dx = 0; dx < 2; dx++) {
            long key = hash(seed ^ stream ^ hash(ix + dx + 0x9e3779b97f4a7c15L)
                    ^ Long.rotateLeft(hash(iz + dz + 0x632be59bd9b4e019L), 29));
            double value = (key >>> 11) * 0x1.0p-53;
            total += (dx == 0 ? 1 - sx : sx) * (dz == 0 ? 1 - sz : sz) * value;
        }
        return total;
    }
    private static double referenceRamp(double value, double min, double max) {
        double t = Math.max(0, Math.min(1, (value - min) / (max - min)));
        return 6 * Math.pow(t, 5) - 15 * Math.pow(t, 4) + 10 * Math.pow(t, 3);
    }
    private static long hash(long value) {
        value = (value ^ value >>> 30) * 0xbf58476d1ce4e5b9L;
        value = (value ^ value >>> 27) * 0x94d049bb133111ebL;
        return value ^ value >>> 31;
    }
    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    private static void close(double actual, double expected, double tolerance, String message) {
        check(Math.abs(actual - expected) <= tolerance, message + ": " + actual + " != " + expected);
    }
    private static void rejects(Runnable action, String message) {
        checks++;
        try { action.run(); throw new AssertionError(message); }
        catch (IllegalArgumentException | IllegalStateException expected) { }
    }
}
