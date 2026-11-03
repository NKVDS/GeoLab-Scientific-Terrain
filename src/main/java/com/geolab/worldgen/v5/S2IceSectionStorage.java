package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Geometric closure for an explicitly declared prismatic reach, not an ice-dynamics model.
 * The sampled piecewise-linear bed is extruded over lengthMetres and the transverse ice
 * surface is horizontal. Neither that approximation nor the supplied stock proves a glacier.
 * No along-valley geometry, catchment ownership, transport or erosion is inferred here. */
public final class S2IceSectionStorage {
    public static final String VERSION = "s2-ice-section-storage-v1";
    private static final double RELATIVE_TOLERANCE = 1e-10;
    private S2IceSectionStorage() {}

    public enum Status { COMPLETE, EMPTY, REJECTED, UNSUPPORTED_RANGE, ITERATION_BUDGET, CANCELLED }
    public record Input(String sourceIdentity, String supportId, List<Double> lateralMetres,
                        List<Double> bedMetres, int axisIndex, double lengthMetres,
                        double iceCubicMetres, String evidence) {
        public Input {
            lateralMetres = List.copyOf(lateralMetres);
            bedMetres = List.copyOf(bedMetres);
        }
    }
    public record Geometry(double surfaceMetres, double areaSquareMetres, double leftMetres,
                           double rightMetres, double representedIceCubicMetres,
                           double volumeResidualCubicMetres) {}
    public record Result(Status status, Geometry geometry, String fingerprint) {
        public Result {
            if (status == null || (status == Status.COMPLETE
                    ? geometry == null || fingerprint == null
                    : geometry != null || fingerprint != null))
                throw new IllegalArgumentException("Atomic geometry required");
        }
    }

    public static Result solve(Input in, int maximumIterations, BooleanSupplier cancelled) {
        try {
            require(cancelled != null); poll(cancelled);
            require(in != null && text(in.sourceIdentity()) && text(in.supportId()) && text(in.evidence()));
            require(maximumIterations > 0 && maximumIterations <= 256);
            int n = in.lateralMetres().size();
            require(n >= 3 && n <= 255 && in.bedMetres().size() == n
                    && in.axisIndex() > 0 && in.axisIndex() < n - 1);
            positive(in.lengthMetres()); nonnegative(in.iceCubicMetres());
            double low = Double.POSITIVE_INFINITY;
            for (int i = 0; i < n; i++) {
                poll(cancelled);
                double x = in.lateralMetres().get(i), bed = in.bedMetres().get(i);
                finite(x); finite(bed);
                if (i > 0) positive(x - in.lateralMetres().get(i - 1));
                low = Math.min(low, bed);
            }
            if (in.iceCubicMetres() == 0) return failure(Status.EMPTY);
            double target = in.iceCubicMetres() / in.lengthMetres(); positive(target);
            double high = Math.min(in.bedMetres().get(0), in.bedMetres().get(n - 1));
            if (!(high > low)) return failure(Status.UNSUPPORTED_RANGE);
            finite(high - low);
            double capacity = area(in, high, cancelled);
            if (target > capacity) return failure(Status.UNSUPPORTED_RANGE);
            double level = high;
            for (int iteration = 0; iteration < maximumIterations; iteration++) {
                poll(cancelled);
                double measured = area(in, level, cancelled);
                double volume = measured * in.lengthMetres(); positive(volume);
                if (Math.abs(volume - in.iceCubicMetres()) / in.iceCubicMetres() <= RELATIVE_TOLERANCE)
                    return complete(in, level, measured, volume, cancelled);
                if (measured > target) high = level; else low = level;
                double next = low + (high - low) * .5;
                if (!(next > low && next < high)) return failure(Status.UNSUPPORTED_RANGE);
                level = next;
            }
            return failure(Status.ITERATION_BUDGET);
        } catch (CancellationException stop) { return failure(Status.CANCELLED); }
        catch (IllegalArgumentException | NullPointerException invalid) { return failure(Status.REJECTED); }
    }

    private static double area(Input in, double level, BooleanSupplier cancelled) {
        double total = 0;
        for (int i = 1; i < in.bedMetres().size(); i++) {
            poll(cancelled);
            double a = level - in.bedMetres().get(i - 1), b = level - in.bedMetres().get(i);
            finite(a); finite(b);
            double width = in.lateralMetres().get(i) - in.lateralMetres().get(i - 1);
            double piece = 0;
            if (a > 0 && b > 0) piece = (.5 * a + .5 * b) * width;
            else if (a > 0 || b > 0) {
                double wet = Math.max(a, b), dry = Math.min(a, b);
                double span = wet - dry; positive(span);
                piece = (.5 * wet * (wet / span)) * width;
            }
            nonnegative(piece);
            if (a > 0 || b > 0) positive(piece);
            total += piece; nonnegative(total);
        }
        return total;
    }

    private static Result complete(Input in, double level, double area, double volume,
                                   BooleanSupplier cancelled) {
        int first = -1, last = -1;
        for (int i = 0; i < in.bedMetres().size(); i++) {
            poll(cancelled);
            if (in.bedMetres().get(i) < level) { if (first < 0) first = i; last = i; }
        }
        if (first < 1 || last >= in.bedMetres().size() - 1
                || !(in.bedMetres().get(in.axisIndex()) < level)) return failure(Status.UNSUPPORTED_RANGE);
        for (int i = first; i <= last; i++) {
            poll(cancelled);
            if (!(in.bedMetres().get(i) < level)) return failure(Status.UNSUPPORTED_RANGE);
        }
        double left = crossing(in, first - 1, first, level);
        double right = crossing(in, last + 1, last, level);
        positive(right - left);
        var geometry = new Geometry(level, area, left, right, volume, volume - in.iceCubicMetres());
        var hash = digest();
        for (String s : new String[] {VERSION, in.sourceIdentity(), in.supportId(), in.evidence()}) {
            byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
            hash.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); hash.update(bytes);
        }
        hash.update(ByteBuffer.allocate(8).putInt(in.axisIndex()).putInt(in.bedMetres().size()).array());
        for (double value : new double[] {in.lengthMetres(), in.iceCubicMetres(), level, area, left, right, volume})
            hash.update(ByteBuffer.allocate(8).putDouble(value).array());
        for (int i = 0; i < in.bedMetres().size(); i++) {
            poll(cancelled);
            hash.update(ByteBuffer.allocate(16).putDouble(in.lateralMetres().get(i))
                    .putDouble(in.bedMetres().get(i)).array());
        }
        poll(cancelled);
        return new Result(Status.COMPLETE, geometry, HexFormat.of().formatHex(hash.digest()));
    }
    private static double crossing(Input in, int dry, int wet, double level) {
        double fraction = (in.bedMetres().get(dry) - level)
                / (in.bedMetres().get(dry) - in.bedMetres().get(wet));
        require(Double.isFinite(fraction) && fraction >= 0 && fraction < 1);
        double x = in.lateralMetres().get(dry) + fraction
                * (in.lateralMetres().get(wet) - in.lateralMetres().get(dry));
        finite(x); return x;
    }
    private static Result failure(Status status) { return new Result(status, null, null); }
    private static boolean text(String s) { return s != null && !s.isBlank(); }
    private static void require(boolean valid) { if (!valid) throw new IllegalArgumentException("Invalid reach storage"); }
    private static void finite(double x) { require(Double.isFinite(x)); }
    private static void nonnegative(double x) { require(Double.isFinite(x) && x >= 0); }
    private static void positive(double x) { require(Double.isFinite(x) && x > 0); }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || cancelled.getAsBoolean()) throw new CancellationException();
    }
    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
