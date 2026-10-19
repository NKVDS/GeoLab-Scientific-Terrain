package com.geolab.worldgen.metre;

import com.geolab.worldgen.geology.GeologicalEnvironment;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Exact values, admission, scope ownership and cancellation; not a throughput benchmark. */
public final class PlanningIntegerFieldMemoTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        exactGrid();
        exactGeology();
        exactAlpineHost();
        boundariesAndNestedScopes();
        limits();
        exceptionsAndCancellation();
        concurrentBudget();
        mutableSourceRejected();
        System.out.println("PLANNING_INTEGER_FIELD_MEMO_OK checks=" + checks);
    }

    private static MetreRegionalEnvironment grid(long seed) {
        var controls = new ArrayList<MetreRegionalEnvironment.Control>();
        for (int z = 0; z < 18; z++) for (int x = 0; x < 18; x++)
            controls.add(new MetreRegionalEnvironment.Control(1900 + x * 3.125 + z * 1.25,
                    .35 + x / 64d, .12 + z / 64d, .125 + x / 128d, .6, -.0,
                    .4, -8 + z / 16d, .006, 1e-8 + x * 1e-10, .5, .25 + z / 128d));
        return MetreRegionalEnvironment.freeze(seed, "integer-memo-test/" + seed,
                MetreRegionalEnvironment.Reference.scientific(),
                new MetreRegionalEnvironment.Grid(-128, -128, 18, 18, 16), controls, 128);
    }

    private static void exactGrid() {
        var environment = grid(73);
        var bounds = new StagedMetrePatch.Bounds(-65, -66, 130, 129);
        var budget = new PlanningIntegerFieldMemo.Budget(PlanningIntegerFieldMemo.DOMAIN_BYTES);
        var expected = new ArrayList<MetreRegionalEnvironment.Sample>();
        for (int z = -66; z < 63; z++) for (int x = -65; x < 65; x++) expected.add(environment.sample(x, z));
        String fingerprint = environment.fingerprint();
        var scope = PlanningIntegerFieldMemo.open(environment, bounds, PlanningIntegerFieldMemo.DOMAIN_BYTES, budget);
        try (scope) {
            for (int repeat = 0; repeat < 3; repeat++) {
                int index = 0;
                for (int z = -66; z < 63; z++) for (int x = -65; x < 65; x++)
                    equal(expected.get(index++), environment.sample(x, z));
            }
            var statistics = scope.statistics();
            check(statistics.misses() == 130L * 129 && statistics.hits() == 2L * 130 * 129, "first read only is uncached");
            check(statistics.tiles() == 9, "unaligned bounds use private relative tile coordinates");
            check(fingerprint.equals(environment.fingerprint()), "memo leaves environment identity unchanged");
        }
        check(budget.retained() == 0 && scope.statistics().closed(), "grid scope released");
        scope.close();
        check(budget.retained() == 0, "double close is harmless");
    }

    private static void exactGeology() {
        var bounds = new StagedMetrePatch.Bounds(-8, -8, 17, 17);
        for (long seed = 72; seed < 76; seed++) {
            var fields = new GeologicalEnvironment(seed, null);
            var environment = fields.freeze(seed, bounds, "memo-geology/" + seed);
            var expected = new ArrayList<MetreRegionalEnvironment.Sample>();
            for (int z = -8; z <= 8; z++) for (int x = -8; x <= 8; x++) expected.add(environment.sample(x, z));
            try (var scope = PlanningIntegerFieldMemo.open(environment, bounds)) {
                for (int repeat = 0; repeat < 2; repeat++) {
                    int index = 0;
                    for (int z = -8; z <= 8; z++) for (int x = -8; x <= 8; x++)
                        equal(expected.get(index++), environment.sample(x, z));
                }
                check(scope.statistics().hits() == 289, "all geological integer repeats hit");
            }
        }
        check(PlanningIntegerFieldMemo.globalRetainedBytes() == 0, "default global admission releases");
        check(PlanningIntegerFieldMemo.globalActiveScopes() == 0, "default global scopes released");
    }

    private static void exactAlpineHost() {
        var bounds = new StagedMetrePatch.Bounds(-9, -7, 21, 19);
        for (long seed : new long[]{73, 74}) for (boolean remediation : new boolean[]{false, true}) {
            var drainage = com.geolab.worldgen.natural.RegionalParentDrainage.discover(seed, bounds, true, remediation);
            var environment = new com.geolab.worldgen.natural.RegionalAlpineEnvironment(seed, drainage)
                    .freeze(seed, bounds, "memo-alpine/" + seed);
            var expected = new ArrayList<MetreRegionalEnvironment.Sample>();
            for (int z = -7; z < 12; z++) for (int x = -9; x < 12; x++) expected.add(environment.sample(x, z));
            var original = environment.hostPatch(bounds, 399);
            try (var scope = PlanningIntegerFieldMemo.open(environment, bounds)) {
                var cached = environment.hostPatch(bounds, 399);
                check(original.witness().equals(cached.witness()), "host witness unchanged with alpine memo");
                check(scope.statistics().misses() == 399 && scope.statistics().heightHits() == 399,
                        "host revalidation reads exact cached heights");
                int index = 0;
                for (int z = -7; z < 12; z++) for (int x = -9; x < 12; x++)
                    equal(expected.get(index++), environment.sample(x, z));
            }
        }
        check(PlanningIntegerFieldMemo.globalRetainedBytes() == 0, "alpine scope releases");
    }

    private static void boundariesAndNestedScopes() {
        var first = grid(1); var second = grid(2);
        var bounds = new StagedMetrePatch.Bounds(-64, -64, 128, 128);
        var budget = new PlanningIntegerFieldMemo.Budget(4 * PlanningIntegerFieldMemo.TILE_BYTES);
        var outer = PlanningIntegerFieldMemo.open(first, bounds, PlanningIntegerFieldMemo.DOMAIN_BYTES, budget);
        try (outer) {
            equal(first.sampleUncached(-1, -2), first.sample(-1, -2));
            equal(first.sampleUncached(-1, -2), first.sample(-1, -2));
            equal(first.sampleUncached(.5, -.5), first.sample(.5, -.5));
            equal(first.sampleUncached(-0d, 0), first.sample(-0d, 0));
            equal(first.sampleUncached(Math.nextUp(1d), 0), first.sample(Math.nextUp(1d), 0));
            equal(first.sampleUncached(-65, 0), first.sample(-65, 0));
            equal(second.sampleUncached(-1, -2), second.sample(-1, -2));
            try (var inner = PlanningIntegerFieldMemo.open(second, bounds, PlanningIntegerFieldMemo.DOMAIN_BYTES, budget)) {
                expect(IllegalStateException.class, outer::close);
                check(budget.retained() > 0, "out of order close preserves live admission");
                equal(second.sampleUncached(1, 2), second.sample(1, 2));
                equal(second.sampleUncached(1, 2), second.sample(1, 2));
                equal(first.sampleUncached(-1, -2), first.sample(-1, -2));
                check(inner.statistics().foreign() == 1, "inner never borrows outer values");
            }
            first.sample(-1, -2);
            var statistics = outer.statistics();
            check(statistics.hits() == 2 && statistics.nonInteger() == 3
                    && statistics.outside() == 1 && statistics.foreign() == 1, "fallback reasons and outer restoration");
            expect(IllegalArgumentException.class, () -> first.sample(-129, 0));
            expect(IllegalArgumentException.class, () -> first.sample(Double.NaN, 0));
            expect(IllegalArgumentException.class, () -> first.sample(0, Double.POSITIVE_INFINITY));
            check(outer.statistics().attempts() == statistics.attempts(), "environment validates before cache");
        }
        check(budget.retained() == 0, "nested scopes release all bytes");
        expect(IllegalArgumentException.class, () -> PlanningIntegerFieldMemo.open(first,
                new StagedMetrePatch.Bounds(-129, 0, 1, 1)));
    }

    private static void limits() {
        var environment = grid(1);
        var bounds = new StagedMetrePatch.Bounds(-64, -64, 128, 128);
        long oneTile = PlanningIntegerFieldMemo.SCOPE_BYTES + PlanningIntegerFieldMemo.TILE_BYTES;
        var budget = new PlanningIntegerFieldMemo.Budget(oneTile);
        try (var scope = PlanningIntegerFieldMemo.open(environment, bounds, oneTile, budget)) {
            environment.sample(-64, -64); environment.sample(-64, -64);
            equal(environment.sampleUncached(0, 0), environment.sample(0, 0));
            equal(environment.sampleUncached(0, 0), environment.sample(0, 0));
            check(scope.statistics().hits() == 1 && scope.statistics().byteLimit() == 2, "cap miss is exact uncached fallback");
            check(budget.retained() == oneTile && budget.peak() <= oneTile, "scope and global byte charge never overshoot");
        }
        check(budget.retained() == 0, "cap scope releases");
        try (var scope = PlanningIntegerFieldMemo.open(environment, bounds, 0, budget)) {
            equal(environment.sampleUncached(0, 0), environment.sample(0, 0));
            check(scope.statistics().retainedBytes() == 0 && scope.statistics().byteLimit() == 1, "zero scope budget allocates no tiles");
        }
        var denied = new PlanningIntegerFieldMemo.Budget(0);
        try (var scope = PlanningIntegerFieldMemo.open(environment, bounds, oneTile, denied)) {
            environment.sample(0, 0);
            check(scope.statistics().tiles() == 0 && denied.retained() == 0, "global initial admission denial falls back");
        }
        expect(IllegalArgumentException.class, () -> PlanningIntegerFieldMemo.open(environment, bounds, -1, budget));
        expect(IllegalArgumentException.class, () -> PlanningIntegerFieldMemo.open(environment, bounds,
                PlanningIntegerFieldMemo.DOMAIN_BYTES + 1, budget));
    }

    private static void exceptionsAndCancellation() {
        var controls = List.of(control(0), control(Math.PI), control(0), control(Math.PI));
        var broken = MetreRegionalEnvironment.freeze(1, "ambiguous-angle", MetreRegionalEnvironment.Reference.scientific(),
                new MetreRegionalEnvironment.Grid(-1, -1, 2, 2, 2), controls, 128);
        var budget = new PlanningIntegerFieldMemo.Budget(PlanningIntegerFieldMemo.DOMAIN_BYTES);
        try (var scope = PlanningIntegerFieldMemo.open(broken, new StagedMetrePatch.Bounds(-1, -1, 3, 3),
                PlanningIntegerFieldMemo.DOMAIN_BYTES, budget)) {
            expect(IllegalArgumentException.class, () -> broken.sample(0, 0));
            expect(IllegalArgumentException.class, () -> broken.sample(0, 0));
            check(scope.statistics().hits() == 0 && scope.statistics().misses() == 2, "failed samples never become present");
        }
        check(budget.retained() == 0, "failed computation releases with scope");
        var environment = grid(1);
        var cancel = new AtomicBoolean();
        var holder = new PlanningIntegerFieldMemo.Scope[1];
        expect(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(cancel::get, () -> {
            try (var scope = PlanningIntegerFieldMemo.open(environment, new StagedMetrePatch.Bounds(0, 0, 1, 1),
                    PlanningIntegerFieldMemo.DOMAIN_BYTES, budget)) {
                holder[0] = scope;
                environment.sample(0, 0);
                cancel.set(true);
                environment.sample(0, 0);
                throw new AssertionError("Cancelled hit returned");
            }
        }));
        check(holder[0].statistics().attempts() == 1 && holder[0].statistics().closed()
                && budget.retained() == 0, "cancellation happens before hit and finally releases");
        equal(environment.sampleUncached(0, 0), environment.sample(0, 0));
    }

    private static void concurrentBudget() throws Exception {
        var environment = grid(1);
        var bounds = new StagedMetrePatch.Bounds(0, 0, 1, 1);
        long maximum = 2 * PlanningIntegerFieldMemo.SCOPE_BYTES + PlanningIntegerFieldMemo.TILE_BYTES;
        var budget = new PlanningIntegerFieldMemo.Budget(maximum);
        var opened = new CountDownLatch(2); var start = new CountDownLatch(1);
        var sampled = new CountDownLatch(2); var finish = new CountDownLatch(1);
        var scopes = new PlanningIntegerFieldMemo.Scope[2];
        var expected = environment.sample(0, 0);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var futures = new ArrayList<java.util.concurrent.Future<PlanningIntegerFieldMemo.Statistics>>();
            for (int index = 0; index < 2; index++) {
                final int at = index;
                futures.add(executor.submit(() -> {
                    try (var scope = PlanningIntegerFieldMemo.open(environment, bounds,
                            PlanningIntegerFieldMemo.DOMAIN_BYTES, budget)) {
                        scopes[at] = scope; opened.countDown(); await(start);
                        var actual = environment.sample(0, 0);
                        if (!java.util.Arrays.equals(bits(expected), bits(actual))) throw new AssertionError("Concurrent value changed");
                        environment.sample(0, 0); sampled.countDown(); await(finish);
                        return scope.statistics();
                    }
                }));
            }
            try {
                check(opened.await(5, TimeUnit.SECONDS), "two scopes admitted");
                check(budget.activeScopes() == 2 && budget.peakScopes() == 2, "parallel scopes explicitly counted");
                expect(IllegalStateException.class, scopes[0]::close);
                start.countDown();
                check(sampled.await(5, TimeUnit.SECONDS), "two samples completed");
                check(budget.retained() == maximum && budget.peak() == maximum, "concurrent reservations cannot exceed shared cap");
            } finally { start.countDown(); finish.countDown(); }
            var first = futures.get(0).get(5, TimeUnit.SECONDS);
            var second = futures.get(1).get(5, TimeUnit.SECONDS);
            check(first.hits() + second.hits() == 1 && first.byteLimit() + second.byteLimit() == 2,
                    "only one worker retains tile; other is exact fallback");
        } finally { start.countDown(); finish.countDown(); }
        check(budget.retained() == 0, "workers close before admission is returned");
        check(budget.activeScopes() == 0, "parallel scope count releases after actual exit");
        System.out.println("PLANNING_INTEGER_FIELD_MEMO_CONCURRENCY peak_scopes=" + budget.peakScopes()
                + " peak_weight_bytes=" + budget.peak() + " retained_weight_bytes=" + budget.retained());
    }

    private static void mutableSourceRejected() {
        var fields = new MetreRegionalEnvironment.ContinuousFields() {
            double angle;
            @Override public MetreRegionalEnvironment.Control at(double x, double z) { return control(angle); }
        };
        var environment = MetreRegionalEnvironment.freezeContinuous(1, "unknown-fields", "unknown-v1",
                MetreRegionalEnvironment.Reference.scientific(), new MetreRegionalEnvironment.Grid(0, 0, 2, 2, 16),
                java.util.Collections.nCopies(4, control(0)), 128, fields);
        expect(IllegalArgumentException.class, () -> PlanningIntegerFieldMemo.open(environment,
                new StagedMetrePatch.Bounds(0, 0, 1, 1)));
    }

    private static MetreRegionalEnvironment.Control control(double angle) {
        return new MetreRegionalEnvironment.Control(2000, .5, .5, angle, .5, 0, .5, -10, .006, 1e-8, .5, angle);
    }

    private static void equal(MetreRegionalEnvironment.Sample expected, MetreRegionalEnvironment.Sample actual) {
        long[] first = bits(expected), second = bits(actual);
        for (int i = 0; i < first.length; i++) check(first[i] == second[i], "raw-bit field " + i);
    }

    private static long[] bits(MetreRegionalEnvironment.Sample sample) {
        return new long[]{bits(sample.groundY()), bits(sample.rockResistance()), bits(sample.jointDensity()),
                bits(sample.jointStrike()), bits(sample.permeability()), bits(sample.lateralContrast()),
                bits(sample.ancientIce()), bits(sample.temperatureC()), bits(sample.precipitationMetresPerSecond()),
                bits(sample.snowSupply()), bits(sample.windAxis())};
    }

    private static long bits(double value) { return Double.doubleToRawLongBits(value); }
    private static void await(CountDownLatch latch) throws InterruptedException {
        if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("Latch timed out");
    }
    private static void expect(Class<? extends RuntimeException> type, Runnable work) {
        try { work.run(); throw new AssertionError("Expected " + type.getName()); }
        catch (RuntimeException failure) { check(type.isInstance(failure), "expected exception " + type.getSimpleName()); }
    }
    private static void check(boolean success, String detail) {
        checks++;
        if (!success) throw new AssertionError(detail);
    }
}
