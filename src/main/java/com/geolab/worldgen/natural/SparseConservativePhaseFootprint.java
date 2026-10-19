package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Conditional spatial observer of ONE implicit exact finite-pool head on the
 * SAME stock-derived contacts. Bounds are correlated observations, not debits. */
public final class SparseConservativePhaseFootprint {
    public static final String EXECUTOR="same-stock-roof-correlated-finite-pool-slab-v1";
    private SparseConservativePhaseFootprint() { }
    public record BindOutcome(Optional<Bound> bound,String reason,long workConsumed) {
        public Bound requireComplete(){return bound.orElseThrow(()->new IllegalStateException("UNKNOWN conservative phase binding: "+reason));}
    }
    public record Outcome(Optional<Batch> batch,String reason,long workConsumed) {
        public Batch requireComplete(){return batch.orElseThrow(()->new IllegalStateException("UNKNOWN conservative phase slices: "+reason));}
    }
    /** These four endpoints are projections of ONE shared head interval.
     * Pair lower-water with upper-air, and upper-water with lower-air.
     * Across slices the same head remains shared, not independently selectable. */
    public record CoupledOpen(String headCorrelationFingerprint,ExactRational openM3,
            ExactRational lowerWaterM3,ExactRational upperWaterM3,ExactRational lowerAirM3,ExactRational upperAirM3) {
        public boolean exactVolumesProved(){return lowerWaterM3.equals(upperWaterM3);}
        public boolean independentlySpendableEndpoints(){return false;}
    }
    public record Slice(ContactSlice geometry,CoupledOpen open,
            Optional<SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice> sedimentSources) {
        public boolean sedimentSourcesIntegrated(){return sedimentSources.isPresent();}
        public boolean intactRockSourcesResolved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record Batch(String boundFingerprint,String observerFingerprint,String implicitPoolFingerprint,
            String headCorrelationFingerprint,ExactRational originalPoolWaterM3,ExactRational lowerHeadY,
            ExactRational upperHeadY,List<Slice> slices) {
        public Batch {slices=List.copyOf(slices);}
        public boolean conditionalGeometricPartitionEnclosed(){return true;}
        public boolean spatialWaterSourcePartitionResolved(){return false;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    private static final class Work {
        final long maximum;long used;
        Work(long maximum){if(maximum<1)throw new IllegalArgumentException("Positive work required");this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Refusal("WORK_EXHAUSTED");used+=n;}
        long remaining(){if(used>=maximum)throw new Refusal("WORK_EXHAUSTED");return maximum-used;}
    }
    public static BindOutcome bind(SparseConservativeHydraulicDomain.Domain domain,
            SparseConservativeSingleBasinWater.Pool pool,Footprint footprint,long maximumWork) {
        Objects.requireNonNull(domain);Objects.requireNonNull(pool);Objects.requireNonNull(footprint);PlanningCancellation.checkpoint();var work=new Work(maximumWork);
        try {
            work.add(1);
            if(!pool.domainFingerprint().equals(domain.fingerprint()))throw new Refusal("FOREIGN_FINITE_POOL");
            if(!footprint.programFingerprint().equals(domain.geometryFingerprint()))throw new Refusal("FOREIGN_STOCK_GEOMETRY");
            work.add(1);var bound=new Bound(footprint,pool);work.add(1);PlanningCancellation.checkpoint();
            return new BindOutcome(Optional.of(bound),"NONE",work.used);
        }catch(Refusal refusal){return new BindOutcome(Optional.empty(),refusal.reason,work.used);}
    }
    /** Caller-owned immutable views only; no domain/history/solver/scratch or
     * global cache. Source integration uses the original shared footprint. */
    public static final class Bound {
        private final Footprint footprint;
        private final SparseConservativeSingleBasinWater.Pool pool;
        private final String fingerprint,observer;
        private Bound(Footprint footprint,SparseConservativeSingleBasinWater.Pool pool) {
            this.footprint=footprint;this.pool=pool;
            fingerprint=NaturalDigests.digest(EXECUTOR,footprint.fingerprint(),pool.fingerprint());
            observer=NaturalDigests.digest(fingerprint,pool.observerFingerprint());
        }
        public String fingerprint(){return fingerprint;}
        public String observerFingerprint(){return observer;}
        public boolean publicationAuthorized(){return false;}
        public Outcome measureGeometry(List<Slab> slabs,int maximumSlabs,long maximumWork) {
            return measure(slabs,maximumSlabs,maximumWork,false,false);
        }
        public Outcome measureSedimentSources(List<Slab> slabs,int maximumSlabs,long maximumWork) {
            return measure(slabs,maximumSlabs,maximumWork,true,false);
        }
        public Outcome measureSedimentSourcesBoundedMoments(List<Slab> slabs,int maximumSlabs,long maximumWork) {
            return measure(slabs,maximumSlabs,maximumWork,true,true);
        }
        public Outcome measureSedimentSourcesSharedMoments(List<Slab> slabs,int maximumSlabs,long maximumWork) {
            return measure(slabs,maximumSlabs,maximumWork,true,true,true);
        }
        private Outcome measure(List<Slab> slabs,int maximumSlabs,long maximumWork,boolean sources,boolean boundedMoments) {
            return measure(slabs,maximumSlabs,maximumWork,sources,boundedMoments,false);
        }
        private Outcome measure(List<Slab> slabs,int maximumSlabs,long maximumWork,boolean sources,boolean boundedMoments,boolean sharedMoments) {
            Objects.requireNonNull(slabs);PlanningCancellation.checkpoint();var work=new Work(maximumWork);
            if(maximumSlabs<1||maximumSlabs>65536)throw new IllegalArgumentException("Invalid phase slab admission");
            if(slabs.size()>maximumSlabs)return new Outcome(Optional.empty(),"STRUCTURE_LIMIT",0);
            try {
                work.add(1L+slabs.size());var input=List.copyOf(slabs);
                var phase=footprint.measureWaterContacts(input,maximumSlabs,work.remaining(),pool.lowerHeadY(),pool.upperHeadY());work.add(phase.workConsumed());
                if(phase.slices().isEmpty())throw new Refusal(phase.reason());
                List<JointSlice> material=List.of();
                if(sources) {
                    var queried=sharedMoments?footprint.measureSlabsSharedMoments(input,maximumSlabs,work.remaining())
                            :boundedMoments?footprint.measureSlabsBoundedMoments(input,maximumSlabs,work.remaining())
                            :footprint.measureSlabs(input,maximumSlabs,work.remaining());work.add(queried.workConsumed());
                    if(queried.slices().isEmpty())throw new Refusal(queried.reason());material=queried.requireComplete();
                }
                var result=new ArrayList<Slice>(input.size());var identities=new ArrayList<String>(input.size());
                for(int i=0;i<input.size();i++) {
                    work.add(1);var value=phase.slices().orElseThrow().get(i);var g=value.contacts();
                    Optional<SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice> source=Optional.empty();
                    if(sources) {
                        var m=material.get(i);
                        if(!m.footprintFingerprint().equals(g.footprintFingerprint())||!m.slab().equals(g.slab())
                                ||!m.substrateBulkM3().equals(g.substrateBulkM3())||!m.sediment().bulkM3().equals(g.sedimentBulkM3())
                                ||!m.unclassifiedOpenM3().equals(g.unclassifiedOpenM3())||!m.totalM3().equals(g.totalM3()))throw new Refusal("SOURCE_PHASE_GEOMETRY_MISMATCH");
                        source=Optional.of(m.sediment());
                    }
                    var open=new CoupledOpen(pool.observerFingerprint(),g.unclassifiedOpenM3(),value.lowerWaterM3(),value.upperWaterM3(),value.lowerAirM3(),value.upperAirM3());
                    result.add(new Slice(g,open,source));identities.add(Double.toHexString(g.slab().minY())+":"+Double.toHexString(g.slab().maxY()));
                }
                work.add(1L+result.size());String query=NaturalDigests.digest(observer,sharedMoments?SHARED_MARGINAL_QUERY:boundedMoments?BOUNDED_MOMENT_QUERY:Boolean.toString(sources),identities.toString());
                var batch=new Batch(fingerprint,query,pool.fingerprint(),pool.observerFingerprint(),pool.waterM3(),pool.lowerHeadY(),pool.upperHeadY(),result);
                work.add(1);PlanningCancellation.checkpoint();return new Outcome(Optional.of(batch),"NONE",work.used);
            }catch(Refusal refusal){return new Outcome(Optional.empty(),refusal.reason,work.used);}
        }
    }
}
