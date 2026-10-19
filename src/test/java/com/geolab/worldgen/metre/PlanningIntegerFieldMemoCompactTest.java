package com.geolab.worldgen.metre;

import com.geolab.worldgen.geology.GeologicalEnvironment;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.ToDoubleFunction;

/** Independent original evaluator and bounded allocation probe; no world/game execution. */
public final class PlanningIntegerFieldMemoCompactTest {
    private static int checks;
    private static volatile MetreRegionalEnvironment.Sample sink;

    public static void main(String[] args) throws Exception {
        if (args.length >= 1 && args[0].equals("benchmark")) {
            benchmark(args.length == 2 ? Integer.parseInt(args[1]) : 0); return;
        }
        originalGridEvaluator();
        originalGeologicalEvaluator();
        exactClimateReuse();
        exposureDiagnosticDefault();
        exactHeightRead();
        diagnosticDefault();
        independentClimateProvider();
        compactRawBits();
        promotionAdmission();
        oversizedIndexAdmission();
        actualCancelledExit();
        System.out.println("PLANNING_INTEGER_FIELD_MEMO_COMPACT_OK checks=" + checks);
    }

    private static List<MetreRegionalEnvironment.Control> controls(boolean varying) {
        var controls = new ArrayList<MetreRegionalEnvironment.Control>();
        for (int z = 0; z < 34; z++) for (int x = 0; x < 34; x++)
            controls.add(new MetreRegionalEnvironment.Control(1900 + (varying ? x * 3.125 + z * 1.25 : 0),
                    .5, .125, .125, .5, -0d, .4, -8, .006, 1e-8, .5, .25));
        return List.copyOf(controls);
    }

    private static MetreRegionalEnvironment grid(List<MetreRegionalEnvironment.Control> controls, String id) {
        return MetreRegionalEnvironment.freeze(73, id, MetreRegionalEnvironment.Reference.scientific(),
                new MetreRegionalEnvironment.Grid(-128, -128, 34, 34, 16), controls, 128);
    }

    // Frozen copy of the pre-memo evaluator, independent of sample/sampleUncached.
    private static MetreRegionalEnvironment.Sample original(List<MetreRegionalEnvironment.Control> controls,
            double x, double z) {
        double u = (x + 128) / 16, v = (z + 128) / 16;
        int ix = Math.min((int) Math.floor(u), 32), iz = Math.min((int) Math.floor(v), 32);
        double tx = u - ix, tz = v - iz;
        var c = new MetreRegionalEnvironment.Control[]{controls.get(iz * 34 + ix), controls.get(iz * 34 + ix + 1),
                controls.get((iz + 1) * 34 + ix), controls.get((iz + 1) * 34 + ix + 1)};
        double[] w = {(1 - tx) * (1 - tz), tx * (1 - tz), (1 - tx) * tz, tx * tz};
        double altitude = sum(c, w, MetreRegionalEnvironment.Control::groundAltitudeMetres);
        return new MetreRegionalEnvironment.Sample(-1024 + altitude,
                sum(c, w, MetreRegionalEnvironment.Control::rockResistance), sum(c, w, MetreRegionalEnvironment.Control::jointDensity),
                angle(c, w, MetreRegionalEnvironment.Control::jointStrike), sum(c, w, MetreRegionalEnvironment.Control::permeability),
                sum(c, w, MetreRegionalEnvironment.Control::lateralContrast), sum(c, w, MetreRegionalEnvironment.Control::ancientIce),
                sum(c, w, MetreRegionalEnvironment.Control::temperatureAtSeaLevelC)
                        - sum(c, w, MetreRegionalEnvironment.Control::lapseCPerMetre) * altitude,
                sum(c, w, MetreRegionalEnvironment.Control::precipitationMetresPerSecond),
                sum(c, w, MetreRegionalEnvironment.Control::snowSupply), angle(c, w, MetreRegionalEnvironment.Control::windAxis));
    }

    private static double sum(MetreRegionalEnvironment.Control[] c, double[] w,
            ToDoubleFunction<MetreRegionalEnvironment.Control> field) {
        double tx = w[1] + w[3], tz = w[2] + w[3];
        double a = field.applyAsDouble(c[0]), b = field.applyAsDouble(c[2]);
        a += (field.applyAsDouble(c[1]) - a) * tx; b += (field.applyAsDouble(c[3]) - b) * tx;
        return a + (b - a) * tz;
    }

