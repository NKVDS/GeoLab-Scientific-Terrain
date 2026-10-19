package com.geolab.worldgen.geology;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Full material identity/orientation oracle, not scalar-property parity alone. */
public final class GeologicalMaterialQueryProgramTest {
    private static long checks;
    public static void main(String[] args) throws Exception {
        var random = new Random(0x4d4154455249414cL);
        for (int seed : new int[]{17, 73, 209}) {
            var original = GeologicalHistory.crossSection(seed, 0, -1);
            for (boolean folded : new boolean[]{false, true}) {
                var history = new GeologicalHistory(original.parent(), original.layers(), original.intrusions(), original.paleoSurfaceY(),
                        folded ? new GeologicalFrame(List.of(new GeologicalFrame.Fold("fold-a", 20, 16, 128, 0),
                                new GeologicalFrame.Fold("fold-b", 30, 7, 64, .75))) : GeologicalFrame.unchanged(), List.of(), List.of());
                var compiled = GeologicalMaterialQueryProgram.compile(history, 1000);
                var program = compiled.requireComplete();
                check(program.historyFingerprint().equals(history.fingerprint()) && !program.publicationAuthorized(), "exact source binding, no native authority");
                check(GeologicalMaterialQueryProgram.compile(history, compiled.workConsumed()).requireComplete().fingerprint().equals(program.fingerprint()), "exact ownership allowance");
                check(GeologicalMaterialQueryProgram.compile(history, compiled.workConsumed() - 1).program().isEmpty(), "no partial snapshot on ownership shortfall");
                var dike = history.intrusions().getFirst();
                double centre = (dike.body().minX() + dike.body().maxX()) / 2, zCentre = (dike.body().minZ() + dike.body().maxZ()) / 2;
                for (int i = 0; i < 12_000; i++) {
                    double x = centre + (random.nextDouble() - .5) * 300;
                    double z = zCentre + (random.nextDouble() - .5) * 3200;
                    double y = -17_000 + random.nextDouble() * 24_000;
                    check(program.sample(x, y, z).equals(history.sample(x, y, z)), "full historical point identity, properties, contact alteration and normal parity");
                }
                for (double x : new double[]{centre, dike.body().minX(), Math.nextDown(dike.body().minX()), dike.body().maxX(),
                        Math.nextDown(dike.body().maxX()), dike.body().maxX() + dike.contactReach() - 1e-6, centre + 200}) {
                    for (double z : new double[]{zCentre, dike.body().minZ(), Math.nextDown(dike.body().maxZ())}) {
                        var old = GeologicalContinuousProfile.compile(history, x, z, -17_000, 7000, 1000);
                        var work = new AtomicLong();
                        var profile = program.profile(x, z, -17_000, 7000, 1000, work::addAndGet);
                        check(profile.equals(old) && work.get() == old.workConsumed(), "same cut order, FP guard, every interval/material, logical work and profile fingerprint");
                        for (var interval : profile.intervals()) {
                            double mid = interval.lowY() + (interval.highY() - interval.lowY()) / 2;
                            check(interval.rock().equals(history.sample(x, mid, z)), "original full sampler remains independent material oracle");
                        }
                    }
                }
                rejects(UnsupportedOperationException.class, () -> program.layers().clear());
                rejects(UnsupportedOperationException.class, () -> program.intrusions().clear());
                rejects(IllegalArgumentException.class, () -> program.sample(30_000_001, 0, 0));
                rejects(IllegalArgumentException.class, () -> program.sample(0, Double.NaN, 0));
                rejects(IllegalArgumentException.class, () -> program.sample(centre, -100_000, zCentre));
                rejects(GeologicalContinuousProfile.IntervalLimitExceeded.class, () -> program.profile(centre, zCentre, -17_000, 7000, 1, n -> { }));
                var observed = new AtomicInteger();
                PlanningCancellation.run(() -> { observed.incrementAndGet(); return false; }, () -> program.profile(centre, zCentre, -17_000, 7000, 1000, n -> { }));
                for (int at : new int[]{1, observed.get() / 2, observed.get() - 1}) {
                    var sites = new AtomicInteger();
                    rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> sites.incrementAndGet() >= at,
                            () -> program.profile(centre, zCentre, -17_000, 7000, 1000, n -> { })));
                }
                rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> true, () -> GeologicalMaterialQueryProgram.compile(history, 1000)));
                check(program.sample(centre, 0, zCentre).equals(history.sample(centre, 0, zCentre)), "cancelled profiles leave no poisoned state");
                try (var pool = Executors.newFixedThreadPool(2)) {
                    var jobs = List.<java.util.concurrent.Callable<String>>of(
                            () -> program.profile(centre, zCentre, -17_000, 7000, 1000, n -> { }).fingerprint(),
                            () -> program.profile(centre, zCentre, -17_000, 7000, 1000, n -> { }).fingerprint());
                    var values = pool.invokeAll(jobs);
                    check(values.get(0).get().equals(values.get(1).get()), "concurrent immutable interval material queries");
                }
                ownership(program, Collections.newSetFromMap(new IdentityHashMap<>()));
            }
        }
        rejects(IllegalArgumentException.class, () -> GeologicalMaterialQueryProgram.compile(GeologicalHistory.structured(17, 0, 0, true), 1000));
        var h = GeologicalHistory.crossSection(17, 0, 0);
        var faulted = new GeologicalHistory(h.parent(), h.layers(), h.intrusions(), h.paleoSurfaceY(),
                new GeologicalFrame(List.of(new GeologicalFrame.Fault("unsupported-fault", 40, 0, 1, 1, .001))), List.of(), List.of());
        rejects(IllegalArgumentException.class, () -> GeologicalMaterialQueryProgram.compile(faulted, 1000));
        System.out.println("GEOLOGICAL_MATERIAL_QUERY_PROGRAM_OK checks=" + checks
                + " full_material_orientation=true profile_record_parity=true history_retained=false declared_processes_only=true"
                + " native=false spatial_mass_integral=false full_chunk_throughput=UNMEASURED");
    }
    private static void ownership(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        check(!(value instanceof GeologicalHistory) && !Set.of("Work", "Solver", "Builder").contains(value.getClass().getSimpleName()), "snapshot retains no original history or scratch");
        if (value instanceof Map<?, ?> m) { for (var e : m.entrySet()) { ownership(e.getKey(), seen); ownership(e.getValue(), seen); } return; }
        if (value instanceof Iterable<?> it) { for (var e : it) ownership(e, seen); return; }
        if (value.getClass().getName().startsWith("com.geolab")) for (var f : value.getClass().getDeclaredFields()) if (!Modifier.isStatic(f.getModifiers())) {
            f.setAccessible(true); ownership(f.get(value), seen);
        }
    }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable action) {
        try { action.run(); } catch (Throwable failure) { check(type.isInstance(failure), "Expected " + type + ", got " + failure); return; }
        throw new AssertionError("Expected " + type);
    }
}
