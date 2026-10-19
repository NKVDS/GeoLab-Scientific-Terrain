package com.geolab.worldgen.geology;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Full-history dense oracle for conservative cube source-property envelopes. */
public final class GeologicalCubeMaterialQueryTest {
    private static long checks;
    public static void main(String[] args) throws Exception {
        var random = new Random(0x435542454d41544cL); int admitted = 0, refused = 0, axes = 0;
        for (int seed : new int[]{17, 73, 209}) for (boolean folded : new boolean[]{false, true}) {
            var original = GeologicalHistory.crossSection(seed, 0, 0);
            var history = new GeologicalHistory(original.parent(), original.layers(), original.intrusions(), original.paleoSurfaceY(),
                    folded ? new GeologicalFrame(List.of(new GeologicalFrame.Fold("cube-fold-x", 20, 16, 128, 0),
                            new GeologicalFrame.Fold("cube-fold-z", 30, 16, 128, Math.PI / 2))) : GeologicalFrame.unchanged(), List.of(), List.of());
            var source = GeologicalMaterialQueryProgram.compile(history, 1000).requireComplete();
            var compiled = GeologicalCubeMaterialQuery.compile(source, 10000); var program = compiled.requireComplete();
            check(program.historyFingerprint().equals(history.fingerprint()) && !program.publicationAuthorized(), "source identity, no placement authority");
            check(GeologicalCubeMaterialQuery.compile(source, compiled.workConsumed()).program().isPresent(), "exact cold thermal/snapshot allowance");
            check(GeologicalCubeMaterialQuery.compile(source, compiled.workConsumed() - 1).program().isEmpty(), "one-short snapshot admission returns no partial program");
            var dike = history.intrusions().getFirst(); int centreX = (int) ((dike.body().minX() + dike.body().maxX()) / 2);
            int centreZ = (int) ((dike.body().minZ() + dike.body().maxZ()) / 2);
            for (int i = 0; i < 600; i++) {
                int x = centreX - 120 + random.nextInt(240), z = centreZ - 1600 + random.nextInt(3200);
                int y = -17500 + random.nextInt(25000);
                var result = program.cube(x, y, z, 10000);
                if (result.properties().isEmpty()) { refused++; continue; }
                admitted++; var properties = result.requireComplete(); var reference = properties.referenceMaterial();
                check(reference.equals(history.sample(x + .5, y + .5, z + .5)), "reference retains the full original dense material");
                check(!properties.occupancyProved() && !properties.publicationAuthorized() && !properties.continuousNormalIsConstant(), "source properties do not certify final geometry or a constant folded normal");
                for (double fz : new double[]{0, .25, .5, .75, 1}) for (double fy : new double[]{0, .25, .5, .75, 1}) for (double fx : new double[]{0, .25, .5, .75, 1}) {
                    var actual = history.sample(x + fx, y + fy, z + fz);
                    check(actual.unitId().equals(reference.unitId()) && actual.lithology() == reference.lithology()
                            && actual.origin().equals(reference.origin()) && actual.properties().equals(reference.properties())
                            && actual.alteration().equals(reference.alteration()), "every admitted cube has one source unit/contact/properties at independent full-history points");
                    close(properties.massPerBulkCubicMetreKg(), (1 - actual.properties().porosity()) * actual.properties().grainDensityKgM3(), "same solid/mass constitutive coefficients throughout admitted cube");
                    if (properties.normalEnvelope().dominantAxis().isPresent()) {
                        check(axis(actual.structure()) == properties.normalEnvelope().dominantAxis().getAsInt(), "native orientation axis is stable throughout independently sampled cube"); axes++;
                    }
                }
                var exact = program.cube(x, y, z, result.workConsumed());
                check(exact.requireComplete().referenceMaterial().equals(reference), "exact shared cube-query work allowance");
                var shortWork = program.cube(x, y, z, result.workConsumed() - 1);
                check(shortWork.properties().isEmpty() && shortWork.reason() == GeologicalCubeMaterialQuery.Reason.WORK_EXHAUSTED, "one-short final result ownership refuses");
            }
            var reference = program.cube(centreX, 0, centreZ, 10000).requireComplete();
            var sites = new AtomicInteger(); PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, () -> program.cube(centreX, 0, centreZ, 10000));
            for (int at : new int[]{1, sites.get() / 2, sites.get() - 1}) {
                var count = new AtomicInteger(); rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> count.incrementAndGet() >= at, () -> program.cube(centreX, 0, centreZ, 10000)));
            }
            check(program.cube(centreX, 0, centreZ, 10000).requireComplete().referenceMaterial().equals(reference.referenceMaterial()), "cancelled query retry is immutable");
            var cacheField = GeologicalHistory.Intrusion.class.getDeclaredField("REACHES"); cacheField.setAccessible(true);
            var cache = (java.util.Map<?, ?>) cacheField.get(null);
            synchronized (cache) { cache.clear(); }
            program.cube(centreX + 20, 0, centreZ, 10000);
            synchronized (cache) { check(cache.isEmpty(), "bounded cube query does not re-enter even an evicted global thermal cache"); }
            try (var pool = Executors.newFixedThreadPool(2)) {
                var jobs = List.<java.util.concurrent.Callable<GeologicalMaterial>>of(
                        () -> program.cube(centreX, 0, centreZ, 10000).requireComplete().referenceMaterial(),
                        () -> program.cube(centreX, 0, centreZ, 10000).requireComplete().referenceMaterial());
                for (var value : pool.invokeAll(jobs)) check(value.get().equals(reference.referenceMaterial()), "concurrent material envelope queries");
            }
        }
        hiddenDike();
        multipleDikesAndThermalFront();
        check(admitted > 1000 && refused > 0 && axes > 100000, "positive admitted/boundary-refused/directional coverage");
        System.out.println("GEOLOGICAL_CUBE_MATERIAL_QUERY_OK checks=" + checks + " admitted=" + admitted + " unresolved=" + refused
                + " independent_axis_samples=" + axes + " dense_history_oracle=true hidden_submetre_dike_refused=true"
                + " centre_or_corners_not_admission=true normal_constant=false occupancy=false native=false formal_normal_fp_proof=false full_visible_chunks_per_second=UNMEASURED");
    }
    private static void multipleDikesAndThermalFront() {
        var base = GeologicalHistory.crossSection(17, 0, 0);
        var old = base.intrusions().getFirst();
        var first = testDike(old, "cube-older-dike", -8, 8, 10);
        var second = testDike(old, "cube-younger-dike", 2, 6, 12);
        int admitted = 0, contacts = 0, older = 0, younger = 0, refused = 0;
        for (boolean folded : new boolean[]{false, true}) {
            var history = new GeologicalHistory(base.parent(), base.layers(), List.of(first, second), base.paleoSurfaceY(),
                    folded ? new GeologicalFrame(List.of(new GeologicalFrame.Fold("late-shear", 20, 2, 64, .7))) : GeologicalFrame.unchanged(), List.of(), List.of());
            var program = GeologicalCubeMaterialQuery.compile(GeologicalMaterialQueryProgram.compile(history, 1000).requireComplete(), 10000).requireComplete();
            for (int x = -24; x < 24; x++) for (int z : new int[]{-101, -100, -99, -70, -69, -68, 0, 67, 68, 69, 70, 99, 100}) {
                int y = -10000;
                var result = program.cube(x, y, z, 10000);
                if (result.properties().isEmpty()) { refused++; continue; }
                admitted++; var reference = result.requireComplete().referenceMaterial();
                if (!reference.alteration().equals("unmodified") && reference.unitId().contains("/contact/")) contacts++;
                if (reference.origin().equals(first.rock().origin())) older++;
                if (reference.origin().equals(second.rock().origin())) younger++;
                for (double fx : new double[]{0, .25, .5, .75, 1}) for (double fy : new double[]{0, .5, 1}) for (double fz : new double[]{0, .5, 1}) {
                    var actual = history.sample(x + fx, y + fy, z + fz);
                    check(actual.unitId().equals(reference.unitId()) && actual.origin().equals(reference.origin())
                            && actual.lithology() == reference.lithology() && actual.properties().equals(reference.properties())
                            && actual.alteration().equals(reference.alteration()), "ordered overlapping intrusions/accommodation/contact predicates preserve original full-history properties throughout cube");
                    result.requireComplete().normalEnvelope().dominantAxis().ifPresent(axis ->
                            check(axis == axis(actual.structure()), "multi-intrusion normal orientation follows actual source age"));
                }
            }
        }
        // The thermal wall lies strictly inside this1m cube while all its
        // geological host-layer boundaries are thousands of metres away.
        double thermal = first.contactReach();
        int front = (int) Math.floor(first.body().maxX() + thermal);
        var single = new GeologicalHistory(base.parent(), base.layers(), List.of(first), base.paleoSurfaceY());
        var cube = GeologicalCubeMaterialQuery.compile(GeologicalMaterialQueryProgram.compile(single, 1000).requireComplete(), 10000).requireComplete();
        check(!single.sample(front, -9999.5, .5).alteration().equals(single.sample(front + 1d, -9999.5, .5).alteration()), "positive sub-cube thermal contact discontinuity in surviving host");
        check(cube.cube(front, -10000, 0, 10000).reason() == GeologicalCubeMaterialQuery.Reason.SOURCE_BOUNDARY_UNRESOLVED, "mixed contact metamorphism must refuse even with one origin and layer");
        check(admitted > 100 && refused > 0 && contacts > 0 && older > 0 && younger > 0, "positive multi-body, surviving older body, contact, host and unresolved coverage");
        System.out.println("GEOLOGICAL_CUBE_MULTI_DIKE_OK admitted=" + admitted + " unresolved=" + refused + " contact=" + contacts
                + " older_body=" + older + " younger_body=" + younger + " thermal_front_refused=true folded_and_unfolded=true");
    }
    private static GeologicalHistory.Intrusion testDike(GeologicalHistory.Intrusion template, String id, double minX, double maxX, int order) {
        var body = new GeologicalHistory.Box(minX, maxX, -11000, -9000, -100, 100);
        double half = (maxX - minX) / 2, face = (body.maxY() - body.minY()) * (body.maxZ() - body.minZ());
        var rock = template.rock();
        var material = new GeologicalMaterial(id, rock.lithology(), id + "/emplaced-and-cooled", rock.properties(), rock.structure(), rock.alteration());
        return new GeologicalHistory.Intrusion(id, body,
                new GeologicalHistory.MagmaSupply(id + "/finite-supply", body.volume() * 2650 * 1.1, 2400, .71),
                new GeologicalHistory.Accommodation(-half, half, half * face, half * face, "test-ordered-opening"),
                template.cooling(), order, order + 1, material);
    }
    private static void hiddenDike() {
        var base = GeologicalHistory.crossSection(17, 0, 0); var old = base.intrusions().getFirst();
        var body = new GeologicalHistory.Box(.2, .3, -1000, 1000, -100, 100);
        double h = (body.maxX() - body.minX()) / 2, face = (body.maxY() - body.minY()) * (body.maxZ() - body.minZ());
        var dike = new GeologicalHistory.Intrusion(old.id(), body,
                new GeologicalHistory.MagmaSupply(old.supply().id(), body.volume() * 2650 * 1.1, 2400, .71),
                new GeologicalHistory.Accommodation(-h, h, h * face, h * face, "test-thin-opening"),
                new GeologicalHistory.Cooling(950, 150, 1e-6, 3.15576e13, 2000, "finite-sensible-heat-equal-diffusivity-slab-v1"),
                old.emplacementOrder(), old.coolingOrder(), old.rock());
        var history = new GeologicalHistory(base.parent(), base.layers(), List.of(dike), base.paleoSurfaceY());
        var reference = history.sample(.5, .5, .5);
        for (double x : new double[]{0, .5, 1}) for (double y : new double[]{0, 1}) for (double z : new double[]{0, 1})
            check(history.sample(x, y, z).equals(reference), "all cube corners and centre can miss a real intrusive body");
        check(!history.sample(.25, .5, .5).equals(reference), "positive internal sub-metre intrusive body");
        var p = GeologicalCubeMaterialQuery.compile(GeologicalMaterialQueryProgram.compile(history, 1000).requireComplete(), 10000).requireComplete();
        check(p.cube(0, 0, 0, 10000).reason() == GeologicalCubeMaterialQuery.Reason.SOURCE_BOUNDARY_UNRESOLVED, "unsampled hidden body is refused by source envelope, not admitted by a dense shortcut");
        rejects(IllegalArgumentException.class, () -> p.cube(Integer.MAX_VALUE, 0, 0, 10000));
    }
    private static int axis(GeologicalMaterial.Structure n) { double x = Math.abs(n.normalX()), y = Math.abs(n.normalY()), z = Math.abs(n.normalZ()); return y >= x && y >= z ? 1 : x >= z ? 0 : 2; }
    private static void close(double a, double b, String message) { check(Math.abs(a - b) <= 1e-10 * Math.max(1, Math.max(Math.abs(a), Math.abs(b))), message); }
    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable action) { try { action.run(); } catch (Throwable e) { check(type.isInstance(e), "Expected " + type + ", got " + e); return; } throw new AssertionError("Expected " + type); }
}
