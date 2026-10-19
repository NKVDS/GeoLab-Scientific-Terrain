package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalCubeMaterialQuery;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.Objects;
import java.util.Optional;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Constitutive arithmetic for a subset of a source-homogeneous unit cube.
 * The caller still has to prove the subset's occupancy and source binding.
 * Exact binary input porosity/density, NOT the legacy rounded nominal mass. */
public final class SparseHomogeneousRockMeasure {
    public static final String MODEL="homogeneous-cube-subset-exact-porosity-density-v1";
    private SparseHomogeneousRockMeasure() { }
    public record Measure(ExactRational bulkM3,ExactRational solidM3,ExactRational poreM3,ExactRational massKg) {
        public boolean occupancyProved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean nativeQuantizationPerformed(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record Outcome(Optional<Measure> measure,String reason,long workConsumed) {
        public Measure requireComplete(){return measure.orElseThrow(()->new IllegalStateException("UNKNOWN rock subset arithmetic: "+reason));}
    }
    public static Outcome measure(GeologicalCubeMaterialQuery.Properties source,ExactRational bulk,int maximumBits,long maximumWork) {
        Objects.requireNonNull(source);Objects.requireNonNull(bulk);PlanningCancellation.checkpoint();
        if(maximumBits<64||maximumBits>65536||maximumWork<1)throw new IllegalArgumentException("Bounded rock subset arithmetic required");
        long[] used={0};
        java.util.function.LongConsumer work=n->{
            PlanningCancellation.checkpoint();if(n<0||n>maximumWork-used[0])throw new Refusal("WORK_EXHAUSTED");used[0]+=n;
        };
        try {
            work.accept(1);
            if(bulk.numerator().bitLength()>maximumBits||bulk.denominator().bitLength()>maximumBits)throw new Refusal("RATIONAL_BITS_EXHAUSTED");
            work.accept(1L+(bulk.numerator().bitLength()+(long)bulk.denominator().bitLength())/64);
            if(bulk.numerator().signum()<0||bulk.numerator().compareTo(bulk.denominator())>0)
                throw new IllegalArgumentException("Subset must fit its certified source cube");
            var a=new Arithmetic(maximumBits,work,true,false,true);var b=new Q(bulk.numerator(),bulk.denominator());
            var properties=source.referenceMaterial().properties();
            Q porosity=a.of(properties.porosity()),density=a.of(properties.grainDensityKgM3());
            Q solid=a.mul(b,a.sub(ONE,porosity)),pore=a.mul(b,porosity),mass=a.mul(solid,density);
            if(!a.add(solid,pore).equals(b))throw new Refusal("CONSTITUTIVE_BALANCE_UNRESOLVED");
            work.accept(4);var value=new Measure(bulk,exact(solid),exact(pore),exact(mass));
            PlanningCancellation.checkpoint();return new Outcome(Optional.of(value),"NONE",used[0]);
        }catch(Refusal failure){return new Outcome(Optional.empty(),failure.reason,used[0]);}
    }
    private static ExactRational exact(Q q){return new ExactRational(q.n(),q.d());}
}
