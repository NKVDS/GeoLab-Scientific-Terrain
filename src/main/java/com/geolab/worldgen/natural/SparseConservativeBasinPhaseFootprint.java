package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.*;

/** Face-bound spatial observations of a finite forest allocation. Every pool
 * keeps one implicit head across all slices; no endpoint is a stock debit. */
public final class SparseConservativeBasinPhaseFootprint {
    public static final String EXECUTOR="same-stock-roof-original-face-finite-pool-vector-slab-v1";
    private SparseConservativeBasinPhaseFootprint() { }
    public record Limits(int maximumBasins,int maximumFaces,int maximumPools,long maximumWork) {
        public Limits {if(maximumBasins<1||maximumFaces<1||maximumPools<1||maximumWork<1)throw new IllegalArgumentException("Positive basin phase limits required");}
    }
    public record PoolObservation(String basinId,String headCorrelationFingerprint,ExactRational originalPoolWaterM3,
            ExactRational lowerHeadY,ExactRational upperHeadY) {
        public boolean independentlySpendableEndpoints(){return false;}
    }
    public record PoolWater(String headCorrelationFingerprint,ExactRational lowerWaterM3,ExactRational upperWaterM3) {
        public boolean independentlySpendableEndpoints(){return false;}
    }
    public record Slice(ContactSlice geometry,SparseConservativePhaseFootprint.CoupledOpen open,
            Map<String,PoolWater> waterByPool,Optional<SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice> sedimentSources) {
        public Slice {waterByPool=Collections.unmodifiableMap(new TreeMap<>(waterByPool));}
        public boolean sedimentSourcesIntegrated(){return sedimentSources.isPresent();}
        public boolean intactRockSourcesResolved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record Batch(String boundFingerprint,String observerFingerprint,String allocationFingerprint,
            String headVectorCorrelationFingerprint,ExactRational originalDomainWaterM3,
            Map<String,PoolObservation> observedPools,List<Slice> slices) {
        public Batch {observedPools=Collections.unmodifiableMap(new TreeMap<>(observedPools));slices=List.copyOf(slices);}
        public boolean conditionalGeometricPartitionEnclosed(){return true;}
        public boolean spatialWaterSourcePartitionResolved(){return false;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record BindOutcome(Optional<Bound> bound,String reason,long workConsumed) {
        public Bound requireComplete(){return bound.orElseThrow(()->new IllegalStateException("UNKNOWN basin phase bind: "+reason));}
    }
    public record Outcome(Optional<Batch> batch,String reason,long workConsumed) {
        public Batch requireComplete(){return batch.orElseThrow(()->new IllegalStateException("UNKNOWN basin phase query: "+reason));}
    }
    private static final class Work {
        final long maximum;long used;
        Work(long maximum){if(maximum<1)throw new IllegalArgumentException("Positive work required");this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new SparseSedimentSlabIntegrator.Refusal("WORK_EXHAUSTED");used+=n;}
        long remaining(){if(used>=maximum)throw new SparseSedimentSlabIntegrator.Refusal("WORK_EXHAUSTED");return maximum-used;}
    }
    private record Visit(String basin,Optional<FacePool> inherited) { }
    public static BindOutcome bind(SparseConservativeHydraulicDomain.Domain domain,SparseExactHydraulicTopology.Forest forest,
            SparseConservativeBasinWater.Allocation allocation,Footprint footprint,Limits limits) {
        Objects.requireNonNull(domain);Objects.requireNonNull(forest);Objects.requireNonNull(allocation);Objects.requireNonNull(footprint);Objects.requireNonNull(limits);
        PlanningCancellation.checkpoint();var work=new Work(limits.maximumWork());
        try {
            work.add(1);
            if(!allocation.domainFingerprint().equals(domain.fingerprint()))throw new SparseSedimentSlabIntegrator.Refusal("FOREIGN_FINITE_ALLOCATION");
            if(!forest.domainFingerprint().equals(domain.fingerprint())||!allocation.forestFingerprint().equals(forest.fingerprint()))
                throw new SparseSedimentSlabIntegrator.Refusal("FOREIGN_HYDRAULIC_FOREST");
            if(!footprint.programFingerprint().equals(domain.geometryFingerprint()))throw new SparseSedimentSlabIntegrator.Refusal("FOREIGN_STOCK_GEOMETRY");
            if(forest.basins().size()>limits.maximumBasins()||domain.faces().size()>limits.maximumFaces()
                    ||footprint.contactCount()>limits.maximumFaces()||allocation.pools().size()>limits.maximumPools())throw new SparseSedimentSlabIntegrator.Refusal("STRUCTURE_LIMIT");
            work.add(1L+forest.basins().size()+allocation.pools().size());
            for(String id:allocation.pools().keySet()){work.add(1);if(!forest.basins().containsKey(id))throw new SparseSedimentSlabIntegrator.Refusal("FOREIGN_FINITE_POOL");}
            var basinPool=new HashMap<String,Optional<FacePool>>();var pending=new ArrayDeque<Visit>();
            for(String root:forest.roots()){work.add(1);pending.addLast(new Visit(root,Optional.empty()));}
            while(!pending.isEmpty()) {
                work.add(1);var visit=pending.removeFirst();var basin=forest.basins().get(visit.basin());
                if(basin==null||basinPool.containsKey(visit.basin()))throw new SparseSedimentSlabIntegrator.Refusal("FOREST_UNRESOLVED");
                var selected=visit.inherited();var pool=allocation.pools().get(visit.basin());
                if(pool!=null) {
                    if(selected.isPresent())throw new SparseSedimentSlabIntegrator.Refusal("OVERLAPPING_FINITE_POOLS");
                    selected=Optional.of(new FacePool(pool.basinId(),pool.lowerHeadY(),pool.upperHeadY()));
                }
                basinPool.put(visit.basin(),selected);
                for(String child:basin.children()){work.add(1);pending.addLast(new Visit(child,selected));}
            }
            if(basinPool.size()!=forest.basins().size())throw new SparseSedimentSlabIntegrator.Refusal("FOREST_UNRESOLVED");
            var prepared=footprint.prepareBasinWater(forest.faceBasin(),basinPool,work.remaining());work.add(prepared.workConsumed());
            if(prepared.water().isEmpty())throw new SparseSedimentSlabIntegrator.Refusal(prepared.reason());var water=prepared.water().orElseThrow();
            var observations=new TreeMap<String,PoolObservation>();
            for(String id:water.poolIds()) {
                work.add(1);var pool=allocation.pools().get(id);if(pool==null)throw new SparseSedimentSlabIntegrator.Refusal("FOREIGN_FINITE_POOL");
                observations.put(id,new PoolObservation(id,NaturalDigests.digest(allocation.observerFingerprint(),"pool-head",id),pool.waterM3(),pool.lowerHeadY(),pool.upperHeadY()));
            }
            work.add(1L+observations.size());PlanningCancellation.checkpoint();
            var bound=new Bound(footprint,water,allocation.fingerprint(),allocation.observerFingerprint(),allocation.retainedM3(),observations);
            work.add(1);PlanningCancellation.checkpoint();return new BindOutcome(Optional.of(bound),"NONE",work.used);
        }catch(SparseSedimentSlabIntegrator.Refusal refusal){return new BindOutcome(Optional.empty(),refusal.reason,work.used);}
    }
    public static final class Bound {
        private final Footprint footprint;
        private final BasinWater water;
        private final String allocation,vector,fingerprint,observer;
        private final ExactRational originalDomainWater;
        private final Map<String,PoolObservation> pools;
        private Bound(Footprint footprint,BasinWater water,String allocation,String vector,ExactRational originalDomainWater,Map<String,PoolObservation> pools) {
            this.footprint=footprint;this.water=water;this.allocation=allocation;this.vector=vector;this.originalDomainWater=originalDomainWater;this.pools=Collections.unmodifiableMap(new TreeMap<>(pools));
            fingerprint=NaturalDigests.digest(EXECUTOR,footprint.fingerprint(),allocation);observer=NaturalDigests.digest(fingerprint,vector);
        }
        public String fingerprint(){return fingerprint;}
        public String observerFingerprint(){return observer;}
        public boolean publicationAuthorized(){return false;}
        public Outcome measureGeometry(List<Slab> slabs,int maximumSlabs,long maximumWork){return measure(slabs,maximumSlabs,maximumWork,0);}
        public Outcome measureSedimentSources(List<Slab> slabs,int maximumSlabs,long maximumWork){return measure(slabs,maximumSlabs,maximumWork,1);}
        public Outcome measureSedimentSourcesBoundedMoments(List<Slab> slabs,int maximumSlabs,long maximumWork){return measure(slabs,maximumSlabs,maximumWork,2);}
        public Outcome measureSedimentSourcesSharedMoments(List<Slab> slabs,int maximumSlabs,long maximumWork){return measure(slabs,maximumSlabs,maximumWork,3);}
        public Outcome measureSedimentSourcesScaledSharedMoments(List<Slab> slabs,int maximumSlabs,long maximumWork){return measure(slabs,maximumSlabs,maximumWork,4);}
        public Outcome measureSedimentSourcesReusedScaledSharedMoments(List<Slab> slabs,int maximumSlabs,long maximumWork){return measure(slabs,maximumSlabs,maximumWork,5);}
        private Outcome measure(List<Slab> slabs,int maximumSlabs,long maximumWork,int sources) {
            Objects.requireNonNull(slabs);PlanningCancellation.checkpoint();var work=new Work(maximumWork);
            if(maximumSlabs<1||maximumSlabs>65536)throw new IllegalArgumentException("Invalid basin phase slab cap");
            if(slabs.size()>maximumSlabs)return new Outcome(Optional.empty(),"STRUCTURE_LIMIT",0);
            try {
                work.add(1L+slabs.size());var input=List.copyOf(slabs);var phase=water.measure(input,maximumSlabs,work.remaining());work.add(phase.workConsumed());
                if(phase.slices().isEmpty())throw new SparseSedimentSlabIntegrator.Refusal(phase.reason());
                List<JointSlice> material=List.of();
                if(sources!=0) {
                    var query=sources==5?footprint.measureSlabsReusedScaledSharedMoments(input,maximumSlabs,work.remaining())
                            :sources==4?footprint.measureSlabsScaledSharedMoments(input,maximumSlabs,work.remaining())
                            :sources==3?footprint.measureSlabsSharedMoments(input,maximumSlabs,work.remaining())
                            :sources==2?footprint.measureSlabsBoundedMoments(input,maximumSlabs,work.remaining()):footprint.measureSlabs(input,maximumSlabs,work.remaining());
                    work.add(query.workConsumed());if(query.slices().isEmpty())throw new SparseSedimentSlabIntegrator.Refusal(query.reason());material=query.requireComplete();
                }
                var slices=new ArrayList<Slice>();var identities=new ArrayList<String>();
                for(int i=0;i<input.size();i++) {
                    work.add(1);var value=phase.slices().orElseThrow().get(i);var g=value.phase().contacts();
                    Optional<SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice> source=Optional.empty();
                    if(sources!=0) {
                        var m=material.get(i);
                        if(!m.footprintFingerprint().equals(g.footprintFingerprint())||!m.slab().equals(g.slab())||!m.substrateBulkM3().equals(g.substrateBulkM3())
                                ||!m.sediment().bulkM3().equals(g.sedimentBulkM3())||!m.unclassifiedOpenM3().equals(g.unclassifiedOpenM3())||!m.totalM3().equals(g.totalM3()))
                            throw new SparseSedimentSlabIntegrator.Refusal("SOURCE_PHASE_GEOMETRY_MISMATCH");source=Optional.of(m.sediment());
                    }
                    var observations=new TreeMap<String,PoolWater>();
                    for(var entry:value.pools().entrySet()) {
                        work.add(1);var meta=pools.get(entry.getKey());if(meta==null)throw new SparseSedimentSlabIntegrator.Refusal("FOREIGN_FINITE_POOL");
                        observations.put(entry.getKey(),new PoolWater(meta.headCorrelationFingerprint(),entry.getValue().lowerM3(),entry.getValue().upperM3()));
                    }
                    var v=value.phase();var open=new SparseConservativePhaseFootprint.CoupledOpen(vector,g.unclassifiedOpenM3(),v.lowerWaterM3(),v.upperWaterM3(),v.lowerAirM3(),v.upperAirM3());
                    slices.add(new Slice(g,open,observations,source));identities.add(Double.toHexString(g.slab().minY())+":"+Double.toHexString(g.slab().maxY()));
                }
                String mode=sources==5?REUSED_SCALED_SHARED_QUERY:sources==4?SCALED_SHARED_QUERY:sources==3?SHARED_MARGINAL_QUERY:sources==2?BOUNDED_MOMENT_QUERY:sources==1?COMPILED_QUERY:"geometry-only";
                work.add(1L+slices.size()+pools.size());var batch=new Batch(fingerprint,NaturalDigests.digest(observer,mode,identities.toString()),allocation,vector,originalDomainWater,pools,slices);
                work.add(1);PlanningCancellation.checkpoint();return new Outcome(Optional.of(batch),"NONE",work.used);
            }catch(SparseSedimentSlabIntegrator.Refusal refusal){return new Outcome(Optional.empty(),refusal.reason,work.used);}
        }
    }
}
