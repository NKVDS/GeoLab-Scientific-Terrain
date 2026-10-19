package com.geolab.worldgen.geology;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;

/** Continuous vertical intervals for the restricted shear/dike teaching model.
 * Contacts are transported before any voxel quantization. Values within the
 * declared floating-point guard are unresolved, not exact cuts. The guard is
 * a numerical diagnostic, not a formal interval-arithmetic error certificate.
 * No polygon-average, stress, weathering or unsupported history is inferred. */
public final class GeologicalContinuousProfile {
    public static final String VERSION = "continuous-shear-dike-rock-profile-v1";
    private GeologicalContinuousProfile() { }
    interface Source {
        String historyFingerprint();
        List<GeologicalHistory.Layer> layers();
        List<GeologicalHistory.Intrusion> intrusions();
        GeologicalFrame frame();
        GeologicalMaterial sample(double x, double y, double z);
    }
    public static final class IntervalLimitExceeded extends IllegalArgumentException {
        public IntervalLimitExceeded(String detail) { super(detail); }
    }

    public record Interval(double lowY, double highY, GeologicalMaterial rock) {
        public Interval {
            Objects.requireNonNull(rock);
            if (!Double.isFinite(lowY) || !Double.isFinite(highY) || lowY >= highY)
                throw new IllegalArgumentException("Invalid continuous rock interval");
        }
    }
    public record Profile(String historyFingerprint, double x, double z, double lowY, double highY,
                          double boundaryRoundoffMetres, List<Interval> intervals, long workConsumed, String fingerprint) {
        public Profile {
            Objects.requireNonNull(historyFingerprint); Objects.requireNonNull(fingerprint);
            intervals = List.copyOf(intervals);
            if (!Double.isFinite(x) || !Double.isFinite(z) || !Double.isFinite(lowY) || !Double.isFinite(highY)
                    || lowY >= highY || !Double.isFinite(boundaryRoundoffMetres) || boundaryRoundoffMetres <= 0
                    || workConsumed < 1 || intervals.isEmpty() || intervals.getFirst().lowY() != lowY
                    || intervals.getLast().highY() != highY)
                throw new IllegalArgumentException("Invalid complete continuous profile");
            for (int i = 1; i < intervals.size(); i++) if (intervals.get(i - 1).highY() != intervals.get(i).lowY())
                throw new IllegalArgumentException("Continuous profile has a gap/overlap");
        }
    }

    public static Profile compile(GeologicalHistory history, double x, double z, double lowY,
                                  double highY, int maximumIntervals) {
        return compile(history, x, z, lowY, highY, maximumIntervals, ignored -> {});
    }

    /** Charges bounded structural visits before doing the work, including
     * intermediate cuts and conservative full-point history traversal. This
     * is logical preparation work, not a FLOP count or wall-clock guarantee. */
    public static Profile compile(GeologicalHistory history, double x, double z, double lowY,
                                  double highY, int maximumIntervals, java.util.function.LongConsumer consumeWork) {
        Objects.requireNonNull(history); PlanningCancellation.checkpoint();
        requireSupported(history);
        return compile(new Source() {
            @Override public String historyFingerprint() { return history.fingerprint(); }
            @Override public List<GeologicalHistory.Layer> layers() { return history.layers(); }
            @Override public List<GeologicalHistory.Intrusion> intrusions() { return history.intrusions(); }
            @Override public GeologicalFrame frame() { return history.frame(); }
            @Override public GeologicalMaterial sample(double sx, double sy, double sz) { return history.sample(sx, sy, sz); }
        }, x, z, lowY, highY, maximumIntervals, consumeWork);
    }
    static void requireSupported(GeologicalHistory history) {
        if (history.layers().size() > 64 || history.intrusions().size() > 64 || history.frame().changes().size() > 32
                || !history.metamorphism().isEmpty() || !history.unconformities().isEmpty() || history.volcanism().isPresent()
                || history.frame().changes().stream().anyMatch(c -> !(c instanceof GeologicalFrame.Fold))
                || history.intrusions().stream().anyMatch(d -> d.kind() != GeologicalHistory.IntrusionKind.DIKE_X))
            throw new IllegalArgumentException("Continuous profile has no proof for this history");
    }
    static Profile compile(Source history, double x, double z, double lowY,
                           double highY, int maximumIntervals, java.util.function.LongConsumer consumeWork) {
        Objects.requireNonNull(history); PlanningCancellation.checkpoint();
        Objects.requireNonNull(consumeWork);
        long[] consumed = {0};
        java.util.function.LongConsumer work = count -> {
            PlanningCancellation.checkpoint(); consumeWork.accept(count); consumed[0] = Math.addExact(consumed[0], count);
        };
        if (!Double.isFinite(x) || !Double.isFinite(z) || Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000
                || !Double.isFinite(lowY) || !Double.isFinite(highY) || lowY >= highY
                || lowY < -1_000_000 || highY > 1_000_000 || maximumIntervals < 1 || maximumIntervals > 1_000_000)
            throw new IllegalArgumentException("Invalid finite continuous profile support/allowance");
        work.accept(1L + history.layers().size() + history.intrusions().size() + history.frame().changes().size());
        double magnitude = Math.max(1, Math.max(Math.abs(lowY), Math.abs(highY)));
        for (var layer : history.layers()) magnitude = Math.max(magnitude, Math.max(Math.abs(layer.baseY()), Math.abs(layer.topY())));
        for (var change : history.frame().changes()) magnitude += ((GeologicalFrame.Fold) change).amplitudeMetres();
        for (var d : history.intrusions()) magnitude = Math.max(magnitude, Math.max(Math.abs(d.body().minY()), Math.abs(d.body().maxY())));
        if (!Double.isFinite(magnitude) || magnitude > 1_000_000)
            throw new IllegalArgumentException("Continuous profile exceeds numerical guard domain");
        // Diagnostic guard for ordered additions/subtractions. Dense point
        // parity away from it is verified independently; it is not a proof.
        double roundoff = 128d * (history.frame().changes().size() + history.intrusions().size() + 1) * Math.ulp(magnitude);
        var cuts = new TreeSet<Double>(); cuts.add(lowY); cuts.add(highY);
        cuts.addAll(GeologicalRayCompiler.boundaries(history, x, z, lowY, highY, maximumIntervals + 1, work));
        if (cuts.size() > maximumIntervals + 1) throw new IntervalLimitExceeded("Continuous profile exceeds fixed interval allowance");
        var intervals = new ArrayList<Interval>(); Double previous = null;
        for (double end : cuts) {
            PlanningCancellation.checkpoint();
            work.accept(1);
            if (previous != null) {
                if (end - previous <= 2 * roundoff)
                    throw new IllegalArgumentException("Unresolved sub-roundoff geological interval at x=" + x + ",z=" + z
                            + " [" + previous + "," + end + "] guard=" + roundoff);
                work.accept(1L + 2L * history.layers().size() + 2L * history.intrusions().size()
                        + 3L * history.frame().changes().size());
                var material = history.sample(x, previous + (end - previous) / 2, z);
                if (!intervals.isEmpty() && intervals.getLast().rock().equals(material)) {
                    var old = intervals.removeLast(); intervals.add(new Interval(old.lowY(), end, material));
                } else intervals.add(new Interval(previous, end, material));
            }
            previous = end;
        }
        work.accept(intervals.size());
        return new Profile(history.historyFingerprint(), x, z, lowY, highY, roundoff, intervals, consumed[0],
                GeologicalHistory.digest(VERSION, history.historyFingerprint(), Double.toString(x), Double.toString(z),
                        Double.toString(roundoff), intervals.toString()));
    }
}
