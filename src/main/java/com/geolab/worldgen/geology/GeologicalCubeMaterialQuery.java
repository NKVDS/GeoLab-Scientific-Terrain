package com.geolab.worldgen.geology;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/** Conservative whole-cube source-property admission for the existing
 * shear/DIKE_X model. Envelopes may refuse homogeneous cubes; dense point
 * sampling is an oracle, never the reason to admit a cube. No occupancy or
 * native authority follows from a source-property result alone. */
public final class GeologicalCubeMaterialQuery {
    public static final String VERSION = "shear-dike-cube-property-envelope-v1";
    private static final long THERMAL_PREPARATION_WORK = 1600;
    private GeologicalCubeMaterialQuery() { }
    public enum Reason { NONE, WORK_EXHAUSTED, SOURCE_BOUNDARY_UNRESOLVED, SOURCE_UNKNOWN, NUMERIC_UNRESOLVED }
    public record CompileOutcome(Optional<Program> program, Reason reason, long workConsumed) {
        public Program requireComplete() {
            return program.orElseThrow(() -> new IllegalStateException("UNKNOWN cube material program: " + reason));
        }
    }
    public record Outcome(Optional<Properties> properties, Reason reason, long workConsumed) {
        public Properties requireComplete() {
            return properties.orElseThrow(() -> new IllegalStateException("UNKNOWN cube material: " + reason));
        }
    }
    public record RegionOutcome(Optional<RegionProperties> properties, Reason reason, int suggestedSplitAxis,
                                double suggestedDirectCut, long workConsumed) { }
    /** The explicit domain flag distinguishes closed proofs from [min,max)
     * proofs. Neither can be used to assert material on excluded high faces. */
    public static final class RegionProperties {
        private final GeologicalHistory.Box box;
        private final GeologicalMaterial reference;
        private final NormalEnvelope normal;
        private final String programFingerprint, historyFingerprint;
        private final boolean halfOpen;
        private RegionProperties(Program p, GeologicalHistory.Box box, Proof proof, boolean halfOpen) {
            this.box = box; reference = proof.reference; normal = proof.normal;
            this.halfOpen = halfOpen;
            programFingerprint = p.fingerprint; historyFingerprint = p.historyFingerprint();
        }
        public GeologicalHistory.Box box() { return box; }
        public GeologicalMaterial referenceMaterial() { return reference; }
        public NormalEnvelope normalEnvelope() { return normal; }
        public String programFingerprint() { return programFingerprint; }
        public String historyFingerprint() { return historyFingerprint; }
        /** true: proof covers [min,max) in EACH axis, not excluded high faces. */
        public boolean halfOpenDomain() { return halfOpen; }
        public boolean occupancyProved() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    private record Proof(GeologicalMaterial reference, NormalEnvelope normal) { }
    /** Raw unnormalized shear-transformed normal envelope. Positive
     * normalization does not change axis dominance in real arithmetic; the
     * FP guard is diagnostic, NOT a formal interval proof of normalization. */
    public record NormalEnvelope(double minX, double maxX, double y, double minZ, double maxZ,
                                 double normalizationRoundoffGuard, OptionalInt dominantAxis) { }
    public static final class Properties {
        private final int x, y, z;
        private final String programFingerprint, historyFingerprint;
        private final GeologicalMaterial reference;
        private final NormalEnvelope normal;
        private Properties(Program p, int x, int y, int z, GeologicalMaterial reference, NormalEnvelope normal) {
            this.x = x; this.y = y; this.z = z; this.reference = reference; this.normal = normal;
            programFingerprint = p.fingerprint; historyFingerprint = p.source.historyFingerprint();
        }
        public int x() { return x; }
        public int y() { return y; }
        public int z() { return z; }
        public String programFingerprint() { return programFingerprint; }
        public String historyFingerprint() { return historyFingerprint; }
        public GeologicalMaterial referenceMaterial() { return reference; }
        public NormalEnvelope normalEnvelope() { return normal; }
        public double solidFraction() { return 1 - reference.properties().porosity(); }
        public double massPerBulkCubicMetreKg() { return solidFraction() * reference.properties().grainDensityKgM3(); }
        public boolean continuousNormalIsConstant() { return false; }
        public boolean occupancyProved() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    private enum Truth { ALL, NONE, MIXED }
    private record Range(double low, double high, boolean highExcluded) {
        Range(double low, double high) { this(low, high, false); }
        private Range {
            if (!Double.isFinite(low) || !Double.isFinite(high) || low > high) throw new Halt(Reason.NUMERIC_UNRESOLVED);
        }
        static Range point(double value) { return new Range(value, value); }
        Range minus(double n) { return new Range(Math.nextDown(low - n), Math.nextUp(high - n)); }
        Range plus(Range n) { return new Range(Math.nextDown(low + n.low), Math.nextUp(high + n.high)); }
        Range minus(Range n) { return new Range(Math.nextDown(low - n.high), Math.nextUp(high - n.low)); }
        Range times(double n) {
            double a = low * n, b = high * n;
            return new Range(Math.nextDown(Math.min(a, b)), Math.nextUp(Math.max(a, b)));
        }
        Range dividedBy(double n) { return new Range(Math.nextDown(low / n), Math.nextUp(high / n)); }
        Range sine() {
            double middle = low + (high - low) / 2;
            double radius = Math.nextUp(Math.max(middle - low, high - middle));
            // |sin(a)-sin(b)| <= |a-b|, plus both Math.sin errors (<=1ulp).
            // Using ulp(1) bounds the absolute error everywhere in [-1,1].
            double error = Math.nextUp(radius + 2 * Math.ulp(1d));
            double value = Math.sin(middle);
            return new Range(Math.max(-Math.nextUp(1d), Math.nextDown(value - error)), Math.min(Math.nextUp(1d), Math.nextUp(value + error)));
        }
        Range abs() {
            return new Range(low <= 0 && high >= 0 ? 0 : Math.min(Math.abs(low), Math.abs(high)), Math.max(Math.abs(low), Math.abs(high)));
        }
        Range hull(Range n) { return new Range(Math.min(low, n.low), Math.max(high, n.high)); }
        Truth halfOpen(double a, double b) {
            return low >= a && (high < b || highExcluded && high == b) ? Truth.ALL
                    : high < a || highExcluded && high == a || low >= b ? Truth.NONE : Truth.MIXED;
        }
        double directCut(double a, double b) {
            // Only untransformed input axes keep openness. All outward FP
            // arithmetic produces CLOSED ranges, even for exact-looking cuts.
            return highExcluded && low < a && a < high ? a : highExcluded && low < b && b < high ? b : Double.NaN;
        }
    }
    private record Envelope(Range x, Range y, Range z) { }
    private static final class Halt extends RuntimeException {
        final Reason reason;
        final int axis;
        final double cut;
        Halt(Reason reason) { this(reason, -1); }
        Halt(Reason reason, int axis) { this(reason, axis, Double.NaN); }
        Halt(Reason reason, int axis, double cut) { this.reason = reason; this.axis = axis; this.cut = cut; }
    }
    private static final class Work {
        final long maximum; long used;
        Work(long maximum) { this.maximum = maximum; }
        void add(long n) {
            PlanningCancellation.checkpoint();
            if (n < 0 || n > maximum - used) throw new Halt(Reason.WORK_EXHAUSTED);
            used += n;
        }
    }
    public static CompileOutcome compile(GeologicalMaterialQueryProgram source, long maximumWork) {
        Objects.requireNonNull(source); PlanningCancellation.checkpoint();
        if (maximumWork < 1) throw new IllegalArgumentException("Positive cube-program preparation allowance required");
        var work = new Work(maximumWork);
        try {
            work.add(1L + source.layers().size() + source.intrusions().size() + source.frame().changes().size());
            var reaches = new ArrayList<Double>();
            for (var d : source.intrusions()) {
                // At most 41 finite heat searches,37 declared time samples each.
                // Charge the cold path even when the existing thermal cache hits.
                work.add(THERMAL_PREPARATION_WORK);
                double reach = d.contactReach();
                if (!Double.isFinite(reach) || reach < 0) throw new Halt(Reason.NUMERIC_UNRESOLVED);
                reaches.add(reach);
            }
            work.add(reaches.size());
            var p = new Program(source, reaches); PlanningCancellation.checkpoint();
            return new CompileOutcome(Optional.of(p), Reason.NONE, work.used);
        } catch (Halt halt) { return new CompileOutcome(Optional.empty(), halt.reason, work.used); }
    }
    public static final class Program {
        private final GeologicalMaterialQueryProgram source;
        private final List<Double> reaches;
        private final String fingerprint;
        private Program(GeologicalMaterialQueryProgram source, List<Double> reaches) {
            this.source = source; this.reaches = List.copyOf(reaches);
            fingerprint = GeologicalHistory.digest(VERSION, source.fingerprint(), this.reaches.toString());
        }
        public String fingerprint() { return fingerprint; }
        public String historyFingerprint() { return source.historyFingerprint(); }
        public boolean publicationAuthorized() { return false; }
        public Outcome cube(int x, int y, int z, long maximumWork) {
            PlanningCancellation.checkpoint();
            if (maximumWork < 1 || x < -30_000_000 || (long) x + 1 > 30_000_000
                    || z < -30_000_000 || (long) z + 1 > 30_000_000 || y < -1_000_000 || (long) y + 1 > 1_000_000)
                throw new IllegalArgumentException("Cube exceeds admitted finite source coordinates/allowance");
            var work = new Work(maximumWork);
            try {
                work.add(1);
                var box = new Envelope(new Range(x, x + 1d), new Range(y, y + 1d), new Range(z, z + 1d));
                var proof = prove(box, x + .5, y + .5, z + .5, false, work);
                work.add(1); var properties = new Properties(this, x, y, z, proof.reference, proof.normal);
                PlanningCancellation.checkpoint(); return new Outcome(Optional.of(properties), Reason.NONE, work.used);
            } catch (Halt halt) { return new Outcome(Optional.empty(), halt.reason, work.used); }
        }
        /** Local envelopes shrink with the requested box. This is a separate
         * observer; historical cube identity, work and refusal policy stay put. */
        public RegionOutcome region(GeologicalHistory.Box b, long maximumWork) {
            return region(b, maximumWork, false);
        }
        /** Exact half-open INPUT support, not an almost-everywhere permission
         * to discard transformed/thermal numerical boundary strips. */
        public RegionOutcome halfOpenRegion(GeologicalHistory.Box b, long maximumWork) {
            return region(b, maximumWork, true);
        }
        private RegionOutcome region(GeologicalHistory.Box b, long maximumWork, boolean halfOpen) {
            Objects.requireNonNull(b); PlanningCancellation.checkpoint();
            if (maximumWork < 1 || b.minX() < -30_000_000 || b.maxX() > 30_000_000
                    || b.minZ() < -30_000_000 || b.maxZ() > 30_000_000 || b.minY() < -1_000_000 || b.maxY() > 1_000_000
                    || b.maxX() - b.minX() > 1 || b.maxY() - b.minY() > 1 || b.maxZ() - b.minZ() > 1)
                throw new IllegalArgumentException("Region exceeds finite unit-box support/allowance");
            var work = new Work(maximumWork);
            try {
                work.add(1);
                var box = new Envelope(new Range(b.minX(), b.maxX(), halfOpen), new Range(b.minY(), b.maxY(), halfOpen), new Range(b.minZ(), b.maxZ(), halfOpen));
                var proof = prove(box, representative(b.minX(), b.maxX(), halfOpen), representative(b.minY(), b.maxY(), halfOpen),
                        representative(b.minZ(), b.maxZ(), halfOpen), true, work);
                work.add(1); var properties = new RegionProperties(this, b, proof, halfOpen);
                PlanningCancellation.checkpoint();
                return new RegionOutcome(Optional.of(properties), Reason.NONE, -1, Double.NaN, work.used);
            } catch (Halt halt) { return new RegionOutcome(Optional.empty(), halt.reason, halt.axis, halt.cut, work.used); }
        }
        private static double representative(double low, double high, boolean halfOpen) {
            double mid = low + (high - low) / 2;
            return halfOpen && mid >= high ? low : mid;
        }
        private Proof prove(Envelope box, double x, double y, double z, boolean localFolds, Work work) {
                for (int i = source.frame().changes().size() - 1; i >= 0; i--) {
                    work.add(1); var fold = (GeologicalFrame.Fold) source.frame().changes().get(i);
                    if (localFolds && fold.order() <= 0) continue;
                    if (fold.amplitudeMetres() != 0) {
                        Range offset;
                        if (localFolds) {
                            work.add(8);
                            offset = box.x.times(Math.cos(fold.strikeRadians())).plus(box.z.times(Math.sin(fold.strikeRadians())))
                                    .times(2 * Math.PI).dividedBy(fold.wavelengthMetres()).sine().times(fold.amplitudeMetres());
                        } else {
                            double amplitude = Math.nextUp(fold.amplitudeMetres() * Math.nextUp(1d));
                            offset = new Range(-amplitude, amplitude);
                        }
                        box = new Envelope(box.x, box.y.minus(offset), box.z);
                    }
                }
                GeologicalMaterial original = null; int originOrder = 0;
                for (int i = source.intrusions().size() - 1; i >= 0; i--) {
                    work.add(1); var d = source.intrusions().get(i); var b = d.body();
                    Truth contained = and(box.x.halfOpen(b.minX(), b.maxX()), and(box.y.halfOpen(b.minY(), b.maxY()), box.z.halfOpen(b.minZ(), b.maxZ())));
                    if (contained == Truth.MIXED) {
                        int axis = box.x.halfOpen(b.minX(), b.maxX()) == Truth.MIXED ? 0
                                : box.z.halfOpen(b.minZ(), b.maxZ()) == Truth.MIXED ? 2 : 1;
                        double cut = axis == 0 ? box.x.directCut(b.minX(), b.maxX()) : axis == 2
                                ? box.z.directCut(b.minZ(), b.maxZ()) : box.y.directCut(b.minY(), b.maxY());
                        throw new Halt(Reason.SOURCE_BOUNDARY_UNRESOLVED, axis, cut);
                    }
                    if (contained == Truth.ALL) { original = d.rock(); originOrder = d.coolingOrder(); break; }
                    work.add(1);
                    if (heated(box, d, reaches.get(i)) == Truth.MIXED) {
                        if (localFolds) work.add(6);
                        throw new Halt(Reason.SOURCE_BOUNDARY_UNRESOLVED,
                                localFolds ? thermalSplitAxis(box, d, reaches.get(i), !source.frame().changes().isEmpty()) : -1);
                    }
                    box = prior(box, d);
                }
                if (original == null) {
                    for (int i = source.layers().size() - 1; i >= 0; i--) {
                        work.add(1); var layer = source.layers().get(i); Truth member = box.y.halfOpen(layer.baseY(), layer.topY());
                        if (member == Truth.MIXED) {
                            double cut = box.y.directCut(layer.baseY(), layer.topY());
                            throw new Halt(Reason.SOURCE_BOUNDARY_UNRESOLVED,
                                    Double.isFinite(cut) ? 1 : localFolds && !source.frame().changes().isEmpty() ? -1 : 1, cut);
                        }
                        if (member == Truth.ALL) { original = layer.material(); break; }
                    }
                    if (original == null) throw new Halt(Reason.SOURCE_UNKNOWN);
                    for (var layer : source.layers()) {
                        work.add(1);
                        if (layer.material().origin().equals(original.origin())) originOrder = layer.result().lithificationOrder();
                    }
                }
                var normal = normal(original.structure(), originOrder, source.frame(), work);
                work.add(1L + 2L * source.layers().size() + 2L * source.intrusions().size() + 3L * source.frame().changes().size());
                return new Proof(source.sample(x, y, z, reaches), normal);
        }
    }
    private static Truth and(Truth a, Truth b) {
        return a == Truth.NONE || b == Truth.NONE ? Truth.NONE : a == Truth.ALL && b == Truth.ALL ? Truth.ALL : Truth.MIXED;
    }
    private static Truth heated(Envelope p, GeologicalHistory.Intrusion d, double reach) {
        if (reach == 0) return Truth.NONE;
        var b = d.body(); double h = d.halfWidth(), margin = 4 * h;
        var edges = List.of(p.y.minus(b.minY()), Range.point(b.maxY()).minus(p.y), p.z.minus(b.minZ()), Range.point(b.maxZ()).minus(p.z));
        double low = Double.POSITIVE_INFINITY, high = Double.POSITIVE_INFINITY;
        for (var e : edges) { low = Math.min(low, e.low); high = Math.min(high, e.high); }
        Truth interior = low >= margin ? Truth.ALL : high < margin ? Truth.NONE : Truth.MIXED;
        var distance = p.x.minus(d.centreX()).abs().minus(h);
        Truth thermal = distance.high < reach ? Truth.ALL : distance.low >= reach ? Truth.NONE : Truth.MIXED;
        return and(interior, thermal);
    }
    private static int thermalSplitAxis(Envelope p, GeologicalHistory.Intrusion d, double reach, boolean folded) {
        var b = d.body(); double h = d.halfWidth(), margin = 4 * h;
        var distance = p.x.minus(d.centreX()).abs().minus(h);
        if (distance.low < reach && distance.high >= reach) return 0;
        var lowerY = p.y.minus(b.minY()); var upperY = Range.point(b.maxY()).minus(p.y);
        if ((lowerY.low < margin && lowerY.high >= margin) || (upperY.low < margin && upperY.high >= margin)) return folded ? -1 : 1;
        return 2;
    }
    private static Envelope prior(Envelope p, GeologicalHistory.Intrusion d) {
        var b = d.body(); Truth plane = and(p.y.halfOpen(b.minY(), b.maxY()), p.z.halfOpen(b.minZ(), b.maxZ()));
        if (plane == Truth.NONE) return p;
        Range shifted;
        if (p.x.high < d.centreX()) shifted = p.x.minus(d.accommodation().leftDisplacementX());
        else if (p.x.low >= d.centreX()) shifted = p.x.minus(d.accommodation().rightDisplacementX());
        else shifted = p.x.minus(d.accommodation().leftDisplacementX()).hull(p.x.minus(d.accommodation().rightDisplacementX()));
        return new Envelope(plane == Truth.ALL ? shifted : p.x.hull(shifted), p.y, p.z);
    }
    private static NormalEnvelope normal(GeologicalMaterial.Structure n, int order, GeologicalFrame frame, Work work) {
        Range x = Range.point(n.normalX()), z = Range.point(n.normalZ()); int changes = 0;
        for (var change : frame.changes()) if (change.order() > order) {
            work.add(1); changes++; var fold = (GeologicalFrame.Fold) change;
            double slope = Math.nextUp(Math.abs(fold.amplitudeMetres() * 2 * Math.PI / fold.wavelengthMetres()) * Math.nextUp(1d));
            Range d = new Range(-slope, slope);
            x = x.minus(d.times(n.normalY()).times(Math.cos(fold.strikeRadians())));
            z = z.minus(d.times(n.normalY()).times(Math.sin(fold.strikeRadians())));
        }
        double magnitude = Math.max(1, Math.max(Math.abs(n.normalY()), Math.max(x.abs().high, z.abs().high)));
        double guard = 128d * (changes + 1) * Math.ulp(magnitude);
        var ax = x.abs(); var az = z.abs(); double ay = Math.abs(n.normalY());
        OptionalInt axis = ay > Math.max(ax.high, az.high) + guard ? OptionalInt.of(1)
                : ax.low > Math.max(ay, az.high) + guard ? OptionalInt.of(0)
                : az.low > Math.max(ay, ax.high) + guard ? OptionalInt.of(2) : OptionalInt.empty();
        return new NormalEnvelope(x.low, x.high, n.normalY(), z.low, z.high, guard, axis);
    }
}
