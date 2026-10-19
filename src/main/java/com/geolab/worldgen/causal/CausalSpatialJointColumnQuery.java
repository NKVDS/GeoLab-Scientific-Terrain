package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.SparseFinalPhaseColumnPlan;
import com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Explicit bridge from selected spatial strata to same-footprint joint cells.
 * Continuous source enclosures are not integer/native allocation authority. */
public final class CausalSpatialJointColumnQuery {
    public static final String VERSION = "joint-cell-certified-spatial-sediment-sources-v1";
    public static final String MOMENT_VERSION = "joint-cell-certified-positive-moment-sediment-sources-v1";
    private CausalSpatialJointColumnQuery() { }

    public record Limits(int maximumCells, int maximumCandidatesPerStage, int maximumComponents,
                         int maximumLayers, int maximumEntries,
                         SparseSpatialSedimentStratigraphy.IntegrationPolicy policy, long maximumWork) {
        public Limits {
            Objects.requireNonNull(policy);
            if (maximumCells < 1 || maximumCells > 1024 || maximumCandidatesPerStage < 1
                    || maximumCandidatesPerStage > 1_000_000 || maximumComponents < 1
                    || maximumComponents > 1_000_000 || maximumLayers < 1 || maximumEntries < 1 || maximumWork < 1)
                throw new IllegalArgumentException("Invalid spatial joint-cell allowance");
        }
    }
    public record Outcome(Optional<Batch> batch, String reason, long workConsumed) {
        public Batch requireComplete() {
            return batch.orElseThrow(() -> new IllegalStateException("UNKNOWN spatial joint cells: " + reason));
        }
    }
    /** Directed enclosure of RAW phase sediment bulk minus certified bulk.
     * This encloses the comparison, NOT the error of the legacy FP integrator. */
    public record GeometryResidual(double lowerM3, double upperM3, double admittedAbsoluteToleranceM3) {
        public GeometryResidual {
            if (!Double.isFinite(lowerM3) || !Double.isFinite(upperM3) || lowerM3 > upperM3
                    || !Double.isFinite(admittedAbsoluteToleranceM3) || admittedAbsoluteToleranceM3 < 0)
                throw new IllegalArgumentException("Finite ordered geometry residual required");
        }
        public boolean exactlyZero() { return lowerM3 == 0 && upperM3 == 0; }
        public boolean formalPhaseIntegrationErrorBound() { return false; }
    }
    public static final class Cell {
        private final CausalJointColumnQuery.Cell base;
        private final SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice sediment;
        private final GeometryResidual residual;
        private final List<CausalJointColumnQuery.Obligation> obligations;
        private Cell(CausalJointColumnQuery.Cell base,
                     SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice sediment, GeometryResidual residual) {
            this.base = base; this.sediment = sediment; this.residual = residual;
            var remaining = EnumSet.noneOf(CausalJointColumnQuery.Obligation.class);
            remaining.addAll(base.unresolvedObligations());
            remaining.remove(CausalJointColumnQuery.Obligation.SEDIMENT_VERTICAL_SOURCES);
            // Bulk, solid and mass are now integrated independently. No
            // uniform whole-column porosity is needed to infer local stock.
            remaining.remove(CausalJointColumnQuery.Obligation.SEDIMENT_PACKING_UNRESOLVED);
            if (sediment.bulkM3().upper() > 0) {
                remaining.add(CausalJointColumnQuery.Obligation.SEDIMENT_GRAINS);
                remaining.add(CausalJointColumnQuery.Obligation.SEDIMENT_NATIVE_SOURCE_ALLOCATION);
            }
            if (!residual.exactlyZero()) remaining.add(CausalJointColumnQuery.Obligation.SEDIMENT_PHASE_GEOMETRY_ALIGNMENT);
            obligations = List.copyOf(remaining);
        }
        public SparseFinalPhaseColumnPlan.Cube phases() { return base.phases(); }
        public Optional<CausalRockEvolutionCompiler.RockCube> intactRock() { return base.intactRock(); }
        public CausalJointColumnQuery.MaterialResolution materialResolution() { return base.materialResolution(); }
        public SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice sediment() { return sediment; }
        public GeometryResidual geometryResidual() { return residual; }
        public List<CausalJointColumnQuery.Obligation> unresolvedObligations() { return obligations; }
        public boolean continuousSedimentSourcesEnclosed() { return true; }
        public boolean nativeSourceAllocationsKnown() { return false; }
        public boolean intactSourceFabricInheritedBySediment() { return false; }
        public boolean nativeBlockQuantizationPerformed() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    public record Batch(String programFingerprint, String jointPlanFingerprint, String observerFingerprint,
                        SparseSpatialSedimentStratigraphy.IntegrationPolicy policy, List<Cell> cells) {
        public Batch { cells = List.copyOf(cells); }
        public boolean nativeSourceAllocationsKnown() { return false; }
        public boolean nativeBlockQuantizationPerformed() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    private static final class Halt extends RuntimeException {
        final String reason;
        Halt(String reason) { this.reason = reason; }
    }
    private static final class Work {
        final long maximum; long used;
        Work(long maximum) { this.maximum = maximum; }
        void add(long amount) {
            PlanningCancellation.checkpoint();
            if (amount < 0 || amount > maximum - used) throw new Halt("WORK_EXHAUSTED");
            used += amount;
        }
        long remaining() {
            if (used == maximum) throw new Halt("WORK_EXHAUSTED");
            return maximum - used;
        }
    }
    /** Only a private-constructed completed component can supply the joined
     * water, rock and selected strata. No caller-provided cell is certified. */
    static Outcome query(CausalRockComponentCompiler.Program program, int x, int z, List<Integer> requested, Limits limits) {
        return query(program, x, z, requested, limits, false, false);
    }
    static Outcome queryMoments(CausalRockComponentCompiler.Program program, int x, int z, List<Integer> requested, Limits limits) {
        return query(program, x, z, requested, limits, false, true);
    }
    static Outcome queryPreparedMoments(CausalRockComponentCompiler.Program program, int x, int z, List<Integer> requested, Limits limits) {
        return query(program, x, z, requested, limits, false, true, true);
    }
    /** Same-JAR work control only; never a fallback after candidate refusal. */
    static Outcome queryAggregateReference(CausalRockComponentCompiler.Program program, int x, int z, List<Integer> requested, Limits limits) {
        return query(program, x, z, requested, limits, true, false);
    }
    private static Outcome query(CausalRockComponentCompiler.Program program, int x, int z, List<Integer> requested, Limits limits,
                                 boolean aggregateReference, boolean moments) {
        return query(program,x,z,requested,limits,aggregateReference,moments,false);
    }
    private static Outcome query(CausalRockComponentCompiler.Program program, int x, int z, List<Integer> requested, Limits limits,
                                 boolean aggregateReference, boolean moments, boolean preparedMoments) {
        Objects.requireNonNull(program); Objects.requireNonNull(requested); Objects.requireNonNull(limits);
        var work = new Work(limits.maximumWork());
        try {
            PlanningCancellation.checkpoint(); int count = requested.size();
            if (count < 1 || count > limits.maximumCells()) throw new Halt("CELL_LIMIT");
            if (program.spatialSedimentStratigraphy().isEmpty()) throw new Halt("SPATIAL_STRATA_CAPABILITY_UNAVAILABLE");
            if (program.finalWater().isEmpty()) throw new Halt("WATER_CAPABILITY_UNAVAILABLE");
            var spatial = program.spatialSedimentStratigraphy().orElseThrow();
            if (!program.finalGeometryFingerprint().equals(spatial.finalGeometryFingerprint())) throw new Halt("SOURCE_MISMATCH");
            var heights = new ArrayList<Integer>(count);
            var slabs = new ArrayList<SparseSpatialSedimentStratigraphy.VerticalSlab>(count);
            for (int i = 0; i < count; i++) {
                work.add(1); int y = Objects.requireNonNull(requested.get(i));
                if (y < TallWorldSpec.MIN_Y || y >= TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT)
                    throw new IllegalArgumentException("Spatial joint cell exceeds native envelope");
                heights.add(y); slabs.add(new SparseSpatialSedimentStratigraphy.VerticalSlab(y, y + 1d));
            }
            work.add(1);
            var jointLimits = new CausalJointColumnQuery.Limits(limits.maximumCandidatesPerStage(), limits.maximumComponents(), work.remaining());
            var joined = aggregateReference ? program.jointColumn(x, z, jointLimits) : program.spatialJointPhaseColumn(x, z, jointLimits);
            work.add(joined.workConsumed());
            if (joined.plan().isEmpty()) throw new Halt("JOINT_" + joined.reason());
            var plan = joined.requireComplete(); var base = new ArrayList<CausalJointColumnQuery.Cell>(count);
            for (int y : heights) {
                work.add(1); var cell = plan.cell(y, work.remaining()); work.add(cell.workConsumed());
                if (cell.cell().isEmpty()) throw new Halt("CELL_" + cell.reason());
                base.add(cell.requireComplete());
            }
            var sourceLimits = new SparseSpatialSedimentStratigraphy.SliceBatchLimits(limits.maximumCells(),
                            new SparseSpatialSedimentStratigraphy.QueryLimits(limits.maximumCandidatesPerStage(),
                                    limits.maximumLayers(), limits.maximumEntries(), work.remaining()));
            var observed = preparedMoments ? spatial.certifiedFootprintSlicesPreparedMoments(x,z,x+1d,z+1d,slabs,sourceLimits,limits.policy())
                    : moments ? spatial.certifiedFootprintSlicesMoments(x, z, x + 1d, z + 1d, slabs, sourceLimits, limits.policy())
                    : spatial.certifiedFootprintSlices(x, z, x + 1d, z + 1d, slabs, sourceLimits, limits.policy());
            work.add(observed.workConsumed());
            if (observed.value().isEmpty()) throw new Halt("SPATIAL_" + observed.reason());
            var sources = observed.requireComplete().slices(); var cells = new ArrayList<Cell>(count);
            double tolerance = program.sedimentQuery().executedRelativeTolerance();
            for (int i = 0; i < count; i++) {
                work.add(1); var source = sources.get(i); var cell = base.get(i);
                double raw = cell.phases().sedimentBulkCubicMetres();
                double scale = Math.max(1, Math.max(raw, source.bulkM3().upper()));
                double slack = Math.max(tolerance * scale, 64 * Math.ulp(scale));
                int components = 0;
                for (var layer : source.layers()) for (var ignored : layer.sources()) {
                    work.add(1);
                    if (++components > limits.maximumComponents()) throw new Halt("SOURCE_COMPONENT_LIMIT");
                }
                var residual = residual(raw, source.bulkM3(), slack);
                if (residual.lowerM3() < -slack || residual.upperM3() > slack) throw new Halt("SEDIMENT_PHASE_GEOMETRY_MISMATCH");
                var result = new Cell(cell, source, residual); work.add(1L + result.unresolvedObligations().size()); cells.add(result);
            }
            work.add(1L + count); PlanningCancellation.checkpoint();
            String observer = GeologicalHistory.digest(moments ? MOMENT_VERSION : VERSION, program.fingerprint(), plan.fingerprint(),
                    limits.policy().toString(), heights.toString());
            return new Outcome(Optional.of(new Batch(program.fingerprint(), plan.fingerprint(), observer, limits.policy(), cells)), "NONE", work.used);
        } catch (Halt halted) { return new Outcome(Optional.empty(), halted.reason, work.used); }
    }
    private static GeometryResidual residual(double raw, SparseSpatialSedimentStratigraphy.Enclosure bulk, double slack) {
        if (raw == bulk.lower() && raw == bulk.upper()) return new GeometryResidual(0, 0, slack);
        return new GeometryResidual(Math.nextDown(raw - bulk.upper()), Math.nextUp(raw - bulk.lower()), slack);
    }
}
