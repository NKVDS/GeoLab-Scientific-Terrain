package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseFinalPhaseColumnPlan;
import com.geolab.worldgen.natural.SparseFinalSedimentQuery;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/** Same-footprint phase/source query. Source allocation constraints describe
 * ALL possible vertical redistributions, not a fabricated sorting law or
 * spendable per-cell stock. No native quantization/publication is performed. */
public final class CausalJointColumnQuery {
    public static final String VERSION = "same-footprint-phase-rock-sediment-constraints-v1";
    public static final String RANGE_EXECUTOR = "original-triangle-pure-fluid-air-range-v1";
    public static final String SPATIAL_GEOMETRY_EXECUTOR = "same-footprint-phase-rock-deferred-spatial-sources-v1";
    private CausalJointColumnQuery() { }
    public record Limits(int maximumCandidatesPerStage, int maximumComponents, long maximumWork) {
        public Limits {
            if (maximumCandidatesPerStage < 1 || maximumCandidatesPerStage > 1_000_000
                    || maximumComponents < 1 || maximumComponents > 1_000_000 || maximumWork < 1)
                throw new IllegalArgumentException("Invalid joint source allowance");
        }
    }
    public enum Obligation { MIXED_ROCK_SOURCE, INTACT_ROCK_UNRESOLVED, SEDIMENT_PACKING_UNRESOLVED,
        SEDIMENT_VERTICAL_SOURCES, SEDIMENT_GRAINS, MIXED_NATIVE_REPRESENTATION,
        SEDIMENT_NATIVE_SOURCE_ALLOCATION, SEDIMENT_PHASE_GEOMETRY_ALIGNMENT }
    public enum MaterialResolution { INTACT_ROCK, AIR, WATER, UNRESOLVED }
    public record Outcome(Optional<Plan> plan, String reason, long workConsumed) {
        public Plan requireComplete() { return plan.orElseThrow(() -> new IllegalStateException("UNKNOWN joint column: " + reason)); }
    }
    public record CellOutcome(Optional<Cell> cell, String reason, long workConsumed) {
        public Cell requireComplete() { return cell.orElseThrow(() -> new IllegalStateException("UNKNOWN joint cell: " + reason)); }
    }
    public record RangeOutcome(Optional<FluidAirRange> range, String reason, long workConsumed) { }
    /** A proven original-triangle pure interval, not a sampled/coarsened run.
     * Per-cube raw FP volumes are constant on this interval and NOT rounded.
     * No rock/source/vertical sediment/native authority is provided. */
    public static final class FluidAirRange {
        private final String planFingerprint;
        private final int minY, maxYExclusive;
        private final MaterialResolution material;
        private final SparseFinalPhaseColumnPlan.Cube first;
        private FluidAirRange(Plan plan, int minY, int maxYExclusive, MaterialResolution material,
                              SparseFinalPhaseColumnPlan.Cube first) {
            planFingerprint = plan.fingerprint; this.minY = minY; this.maxYExclusive = maxYExclusive;
            this.material = material; this.first = first;
        }
        public String planFingerprint() { return planFingerprint; }
        public String executionRecipe() { return RANGE_EXECUTOR; }
        public int minY() { return minY; }
        public int maxYExclusive() { return maxYExclusive; }
        public MaterialResolution materialResolution() { return material; }
        public SparseFinalPhaseColumnPlan.Cube firstCube() { return first; }
        public boolean publicationAuthorized() { return false; }
    }
    public record SourceRange(String componentId, GeologicalMaterial sourceRock,
                              double minimumSolidCubicMetres, double maximumSolidCubicMetres) { }
    public static final class SedimentConstraints {
        private final double nominalSolid, minimumDensity, maximumDensity, numericalSlack;
        private final List<SourceRange> sources;
        private SedimentConstraints(double solid, double minimumDensity, double maximumDensity,
                                    double slack, List<SourceRange> sources) {
            nominalSolid = solid; this.minimumDensity = minimumDensity; this.maximumDensity = maximumDensity;
            numericalSlack = slack; this.sources = List.copyOf(sources);
        }
        public double nominalSolidCubicMetres() { return nominalSolid; }
        public double minimumGrainDensityKgM3() { return minimumDensity; }
        public double maximumGrainDensityKgM3() { return maximumDensity; }
        public double nominalMinimumMassKg() { return nominalSolid * minimumDensity; }
        public double nominalMaximumMassKg() { return nominalSolid * maximumDensity; }
        public OptionalDouble densityIndependentOfVerticalSourcesMassKg() {
            return minimumDensity == maximumDensity ? OptionalDouble.of(nominalSolid * minimumDensity) : OptionalDouble.empty();
        }
        public double numericalSlackSolidCubicMetres() { return numericalSlack; }
        public List<SourceRange> sourceConstraints() { return sources; }
        public boolean sourceAllocationsKnown() { return false; }
        public boolean intactSourceFabricInherited() { return false; }
        public boolean spendableInventory() { return false; }
        public boolean formalFloatingPointEnclosure() { return false; }
    }
    public static final class Cell {
        private final String planFingerprint;
        private final SparseFinalPhaseColumnPlan.Cube phases;
        private final Optional<CausalRockEvolutionCompiler.RockCube> rock;
        private final Optional<SedimentConstraints> sediment;
        private final List<Obligation> obligations;
        private final MaterialResolution material;
        private Cell(Plan plan, SparseFinalPhaseColumnPlan.Cube phases, Optional<CausalRockEvolutionCompiler.RockCube> rock,
                     Optional<SedimentConstraints> sediment, EnumSet<Obligation> obligations, MaterialResolution material) {
            planFingerprint = plan.fingerprint; this.phases = phases; this.rock = rock; this.sediment = sediment;
            this.obligations = List.copyOf(obligations); this.material = material;
        }
        public String planFingerprint() { return planFingerprint; }
        public SparseFinalPhaseColumnPlan.Cube phases() { return phases; }
        public Optional<CausalRockEvolutionCompiler.RockCube> intactRock() { return rock; }
        public Optional<SedimentConstraints> sediment() { return sediment; }
        public List<Obligation> unresolvedObligations() { return obligations; }
        public MaterialResolution materialResolution() { return material; }
        public boolean nativeBlockQuantizationPerformed() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    private static final class Halt extends RuntimeException {
        final String reason;
        Halt(String reason) { this.reason = reason; }
    }
    private static final class Work {
        final long limit; long used;
        Work(long limit) { if (limit < 1) throw new IllegalArgumentException("Positive joint allowance required"); this.limit = limit; }
        void add(long n) {
            PlanningCancellation.checkpoint();
            if (n < 0 || n > limit - used) throw new Halt("WORK_EXHAUSTED"); used += n;
        }
        long remaining() { if (used == limit) throw new Halt("WORK_EXHAUSTED"); return limit - used; }
    }
    /** Actual private-constructed products are checked before any footprint
     * work. This factory is not an approval API for caller-made cube records. */
    static Outcome compile(SparseFinalHydrology.Result water, CausalRockEvolutionCompiler.RockQuery rock,
                           SparseFinalSedimentQuery.Program sediment, int x, int z, Limits limits) {
        return compile(water, rock, sediment, x, z, limits, true);
    }
    static Outcome compileForSpatialSources(SparseFinalHydrology.Result water, CausalRockEvolutionCompiler.RockQuery rock,
                                             SparseFinalSedimentQuery.Program sediment, int x, int z, Limits limits) {
        return compile(water, rock, sediment, x, z, limits, false);
    }
    private static Outcome compile(SparseFinalHydrology.Result water, CausalRockEvolutionCompiler.RockQuery rock,
                                   SparseFinalSedimentQuery.Program sediment, int x, int z, Limits limits, boolean aggregateConstraints) {
        Objects.requireNonNull(water); Objects.requireNonNull(rock); Objects.requireNonNull(sediment); Objects.requireNonNull(limits);
        PlanningCancellation.checkpoint();
        if (!water.finalGeometryFingerprint().equals(rock.finalGeometryFingerprint())
                || !water.finalGeometryFingerprint().equals(sediment.finalGeometryFingerprint()))
            return new Outcome(Optional.empty(), "SOURCE_MISMATCH", 0);
        var work = new Work(limits.maximumWork());
        try {
            work.add(1);
            var phases = SparseFinalPhaseColumnPlan.compile(water, x, z,
                    new SparseFinalPhaseColumnPlan.Limits(limits.maximumCandidatesPerStage(), work.remaining()));
            work.add(phases.workConsumed());
            if (phases.plan().isEmpty()) throw new Halt("PHASE_" + phases.reason());
            var p = phases.requireComplete();
            var source = rock.columnFromPhases(p, work.remaining());
            work.add(source.workConsumed());
            if (source.column().isEmpty()) throw new Halt("ROCK_" + source.reason());
            Optional<SparseFinalSedimentQuery.Inventory> inventory = Optional.empty();
            if (p.accounting().sedimentBulkCubicMetres() < 0) throw new Halt("NEGATIVE_RAW_SEDIMENT");
            if (aggregateConstraints && p.accounting().sedimentBulkCubicMetres() > 0) {
                var result = sediment.inventory(x, z, x + 1d, z + 1d,
                        new SparseFinalSedimentQuery.Limits(limits.maximumCandidatesPerStage(), limits.maximumComponents(), work.remaining()));
                work.add(result.workConsumed());
                if (result.inventory().isEmpty()) throw new Halt("SEDIMENT_" + result.reason());
                inventory = result.inventory();
                if (Math.abs(inventory.orElseThrow().bulkCubicMetres() - p.accounting().sedimentBulkCubicMetres())
                        > sediment.executedRelativeTolerance() * Math.max(1, inventory.orElseThrow().bulkCubicMetres()))
                    throw new Halt("GEOMETRY_INVENTORY_MISMATCH");
            }
            work.add(1);
            var plan = new Plan(p, source.requireComplete(), inventory,
                    aggregateConstraints ? sediment.uniformSedimentPorosity() : OptionalDouble.empty(),
                    sediment.executedRelativeTolerance(), aggregateConstraints);
            PlanningCancellation.checkpoint(); return new Outcome(Optional.of(plan), "NONE", work.used);
        } catch (Halt halted) { return new Outcome(Optional.empty(), halted.reason, work.used); }
    }
    public static final class Plan {
        private final SparseFinalPhaseColumnPlan.Plan phases;
        private final CausalRockEvolutionCompiler.RockColumn rock;
        private final Optional<SparseFinalSedimentQuery.Inventory> sediment;
        private final OptionalDouble porosity;
        private final double tolerance;
        private final String fingerprint;
        private Plan(SparseFinalPhaseColumnPlan.Plan phases, CausalRockEvolutionCompiler.RockColumn rock,
                     Optional<SparseFinalSedimentQuery.Inventory> sediment, OptionalDouble porosity, double tolerance, boolean aggregateConstraints) {
            this.phases = phases; this.rock = rock; this.sediment = sediment; this.porosity = porosity; this.tolerance = tolerance;
            fingerprint = GeologicalHistory.digest(aggregateConstraints ? VERSION : SPATIAL_GEOMETRY_EXECUTOR, phases.fingerprint(), rock.fingerprint(), porosity.toString(),
                    Double.toHexString(tolerance), sediment.map(s -> s.programFingerprint() + "/" + s.components()).orElse("NO_SEDIMENT"));
        }
        public int x() { return phases.x(); }
        public int z() { return phases.z(); }
        public String fingerprint() { return fingerprint; }
        public String finalGeometryFingerprint() { return phases.finalGeometryFingerprint(); }
        public String finalWaterFingerprint() { return phases.waterFingerprint(); }
        public SparseFinalPhaseColumnPlan.Accounting phaseAccounting() { return phases.accounting(); }
        public Optional<SparseFinalSedimentQuery.Inventory> wholeColumnSedimentInventory() { return sediment; }
        public boolean aggregateSourceInventoryPrepared() { return sediment.isPresent(); }
        public boolean publicationAuthorized() { return false; }
        /** Fall back to cell() when no original-triangle pure air/water
         * interval covers the requested start. Work is still consumed on miss. */
        public RangeOutcome fluidAirRange(int minY, int maxYExclusive, long maximumWork) {
            int bottom = com.geolab.worldgen.height.TallWorldSpec.MIN_Y;
            if (minY < bottom || maxYExclusive > bottom + com.geolab.worldgen.height.TallWorldSpec.HEIGHT || minY >= maxYExclusive)
                throw new IllegalArgumentException("Invalid fluid/air range");
            PlanningCancellation.checkpoint(); var work = new Work(maximumWork);
            try {
                for (var interval : phases.pureIntervals()) {
                    work.add(1);
                    if (minY < interval.minY() || minY >= interval.maxYExclusive()
                            || interval.phase() != SparseFinalPhaseColumnPlan.Phase.AIR && interval.phase() != SparseFinalPhaseColumnPlan.Phase.WATER) continue;
                    var measured = phases.measureCube(minY, work.remaining()); work.add(measured.workConsumed());
                    if (measured.cube().isEmpty()) throw new Halt("PHASE_" + measured.reason());
                    var cube = measured.requireComplete();
                    if (negative(cube)) throw new Halt("NEGATIVE_RAW_PHASE");
                    if (cube.completePhase().orElse(null) != interval.phase()) throw new Halt("PHASE_RANGE_MISMATCH");
                    work.add(1);
                    var result = new FluidAirRange(this, minY, Math.min(maxYExclusive, interval.maxYExclusive()),
                            interval.phase() == SparseFinalPhaseColumnPlan.Phase.AIR ? MaterialResolution.AIR : MaterialResolution.WATER, cube);
                    PlanningCancellation.checkpoint(); return new RangeOutcome(Optional.of(result), "NONE", work.used);
                }
                return new RangeOutcome(Optional.empty(), "NO_PURE_FLUID_AIR_RANGE", work.used);
            } catch (Halt halted) { return new RangeOutcome(Optional.empty(), halted.reason, work.used); }
        }
        public CellOutcome cell(int y, long maximumWork) {
            PlanningCancellation.checkpoint(); var work = new Work(maximumWork);
            try {
                var measured = phases.measureCube(y, work.remaining()); work.add(measured.workConsumed());
                if (measured.cube().isEmpty()) throw new Halt("PHASE_" + measured.reason());
                var cube = measured.requireComplete();
                if (negative(cube)) throw new Halt("NEGATIVE_RAW_PHASE");
                var obligations = EnumSet.noneOf(Obligation.class);
                Optional<CausalRockEvolutionCompiler.RockCube> intact = Optional.empty();
                Optional<SedimentConstraints> loose = Optional.empty();
                var material = MaterialResolution.UNRESOLVED;
                if (cube.completePhase().orElse(null) == SparseFinalPhaseColumnPlan.Phase.ROCK) {
                    var source = rock.cube(y, work.remaining()); work.add(source.workConsumed());
                    if (source.cube().isPresent()) { intact = source.cube(); material = MaterialResolution.INTACT_ROCK; }
                    else if (source.reason().contains("WORK_EXHAUSTED")) throw new Halt("WORK_EXHAUSTED");
                    else obligations.add(Obligation.INTACT_ROCK_UNRESOLVED);
                } else if (cube.rockBulkCubicMetres() > 0) obligations.add(Obligation.MIXED_ROCK_SOURCE);
                if (cube.completePhase().orElse(null) == SparseFinalPhaseColumnPlan.Phase.AIR) material = MaterialResolution.AIR;
                if (cube.completePhase().orElse(null) == SparseFinalPhaseColumnPlan.Phase.WATER) material = MaterialResolution.WATER;
                if (cube.sedimentBulkCubicMetres() > 0) {
                    obligations.add(Obligation.SEDIMENT_VERTICAL_SOURCES); obligations.add(Obligation.SEDIMENT_GRAINS);
                    if (porosity.isEmpty()) obligations.add(Obligation.SEDIMENT_PACKING_UNRESOLVED);
                    else {
                        var inventory = sediment.orElseThrow(() -> new Halt("SEDIMENT_STOCK_MISSING"));
                        loose = Optional.of(constraints(inventory, cube.sedimentBulkCubicMetres() * (1 - porosity.getAsDouble()), tolerance, work));
                    }
                }
                if (cube.completePhase().isEmpty()) obligations.add(Obligation.MIXED_NATIVE_REPRESENTATION);
                work.add(1 + obligations.size());
                var cell = new Cell(this, cube, intact, loose, obligations, material); PlanningCancellation.checkpoint();
                return new CellOutcome(Optional.of(cell), "NONE", work.used);
            } catch (Halt halted) { return new CellOutcome(Optional.empty(), halted.reason, work.used); }
        }
    }
    private static boolean negative(SparseFinalPhaseColumnPlan.Cube cube) {
        return cube.rockBulkCubicMetres() < 0 || cube.sedimentBulkCubicMetres() < 0 || cube.waterCubicMetres() < 0 || cube.airCubicMetres() < 0
                || cube.waterByLakeCubicMetres().values().stream().anyMatch(v -> v < 0);
    }
    private static SedimentConstraints constraints(SparseFinalSedimentQuery.Inventory inventory, double solid, double tolerance, Work work) {
        double all = inventory.sourcedSolidCubicMetres();
        if (!Double.isFinite(solid) || solid < 0 || all <= 0) throw new Halt("SEDIMENT_CONSTRAINT_UNRESOLVED");
        double slack = Math.max(tolerance * Math.max(1, Math.max(solid, all)), 64 * Math.ulp(Math.max(1, Math.max(solid, all))));
        if (solid > all + slack) throw new Halt("SEDIMENT_CONSTRAINT_UNRESOLVED");
        double lowDensity = Double.POSITIVE_INFINITY, highDensity = Double.NEGATIVE_INFINITY;
        var ranges = new ArrayList<SourceRange>();
        for (var source : inventory.components()) {
            work.add(1); if (source.solidCubicMetres() == 0) continue;
            double density = source.sourceRock().properties().grainDensityKgM3();
            lowDensity = Math.min(lowDensity, density); highDensity = Math.max(highDensity, density);
            // Frechet bounds with explicit numerical slack, NOT an allocation.
            double low = Math.max(0, Math.nextDown(source.solidCubicMetres() - (all - solid) - slack));
            double high = Math.nextUp(Math.min(source.solidCubicMetres(), solid) + slack);
            if (low > high) throw new Halt("SEDIMENT_CONSTRAINT_UNRESOLVED");
            ranges.add(new SourceRange(source.id(), source.sourceRock(), low, high));
        }
        if (!Double.isFinite(lowDensity) || !Double.isFinite(highDensity)) throw new Halt("SEDIMENT_STOCK_MISSING");
        work.add(ranges.size() + 1L);
        return new SedimentConstraints(solid, lowDensity, highDensity, slack, ranges);
    }
}
