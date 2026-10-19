package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.BigInteger;
import java.util.Objects;
import java.util.Optional;
import java.util.List;

/** Canonical finite value, not physical evidence or publication authority.
 * Shared by exact phase geometry and source-volume receipts. */
public record ExactRational(BigInteger numerator,BigInteger denominator) {
    public ExactRational {
        Objects.requireNonNull(numerator);Objects.requireNonNull(denominator);
        if(denominator.signum()<=0||!numerator.gcd(denominator).equals(BigInteger.ONE))
            throw new IllegalArgumentException("Canonical finite fraction required");
    }
    public boolean isZero(){return numerator.signum()==0;}
    public record Difference(ExactRational exact,double lower,double upper) {
        public boolean exactlyZero(){return exact.isZero();}
    }
    public record Outcome(Optional<Difference> difference,String reason,long workConsumed) {
        public Difference requireComplete(){return difference.orElseThrow(()->new IllegalStateException(reason));}
    }
    public record ValueOutcome(Optional<ExactRational> value,String reason,long workConsumed) {
        public ExactRational requireComplete(){return value.orElseThrow(()->new IllegalStateException(reason));}
    }
    /** Exact volume of the declared binary endpoints, not a rounded double
     * length/product. Geometry alone supplies no physical/source authority. */
    public static ValueOutcome boxVolume(double minX,double maxX,double minY,double maxY,double minZ,double maxZ,
                                          int maximumBits,long maximumWork) {
        if(!Double.isFinite(minX)||!Double.isFinite(maxX)||!Double.isFinite(minY)||!Double.isFinite(maxY)
                ||!Double.isFinite(minZ)||!Double.isFinite(maxZ)||minX>=maxX||minY>=maxY||minZ>=maxZ)
            throw new IllegalArgumentException("Finite positive box required");
        var work=new ValueWork(maximumBits,maximumWork);
        try {
            var a=new SparseSedimentSlabIntegrator.Arithmetic(maximumBits,work::add,true,false,true);
            var x=a.sub(a.of(maxX),a.of(minX));var y=a.sub(a.of(maxY),a.of(minY));var z=a.sub(a.of(maxZ),a.of(minZ));
            var q=a.mul(a.mul(x,y),z);work.add(1);
            var value=new ExactRational(q.n(),q.d());PlanningCancellation.checkpoint();
            return new ValueOutcome(Optional.of(value),"NONE",work.used);
        }catch(SparseSedimentSlabIntegrator.Refusal refusal){return new ValueOutcome(Optional.empty(),refusal.reason,work.used);}
    }
    /** Bounded exact accumulation. Size admission precedes element access. */
    public static ValueOutcome sum(List<ExactRational> values,int maximumValues,int maximumBits,long maximumWork) {
        Objects.requireNonNull(values);var work=new ValueWork(maximumBits,maximumWork);
        if(maximumValues<0||maximumValues>1_000_000)throw new IllegalArgumentException("Bounded sum entries required");
        try {
            work.add(1);int size=values.size();
            if(size>maximumValues)throw new SparseSedimentSlabIntegrator.Refusal("ENTRY_LIMIT");
            var a=new SparseSedimentSlabIntegrator.Arithmetic(maximumBits,work::add,true,false,true);
            var total=SparseSedimentSlabIntegrator.ZERO;
            for(int i=0;i<size;i++) {
                work.add(1);var value=Objects.requireNonNull(values.get(i));
                if(value.numerator.bitLength()>maximumBits||value.denominator.bitLength()>maximumBits)
                    throw new SparseSedimentSlabIntegrator.Refusal("RATIONAL_BITS_EXHAUSTED");
                work.add(1L+(value.numerator.bitLength()+(long)value.denominator.bitLength())/64);
                total=a.add(total,new SparseSedimentSlabIntegrator.Q(value.numerator,value.denominator));
            }
            work.add(1);var result=new ExactRational(total.n(),total.d());PlanningCancellation.checkpoint();
            return new ValueOutcome(Optional.of(result),"NONE",work.used);
        }catch(SparseSedimentSlabIntegrator.Refusal refusal){return new ValueOutcome(Optional.empty(),refusal.reason,work.used);}
    }
    private static final class ValueWork {
        final long maximum;long used;
        ValueWork(int bits,long maximum) {
            PlanningCancellation.checkpoint();
            if(bits<64||bits>65536||maximum<1)throw new IllegalArgumentException("Bounded exact arithmetic required");
            this.maximum=maximum;
        }
        void add(long n) {
            PlanningCancellation.checkpoint();
            if(n<0||n>maximum-used)throw new SparseSedimentSlabIntegrator.Refusal("WORK_EXHAUSTED");used+=n;
        }
    }
    /** Bound the arithmetic and directed output of left-right. No geological
     * tolerance is applied and no caller-supplied number becomes source credit. */
    public static Outcome difference(ExactRational left,ExactRational right,int maximumBits,long maximumWork) {
        Objects.requireNonNull(left);Objects.requireNonNull(right);PlanningCancellation.checkpoint();
        if(maximumBits<64||maximumBits>65536||maximumWork<1)throw new IllegalArgumentException("Bounded rational difference required");
        long[] used={0};
        java.util.function.LongConsumer work=n->{
            PlanningCancellation.checkpoint();
            if(n<0||n>maximumWork-used[0])throw new Exhausted();used[0]+=n;
        };
        try {
            for(var value:java.util.List.of(left,right)) {
                work.accept(1);
                if(value.numerator.bitLength()>maximumBits||value.denominator.bitLength()>maximumBits)
                    throw new SparseSedimentSlabIntegrator.Refusal("RATIONAL_BITS_EXHAUSTED");
                work.accept(1L+(value.numerator.bitLength()+(long)value.denominator.bitLength())/64);
            }
            var a=new SparseSedimentSlabIntegrator.Arithmetic(maximumBits,work);
            var result=a.sub(new SparseSedimentSlabIntegrator.Q(left.numerator,left.denominator),
                    new SparseSedimentSlabIntegrator.Q(right.numerator,right.denominator));
            var output=new Difference(new ExactRational(result.n(),result.d()),a.rounded(result,false),a.rounded(result,true));
            work.accept(2);PlanningCancellation.checkpoint();return new Outcome(Optional.of(output),"NONE",used[0]);
        }catch(Exhausted failure){return new Outcome(Optional.empty(),"WORK_EXHAUSTED",used[0]);}
        catch(SparseSedimentSlabIntegrator.Refusal failure){return new Outcome(Optional.empty(),failure.reason,used[0]);}
    }
    private static final class Exhausted extends RuntimeException { }
}