    private static double angle(MetreRegionalEnvironment.Control[] c, double[] w,
            ToDoubleFunction<MetreRegionalEnvironment.Control> field) {
        double x = 0, z = 0;
        for (int i = 0; i < 4; i++) { x += w[i] * Math.cos(field.applyAsDouble(c[i])); z += w[i] * Math.sin(field.applyAsDouble(c[i])); }
        if (Math.hypot(x, z) < 1e-10) throw new IllegalArgumentException("Ambiguous opposed regional direction controls");
        return Math.atan2(z, x);
    }

    private static void originalGridEvaluator() {
        var controls = controls(true); var environment = grid(controls, "compact-original-grid");
        String fingerprint = environment.fingerprint();
        var bounds = new StagedMetrePatch.Bounds(-65, -66, 130, 129);
        try (var scope = PlanningIntegerFieldMemo.open(environment, bounds)) {
            for (int pass = 0; pass < 3; pass++) for (int z = -66; z < 63; z++) for (int x = -65; x < 65; x++)
                equal(original(controls, x, z), environment.sample(x, z));
            for (double x : new double[]{-0d, 0d, .5, Math.nextUp(1d), -66})
                equal(original(controls, x, 0), environment.sample(x, 0));
            check(scope.statistics().hits() >= 2 * 130L * 129, "complete first traversal and repeat hits");
            check(scope.statistics().peakRetainedBytes() < 9 * 364L * 1024, "repeated fields avoid full old tile payloads");
            check(fingerprint.equals(environment.fingerprint()), "scientific fingerprint unchanged");
        }
        equal(original(controls, 1, 2), environment.sample(1, 2));
        try (var scope = PlanningIntegerFieldMemo.open(environment, bounds)) {
            environment.sample(1, 2);
            check(scope.statistics().misses() == 1 && scope.statistics().hits() == 0, "closed cache cannot leak into new scope");
        }
    }

    private static MetreRegionalEnvironment.Sample fromControl(MetreRegionalEnvironment.Control c) {
        return new MetreRegionalEnvironment.Sample(-1024 + c.groundAltitudeMetres(), c.rockResistance(), c.jointDensity(),
                c.jointStrike(), c.permeability(), c.lateralContrast(), c.ancientIce(),
                c.temperatureAtSeaLevelC() - c.lapseCPerMetre() * c.groundAltitudeMetres(),
                c.precipitationMetresPerSecond(), c.snowSupply(), c.windAxis());
    }

    private static void originalGeologicalEvaluator() {
        var bounds = new StagedMetrePatch.Bounds(-33, -34, 67, 69);
        for (long seed = 72; seed < 76; seed++) {
            var oracle = new GeologicalEnvironment(seed, null);
            var environment = new GeologicalEnvironment(seed, null).freeze(seed, bounds, "compact-original-geology/" + seed);
            try (var scope = PlanningIntegerFieldMemo.open(environment, bounds)) {
                for (int pass = 0; pass < 2; pass++) for (int z = -34; z < 35; z++) for (int x = -33; x < 34; x++)
                    equal(fromControl(oracle.at(x, z)), environment.sample(x, z));
                check(scope.statistics().hits() == (long) bounds.width() * bounds.depth(), "all four geology modes repeat exactly");
            }
        }
    }

