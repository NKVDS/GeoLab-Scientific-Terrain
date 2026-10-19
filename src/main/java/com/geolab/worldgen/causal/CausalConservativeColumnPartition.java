package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;

/** Current selected owner -> one disjoint stock-roof source/pool window.
 * Not the historical projected-strata partition or native allocation. */
public final class CausalConservativeColumnPartition {
    public static final String EXECUTOR="joint-selected-stock-roof-disjoint-column-partition-v1";
    private CausalConservativeColumnPartition() { }
    public record Outcome(Optional<Partition> partition,String reason,long workConsumed) {
        public Partition requireComplete(){return partition.orElseThrow(()->new IllegalStateException("UNKNOWN joint column partition: "+reason));}
    }
    /** A retry may return only its EXISTING ownership handle. It does not
     * promise fresh geometry, refined accuracy or any native realization. */
    public record OwnedOutcome(Optional<SparseConservativeStockOwnership.Claim> claim,Optional<Partition> partition,
            String reason,boolean idempotent,boolean queryExecuted,long workConsumed) {
        public SparseConservativeStockOwnership.Claim requireComplete(){return claim.orElseThrow(()->new IllegalStateException("UNKNOWN owned conservative window: "+reason));}
    }
    public static final class Partition {
        private final String program,fingerprint;
        private final int x,z;
        private final SparseConservativeSourcePartition.Partition sources;
        private Partition(String program,int x,int z,SparseConservativeSourcePartition.Partition sources) {
            this.program=program;this.x=x;this.z=z;this.sources=sources;
            fingerprint=GeologicalHistory.digest(EXECUTOR,program,Integer.toString(x),Integer.toString(z),sources.fingerprint());
        }
        public String programFingerprint(){return program;}
        public String fingerprint(){return fingerprint;}
        public int x(){return x;}
        public int z(){return z;}
        public SparseConservativeSourcePartition.Partition sources(){return sources;}
        public boolean nativeSourceAllocationResolved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    private static final class Halt extends RuntimeException {
        final String reason;Halt(String reason){this.reason=reason;}
    }
    private static final class Work {
        final long maximum;long used;
        Work(long maximum){this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Halt("WORK_EXHAUSTED");used+=n;}
        long remaining(){if(used==maximum)throw new Halt("WORK_EXHAUSTED");return maximum-used;}
    }
    static OwnedOutcome claim(CausalJointCapabilityCompiler.Program program,SparseConservativeStockOwnership.Session session,
            int x,int z,int firstY,int count,CausalConservativeJointColumnQuery.Limits limits) {
        Objects.requireNonNull(program);Objects.requireNonNull(session);Objects.requireNonNull(limits);PlanningCancellation.checkpoint();
        if(x<-30_000_000||(long)x+1>30_000_000||z<-30_000_000||(long)z+1>30_000_000)
            throw new IllegalArgumentException("Owned partition exceeds source coordinates");
        var c=limits.cells();var work=new Work(c.maximumWork());SparseConservativeStockOwnership.Reservation reservation=null;
        boolean queried=false;
        try {
            if(count<1||count>c.maximumCells())throw new Halt("CELL_LIMIT");
            long end=(long)firstY+count;
            if(firstY<TallWorldSpec.MIN_Y||end>TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT)
                throw new IllegalArgumentException("Owned partition exceeds native envelope");
            if(program.finiteWater().isEmpty())throw new Halt("WATER_CAPABILITY_UNAVAILABLE");
            // Admit wrapper/result work before mutation. No checkpoint or
            // fallible budget charge may follow a successful stock commit.
            work.add(2);reservation=session.preparation(new SparseConservativeStockOwnership.Window(x,z,firstY,count));
            var admission=session.reserve(program.surface().fingerprint(),reservation,work.remaining());
            work.add(admission.workConsumed());
            if(admission.existing().isPresent())return new OwnedOutcome(admission.existing(),Optional.empty(),"NONE",true,false,work.used);
            if(admission.reservation().isEmpty())throw new Halt(admission.reason());
            var q=new CausalSpatialJointColumnQuery.Limits(c.maximumCells(),c.maximumCandidatesPerStage(),c.maximumComponents(),
                    c.maximumLayers(),c.maximumEntries(),c.policy(),work.remaining());
            queried=true;var observed=compile(program,x,z,firstY,count,new CausalConservativeJointColumnQuery.Limits(q,limits.water()));
            work.add(observed.workConsumed());if(observed.partition().isEmpty())throw new Halt(observed.reason());
            var claimed=session.claimReserved(observed.requireComplete().sources(),reservation,work.remaining());
            long total=work.used+claimed.workConsumed();
            return new OwnedOutcome(claimed.claim(),claimed.claim().isPresent()?observed.partition():Optional.empty(),
                    claimed.reason(),claimed.idempotent(),true,total);
        }catch(Halt failure){return new OwnedOutcome(Optional.empty(),Optional.empty(),failure.reason,false,queried,work.used);}
        finally {if(reservation!=null)session.abandon(reservation);}
    }
    static Outcome compile(CausalJointCapabilityCompiler.Program program,int x,int z,int firstY,int count,
            CausalConservativeJointColumnQuery.Limits limits) {
        Objects.requireNonNull(program);Objects.requireNonNull(limits);PlanningCancellation.checkpoint();
        if(x<-30_000_000||(long)x+1>30_000_000||z<-30_000_000||(long)z+1>30_000_000)
            throw new IllegalArgumentException("Conservative partition exceeds source coordinates");
        var c=limits.cells();var work=new Work(c.maximumWork());
        try {
            if(count<1||count>c.maximumCells())throw new Halt("CELL_LIMIT");
            long end=(long)firstY+count;
            if(firstY<TallWorldSpec.MIN_Y||end>TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT)
                throw new IllegalArgumentException("Conservative partition exceeds native envelope");
            if(program.finiteWater().isEmpty())throw new Halt("WATER_CAPABILITY_UNAVAILABLE");
            var water=program.requireWater();if(water.source()!=program.surface())throw new Halt("SOURCE_MISMATCH");
            work.add(2);var policy=c.policy();
            // Allocate one aggregate error allowance across the independent
            // parent and EVERY cell; never loosen the declared accuracy.
            double sw=Math.nextDown(policy.maximumSolidWidthM3()/(count+1d));
            double mw=Math.nextDown(policy.maximumMassWidthKg()/(count+1d));
            if(sw<=0||mw<=0)throw new Halt("PARTITION_PRECISION_UNRESOLVED");
            var observationPolicy=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(sw,mw,
                    policy.maximumDepth(),policy.maximumTerms(),policy.maximumRationalBits());
            var prepared=program.surface().prepareDemandSourceFootprint(x,z,x+1d,z+1d,
                    new SparseSpatialSedimentStratigraphy.QueryLimits(c.maximumCandidatesPerStage(),c.maximumLayers(),c.maximumEntries(),work.remaining()),observationPolicy);
            work.add(prepared.workConsumed());if(prepared.footprint().isEmpty())throw new Halt("FOOTPRINT_"+prepared.reason());
            var w=limits.water();var bound=water.bindFootprint(prepared.requireComplete(),new SparseConservativeBasinPhaseFootprint.Limits(
                    w.maximumBasins(),w.maximumFaces(),w.maximumPools(),Math.min(w.maximumWork(),work.remaining())));
            work.add(bound.workConsumed());if(bound.bound().isEmpty())throw new Halt("WATER_BIND_"+bound.reason());
            var measured=SparseConservativeSourcePartition.compile(bound.requireComplete(),firstY,count,
                    new SparseConservativeSourcePartition.Limits(c.maximumCells(),c.maximumComponents(),work.remaining()),policy);
            work.add(measured.workConsumed());if(measured.partition().isEmpty())throw new Halt(measured.reason());
            work.add(1);var value=new Partition(program.fingerprint(),x,z,measured.requireComplete());
            work.add(1);PlanningCancellation.checkpoint();return new Outcome(Optional.of(value),"NONE",work.used);
        }catch(Halt failure){return new Outcome(Optional.empty(),failure.reason,work.used);}
    }
}
