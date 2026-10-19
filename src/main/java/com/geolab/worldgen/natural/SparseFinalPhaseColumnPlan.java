package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/** Common cut-cell geometry for rock, loose sediment, finite standing water
 * and air on ONE executed final bed. Mixed cells remain mixed; this does not
 * select a block proxy, manufacture whole-voxel stock or solve fluid ticks. */
public final class SparseFinalPhaseColumnPlan {
    public static final String MODEL = "final-pl-joint-phase-cut-cells-v1";
    private static final double TOLERANCE = 1e-9;
    private SparseFinalPhaseColumnPlan() { }
    public record Limits(int maximumCandidates, long maximumWork) {
        public Limits {
            if (maximumCandidates < 1 || maximumCandidates > 1_000_000 || maximumWork < 1)
                throw new IllegalArgumentException("Invalid joint phase admission");
        }
    }
    public enum Phase { ROCK, SEDIMENT, WATER, AIR }
    public enum Reason { NONE, WATER_UNKNOWN, SUPPORT_UNKNOWN, STRUCTURE_LIMIT, WORK_EXHAUSTED, GEOMETRY_UNRESOLVED }
    record LakeHead(String lakeId, double headMetres) { }
    record SourcePatch(SparseHistoryReconstruction.SurfacePatch geometry, Optional<LakeHead> lake) { }
    public record Accounting(double coveredAreaSquareMetres, double rockBulkInNativeEnvelopeCubicMetres,
                             double sedimentBulkCubicMetres, double sedimentSolidCubicMetres,
                             double waterCubicMetres, double airInNativeEnvelopeCubicMetres) { }
    public record PureInterval(int minY, int maxYExclusive, Phase phase, Optional<String> lakeId) {
        public PureInterval {
            Objects.requireNonNull(phase); Objects.requireNonNull(lakeId);
            if (minY < TallWorldSpec.MIN_Y || maxYExclusive > TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT
                    || minY >= maxYExclusive || (phase == Phase.WATER) != lakeId.isPresent())
                throw new IllegalArgumentException("Invalid conservative pure-phase interval");
        }
    }
    /** Raw integrated floating-point volumes are retained, not clamped or
     * normalized. The tolerance is an admission check, not an interval proof. */
    public record Cube(int x, int y, int z, String planFingerprint, double coveredAreaSquareMetres,
                       double rockBulkCubicMetres, double sedimentBulkCubicMetres,
                       Map<String, Double> waterByLakeCubicMetres, double airCubicMetres,
                       Optional<Phase> completePhase) {
        public Cube {
            waterByLakeCubicMetres = Collections.unmodifiableMap(new TreeMap<>(waterByLakeCubicMetres));
            completePhase = Objects.requireNonNull(completePhase);
        }
        public double waterCubicMetres() { double sum = 0; for (var v : waterByLakeCubicMetres.values()) sum += v; return sum; }
        public double totalBulkCubicMetres() { return rockBulkCubicMetres + sedimentBulkCubicMetres + waterCubicMetres() + airCubicMetres; }
        public boolean publicationAuthorized() { return false; }
    }
    public record Outcome(Optional<Plan> plan, Reason reason, String detail, long workConsumed) {
        public Plan requireComplete() { return plan.orElseThrow(() -> new IllegalStateException("UNKNOWN joint phase plan: " + reason + ": " + detail)); }
    }
    public record Measurement(Optional<Cube> cube, Reason reason, String detail, long workConsumed) {
        public Cube requireComplete() { return cube.orElseThrow(() -> new IllegalStateException("UNKNOWN joint phase cube: " + reason + ": " + detail)); }
    }
    public record ChunkOutcome(Optional<ChunkPlan> plan, Reason reason, String detail, long workConsumed) {
        public ChunkPlan requireComplete() { return plan.orElseThrow(() -> new IllegalStateException("UNKNOWN joint phase chunk: " + reason + ": " + detail)); }
    }
    public static final class ChunkPlan {
        private final int chunkX, chunkZ;
        private final String fingerprint, waterFingerprint, geometryFingerprint;
        private final List<Plan> columns;
        private final int admittedCandidates;
        private ChunkPlan(int chunkX, int chunkZ, SparseFinalHydrology.Result water, List<Plan> columns, int candidates) {
            this.chunkX = chunkX; this.chunkZ = chunkZ; this.columns = List.copyOf(columns); admittedCandidates = candidates;
            waterFingerprint = water.fingerprint(); geometryFingerprint = water.finalGeometryFingerprint();
            fingerprint = NaturalDigests.digest(MODEL, "chunk", Integer.toString(chunkX), Integer.toString(chunkZ),
                    waterFingerprint, geometryFingerprint, this.columns.stream().map(Plan::fingerprint).toList().toString());
        }
        public int chunkX() { return chunkX; }
        public int chunkZ() { return chunkZ; }
        public String fingerprint() { return fingerprint; }
        public String waterFingerprint() { return waterFingerprint; }
        public String finalGeometryFingerprint() { return geometryFingerprint; }
        public List<Plan> columns() { return columns; }
        public int admittedCandidates() { return admittedCandidates; }
        public boolean publicationAuthorized() { return false; }
    }
    public static final class Plan {
        private final int x, z;
        private final String waterFingerprint, geometryFingerprint, fingerprint;
        private final List<SourcePatch> patches;
        private final Accounting accounting;
        private final List<PureInterval> pureIntervals;
        private final double polygonArea;
        private final int admittedCandidates;
        private Plan(SparseFinalHydrology.Result water, int x, int z, List<SourcePatch> patches, Accounting accounting,
                     List<PureInterval> pureIntervals, double polygonArea, int candidates) {
            this.x = x; this.z = z; this.patches = List.copyOf(patches); this.accounting = accounting;
            this.pureIntervals = List.copyOf(pureIntervals); this.polygonArea = polygonArea;
            admittedCandidates = candidates;
            waterFingerprint = water.fingerprint(); geometryFingerprint = water.finalGeometryFingerprint();
            fingerprint = NaturalDigests.digest(MODEL, waterFingerprint, geometryFingerprint, Integer.toString(x), Integer.toString(z),
                    this.patches.toString(), accounting.toString());
        }
        public int x() { return x; }
        public int z() { return z; }
        public String fingerprint() { return fingerprint; }
        public String waterFingerprint() { return waterFingerprint; }
        public String finalGeometryFingerprint() { return geometryFingerprint; }
        public Accounting accounting() { return accounting; }
        public List<PureInterval> pureIntervals() { return pureIntervals; }
        public int admittedCandidates() { return admittedCandidates; }
        public boolean publicationAuthorized() { return false; }
        public boolean nativeBlockQuantizationPerformed() { return false; }
        public boolean grainOrMaterialIdentityResolved() { return false; }
        public Measurement measureCube(int y, long maximumWork) {
            return measureCube(y, maximumWork, true);
        }
        Measurement measureCubeClipped(int y, long maximumWork) {
            return measureCube(y, maximumWork, false);
        }
        private Measurement measureCube(int y, long maximumWork, boolean compiledIntervals) {
            if (y < TallWorldSpec.MIN_Y || y >= TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT)
                throw new IllegalArgumentException("Joint cube exceeds native envelope");
            var work = new Work(maximumWork); PlanningCancellation.checkpoint();
            try {
                if (compiledIntervals) for (var interval : pureIntervals) {
                    work.add(1);
                    if (y < interval.minY() || y >= interval.maxYExclusive()) continue;
                    double rock = interval.phase() == Phase.ROCK ? polygonArea : 0;
                    double sediment = interval.phase() == Phase.SEDIMENT ? polygonArea : 0;
                    double water = interval.phase() == Phase.WATER ? polygonArea : 0;
                    double air = accounting.coveredAreaSquareMetres() - rock - sediment - water;
                    var volumes = interval.lakeId().map(id -> Map.of(id, water)).orElseGet(Map::of);
                    work.add(2);
                    var cube = new Cube(x, y, z, fingerprint, accounting.coveredAreaSquareMetres(), rock, sediment, volumes, air,
                            Optional.of(interval.phase()));
                    PlanningCancellation.checkpoint();
                    return new Measurement(Optional.of(cube), Reason.NONE, "Conservative original-triangle pure interval; no block authority", work.used);
                }
                double rock = 0, sediment = 0; var volumes = new TreeMap<String, Double>();
                Phase common = null; boolean uniform = true; String waterLake = null;
                for (var patch : patches) {
                    work.add(1); var g = patch.geometry();
                    double rb = below(g.polygon(), y, false, work), cover = below(g.polygon(), y, true, work);
                    rock += rb; sediment += cover - rb;
                    if (patch.lake().isPresent()) {
                        var lake = patch.lake().orElseThrow();
                        var wet = clip(g.polygon(), lake.headMetres(), true, false, work);
                        double volume = area(wet, work) * clampHead(lake.headMetres(), y) - below(wet, y, true, work);
                        if (volume != 0) volumes.merge(lake.lakeId(), volume, Double::sum);
                    }
                    var phase = fullPhase(patch, y);
                    if (phase == Phase.WATER) {
                        String id = patch.lake().orElseThrow().lakeId();
                        if (waterLake == null) waterLake = id;
                        else if (!waterLake.equals(id)) uniform = false;
                    }
                    if (phase == null) uniform = false;
                    else if (common == null) common = phase;
                    else if (common != phase) uniform = false;
                }
                double water = 0; for (var amount : volumes.values()) { work.add(1); validateVolume(amount, accounting.coveredAreaSquareMetres()); water += amount; }
                double air = accounting.coveredAreaSquareMetres() - rock - sediment - water;
                validateVolume(rock, accounting.coveredAreaSquareMetres()); validateVolume(sediment, accounting.coveredAreaSquareMetres());
                validateVolume(water, accounting.coveredAreaSquareMetres()); validateVolume(air, accounting.coveredAreaSquareMetres());
                work.add(volumes.size() + 1L);
                var cube = new Cube(x, y, z, fingerprint, accounting.coveredAreaSquareMetres(), rock, sediment, volumes, air,
                        uniform ? Optional.ofNullable(common) : Optional.empty());
                PlanningCancellation.checkpoint(); return new Measurement(Optional.of(cube), Reason.NONE, "Joint physical cut cell; mixed phases have no block authority", work.used);
            } catch (Stop stop) { return new Measurement(Optional.empty(), stop.reason, stop.getMessage(), work.used); }
        }
    }
    public static Outcome compile(SparseFinalHydrology.Result water, int x, int z, Limits limits) {
        Objects.requireNonNull(water); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        var work = new Work(limits.maximumWork());
        try {
            work.add(1);
            if (water.status() != SparseFinalHydrology.Status.COMPLETE) throw new Stop(Reason.WATER_UNKNOWN, "Requires complete same-bed finite water");
            List<SourcePatch> patches;
            int[] candidates = {0};
            try {
                patches = water.phasePatches(x, z, work::add, n -> {
                    if (n > limits.maximumCandidates()) throw new Stop(Reason.STRUCTURE_LIMIT, "Actual footprint candidates exceed admission before retention");
                    candidates[0] = n;
                });
            } catch (IllegalArgumentException unsupported) { throw new Stop(Reason.SUPPORT_UNKNOWN, unsupported.getMessage()); }
            double covered = 0, polygonArea = 0, rock = 0, sediment = 0, solid = 0, stored = 0;
            for (var patch : patches) {
                work.add(1); var g = patch.geometry(); covered += g.areaSquareMetres(); solid += g.sedimentSolidCubicMetres();
                polygonArea += area(g.polygon(), work);
                if (g.sourceTriangleMinimumBedrockYMetres() < TallWorldSpec.MIN_Y
                        || g.sourceTriangleMaximumSurfaceYMetres() > TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT)
                    throw new Stop(Reason.GEOMETRY_UNRESOLVED, "No clipping of geological solid to native envelope");
                rock += integral(g.polygon(), false, TallWorldSpec.MIN_Y, work);
                sediment += integralThickness(g.polygon(), work);
                if (patch.lake().isPresent()) {
                    var lake = patch.lake().orElseThrow();
                    if (lake.headMetres() > TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT) throw new Stop(Reason.GEOMETRY_UNRESOLVED, "Water exceeds native envelope");
                    var wet = clip(g.polygon(), lake.headMetres(), true, false, work);
                    stored -= integral(wet, true, lake.headMetres(), work);
                }
            }
            if (!Double.isFinite(covered) || Math.abs(covered - 1) > TOLERANCE) throw new Stop(Reason.GEOMETRY_UNRESOLVED, "Incomplete/overlapping unit footprint");
            double air = covered * TallWorldSpec.HEIGHT - rock - sediment - stored;
            for (double v : new double[]{rock, sediment, solid, stored, air}) validateVolume(v, TallWorldSpec.HEIGHT);
            if (Math.abs(polygonArea - covered) > TOLERANCE) throw new Stop(Reason.GEOMETRY_UNRESOLVED, "Polygon and integrated basis areas disagree");
            if (solid > sediment + TOLERANCE) throw new Stop(Reason.GEOMETRY_UNRESOLVED, "Sediment solid exceeds its physical bulk");
            var intervals = pureIntervals(patches, work);
            work.add(patches.size() + 1L);
            var plan = new Plan(water, x, z, patches, new Accounting(covered, rock, sediment, solid, stored, air), intervals, polygonArea, candidates[0]);
            PlanningCancellation.checkpoint(); return new Outcome(Optional.of(plan), Reason.NONE, "Same-bed joint phase geometry; no material/grain/native block selection", work.used);
        } catch (Stop stop) { return new Outcome(Optional.empty(), stop.reason, stop.getMessage(), work.used); }
    }
    /** Limits cover all256 columns and all candidate admissions, not256 fresh
     * allowances. A failed/cancelled request exposes no partial chunk plan. */
    public static ChunkOutcome compileChunk(SparseFinalHydrology.Result water, int chunkX, int chunkZ, Limits limits) {
        Objects.requireNonNull(water); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        int minX = Math.multiplyExact(chunkX, 16), minZ = Math.multiplyExact(chunkZ, 16);
        Math.addExact(minX, 15); Math.addExact(minZ, 15);
        var work = new Work(limits.maximumWork());
        try {
            work.add(1);
            if (water.status() != SparseFinalHydrology.Status.COMPLETE) throw new Stop(Reason.WATER_UNKNOWN, "Requires complete same-bed finite water");
            var columns = new ArrayList<Plan>(256); int candidates = 0;
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                work.add(1);
                if (candidates == limits.maximumCandidates()) throw new Stop(Reason.STRUCTURE_LIMIT, "Joint chunk candidate ownership exhausted");
                if (work.used == work.limit) throw new Stop(Reason.WORK_EXHAUSTED, "No column work allowance remains");
                var outcome = compile(water, minX + x, minZ + z,
                        new Limits(limits.maximumCandidates() - candidates, work.limit - work.used));
                work.add(outcome.workConsumed());
                if (outcome.plan().isEmpty()) throw new Stop(outcome.reason(), outcome.detail());
                var column = outcome.requireComplete(); candidates = Math.addExact(candidates, column.admittedCandidates());
                columns.add(column);
            }
            work.add(257);
            var plan = new ChunkPlan(chunkX, chunkZ, water, columns, candidates);
            PlanningCancellation.checkpoint();
            return new ChunkOutcome(Optional.of(plan), Reason.NONE, "Complete256-column physical phases; no native/material authority", work.used);
        } catch (Stop stop) { return new ChunkOutcome(Optional.empty(), stop.reason, stop.getMessage(), work.used); }
    }
    private static List<PureInterval> pureIntervals(List<SourcePatch> patches, Work work) {
        double minBed = Double.POSITIVE_INFINITY, maxBed = Double.NEGATIVE_INFINITY;
        double minSurface = Double.POSITIVE_INFINITY, maxSurface = Double.NEGATIVE_INFINITY;
        double maxHead = TallWorldSpec.MIN_Y, commonHead = Double.NaN;
        String commonLake = null; boolean sameLake = true;
        for (var p : patches) {
            work.add(1); var g = p.geometry();
            minBed = Math.min(minBed, g.sourceTriangleMinimumBedrockYMetres());
            maxBed = Math.max(maxBed, g.sourceTriangleMaximumBedrockYMetres());
            minSurface = Math.min(minSurface, g.sourceTriangleMinimumSurfaceYMetres());
            maxSurface = Math.max(maxSurface, g.sourceTriangleMaximumSurfaceYMetres());
            if (p.lake().isEmpty()) sameLake = false;
            else {
                var lake = p.lake().orElseThrow(); maxHead = Math.max(maxHead, lake.headMetres());
                if (commonLake == null) { commonLake = lake.lakeId(); commonHead = lake.headMetres(); }
                else if (!commonLake.equals(lake.lakeId()) || Double.compare(commonHead, lake.headMetres()) != 0) sameLake = false;
            }
        }
        var intervals = new ArrayList<PureInterval>(4);
        interval(intervals, TallWorldSpec.MIN_Y, (int) Math.floor(minBed), Phase.ROCK, Optional.empty(), work);
        interval(intervals, (int) Math.ceil(maxBed), (int) Math.floor(minSurface), Phase.SEDIMENT, Optional.empty(), work);
        if (sameLake) interval(intervals, (int) Math.ceil(maxSurface), (int) Math.floor(commonHead), Phase.WATER, Optional.of(commonLake), work);
        interval(intervals, (int) Math.ceil(Math.max(maxSurface, maxHead)), TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT, Phase.AIR, Optional.empty(), work);
        return List.copyOf(intervals);
    }
    private static void interval(List<PureInterval> out, int min, int max, Phase phase, Optional<String> lake, Work work) {
        work.add(1); if (min < max) out.add(new PureInterval(min, max, phase, lake));
    }
    private static Phase fullPhase(SourcePatch patch, int y) {
        var g = patch.geometry();
        if (g.sourceTriangleMinimumBedrockYMetres() >= (long) y + 1) return Phase.ROCK;
        if (g.sourceTriangleMaximumBedrockYMetres() <= y && g.sourceTriangleMinimumSurfaceYMetres() >= (long) y + 1) return Phase.SEDIMENT;
        if (g.sourceTriangleMaximumSurfaceYMetres() > y) return null;
        if (patch.lake().isEmpty() || patch.lake().orElseThrow().headMetres() <= y) return Phase.AIR;
        return patch.lake().orElseThrow().headMetres() >= (long) y + 1 ? Phase.WATER : null;
    }
    private static double clampHead(double h, int y) { return Math.max(0, Math.min(1, h - y)); }
    private static double below(List<SparseHistoryReconstruction.SurfacePoint> polygon, int y, boolean surface, Work work) {
        if (polygon.size() < 3) return 0;
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (var p : polygon) { work.add(1); double h = height(p, surface); min = Math.min(min, h); max = Math.max(max, h); }
        if (max <= y) return 0;
        if (min >= (long) y + 1) return area(polygon, work);
        var above = clip(polygon, y, surface, true, work);
        var full = clip(above, (long) y + 1, surface, true, work);
        var partial = clip(above, (long) y + 1, surface, false, work);
        return area(full, work) + integral(partial, surface, y, work);
    }
    private static double height(SparseHistoryReconstruction.SurfacePoint p, boolean surface) { return surface ? p.surfaceYMetres() : p.bedrockYMetres(); }
    private static List<SparseHistoryReconstruction.SurfacePoint> clip(List<SparseHistoryReconstruction.SurfacePoint> input,
                                                                      double plane, boolean surface, boolean greater, Work work) {
        var out = new ArrayList<SparseHistoryReconstruction.SurfacePoint>();
        for (int i = 0; i < input.size(); i++) {
            work.add(1); var a = input.get(i); var b = input.get((i + 1) % input.size());
            double av = height(a, surface), bv = height(b, surface);
            boolean ai = greater ? av >= plane : av <= plane, bi = greater ? bv >= plane : bv <= plane;
            if (ai) out.add(a);
            if (ai != bi) {
                double f = (plane - av) / (bv - av);
                out.add(new SparseHistoryReconstruction.SurfacePoint(a.xMetres() + f * (b.xMetres() - a.xMetres()),
                        a.zMetres() + f * (b.zMetres() - a.zMetres()), a.bedrockYMetres() + f * (b.bedrockYMetres() - a.bedrockYMetres()),
                        a.surfaceYMetres() + f * (b.surfaceYMetres() - a.surfaceYMetres())));
            }
        }
        return out;
    }
    private static double triangleArea(SparseHistoryReconstruction.SurfacePoint a, SparseHistoryReconstruction.SurfacePoint b,
                                       SparseHistoryReconstruction.SurfacePoint c) {
        return Math.abs((b.xMetres() - a.xMetres()) * (c.zMetres() - a.zMetres()) - (c.xMetres() - a.xMetres()) * (b.zMetres() - a.zMetres())) / 2;
    }
    private static double area(List<SparseHistoryReconstruction.SurfacePoint> polygon, Work work) {
        double sum = 0;
        for (int i = 1; i + 1 < polygon.size(); i++) { work.add(1); sum += triangleArea(polygon.getFirst(), polygon.get(i), polygon.get(i + 1)); }
        return sum;
    }
    private static double integral(List<SparseHistoryReconstruction.SurfacePoint> polygon, boolean surface, double baseline, Work work) {
        double sum = 0;
        for (int i = 1; i + 1 < polygon.size(); i++) {
            work.add(1); var a = polygon.getFirst(); var b = polygon.get(i); var c = polygon.get(i + 1);
            sum += triangleArea(a, b, c) * ((height(a, surface) - baseline) + (height(b, surface) - baseline) + (height(c, surface) - baseline)) / 3;
        }
        return sum;
    }
    private static double integralThickness(List<SparseHistoryReconstruction.SurfacePoint> polygon, Work work) {
        double sum = 0;
        for (int i = 1; i + 1 < polygon.size(); i++) {
            work.add(1); var a = polygon.getFirst(); var b = polygon.get(i); var c = polygon.get(i + 1);
            sum += triangleArea(a, b, c) * ((a.surfaceYMetres() - a.bedrockYMetres()) + (b.surfaceYMetres() - b.bedrockYMetres())
                    + (c.surfaceYMetres() - c.bedrockYMetres())) / 3;
        }
        return sum;
    }
    private static void validateVolume(double value, double upper) {
        if (!Double.isFinite(value) || value < -TOLERANCE || value > upper + TOLERANCE)
            throw new Stop(Reason.GEOMETRY_UNRESOLVED, "Joint phase volume fails unmodified floating-point admission: " + value);
    }
    private static final class Stop extends RuntimeException {
        final Reason reason;
        Stop(Reason reason, String detail) { super(detail); this.reason = reason; }
    }
    private static final class Work {
        final long limit; long used;
        Work(long limit) { if (limit < 1) throw new IllegalArgumentException("Positive phase query allowance required"); this.limit = limit; }
        void add(long n) {
            PlanningCancellation.checkpoint();
            if (n < 0 || n > limit - used) throw new Stop(Reason.WORK_EXHAUSTED, "One phase clipping/measurement allowance exhausted");
            used += n;
        }
    }
}
