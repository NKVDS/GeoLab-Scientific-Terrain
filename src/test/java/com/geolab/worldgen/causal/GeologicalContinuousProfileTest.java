package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalContinuousProfile;
import com.geolab.worldgen.geology.GeologicalFrame;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Point-reader oracle, independent of transported contact construction. */
public final class GeologicalContinuousProfileTest {
    private static long checks;
    public static void main(String[] args) {
        for (boolean folds : new boolean[]{false, true}) {
            var history = CausalDryProgramTest.fixture(73, true, folds).history();
            var dike = history.intrusions().getFirst();
            double near = 6 + dike.contactReach() / 2;
            for (double x : new double[]{-24.25, -6, -5.75, 0, 5.75, 6, near, 37.125})
                for (double z : new double[]{-513, -511.5, -487.75, -16.375, 0, 511.5, 512}) {
                    var p = GeologicalContinuousProfile.compile(history, x, z, -3200.125, 1599.75, 128);
                    check(p.intervals().getFirst().lowY() == -3200.125 && p.intervals().getLast().highY() == 1599.75,
                            "full fractional support");
                    for (var interval : p.intervals()) {
                        for (double fraction : new double[]{.0001, .03, .25, .5, .75, .97, .9999}) {
                            double y = interval.lowY() + (interval.highY() - interval.lowY()) * fraction;
                            check(interval.rock().equals(history.sample(x, y, z)), "full material/orientation point parity");
                        }
                        for (double edge : new double[]{interval.lowY(), interval.highY()}) {
                            for (double sign : new double[]{-1, 1}) {
                                double y = edge + sign * 8 * p.boundaryRoundoffMetres();
                                if (y <= p.lowY() || y >= p.highY()) continue;
                                check(materialAt(p, y).equals(history.sample(x, y, z)), "contact parity outside diagnostic guard");
                            }
                        }
                    }
                    for (int i = 0; i < 4096; i++) {
                        double y = p.lowY() + (i + .314159) * (p.highY() - p.lowY()) / 4096;
                        check(materialAt(p, y).equals(history.sample(x, y, z)), "dense independent fractional point oracle");
                    }
                    long[] charged = {0};
                    var again = GeologicalContinuousProfile.compile(history, x, z, p.lowY(), p.highY(), 128,
                            count -> charged[0] += count);
                    check(again.equals(p) && charged[0] == p.workConsumed(), "deterministic identity and complete structural charge");
                }
        }
        var h = CausalDryProgramTest.fixture(73, true, true).history();
        var p = GeologicalContinuousProfile.compile(h, 37.125, -16.375, -3200.125, 1599.75, 128);
        check(p.intervals().stream().anyMatch(i -> i.lowY() != Math.rint(i.lowY()) && i.lowY() != p.lowY()),
                "transported contacts preserve fractional Y, never voxel rounding");
        rejects(UnsupportedOperationException.class, () -> p.intervals().clear());
        rejects(IllegalArgumentException.class, () -> GeologicalContinuousProfile.compile(h, 0, 0, -3200, 1999, 1));
        rejects(IllegalArgumentException.class, () -> GeologicalContinuousProfile.compile(h, Double.NaN, 0, -10, 10, 128));
        rejects(IllegalArgumentException.class, () -> GeologicalContinuousProfile.compile(h, 0, 0, -3200, 2100, 128));
        rejects(IllegalArgumentException.class, () -> GeologicalContinuousProfile.compile(h, 0, 0, 10, Math.nextUp(10d), 128));
        rejects(IllegalArgumentException.class, () -> new GeologicalContinuousProfile.Profile(p.historyFingerprint(), p.x(), p.z(),
                p.lowY(), p.highY(), p.boundaryRoundoffMetres(), p.intervals().subList(1, p.intervals().size()), p.workConsumed(), p.fingerprint()));
        var fault = new GeologicalHistory(h.parent(), h.layers(), h.intrusions(), h.paleoSurfaceY(),
                new GeologicalFrame(List.of(new GeologicalFrame.Fault("unsupported-fault", 40, 0, 5, 2, .001))), List.of(), List.of());
        rejects(IllegalArgumentException.class, () -> GeologicalContinuousProfile.compile(fault, 0, 0, -3200, 1999, 128));
        for (long limit : new long[]{0, 1, p.workConsumed() - 1}) {
            long[] used = {0};
            rejects(BudgetStop.class, () -> GeologicalContinuousProfile.compile(h, p.x(), p.z(), p.lowY(), p.highY(), 128, count -> {
                if (count > limit - used[0]) throw new BudgetStop();
                used[0] += count;
            }));
            check(used[0] <= limit, "callback stops before unbudgeted work");
        }
        var polls = new AtomicInteger();
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> polls.incrementAndGet() > 8,
                () -> GeologicalContinuousProfile.compile(h, 37.125, -16.375, -3200.125, 1599.75, 128)));
        check(p.equals(GeologicalContinuousProfile.compile(h, 37.125, -16.375, -3200.125, 1599.75, 128)),
                "cancelled scratch does not poison later compilation");
        System.out.println("GEOLOGICAL_CONTINUOUS_PROFILE_OK checks=" + checks
                + " continuous_contacts=true full_point_oracle=true formal_roundoff_proof=false native=false");
    }
    private static GeologicalMaterial materialAt(GeologicalContinuousProfile.Profile p, double y) {
        for (var interval : p.intervals()) if (y >= interval.lowY() && y < interval.highY()) return interval.rock();
        throw new AssertionError("profile gap");
    }
    private static final class BudgetStop extends RuntimeException { }
    private static void rejects(Class<? extends Throwable> type, Runnable operation) {
        try { operation.run(); } catch (Throwable failure) {
            if (type.isInstance(failure)) { checks++; return; }
            throw failure;
        }
        throw new AssertionError("Expected " + type.getSimpleName());
    }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
}
