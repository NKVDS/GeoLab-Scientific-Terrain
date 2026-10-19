package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.ExactRational;
import com.geolab.worldgen.natural.SparseCertifiedPhaseColumnPlan;
import com.geolab.worldgen.natural.SparseFinalPhaseColumnPlan.Phase;
import com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy;
import com.geolab.worldgen.natural.SparseSedimentSourcePartition;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Explicit exact phase/source-geometry join. Source solid/mass remain
 * independent enclosures; neither residual admission nor equality grants stock
 * spending, loose-grain fabric, integer quantization or publication. */
public final class CausalExactSpatialJointColumnQuery {
    public static final String EXECUTOR="exact-original-phase-and-source-bulk-cell-join-v1";
    public static final String ALIGNED_EXECUTOR="exact-original-phase-source-occupancy-alignment-cell-join-v1";
    public static final String PARTITIONED_EXECUTOR="exact-original-phase-contiguous-source-partition-join-v1";
    private CausalExactSpatialJointColumnQuery(){ }
    public record Outcome(Optional<Batch> batch,String reason,long workConsumed) {
        public Batch requireComplete(){return batch.orElseThrow(()->new IllegalStateException("UNKNOWN exact source join: "+reason));}
    }
    public static final class Cell {
        private final SparseCertifiedPhaseColumnPlan.Cube phases;
        private final SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice sediment;
        private final Optional<CausalRockEvolutionCompiler.RockCube> intact;
        private final ExactRational.Difference residual;
        private final double tolerance;
        private final CausalJointColumnQuery.MaterialResolution material;
        private final List<CausalJointColumnQuery.Obligation> obligations;
        private final Optional<SparseSpatialSedimentStratigraphy.GeometryAlignment> alignment;
        private Cell(SparseCertifiedPhaseColumnPlan.Cube phases,SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice sediment,
                     Optional<CausalRockEvolutionCompiler.RockCube> intact,ExactRational.Difference residual,double tolerance,
                     CausalJointColumnQuery.MaterialResolution material,EnumSet<CausalJointColumnQuery.Obligation> obligations,
                     Optional<SparseSpatialSedimentStratigraphy.GeometryAlignment> alignment) {
            this.phases=phases;this.sediment=sediment;this.intact=intact;this.residual=residual;this.tolerance=tolerance;this.material=material;
            this.obligations=List.copyOf(obligations);
            this.alignment=alignment;
        }
        public SparseCertifiedPhaseColumnPlan.Cube phases(){return phases;}
        public SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice sediment(){return sediment;}
        public Optional<CausalRockEvolutionCompiler.RockCube> intactRock(){return intact;}
        public ExactRational.Difference geometryResidual(){return residual;}
        public double admittedGeometryToleranceM3(){return tolerance;}
        /** Equality of integrated per-cell geometric bulk, NOT pointwise layer
         * alignment, source budgets or a causal history-closure assertion. */
        public boolean exactCellBulkAgreement(){return residual.exactlyZero();}
        public Optional<SparseSpatialSedimentStratigraphy.GeometryAlignment> sourceOccupancyAlignment(){return alignment;}
        public boolean pointwiseSourceGeometryAlignmentProved(){return alignment.map(SparseSpatialSedimentStratigraphy.GeometryAlignment::pointwiseSedimentOccupancyAligned).orElse(false);}
        public CausalJointColumnQuery.MaterialResolution materialResolution(){return material;}
        public List<CausalJointColumnQuery.Obligation> unresolvedObligations(){return obligations;}
        public boolean nativeSourceAllocationsKnown(){return false;}
        public boolean intactSourceFabricInheritedBySediment(){return false;}
        public boolean nativeBlockQuantizationPerformed(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record Batch(String programFingerprint,String phasePlanFingerprint,String observerFingerprint,
                        SparseSpatialSedimentStratigraphy.IntegrationPolicy policy,
                        SparseCertifiedPhaseColumnPlan.Enclosure contactProjectionResidualM3,
                        SparseCertifiedPhaseColumnPlan.Enclosure nodalAbsoluteProjectionBoundM3,List<Cell> cells,
                        Optional<SparseSedimentSourcePartition.Partition> sourcePartition) {
        public Batch {cells=List.copyOf(cells);sourcePartition=Objects.requireNonNull(sourcePartition);}
        public boolean nativeBlockQuantizationPerformed(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    private static final class Halt extends RuntimeException {
        final String reason;Halt(String reason){super(reason);this.reason=reason;}
    }
    private static final class Work {
        final long limit;long used;Work(long limit){this.limit=limit;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>limit-used)throw new Halt("WORK_EXHAUSTED");used+=n;}
        long remaining(){if(used==limit)throw new Halt("WORK_EXHAUSTED");return limit-used;}
    }
    /** Only a private-constructed component supplies the phase/rock/source
     * owners; caller-made numerical records cannot enter the certification. */
    static Outcome query(CausalRockComponentCompiler.Program program,int x,int z,List<Integer> requested,CausalSpatialJointColumnQuery.Limits limits) {
        return query(program,x,z,requested,limits,false,false);
    }
    static Outcome queryCompiledSources(CausalRockComponentCompiler.Program program,int x,int z,List<Integer> requested,CausalSpatialJointColumnQuery.Limits limits) {
        return query(program,x,z,requested,limits,true,false);
    }
    static Outcome queryAlignedSources(CausalRockComponentCompiler.Program program,int x,int z,List<Integer> requested,CausalSpatialJointColumnQuery.Limits limits) {
        return query(program,x,z,requested,limits,true,true);
    }
    static Outcome queryReducedAlignedSources(CausalRockComponentCompiler.Program program,int x,int z,List<Integer> requested,CausalSpatialJointColumnQuery.Limits limits) {
        return query(program,x,z,requested,limits,true,true,true);
    }
    static Outcome queryPartitionedSources(CausalRockComponentCompiler.Program program,int x,int z,int firstY,int count,CausalSpatialJointColumnQuery.Limits limits) {
        Objects.requireNonNull(program);Objects.requireNonNull(limits);PlanningCancellation.checkpoint();
        if(count<1||count>Math.min(1023,limits.maximumCells()))return new Outcome(Optional.empty(),"CELL_LIMIT",0);
        long end=(long)firstY+count;
        if(firstY<TallWorldSpec.MIN_Y||end>TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT)
            throw new IllegalArgumentException("Partitioned joint window exceeds native envelope");
        var heights=new ArrayList<Integer>(count);for(int i=0;i<count;i++){PlanningCancellation.checkpoint();heights.add(firstY+i);}
        return query(program,x,z,heights,limits,true,true,true,true);
    }
    private static Outcome query(CausalRockComponentCompiler.Program program,int x,int z,List<Integer> requested,
                                 CausalSpatialJointColumnQuery.Limits limits,boolean compiledSources,boolean alignedSources) {
        return query(program,x,z,requested,limits,compiledSources,alignedSources,false);
    }
    private static Outcome query(CausalRockComponentCompiler.Program program,int x,int z,List<Integer> requested,
                                 CausalSpatialJointColumnQuery.Limits limits,boolean compiledSources,boolean alignedSources,boolean directReduction) {
        return query(program,x,z,requested,limits,compiledSources,alignedSources,directReduction,false);
    }
    private static Outcome query(CausalRockComponentCompiler.Program program,int x,int z,List<Integer> requested,
                                 CausalSpatialJointColumnQuery.Limits limits,boolean compiledSources,boolean alignedSources,boolean directReduction,boolean partitionedSources) {
        Objects.requireNonNull(program);Objects.requireNonNull(requested);Objects.requireNonNull(limits);
        var work=new Work(limits.maximumWork());PlanningCancellation.checkpoint();
        try {
            int count=requested.size();if(count<1||count>limits.maximumCells())throw new Halt("CELL_LIMIT");
            if(program.spatialSedimentStratigraphy().isEmpty())throw new Halt("SPATIAL_STRATA_CAPABILITY_UNAVAILABLE");
            if(program.finalWater().isEmpty())throw new Halt("WATER_CAPABILITY_UNAVAILABLE");
            var spatial=program.spatialSedimentStratigraphy().orElseThrow();var water=program.finalWater().orElseThrow();
            if(!program.finalGeometryFingerprint().equals(spatial.finalGeometryFingerprint())
                    ||!program.finalGeometryFingerprint().equals(water.finalGeometryFingerprint())
                    ||!program.finalGeometryFingerprint().equals(program.rockQuery().finalGeometryFingerprint()))throw new Halt("SOURCE_MISMATCH");
            var heights=new ArrayList<Integer>(count);var slabs=new ArrayList<SparseSpatialSedimentStratigraphy.VerticalSlab>(count);
            for(int i=0;i<count;i++) {
                work.add(1);int y=Objects.requireNonNull(requested.get(i));
                if(y<TallWorldSpec.MIN_Y||y>=TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT)throw new IllegalArgumentException("Exact joint cell exceeds native envelope");
                heights.add(y);slabs.add(new SparseSpatialSedimentStratigraphy.VerticalSlab(y,y+1d));
            }
            work.add(1);var compiled=SparseCertifiedPhaseColumnPlan.compile(water,x,z,new SparseCertifiedPhaseColumnPlan.Limits(
                    limits.maximumCandidatesPerStage(),limits.policy().maximumRationalBits(),work.remaining()));
            work.add(compiled.workConsumed());if(compiled.plan().isEmpty())throw new Halt("PHASE_"+compiled.reason());
            var plan=compiled.requireComplete();var measured=plan.measureCubes(heights,limits.maximumCells(),work.remaining());
            work.add(measured.workConsumed());if(measured.cubes().isEmpty())throw new Halt("PHASE_"+measured.reason());
            var phaseCells=measured.requireComplete();
            var sourceLimits=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(limits.maximumCells(),new SparseSpatialSedimentStratigraphy.QueryLimits(
                    limits.maximumCandidatesPerStage(),limits.maximumLayers(),limits.maximumEntries(),work.remaining()));
            List<SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice> sources;
            List<SparseSpatialSedimentStratigraphy.GeometryAlignment> alignments=null;
            Optional<SparseSedimentSourcePartition.Partition> partition=Optional.empty();
            if(partitionedSources) {
                var observed=SparseSedimentSourcePartition.compileAligned(spatial,x,z,heights.getFirst(),count,
                        new SparseSedimentSourcePartition.Limits(Math.min(1023,limits.maximumCells()),limits.maximumComponents(),sourceLimits.query()),limits.policy());
                work.add(observed.workConsumed());if(observed.partition().isEmpty())throw new Halt("PARTITION_"+observed.reason());
                var result=observed.requireComplete();partition=Optional.of(result);sources=result.cells();alignments=result.alignment().orElseThrow().cells();
            } else if(alignedSources) {
                var observed=directReduction?spatial.certifiedFootprintSlicesReducedAlignedGeometry(x,z,x+1d,z+1d,slabs,sourceLimits,limits.policy())
                        :spatial.certifiedFootprintSlicesAlignedGeometry(x,z,x+1d,z+1d,slabs,sourceLimits,limits.policy());
                work.add(observed.workConsumed());if(observed.value().isEmpty())throw new Halt("SPATIAL_"+observed.reason());
                var result=observed.requireComplete();sources=result.geometry().slices();alignments=result.alignment();
            } else {
                var observed=compiledSources?spatial.certifiedFootprintSlicesCompiledGeometry(x,z,x+1d,z+1d,slabs,sourceLimits,limits.policy())
                        :spatial.certifiedFootprintSlicesPreparedGeometry(x,z,x+1d,z+1d,slabs,sourceLimits,limits.policy());
                work.add(observed.workConsumed());if(observed.value().isEmpty())throw new Halt("SPATIAL_"+observed.reason());
                sources=observed.requireComplete().slices();
            }
            CausalRockEvolutionCompiler.RockColumn rock=null;var cells=new ArrayList<Cell>(count);
            for(int i=0;i<count;i++) {
                work.add(1);var phase=phaseCells.get(i);var sediment=sources.get(i);int components=0;
                for(var layer:sediment.sources().layers())for(var source:layer.sources()) {
                    work.add(1);if(++components>limits.maximumComponents())throw new Halt("SOURCE_COMPONENT_LIMIT");
                }
                var comparison=ExactRational.difference(phase.sedimentBulkM3().exact(),sediment.bulkM3(),limits.policy().maximumRationalBits(),work.remaining());
                work.add(comparison.workConsumed());if(comparison.difference().isEmpty())throw new Halt("RESIDUAL_"+comparison.reason());
                var residual=comparison.requireComplete();double scale=Math.max(1,Math.max(phase.sedimentBulkM3().upper(),sediment.sources().bulkM3().upper()));
                double slack=Math.max(program.sedimentQuery().executedRelativeTolerance()*scale,64*Math.ulp(scale));
                if(residual.lower() < -slack||residual.upper()>slack)throw new Halt("SEDIMENT_PHASE_GEOMETRY_MISMATCH");
                Optional<SparseSpatialSedimentStratigraphy.GeometryAlignment> alignment=alignments==null?Optional.empty():Optional.of(alignments.get(i));
                if(alignment.isPresent()) {
                    var certificate=alignment.orElseThrow();
                    var signed=ExactRational.difference(certificate.phaseOnlyM3(),certificate.sourceOnlyM3(),limits.policy().maximumRationalBits(),work.remaining());
                    work.add(signed.workConsumed());if(signed.difference().isEmpty())throw new Halt("ALIGNMENT_"+signed.reason());
                    if(!signed.requireComplete().exact().equals(residual.exact()))throw new Halt("SOURCE_ALIGNMENT_RESIDUAL_MISMATCH");
                }
                var obligations=EnumSet.noneOf(CausalJointColumnQuery.Obligation.class);
                Optional<CausalRockEvolutionCompiler.RockCube> intact=Optional.empty();
                var material=CausalJointColumnQuery.MaterialResolution.UNRESOLVED;
                if(phase.completePhase().orElse(null)==Phase.ROCK) {
                    if(rock==null) {
                        var column=program.rockQuery().columnFromCertifiedPhases(plan,work.remaining());work.add(column.workConsumed());
                        if(column.column().isEmpty())throw new Halt("ROCK_"+column.reason());rock=column.requireComplete();
                    }
                    var cube=rock.cube(phase.y(),work.remaining());work.add(cube.workConsumed());
                    if(cube.cube().isPresent()){intact=cube.cube();material=CausalJointColumnQuery.MaterialResolution.INTACT_ROCK;}
                    else if(cube.reason().contains("WORK_EXHAUSTED"))throw new Halt("WORK_EXHAUSTED");
                    else obligations.add(CausalJointColumnQuery.Obligation.INTACT_ROCK_UNRESOLVED);
                } else if(!phase.rockBulkM3().exact().isZero())obligations.add(CausalJointColumnQuery.Obligation.MIXED_ROCK_SOURCE);
                if(phase.completePhase().orElse(null)==Phase.AIR)material=CausalJointColumnQuery.MaterialResolution.AIR;
                if(phase.completePhase().orElse(null)==Phase.WATER)material=CausalJointColumnQuery.MaterialResolution.WATER;
                if(!sediment.bulkM3().isZero()||!phase.sedimentBulkM3().exact().isZero()) {
                    obligations.add(CausalJointColumnQuery.Obligation.SEDIMENT_GRAINS);
                    obligations.add(CausalJointColumnQuery.Obligation.SEDIMENT_NATIVE_SOURCE_ALLOCATION);
                    if(alignment.isEmpty()||!alignment.orElseThrow().pointwiseSedimentOccupancyAligned())
                        obligations.add(CausalJointColumnQuery.Obligation.SEDIMENT_PHASE_GEOMETRY_ALIGNMENT);
                }
                if(phase.completePhase().isEmpty())obligations.add(CausalJointColumnQuery.Obligation.MIXED_NATIVE_REPRESENTATION);
                work.add(1L+obligations.size()+(alignment.isPresent()?1:0));cells.add(new Cell(phase,sediment,intact,residual,slack,material,obligations,alignment));
            }
            work.add(count+1L);String observer=partitionedSources
                    ?GeologicalHistory.digest(PARTITIONED_EXECUTOR,program.fingerprint(),plan.fingerprint(),limits.policy().toString(),heights.toString(),partition.orElseThrow().fingerprint())
                    :GeologicalHistory.digest(alignedSources?ALIGNED_EXECUTOR:EXECUTOR,program.fingerprint(),plan.fingerprint(),limits.policy().toString(),heights.toString());
            var batch=new Batch(program.fingerprint(),plan.fingerprint(),observer,limits.policy(),plan.contactProjectionResidualM3(),plan.nodalAbsoluteProjectionBoundM3(),cells,partition);
            PlanningCancellation.checkpoint();return new Outcome(Optional.of(batch),"NONE",work.used);
        }catch(Halt failure){return new Outcome(Optional.empty(),failure.reason,work.used);}
    }
}
