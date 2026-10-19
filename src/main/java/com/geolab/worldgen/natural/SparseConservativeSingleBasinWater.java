package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Conditional equilibrium of one positive finite inventory on one exact
 * lower-star basin. No implicit wall, child allocation or external inflow. */
public final class SparseConservativeSingleBasinWater {
    public static final String MODEL="single-exact-basin-finite-inventory-algebraic-equilibrium-v1";
    public static final String EXECUTOR="bound-exact-profile-strict-exterior-gap-bisection-v1";
    private SparseConservativeSingleBasinWater() { }
    public record Limits(int maximumRefinements,long maximumWork) {
        public Limits {if(maximumRefinements<0||maximumRefinements>128||maximumWork<1)throw new IllegalArgumentException("Invalid finite water limits");}
    }
    public record Outcome(Optional<Pool> pool,String reason,long workConsumed) {
        public Pool requireComplete(){return pool.orElseThrow(()->new IllegalStateException("UNKNOWN conservative finite water: "+reason));}
    }
    /** Endpoints enclose an implicit exact algebraic head, NOT two spendable
     * water stocks. Stored volume is the original inventory, not V(endpoint). */
    public static final class Pool {
        private final String domain,forest,fingerprint,observer;
        private final SparseExactRoofStorageProfile.Profile profile;
        private final ExactRational water,lower,upper,firstExterior;
        private final int refinements;
        private Pool(String domain,String forest,SparseExactRoofStorageProfile.Profile profile,ExactRational water,
                ExactRational lower,ExactRational upper,ExactRational firstExterior,int refinements) {
            this.domain=domain;this.forest=forest;this.profile=profile;this.water=water;this.lower=lower;this.upper=upper;this.firstExterior=firstExterior;this.refinements=refinements;
            fingerprint=NaturalDigests.digest(MODEL,EXECUTOR,domain,forest,profile.fingerprint());
            observer=NaturalDigests.digest(fingerprint,"exact-head-bracket-v1",Integer.toString(refinements));
        }
        public String fingerprint(){return fingerprint;}
        public String domainFingerprint(){return domain;}
        public String observerFingerprint(){return observer;}
        public ExactRational waterM3(){return water;}
        public ExactRational lowerHeadY(){return lower;}
        public ExactRational upperHeadY(){return upper;}
        public ExactRational firstUnknownExteriorHeadY(){return firstExterior;}
        public int refinements(){return refinements;}
        public boolean rationalHeadProved(){return lower.equals(upper);}
        public boolean finiteInventoryEquilibrated(){return true;}
        public boolean exteriorNotReachedByThisInventory(){return true;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean spatialWaterSourcePartitionResolved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    private static final class Work {
        final long maximum;long used;
        Work(long maximum){this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Refusal("WORK_EXHAUSTED");used+=n;}
        long remaining(){if(used>=maximum)throw new Refusal("WORK_EXHAUSTED");return maximum-used;}
    }
    public static Outcome solve(SparseConservativeHydraulicDomain.Domain domain,SparseExactHydraulicTopology.Forest forest,
            SparseExactRoofStorageProfile.Profile profile,Limits limits) {
        Objects.requireNonNull(domain);Objects.requireNonNull(forest);Objects.requireNonNull(profile);Objects.requireNonNull(limits);
        PlanningCancellation.checkpoint();var work=new Work(limits.maximumWork());
        try {
            work.add(1);
            if(!forest.domainFingerprint().equals(domain.fingerprint())||!profile.domainFingerprint().equals(domain.fingerprint()))throw new Refusal("FOREIGN_HYDRAULIC_INPUT");
            if(forest.roots().size()!=1||forest.basins().size()!=1)throw new Refusal("MULTI_BASIN_ALLOCATION_UNRESOLVED");
            Q stock=q(domain.retainedM3());if(stock.signum()<=0)throw new Refusal("POSITIVE_INVENTORY_REQUIRED");
            if(domain.boundaryGaps().isEmpty())throw new Refusal("EXTERIOR_GEOMETRY_UNRESOLVED");
            var a=new Arithmetic(domain.rationalBits(),work::add,true,false,true);
            Q low=q(domain.nodes().get(domain.exactHeightOrder().getFirst()).roofY()),high=null;
            for(var gap:domain.boundaryGaps()){work.add(1);high=high==null?q(gap.firstContactY()):a.min(high,q(gap.firstContactY()));}
            Q boundary=Objects.requireNonNull(high);
            if(high.compareTo(low)<=0)throw new Refusal("BOUNDARY_UNKNOWN");
            if(storage(profile,low,work).signum()!=0)throw new Refusal("PROFILE_GEOMETRY_UNRESOLVED");
            // Equality touches unsupported exterior; this executor deliberately
            // withholds it for explicit reconciliation rather than creating a wall.
            if(storage(profile,high,work).compareTo(stock)<=0)throw new Refusal("BOUNDARY_UNKNOWN");
            int refinements=0;
            for(int i=0;i<limits.maximumRefinements();i++) {
                work.add(1);Q middle=a.div(a.add(low,high),a.of(2)),volume=storage(profile,middle,work);refinements++;
                int comparison=volume.compareTo(stock);
                if(comparison==0){low=middle;high=middle;break;}
                if(comparison<0)low=middle;else high=middle;
            }
            work.add(1);PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(new Pool(domain.fingerprint(),forest.fingerprint(),profile,exact(stock),exact(low),exact(high),exact(boundary),refinements)),"NONE",work.used);
        }catch(Refusal refusal){return new Outcome(Optional.empty(),refusal.reason,work.used);}
    }
    private static Q storage(SparseExactRoofStorageProfile.Profile profile,Q head,Work work) {
        var query=profile.storageAt(exact(head),work.remaining());work.add(query.workConsumed());
        if(query.storage().isEmpty())throw new Refusal(query.reason());return q(query.requireComplete().volumeM3());
    }
    private static Q q(ExactRational value){return new Q(value.numerator(),value.denominator());}
    private static ExactRational exact(Q value){return new ExactRational(value.n(),value.d());}
}
