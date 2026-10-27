package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Spatially disjoint, fully contained unit-cube WATER intents. This does not
 * quantize the terrain, merge a native solid plan, or authorize publication.
 * No centre-sample depth, whole-lake credit or mutable water bank is used. */
public final class SparseFinalWaterVoxelPlan {
    public static final String MODEL = "finite-pl-water-contained-unit-cubes-v1";
    private SparseFinalWaterVoxelPlan() { }
    public record Limits(int maximumColumns, long maximumVoxels, long maximumWork) {
        public Limits {
            if (maximumColumns < 1 || maximumColumns > 1_000_000 || maximumVoxels < 1 || maximumWork < 1)
                throw new IllegalArgumentException("Invalid finite-water voxel admission");
        }
    }
    public enum Reason { NONE, WATER_UNKNOWN, STRUCTURE_LIMIT, WORK_EXHAUSTED, SUPPORT_UNKNOWN,
        ENVELOPE_UNKNOWN, INVALID_QUANTIZATION }
    /** Complete unit cubes [minY,maxYExclusive); no fractional top-up. */
    public record Range(int minY, int maxYExclusive, String lakeId) {
        public Range {
            if (minY >= maxYExclusive || lakeId == null || lakeId.isBlank())
                throw new IllegalArgumentException("Invalid native-water interval");
        }
        public long voxels() { return (long) maxYExclusive - minY; }
    }
    public record Column(SparseFinalHydrology.WaterFootprint physical, Optional<Range> range,
                         double unrepresentedWaterCubicMetres) {
        public Column { Objects.requireNonNull(physical); range = Objects.requireNonNull(range); }
    }
    public record Accounting(double observedContinuousWaterCubicMetres, long fullUnitVoxelCubes,
                             double unrepresentedContinuousWaterCubicMetres) { }
    public static final class Plan {
        private final String parentFingerprint, waterFingerprint, geometryFingerprint, fingerprint;
        private final StagedMetrePatch.Bounds bounds;
        private final List<Column> columns;
        private final Accounting accounting;
        private Plan(SparseFinalHydrology.Result water, StagedMetrePatch.Bounds bounds, List<Column> columns, Accounting accounting) {
            parentFingerprint = water.parentFingerprint(); waterFingerprint = water.fingerprint(); geometryFingerprint = water.finalGeometryFingerprint();
            this.bounds = bounds; this.columns = List.copyOf(columns); this.accounting = accounting;
            fingerprint = NaturalDigests.digest(MODEL, parentFingerprint, waterFingerprint, geometryFingerprint, bounds.toString(), this.columns.toString(), accounting.toString());
        }
        public String fingerprint() { return fingerprint; }
        public String parentFingerprint() { return parentFingerprint; }
        public String waterFingerprint() { return waterFingerprint; }
        public String finalGeometryFingerprint() { return geometryFingerprint; }
        public StagedMetrePatch.Bounds bounds() { return bounds; }
        public List<Column> columns() { return columns; }
        public Accounting accounting() { return accounting; }
        public boolean publicationAuthorized() { return false; }
        public boolean nativeSolidCompatibilityProved() { return false; }
        public boolean fluidDynamicsVolumeConserved() { return false; }
    }
    public record Outcome(Optional<Plan> plan, Reason reason, String detail, long workConsumed) {
        public Outcome { plan = Objects.requireNonNull(plan); }
        public Plan requireComplete() { return plan.orElseThrow(() -> new IllegalStateException("UNKNOWN native water: " + reason + ": " + detail)); }
    }
    private static final class Stop extends RuntimeException {
        private final Reason reason;
        private Stop(Reason reason, String detail) { super(detail); this.reason = reason; }
    }
    private static final class Work {
        private final long limit; private long used;
        private Work(long limit) { this.limit = limit; }
        private void add(long n) {
            PlanningCancellation.checkpoint();
            if (n < 0 || n > limit - used) throw new Stop(Reason.WORK_EXHAUSTED, "One footprint/clip/quantization allowance exhausted");
            used += n;
        }
    }
    public static Outcome compile(SparseFinalHydrology.Result water, StagedMetrePatch.Bounds bounds, Limits limits) {
        Objects.requireNonNull(water); Objects.requireNonNull(bounds); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        var work = new Work(limits.maximumWork());
        try {
            work.add(1);
            if (water.status() != SparseFinalHydrology.Status.COMPLETE) throw new Stop(Reason.WATER_UNKNOWN, water.reason() + ": " + water.detail());
            long count = (long) bounds.width() * bounds.depth();
            if (count > limits.maximumColumns() || count > limits.maximumWork() - work.used)
                throw new Stop(Reason.STRUCTURE_LIMIT, "Requested footprint count rejected before iteration/allocation");
            if ((long) bounds.minX() + bounds.width() - 1 > Integer.MAX_VALUE
                    || (long) bounds.minZ() + bounds.depth() - 1 > Integer.MAX_VALUE)
                throw new Stop(Reason.STRUCTURE_LIMIT, "Footprint request exceeds integer block coordinates");
            var columns = new ArrayList<Column>((int) count); long cubes = 0; double physical = 0, residual = 0;
            for (long z = bounds.minZ(); z < (long) bounds.minZ() + bounds.depth(); z++)
                for (long x = bounds.minX(); x < (long) bounds.minX() + bounds.width(); x++) {
                    work.add(1); SparseFinalHydrology.WaterFootprint footprint;
                    try { footprint = water.footprint((int) x, (int) z, work::add); }
                    catch (IllegalArgumentException unsupported) { throw new Stop(Reason.SUPPORT_UNKNOWN, unsupported.getMessage()); }
                    Optional<Range> range = Optional.empty();
                    if (footprint.uniformLakeId().isPresent()) {
                        double low = Math.ceil(footprint.maximumSurfaceBoundMetres());
                        double high = Math.floor(footprint.uniformHeadMetres().orElseThrow());
                        if (low < high) {
                            if (low < TallWorldSpec.MIN_Y || high > TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT)
                                throw new Stop(Reason.ENVELOPE_UNKNOWN, "Actual full water cubes exceed native world envelope; no clipping");
                            range = Optional.of(new Range((int) low, (int) high, footprint.uniformLakeId().orElseThrow()));
                        }
                    }
                    long voxels = range.map(Range::voxels).orElse(0L);
                    if (voxels > limits.maximumVoxels() - cubes) throw new Stop(Reason.STRUCTURE_LIMIT, "Actual full-water voxel count exceeds admission");
                    double amount = footprint.waterCubicMetres(), left = amount - voxels;
                    if (!Double.isFinite(amount) || !Double.isFinite(left) || left < 0)
                        throw new Stop(Reason.INVALID_QUANTIZATION, "Contained cube inventory exceeds the measured local continuous water; no top-up/trimming");
                    cubes += voxels; physical += amount; residual += left; columns.add(new Column(footprint, range, left));
                }
            work.add(columns.size() + 1L);
            if (!Double.isFinite(physical) || !Double.isFinite(residual)) throw new Stop(Reason.INVALID_QUANTIZATION, "Nonfinite local water accounting");
            var plan = new Plan(water, bounds, columns, new Accounting(physical, cubes, residual));
            PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(plan), Reason.NONE, "Contained unit-cube water intents; remainder unrepresented, no native solid/fluid/publication approval", work.used);
        } catch (Stop stop) { return new Outcome(Optional.empty(), stop.reason, stop.getMessage(), work.used); }
    }
}