    private static void exactClimateReuse() {
        var bounds = new StagedMetrePatch.Bounds(-65, -66, 130, 129);
        for(long seed:new long[]{72,73,74,75})for(boolean remediation:new boolean[]{false,true}) {
            var oracle = new GeologicalEnvironment(seed,null,remediation);
            var environment = new GeologicalEnvironment(seed,null,remediation).freeze(seed,bounds,"climate-reuse/"+seed+"/"+remediation);
            for(long maximum:new long[]{0,PlanningIntegerFieldMemo.SCOPE_BYTES+PlanningIntegerFieldMemo.TILE_BYTES,PlanningIntegerFieldMemo.DOMAIN_BYTES}) {
                var budget = new PlanningIntegerFieldMemo.Budget(maximum);
                try(var scope=PlanningIntegerFieldMemo.open(environment,bounds,maximum,budget)) {
                    for(int pass=0;pass<2;pass++)for(double x:new double[]{-65,-1,-0d,0d,.5,1,63,64,Math.nextUp(1d),65}) {
                        double z=-1;
                        var inherited=fromControl(oracle.at(x,z));
                        environment.sample(x,z);
                        var c=oracle.climateAt(x,z);
                        for(double y:new double[]{inherited.groundY(),inherited.groundY()-32.25}) {
                            var rock=oracle.geology().orElseThrow().sample(x+.5,Math.floor(y)+.5,z+.5);
                            var p=rock.properties();
                            var expected=new MetreRegionalEnvironment.Sample(y,p.resistance(),p.jointDensity(),inherited.jointStrike(),
                                    Math.min(1,p.conductivityMPerS()/1e-7),0,inherited.ancientIce(),
                                    inherited.temperatureC()+c.lapseCPerMetre()*(inherited.groundY()-y),
                                    inherited.precipitationMetresPerSecond(),inherited.snowSupply(),inherited.windAxis());
                            equal(expected,environment.sampleAtHeight(x,y,z));
                            var climate=environment.climateAtHeight(x,y,z);
                            bits(c.temperatureAtSeaLevelC()-c.lapseCPerMetre()*(y+1024),climate.temperatureC(),"climate temperature raw bits");
                            bits(c.precipitationMetresPerSecond(),climate.precipitationMetresPerSecond(),"climate precipitation raw bits");
                            bits(c.snowSupply(),climate.snowSupply(),"climate snow raw bits");
                        }
                    }
                    check(scope.statistics().peakRetainedBytes()<=maximum,"climate additions obey the shared byte budget");
                    if(maximum==PlanningIntegerFieldMemo.DOMAIN_BYTES) {
                        check(scope.statistics().climateHits()>0&&scope.statistics().climateFallbacks()>0,"climate reuse and fractional/outside fallback exercised");
                        var foreign=new GeologicalEnvironment(seed+1,null,remediation).freeze(seed+1,bounds,"foreign-climate");
                        check(foreign.climateAtHeight(0,1000,0).equals(new GeologicalEnvironment(seed+1,null,remediation)
                                .freeze(seed+1,bounds,"foreign-oracle").climateAtHeight(0,1000,0)),"foreign climate never borrows active scope");
                        var cancelled=new AtomicBoolean();
                        PlanningCancellation.run(cancelled::get,()->{
                            cancelled.set(true);
                            try{environment.climateAtHeight(0,1000,-1);throw new AssertionError("Climate hit ignored cancellation");}
                            catch(PlanningCancellation.Cancelled expected){cancelled.set(false);}
                            return null;
                        });
                    }
                }
                check(budget.retained()==0,"climate storage released with scope");
            }
        }
    }

    private static void diagnosticDefault() {
        String key="geolab.experimentalPlanningIntegerMemo", previous=System.getProperty(key);
        try {
            System.clearProperty(key);
            check(PlanningIntegerFieldMemo.enabled(),"exact reuse requires no JVM flag");
            System.setProperty(key,"false");
            check(!PlanningIntegerFieldMemo.enabled(),"explicit diagnostic off remains available");
            System.setProperty(key,"true");
            check(PlanningIntegerFieldMemo.enabled(),"explicit diagnostic on remains available");
        } finally {
            if(previous==null)System.clearProperty(key);else System.setProperty(key,previous);
        }
    }

    private static void exactHeightRead() {
        var values=controls(true);var environment=grid(values,"height-read");
        var bounds=new StagedMetrePatch.Bounds(-65,-66,130,129);
        try(var scope=PlanningIntegerFieldMemo.open(environment,bounds)) {
            for(int pass=0;pass<3;pass++)for(int z=-66;z<63;z++)for(int x=-65;x<65;x++)
                bits(original(values,x,z).groundY(),environment.height(x,z),"height raw bits");
            for(double x:new double[]{-0d,0d,.5,Math.nextUp(1d),-66})
                bits(original(values,x,0).groundY(),environment.height(x,0),"height fallback raw bits");
            check(scope.statistics().heightHits()>=2*130L*129,"height reads use scalar cached field");
            var cancelled=new AtomicBoolean();
            PlanningCancellation.run(cancelled::get,()->{
                cancelled.set(true);
                try{environment.height(0,1);throw new AssertionError("Height hit ignored cancellation");}
                catch(PlanningCancellation.Cancelled expected){cancelled.set(false);}return null;
            });
            try{environment.height(Double.NaN,0);throw new AssertionError("Nonfinite height admitted");}
            catch(IllegalArgumentException expected){}
            try{environment.height(-129,0);throw new AssertionError("Outside height admitted");}
            catch(IllegalArgumentException expected){}
        }
    }

