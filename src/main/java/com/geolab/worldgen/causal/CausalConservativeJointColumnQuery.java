package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalCubeMaterialQuery;
import com.geolab.worldgen.geology.GeologicalSourcePartition;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.BigInteger;
import java.util.*;

/** Actual selected stock-roof cells, not the historical projected contact law.
 * One footprint supplies sediment geometry, source moments and finite-pool
 * phases. The default retains whole-substrate rock cubes; the explicit cut
 * observer additionally binds exact subsets to whole-cube source proofs. */
public final class CausalConservativeJointColumnQuery {
    public static final String REFERENCE_EXECUTOR="joint-selected-stock-roof-demand-source-rock-cells-v2";
    public static final String EXECUTOR="joint-selected-stock-roof-scaled-source-rock-cells-v3";
    public static final String PORTION_EXECUTOR="joint-selected-stock-roof-certified-cut-rock-portions-v1";
    public static final String PARTITION_EXECUTOR="joint-selected-stock-roof-intersected-rock-sources-v1";
    private static final ExactRational ONE=new ExactRational(BigInteger.ONE,BigInteger.ONE);
    private CausalConservativeJointColumnQuery(){ }

    public record Limits(CausalSpatialJointColumnQuery.Limits cells,SparseConservativeBasinPhaseFootprint.Limits water) {
        public Limits {Objects.requireNonNull(cells);Objects.requireNonNull(water);}
    }
    public record Outcome(Optional<Batch> batch,String reason,long workConsumed) {
        public Batch requireComplete(){return batch.orElseThrow(()->new IllegalStateException("UNKNOWN conservative joint cells: "+reason));}
    }
    public record SourceRefinement(int maximumDepth,int maximumLeaves) {
        public SourceRefinement {new GeologicalSourcePartition.Limits(maximumDepth,maximumLeaves,1);}
    }
    /** Private selected-owner binding around exact occupied source measures.
     * A homogeneous native block is NOT implied by complete source accounting. */
    public static final class PartitionedIntact {
        private final String program,rockQuery,fingerprint;
        private final SparseOccupiedRockMeasure.Measure measure;
        private PartitionedIntact(String program,String rockQuery,SparseOccupiedRockMeasure.Measure measure){
            this.program=program;this.rockQuery=rockQuery;this.measure=measure;
            fingerprint=GeologicalHistory.digest(PARTITION_EXECUTOR,SparseOccupiedRockMeasure.MODEL,program,rockQuery,
                    measure.footprintFingerprint(),measure.partition().fingerprint());
        }
        public String programFingerprint(){return program;}
        public String rockQueryFingerprint(){return rockQuery;}
        public String fingerprint(){return fingerprint;}
        public SparseOccupiedRockMeasure.Measure measure(){return measure;}
        public boolean wholeHistoryRockMassClosureProved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean nativeBlockQuantizationPerformed(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    /** Whole-cube source homogeneity plus the actual owner's exact substrate
     * subset. No whole-column substitute, native block or global debit. */
    public static final class IntactPortion {
        private final String program,footprint,rockQuery,fingerprint;
        private final GeologicalCubeMaterialQuery.Properties source;
        private final SparseHomogeneousRockMeasure.Measure measure;
        private IntactPortion(String program,String footprint,String rockQuery,GeologicalCubeMaterialQuery.Properties source,
                              SparseHomogeneousRockMeasure.Measure measure) {
            this.program=program;this.footprint=footprint;this.rockQuery=rockQuery;this.source=source;this.measure=measure;
            fingerprint=GeologicalHistory.digest(PORTION_EXECUTOR,SparseHomogeneousRockMeasure.MODEL,program,footprint,rockQuery,
                    source.programFingerprint(),Integer.toString(source.x()),Integer.toString(source.y()),Integer.toString(source.z()),measure.toString());
        }
        public String programFingerprint(){return program;}
        public String footprintFingerprint(){return footprint;}
        public String rockQueryFingerprint(){return rockQuery;}
        public String fingerprint(){return fingerprint;}
        public GeologicalCubeMaterialQuery.Properties sourceProperties(){return source;}
        public SparseHomogeneousRockMeasure.Measure measure(){return measure;}
        public boolean localSubstrateSourceResolved(){return true;}
        public boolean continuousOrientationConstant(){return false;}
        public boolean wholeHistoryRockMassClosureProved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean nativeBlockQuantizationPerformed(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public static final class Cell {
        private final int y;
        private final SparseConservativeBasinPhaseFootprint.Slice phase;
        private final Optional<SparseFinalPhaseColumnPlan.Phase> complete;
        private final Optional<CausalRockEvolutionCompiler.RockCube> rock;
        private final Optional<IntactPortion> portion;
        private final Optional<PartitionedIntact> partitioned;
        private final CausalJointColumnQuery.MaterialResolution material;
        private final List<CausalJointColumnQuery.Obligation> obligations;
        private final String intactReason;
        private Cell(int y,SparseConservativeBasinPhaseFootprint.Slice phase,Optional<SparseFinalPhaseColumnPlan.Phase> complete,
                     Optional<CausalRockEvolutionCompiler.RockCube> rock,CausalJointColumnQuery.MaterialResolution material,
                     EnumSet<CausalJointColumnQuery.Obligation> obligations,String intactReason,Optional<IntactPortion> portion,
                     Optional<PartitionedIntact> partitioned) {
            this.y=y;this.phase=phase;this.complete=complete;this.rock=rock;this.material=material;
            this.obligations=List.copyOf(obligations);this.intactReason=intactReason;this.portion=portion;
            this.partitioned=partitioned;
        }
        public int y(){return y;}
        public SparseConservativeBasinPhaseFootprint.Slice phaseAndSources(){return phase;}
        public Optional<SparseFinalPhaseColumnPlan.Phase> completePhase(){return complete;}
        public Optional<CausalRockEvolutionCompiler.RockCube> intactRock(){return rock;}
        /** Separate carrier: does not turn a mixed cell into an INTACT_ROCK
         * block or change the legacy whole-cube material adapter. */
        public Optional<IntactPortion> intactPortion(){return portion;}
        public Optional<PartitionedIntact> partitionedIntact(){return partitioned;}
        public CausalJointColumnQuery.MaterialResolution materialResolution(){return material;}
        public List<CausalJointColumnQuery.Obligation> unresolvedObligations(){return obligations;}
        public String intactRockReason(){return intactReason;}
        public boolean nativeSourceAllocationsKnown(){return false;}
        public boolean intactSourceFabricInheritedBySediment(){return false;}
        public boolean nativeBlockQuantizationPerformed(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public static final class Batch {
        private final String program,fingerprint;
        private final int x,z;
        private final SparseConservativeBasinPhaseFootprint.Batch phases;
        private final List<Cell> cells;
        private Batch(String program,String fingerprint,int x,int z,SparseConservativeBasinPhaseFootprint.Batch phases,List<Cell> cells) {
            this.program=program;this.fingerprint=fingerprint;this.x=x;this.z=z;this.phases=phases;this.cells=List.copyOf(cells);
        }
        public String programFingerprint(){return program;}
        public String fingerprint(){return fingerprint;}
        public int x(){return x;}
        public int z(){return z;}
        public SparseConservativeBasinPhaseFootprint.Batch phases(){return phases;}
        public List<Cell> cells(){return cells;}
        public boolean sameStockGeometryAndSourcesProved(){return true;}
        public boolean globalStockSpent(){return false;}
        public boolean spatialWaterSourcePartitionResolved(){return false;}
        public boolean wholeHistoryRockMassClosureProved(){return false;}
        public boolean nativeBlockQuantizationPerformed(){return false;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    private static final class Halt extends RuntimeException {
        final String reason;Halt(String reason){this.reason=reason;}
    }
    private static final class Work {
        final long limit;long used;Work(long limit){this.limit=limit;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>limit-used)throw new Halt("WORK_EXHAUSTED");used+=n;}
        long remaining(){if(used>=limit)throw new Halt("WORK_EXHAUSTED");return limit-used;}
    }
    // Only a privately constructed completed graph owner may supply sources.
    static Outcome query(CausalJointCapabilityCompiler.Program program,int x,int z,List<Integer> requested,Limits limits) {
        return query(program,x,z,requested,limits,true,false);
    }
    static Outcome queryReference(CausalJointCapabilityCompiler.Program program,int x,int z,List<Integer> requested,Limits limits) {
        return query(program,x,z,requested,limits,false,false);
    }
    static Outcome queryWithIntactPortions(CausalJointCapabilityCompiler.Program program,int x,int z,List<Integer> requested,Limits limits) {
        return query(program,x,z,requested,limits,true,true);
    }
    static Outcome queryWithPartitionedRock(CausalJointCapabilityCompiler.Program program,int x,int z,List<Integer> requested,
                                           Limits limits,SourceRefinement refinement) {
        return query(program,x,z,requested,limits,true,false,Objects.requireNonNull(refinement));
    }
    private static Outcome query(CausalJointCapabilityCompiler.Program program,int x,int z,List<Integer> requested,Limits limits,boolean scaled,boolean portions) {
        return query(program,x,z,requested,limits,scaled,portions,null);
    }
    private static Outcome query(CausalJointCapabilityCompiler.Program program,int x,int z,List<Integer> requested,Limits limits,
                                 boolean scaled,boolean portions,SourceRefinement refinement) {
        Objects.requireNonNull(program);Objects.requireNonNull(requested);Objects.requireNonNull(limits);PlanningCancellation.checkpoint();
        if(x<-30_000_000||(long)x+1>30_000_000||z<-30_000_000||(long)z+1>30_000_000)
            throw new IllegalArgumentException("Conservative joint footprint exceeds source coordinates");
        var c=limits.cells();var work=new Work(c.maximumWork());
        try {
            int count=requested.size();if(count<1||count>c.maximumCells())throw new Halt("CELL_LIMIT");
            if(program.finiteWater().isEmpty())throw new Halt("WATER_CAPABILITY_UNAVAILABLE");
            if(program.intactRock().isEmpty())throw new Halt("INTACT_ROCK_CAPABILITY_UNAVAILABLE");
            var water=program.requireWater();var rock=program.requireIntactRock();
            if(water.source()!=program.surface())throw new Halt("SOURCE_MISMATCH");
            var heights=new ArrayList<Integer>(count);var slabs=new ArrayList<SparseConservativeSedimentStratigraphy.Slab>(count);
            for(int i=0;i<count;i++) {
                work.add(1);int y=Objects.requireNonNull(requested.get(i));
                if(y<TallWorldSpec.MIN_Y||y>=TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT)
                    throw new IllegalArgumentException("Conservative joint cube exceeds native envelope");
                heights.add(y);slabs.add(new SparseConservativeSedimentStratigraphy.Slab(y,y+1d));
            }
            work.add(1);
            var prepared=program.surface().prepareDemandSourceFootprint(x,z,x+1d,z+1d,new SparseSpatialSedimentStratigraphy.QueryLimits(
                    c.maximumCandidatesPerStage(),c.maximumLayers(),c.maximumEntries(),work.remaining()),c.policy());
            work.add(prepared.workConsumed());if(prepared.footprint().isEmpty())throw new Halt("FOOTPRINT_"+prepared.reason());
            var w=limits.water();var bound=water.bindFootprint(prepared.requireComplete(),new SparseConservativeBasinPhaseFootprint.Limits(
                    w.maximumBasins(),w.maximumFaces(),w.maximumPools(),Math.min(w.maximumWork(),work.remaining())));
            work.add(bound.workConsumed());if(bound.bound().isEmpty())throw new Halt("WATER_BIND_"+bound.reason());
            var observer=bound.requireComplete();
            var observed=scaled?observer.measureSedimentSourcesScaledSharedMoments(slabs,c.maximumCells(),work.remaining())
                    :observer.measureSedimentSourcesSharedMoments(slabs,c.maximumCells(),work.remaining());
            work.add(observed.workConsumed());if(observed.batch().isEmpty())throw new Halt("SOURCES_"+observed.reason());
            var phases=observed.requireComplete();var cells=new ArrayList<Cell>(count);
            CausalRockEvolutionCompiler.RockColumn column=null;
            for(int i=0;i<count;i++) {
                work.add(1);var phase=phases.slices().get(i);var geometry=phase.geometry();int components=0;
                var source=phase.sedimentSources().orElseThrow();
                if(!source.bulkM3().equals(geometry.sedimentBulkM3())||!geometry.totalM3().equals(ONE))throw new Halt("SOURCE_PHASE_GEOMETRY_MISMATCH");
                for(var layer:source.sources().layers())for(var component:layer.sources()) {
                    work.add(1);if(++components>c.maximumComponents())throw new Halt("SOURCE_COMPONENT_LIMIT");
                }
                Optional<SparseFinalPhaseColumnPlan.Phase> complete=Optional.empty();
                if(geometry.substrateBulkM3().equals(ONE))complete=Optional.of(SparseFinalPhaseColumnPlan.Phase.ROCK);
                else if(geometry.sedimentBulkM3().equals(ONE))complete=Optional.of(SparseFinalPhaseColumnPlan.Phase.SEDIMENT);
                else if(phase.open().lowerWaterM3().equals(ONE))complete=Optional.of(SparseFinalPhaseColumnPlan.Phase.WATER);
                else if(phase.open().lowerAirM3().equals(ONE))complete=Optional.of(SparseFinalPhaseColumnPlan.Phase.AIR);
                var obligations=EnumSet.noneOf(CausalJointColumnQuery.Obligation.class);
                var material=CausalJointColumnQuery.MaterialResolution.UNRESOLVED;
                Optional<CausalRockEvolutionCompiler.RockCube> intact=Optional.empty();String intactReason="NOT_PURE_ROCK";
                Optional<IntactPortion> portion=Optional.empty();
                Optional<PartitionedIntact> partitioned=Optional.empty();
                if(complete.orElse(null)==SparseFinalPhaseColumnPlan.Phase.ROCK) {
                    if(column==null) {
                        var compiled=rock.column(x,z,new CausalRockEvolutionCompiler.CubeLimits(c.maximumCandidatesPerStage(),work.remaining()));
                        work.add(compiled.workConsumed());if(compiled.column().isEmpty())throw new Halt("ROCK_COLUMN_"+compiled.reason());
                        column=compiled.requireComplete();
                    }
                    var cube=column.cube(heights.get(i),work.remaining());work.add(cube.workConsumed());intactReason=cube.reason();
                    if(cube.cube().isPresent()){intact=cube.cube();material=CausalJointColumnQuery.MaterialResolution.INTACT_ROCK;}
                    else if(cube.reason().contains("WORK_EXHAUSTED"))throw new Halt("WORK_EXHAUSTED");
                    else obligations.add(CausalJointColumnQuery.Obligation.INTACT_ROCK_UNRESOLVED);
                } else if(!geometry.substrateBulkM3().isZero())obligations.add(CausalJointColumnQuery.Obligation.MIXED_ROCK_SOURCE);
                if(portions&&!geometry.substrateBulkM3().isZero()) {
                    GeologicalCubeMaterialQuery.Properties properties=null;
                    if(intact.isPresent())properties=intact.orElseThrow().properties();
                    else {
                        var certified=rock.cutCubeSourceProperties(x,heights.get(i),z,work.remaining());
                        work.add(certified.workConsumed());
                        if(certified.properties().isPresent())properties=certified.requireComplete();
                        else {
                            intactReason="CUT_SOURCE_"+certified.reason();
                            if(certified.reason()==GeologicalCubeMaterialQuery.Reason.WORK_EXHAUSTED)throw new Halt("WORK_EXHAUSTED");
                        }
                    }
                    if(properties!=null) {
                        work.add(1);if(++components>c.maximumComponents())throw new Halt("SOURCE_COMPONENT_LIMIT");
                        if(properties.x()!=x||properties.y()!=heights.get(i)||properties.z()!=z
                                ||!properties.historyFingerprint().equals(rock.sourceHistoryFingerprint()))throw new Halt("INTACT_SOURCE_MISMATCH");
                        var measured=SparseHomogeneousRockMeasure.measure(properties,geometry.substrateBulkM3(),c.policy().maximumRationalBits(),work.remaining());
                        work.add(measured.workConsumed());if(measured.measure().isEmpty())throw new Halt("INTACT_MEASURE_"+measured.reason());
                        work.add(1);portion=Optional.of(new IntactPortion(program.fingerprint(),geometry.footprintFingerprint(),rock.fingerprint(),properties,measured.requireComplete()));
                        obligations.remove(CausalJointColumnQuery.Obligation.MIXED_ROCK_SOURCE);
                        obligations.remove(CausalJointColumnQuery.Obligation.INTACT_ROCK_UNRESOLVED);
                        intactReason="NONE";
                    }
                }
                if(refinement!=null&&!geometry.substrateBulkM3().isZero()) {
                    var split=rock.cutCubeSourcePartition(x,heights.get(i),z,new GeologicalSourcePartition.ContactLimits(
                            new GeologicalSourcePartition.Limits(refinement.maximumDepth(),refinement.maximumLeaves(),work.remaining()),c.policy().maximumRationalBits()));
                    work.add(split.workConsumed());
                    if(split.partition().isEmpty()) {
                        intactReason="PARTITION_"+split.reason();
                        if(split.reason().contains("WORK_EXHAUSTED"))throw new Halt("WORK_EXHAUSTED");
                    }else {
                        if(!split.requireComplete().historyFingerprint().equals(rock.sourceHistoryFingerprint()))throw new Halt("INTACT_SOURCE_MISMATCH");
                        var measured=SparseOccupiedRockMeasure.measure(split.requireComplete(),prepared.requireComplete(),
                                refinement.maximumLeaves(),c.policy().maximumRationalBits(),work.remaining());
                        work.add(measured.workConsumed());if(measured.measure().isEmpty())throw new Halt("OCCUPIED_ROCK_"+measured.reason());
                        var value=measured.requireComplete();
                        if(!value.substrateBulkM3().equals(geometry.substrateBulkM3())
                                ||!value.footprintFingerprint().equals(geometry.footprintFingerprint()))throw new Halt("OCCUPIED_SOURCE_GEOMETRY_MISMATCH");
                        for(var part:value.portions()) {
                            work.add(1);if(!part.measure().bulkM3().isZero()&&++components>c.maximumComponents())throw new Halt("SOURCE_COMPONENT_LIMIT");
                        }
                        for(var part:value.unresolved()) {
                            work.add(1);if(!part.occupiedBulkM3().isZero()&&++components>c.maximumComponents())throw new Halt("SOURCE_COMPONENT_LIMIT");
                        }
                        work.add(1);partitioned=Optional.of(new PartitionedIntact(program.fingerprint(),rock.fingerprint(),value));
                        if(value.allOccupiedSourcesResolved()) {
                            obligations.remove(CausalJointColumnQuery.Obligation.MIXED_ROCK_SOURCE);
                            obligations.remove(CausalJointColumnQuery.Obligation.INTACT_ROCK_UNRESOLVED);intactReason="NONE";
                        }else intactReason="OCCUPIED_SOURCE_BOUNDARY_UNRESOLVED";
                        if(intact.isEmpty())obligations.add(CausalJointColumnQuery.Obligation.MIXED_NATIVE_REPRESENTATION);
                    }
                }
                if(complete.orElse(null)==SparseFinalPhaseColumnPlan.Phase.WATER)material=CausalJointColumnQuery.MaterialResolution.WATER;
                if(complete.orElse(null)==SparseFinalPhaseColumnPlan.Phase.AIR)material=CausalJointColumnQuery.MaterialResolution.AIR;
                if(!geometry.sedimentBulkM3().isZero()) {
                    obligations.add(CausalJointColumnQuery.Obligation.SEDIMENT_GRAINS);
                    obligations.add(CausalJointColumnQuery.Obligation.SEDIMENT_NATIVE_SOURCE_ALLOCATION);
                }
                if(complete.isEmpty())obligations.add(CausalJointColumnQuery.Obligation.MIXED_NATIVE_REPRESENTATION);
                work.add(1L+obligations.size());cells.add(new Cell(heights.get(i),phase,complete,intact,material,obligations,intactReason,portion,partitioned));
            }
            work.add(1L+count);
            String fingerprint=GeologicalHistory.digest(portions?PORTION_EXECUTOR:scaled?EXECUTOR:REFERENCE_EXECUTOR,program.fingerprint(),phases.observerFingerprint(),rock.fingerprint(),
                    Integer.toString(x),Integer.toString(z),heights.toString());
            if(refinement!=null)fingerprint=GeologicalHistory.digest(PARTITION_EXECUTOR,program.fingerprint(),phases.observerFingerprint(),rock.fingerprint(),
                    Integer.toString(x),Integer.toString(z),heights.toString(),refinement.toString());
            PlanningCancellation.checkpoint();return new Outcome(Optional.of(new Batch(program.fingerprint(),fingerprint,x,z,phases,cells)),"NONE",work.used);
        }catch(Halt failure){return new Outcome(Optional.empty(),failure.reason,work.used);}
    }
}