    private static void exposureDiagnosticDefault() {
        String key="geolab.planningExposureMemo",previous=System.getProperty(key);
        try {
            System.clearProperty(key);
            check(!PlanningIntegerFieldMemo.exposureEnabled(),"unproven exposure cache defaults off");
            System.setProperty(key,"true");
            check(PlanningIntegerFieldMemo.exposureEnabled(),"exposure diagnostic can be enabled");
            exactExposureReuse();
        } finally {if(previous==null)System.clearProperty(key);else System.setProperty(key,previous);}
    }

    private static void exactExposureReuse() {
        var bounds=new StagedMetrePatch.Bounds(-65,-66,130,129);
        for(long seed:new long[]{72,73,74,75})for(boolean remediation:new boolean[]{false,true}) {
            var oracle=new GeologicalEnvironment(seed,null,remediation);
            var source=new GeologicalEnvironment(seed,null,remediation);
            var environment=source.freeze(seed,bounds,"exposure-reuse/"+seed+"/"+remediation);
            for(long maximum:new long[]{0,PlanningIntegerFieldMemo.SCOPE_BYTES+PlanningIntegerFieldMemo.TILE_BYTES,
                    PlanningIntegerFieldMemo.DOMAIN_BYTES}) {
                var budget=new PlanningIntegerFieldMemo.Budget(maximum);
                try(var scope=PlanningIntegerFieldMemo.open(environment,bounds,maximum,budget)) {
                    for(int pass=0;pass<3;pass++)for(double x:new double[]{-64.5,-.5,.5,1.5,63.5,64.5,
                            -0d,0d,.25,Math.nextUp(.5),65.5}) {
                        double z=-.5;var c=oracle.climateAt(x,z);
                        var actual=PlanningIntegerFieldMemo.exposureClimate(source,x,z);
                        bits(c.groundAltitudeMetres()-1024,actual.exposedGroundY(),"exposure height bits");
                        bits(c.temperatureAtSeaLevelC()-c.lapseCPerMetre()*c.groundAltitudeMetres(),actual.meanTemperatureC(),"exposure temperature bits");
                        bits(c.precipitationMetresPerSecond(),actual.precipitationMPerS(),"exposure rain bits");
                        double y=Math.floor(actual.exposedGroundY())+.5;
                        check(oracle.geology().orElseThrow().sample(x,y,z).equals(source.geology().orElseThrow().sample(x,y,z)),
                                "weathered rock receipt unchanged");
                    }
                    check(scope.statistics().peakRetainedBytes()<=maximum,"shared exposure admission bound");
                    if(maximum==PlanningIntegerFieldMemo.DOMAIN_BYTES) {
                        check(scope.statistics().exposureHits()>0&&scope.statistics().exposureMisses()>0
                                &&scope.statistics().exposureFallbacks()>0,"half centres reuse and fallback exercised");
                        var foreign=new GeologicalEnvironment(seed+1,null,remediation);
                        var expected=foreign.exposureClimateUncached(.5,-.5);
                        check(expected.equals(PlanningIntegerFieldMemo.exposureClimate(foreign,.5,-.5)),"foreign geology not borrowed");
                        var cancelled=new AtomicBoolean();
                        PlanningCancellation.run(cancelled::get,()->{
                            cancelled.set(true);
                            try{PlanningIntegerFieldMemo.exposureClimate(source,.5,-.5);throw new AssertionError("Exposure hit ignored cancellation");}
                            catch(PlanningCancellation.Cancelled expectedCancel){cancelled.set(false);}return null;
                        });
                    }
                }
                check(budget.retained()==0&&budget.activeScopes()==0,"exposure scope storage released");
            }
        }
        String key="geolab.planningExposureMemo",previous=System.getProperty(key);
        try {
            System.setProperty(key,"false");
            var source=new GeologicalEnvironment(73,null);var environment=source.freeze(73,bounds,"exposure-off");
            try(var scope=PlanningIntegerFieldMemo.open(environment,bounds)) {
                PlanningIntegerFieldMemo.exposureClimate(source,.5,-.5);
                PlanningIntegerFieldMemo.exposureClimate(source,.5,-.5);
                check(scope.statistics().exposureHits()==0&&scope.statistics().exposureFallbacks()==2,"same-JAR diagnostic off");
            }
        } finally {if(previous==null)System.clearProperty(key);else System.setProperty(key,previous);}
    }

    private static void independentClimateProvider() {
        var source=new GeologicalEnvironment(73,null);
        var c=controls(false).get(0);
        var fields=new MetreRegionalEnvironment.ContinuousFields() {
            public MetreRegionalEnvironment.Control at(double x,double z){return c;}
            public MetreRegionalEnvironment.Control climateAt(double x,double z){
                return new MetreRegionalEnvironment.Control(c.groundAltitudeMetres(),c.rockResistance(),c.jointDensity(),
                        c.jointStrike(),c.permeability(),c.lateralContrast(),c.ancientIce(),
                        c.temperatureAtSeaLevelC(),.003,c.precipitationMetresPerSecond(),c.snowSupply(),c.windAxis());
            }
            public java.util.Optional<com.geolab.worldgen.geology.GeologicalField> geology(){return source.geology();}
        };
        var environment=MetreRegionalEnvironment.freezeContinuous(73,"independent-climate","independent-climate-v1",
                MetreRegionalEnvironment.Reference.scientific(),new MetreRegionalEnvironment.Grid(0,0,2,2,16),
                List.of(c,c,c,c),128,fields);
        double y=800.25;
        var inherited=fromControl(c);
        bits(inherited.temperatureC()+c.lapseCPerMetre()*(inherited.groundY()-y),
                environment.sampleAtHeight(1,y,2).temperatureC(),"material-height queries retain the at() lapse");
        bits(c.temperatureAtSeaLevelC()-.003*(y+1024),environment.climateAtHeight(1,y,2).temperatureC(),
                "climate-height queries retain the separate climateAt() lapse");
    }

    private static void compactRawBits() throws Exception {
        Class<?> type = Class.forName("com.geolab.worldgen.metre.PlanningIntegerFieldMemo$Tile");
        var constructor = type.getDeclaredConstructor(); constructor.setAccessible(true);
        Object tile = constructor.newInstance();
        var write = type.getDeclaredMethod("write", int.class, MetreRegionalEnvironment.Sample.class); write.setAccessible(true);
        var read = type.getDeclaredMethod("read", int.class); read.setAccessible(true);
        var promotions = type.getDeclaredMethod("promotions", MetreRegionalEnvironment.Sample.class); promotions.setAccessible(true);
        var expand = type.getDeclaredMethod("expand", int.class); expand.setAccessible(true);
        double payloadNan = Double.longBitsToDouble(0x7ff8000000000042L);
        var first = new MetreRegionalEnvironment.Sample(-0d, -0d, -0d, -0d, -0d, -0d, -0d, -0d, -0d, -0d, payloadNan);
        var second = new MetreRegionalEnvironment.Sample(0d, 0d, 0d, 0d, 0d, 0d, 0d, 0d, 0d, 0d, Double.NaN);
        check((int) promotions.invoke(tile, first) == 0, "first value stays compact");
        write.invoke(tile, 0, first); write.invoke(tile, 4095, first);
        int mask = (int) promotions.invoke(tile, second);
        check(Integer.bitCount(mask) == 11, "signed zero and distinct NaN payloads promote separately");
        expand.invoke(tile, mask); write.invoke(tile, 17, second);
        equal(first, (MetreRegionalEnvironment.Sample) read.invoke(tile, 0));
        equal(first, (MetreRegionalEnvironment.Sample) read.invoke(tile, 4095));
        equal(second, (MetreRegionalEnvironment.Sample) read.invoke(tile, 17));
        check((int) promotions.invoke(tile, first) == 0, "dense representation does not repeatedly promote");
    }

    private static void promotionAdmission() {
        var controls = controls(true); var environment = grid(controls, "compact-admission");
        var bounds = new StagedMetrePatch.Bounds(0, 0, 64, 64);
        long limit = PlanningIntegerFieldMemo.SCOPE_BYTES + PlanningIntegerFieldMemo.TILE_BYTES;
        var budget = new PlanningIntegerFieldMemo.Budget(limit);
        try (var scope = PlanningIntegerFieldMemo.open(environment, bounds, limit, budget)) {
            equal(original(controls, 0, 0), environment.sample(0, 0));
            for (int pass = 0; pass < 2; pass++) {
                equal(original(controls, 1, 0), environment.sample(1, 0));
                equal(original(controls, 0, 0), environment.sample(0, 0));
            }
            check(scope.statistics().hits() == 2 && scope.statistics().misses() == 3, "denied promotion leaves old presence/value intact");
            check(scope.statistics().byteLimit() == 2 && budget.peak() == limit, "promotion reserves before allocating");
        }
        check(budget.retained() == 0, "denied promotion scope releases actual charged bytes");
    }

    private static void oversizedIndexAdmission() {
        var control = controls(false).getFirst();
        var environment = MetreRegionalEnvironment.freeze(73, "compact-large-index",
                MetreRegionalEnvironment.Reference.scientific(),
                new MetreRegionalEnvironment.Grid(-1_000_000_000, -1_000_000_000, 2, 2, 1_000_000_000),
                java.util.Collections.nCopies(4, control), 128);
        var expected = environment.sample(-1_000_000_000, -1_000_000_000);
        try (var scope = PlanningIntegerFieldMemo.open(environment,
                new StagedMetrePatch.Bounds(-1_000_000_000, -1_000_000_000, 1_000_000_000, 1_000_000_000))) {
            equal(expected, environment.sample(-1_000_000_000, -1_000_000_000));
            check(scope.statistics().retainedBytes() == 0 && scope.statistics().byteLimit() == 1,
                    "oversized primitive index is rejected before allocation or narrowing");
        }
        check(PlanningIntegerFieldMemo.DOMAIN_BYTES == 24L * 1024 * 1024
                        && PlanningIntegerFieldMemo.GLOBAL_BYTES == 96L * 1024 * 1024,
                "original domain and whole-process maxima unchanged");
        check(PlanningIntegerFieldMemo.SCOPE_BYTES + 64 * (PlanningIntegerFieldMemo.TILE_BYTES
                        + 11 * PlanningIntegerFieldMemo.DENSE_FIELD_BYTES) <= PlanningIntegerFieldMemo.DOMAIN_BYTES,
                "original eleven fully varying grid fields still fit; extra geological climate fields remain admission-limited");
    }

    private static void actualCancelledExit() throws Exception {
        var environment = grid(controls(false), "compact-cancel");
        var budget = new PlanningIntegerFieldMemo.Budget(PlanningIntegerFieldMemo.DOMAIN_BYTES);
        var cancel = new AtomicBoolean(); var sampled = new CountDownLatch(1); var resume = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var future = executor.submit(() -> PlanningCancellation.run(cancel::get, () -> {
                try (var scope = PlanningIntegerFieldMemo.open(environment, new StagedMetrePatch.Bounds(0, 0, 64, 64),
                        PlanningIntegerFieldMemo.DOMAIN_BYTES, budget)) {
                    environment.sample(0, 0); sampled.countDown(); await(resume);
                    environment.sample(0, 0); return false;
                }
            }));
            try {
                check(sampled.await(5, TimeUnit.SECONDS), "worker owns live tile");
                long retained = budget.retained(); cancel.set(true);
                check(retained > 0 && budget.retained() == retained && budget.activeScopes() == 1,
                        "cancel signal cannot prematurely return running task admission");
            } finally { resume.countDown(); }
            try { future.get(5, TimeUnit.SECONDS); throw new AssertionError("Cancelled hit returned"); }
            catch (java.util.concurrent.ExecutionException failure) {
                check(failure.getCause() instanceof PlanningCancellation.Cancelled, "cancelled cache hit still checkpoints");
            }
        } finally { resume.countDown(); }
        check(budget.retained() == 0 && budget.activeScopes() == 0, "admission returns only after worker really exits");
    }

    private static void await(CountDownLatch latch) {
        try { if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("Latch timed out"); }
        catch (InterruptedException failure) { Thread.currentThread().interrupt(); throw new AssertionError(failure); }
    }

    private static void benchmark(int side) {
        if (side != 0 && side != 512) throw new IllegalArgumentException("Bounded probe allows default or 512 only");
        var varying = grid(controls(true), "compact-benchmark-grid");
        var bounds = side == 0 ? new StagedMetrePatch.Bounds(-64, -64, 256, 256)
                : new StagedMetrePatch.Bounds(-112, -112, side, side);
        var geologicalBounds = side == 0 ? new StagedMetrePatch.Bounds(-64, -64, 128, 128) : bounds;
        var geological = new GeologicalEnvironment(73, null).freeze(73, geologicalBounds, "compact-benchmark-geology");
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        if (!bean.isThreadAllocatedMemorySupported()) throw new IllegalStateException("Allocation counter unavailable");
        bean.setThreadAllocatedMemoryEnabled(true);
        for (int round = 0; round < 4; round++) {
            probe("grid", round, varying, bounds, bean);
            probe("geology", round, geological, geologicalBounds, bean);
        }
    }

    private static void probe(String label, int round, MetreRegionalEnvironment environment, StagedMetrePatch.Bounds bounds,
            com.sun.management.ThreadMXBean bean) {
        long thread = Thread.currentThread().threadId();
        long before = bean.getThreadAllocatedBytes(thread), cpuBefore = bean.getThreadCpuTime(thread), started = System.nanoTime();
        PlanningIntegerFieldMemo.Statistics stats;
        try (var scope = PlanningIntegerFieldMemo.open(environment, bounds)) {
            for (int pass = 0; pass < 3; pass++) for (int z = bounds.minZ(); z < bounds.minZ() + bounds.depth(); z++)
                for (int x = bounds.minX(); x < bounds.minX() + bounds.width(); x++) sink = environment.sample(x, z);
            stats = scope.statistics();
        }
        long elapsed = System.nanoTime() - started, allocated = bean.getThreadAllocatedBytes(thread) - before;
        System.out.println("COMPACT_MEMO_PROBE label=" + label + " round=" + round + " columns=" + (long) bounds.width() * bounds.depth()
                + " passes=3 wall_ns=" + elapsed + " cpu_ns=" + (bean.getThreadCpuTime(thread) - cpuBefore)
                + " allocated_bytes=" + allocated + " peak_weight_bytes=" + stats.peakRetainedBytes()
                + " hits=" + stats.hits() + " misses=" + stats.misses() + " byte_limit=" + stats.byteLimit());
        check(PlanningIntegerFieldMemo.globalRetainedBytes() == 0 && PlanningIntegerFieldMemo.globalActiveScopes() == 0, "probe cleanup");
    }

    private static void bits(double expected,double actual,String context) {
        check(Double.doubleToRawLongBits(expected)==Double.doubleToRawLongBits(actual),context);
    }
    private static long[] bits(MetreRegionalEnvironment.Sample s) {
        return new long[]{Double.doubleToRawLongBits(s.groundY()), Double.doubleToRawLongBits(s.rockResistance()),
                Double.doubleToRawLongBits(s.jointDensity()), Double.doubleToRawLongBits(s.jointStrike()),
                Double.doubleToRawLongBits(s.permeability()), Double.doubleToRawLongBits(s.lateralContrast()),
                Double.doubleToRawLongBits(s.ancientIce()), Double.doubleToRawLongBits(s.temperatureC()),
                Double.doubleToRawLongBits(s.precipitationMetresPerSecond()), Double.doubleToRawLongBits(s.snowSupply()),
                Double.doubleToRawLongBits(s.windAxis())};
    }
    private static void equal(MetreRegionalEnvironment.Sample expected, MetreRegionalEnvironment.Sample actual) {
        check(Arrays.equals(bits(expected), bits(actual)), "independent evaluator raw bits");
    }
    private static void check(boolean success, String label) { checks++; if (!success) throw new AssertionError(label); }
}
