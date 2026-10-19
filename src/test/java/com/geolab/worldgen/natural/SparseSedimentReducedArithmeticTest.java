package com.geolab.worldgen.natural;

import java.math.BigInteger;
import java.util.Random;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Exact canonical values and resource failures, not merely FP agreement. */
public final class SparseSedimentReducedArithmeticTest {
    private static long checks;
    private static final long[] RW={0},CW={0};
    private static final Arithmetic R=new Arithmetic(8192,n->RW[0]+=n),C=new Arithmetic(8192,n->CW[0]+=n,true,false,true);
    public static void main(String[] args) throws Exception {
        compareExactProducts();
        var random=new Random(0x991017L);
        double[] extremes={0,-0d,Double.MIN_VALUE,-Double.MIN_VALUE,Double.MIN_NORMAL,-Double.MIN_NORMAL,Double.MAX_VALUE,-Double.MAX_VALUE,1,-1,.125,-.125};
        for(int i=0;i<512;i++) {
            double x=i<extremes.length?extremes[i]:Math.scalb(random.nextDouble()-.5,random.nextInt(2100)-1074);
            double y=i<extremes.length?extremes[extremes.length-1-i]:Math.scalb(random.nextDouble()+.01,random.nextInt(2100)-1074);
            Q a=R.of(x),b=R.of(y);check(a.equals(C.of(x))&&b.equals(C.of(y)),"canonical exact binary input");
            operations(a,b);
        }
        var reduced=Arithmetic.class.getDeclaredMethod("reduced",BigInteger.class,BigInteger.class);reduced.setAccessible(true);
        for(int i=0;i<1000;i++) {
            BigInteger n=new BigInteger(1+random.nextInt(1600),random),d;
            if(i%4==0)d=BigInteger.ONE.shiftLeft(random.nextInt(1800));
            else if(i%4==1)d=BigInteger.ONE;
            else d=new BigInteger(1+random.nextInt(1600),random).add(BigInteger.ONE);
            if((i&1)!=0)n=n.negate();if(i%7==0)d=d.negate();if(i%17==0)n=BigInteger.ZERO;
            Q a=(Q)reduced.invoke(R,n,d),b=(Q)reduced.invoke(C,n,d);
            check(a.equals(b),"canonical numerator/positive denominator exactly equal");
            check(a.n().gcd(a.d()).equals(BigInteger.ONE)&&a.d().signum()>0,"canonical coprime invariant");
            check(RW[0]==CW[0],"identical reduced bit-charge after every invocation");
            operations(a,new Q(BigInteger.valueOf(i+1),BigInteger.valueOf(i+2)));
        }
        for(int bits:new int[]{64,128,8192})for(boolean candidate:new boolean[]{false,true}) {
            var a=new Arithmetic(bits,n->{},true,false,candidate);
            if(bits<1075) {
                try{a.of(Double.MIN_VALUE);throw new AssertionError("subnormal bit cap missing");}
                catch(Refusal e){check(e.reason.equals("RATIONAL_BITS_EXHAUSTED"),"bit cap unchanged after reduction");}
            }
            Q huge=new Q(BigInteger.ONE.shiftLeft(bits+16),BigInteger.ONE.shiftLeft(bits+16));
            check(((Q)reduced.invoke(a,huge.n(),huge.d())).equals(ONE),"reduce before bit ceiling, no premature refusal");
            try{reduced.invoke(a,BigInteger.ONE,BigInteger.ZERO);throw new AssertionError("zero divisor missing");}
            catch(java.lang.reflect.InvocationTargetException e){check(e.getCause() instanceof Refusal f&&f.reason.equals("NUMERICAL_UNRESOLVED"),"zero denominator same failure");}
        }
        System.out.println("SEDIMENT_REDUCED_ARITHMETIC_OK checks="+checks+" exact_canonical_values=true identical_work=true integer_dyadic_coprime_signed_zero_subnormal=true bit_caps_unchanged=true exact_comparison_products=true native=false publication=false");
    }
    private static void compareExactProducts() {
        long[] edges={Long.MIN_VALUE,Long.MIN_VALUE+1,-Long.MAX_VALUE,-(1L<<62),-2,-1,0,1,2,(1L<<62)-1,1L<<62,Long.MAX_VALUE-1,Long.MAX_VALUE};
        long[] denominators={1,2,3,(1L<<32)-1,1L<<32,(1L<<62)-1,1L<<62,Long.MAX_VALUE};
        for(long n:edges)for(long m:edges)for(long d:denominators)for(long e:denominators)
            compare(new Q(BigInteger.valueOf(n),BigInteger.valueOf(d)),new Q(BigInteger.valueOf(m),BigInteger.valueOf(e)));
        var random=new Random(0x128c0aL);
        for(int i=0;i<12000;i++) {
            int bits=switch(i%4){case 0->63;case 1->64;case 2->128;default->8192;};
            BigInteger n=new BigInteger(bits,random),m=new BigInteger(bits,random);
            BigInteger d=new BigInteger(bits,random).add(BigInteger.ONE),e=new BigInteger(bits,random).add(BigInteger.ONE);
            if((i&1)!=0)n=n.negate();if(i%3==0)m=m.negate();
            if(i%5==0)e=d;if(i%11==0)m=n;if(i%17==0)n=BigInteger.ZERO;
            compare(new Q(n,d),new Q(m,e));
            if(i%19==0)compare(new Q(n,d.negate()),new Q(m,e));
            if(i%23==0)compare(new Q(n,BigInteger.ZERO),new Q(m,e));
            compare(new Q(n,d),new Q(n.shiftLeft(1),d.shiftLeft(1)));
        }
        Q nearOne=new Q(BigInteger.valueOf(Long.MAX_VALUE-1),BigInteger.valueOf(Long.MAX_VALUE));
        check(nearOne.compareTo(ONE)<0,"integer products distinguish ratios rounded to the same double");
    }
    private static void compare(Q a,Q b) {
        int expected=a.n().multiply(b.d()).compareTo(b.n().multiply(a.d()));
        check(Integer.signum(a.compareTo(b))==Integer.signum(expected),"independent full-product comparator oracle");
        check(Integer.signum(b.compareTo(a))==-Integer.signum(expected),"reverse comparison including signed high/unsigned low words");
        check(a.compareTo(a)==0&&b.compareTo(b)==0,"reflexive including noncanonical fallback values");
    }
    private static void operations(Q a,Q b) {
        check(R.add(a,b).equals(C.add(a,b)),"exact addition");check(R.sub(a,b).equals(C.sub(a,b)),"exact subtraction");
        check(R.mul(a,b).equals(C.mul(a,b)),"exact multiplication");if(b.signum()!=0)check(R.div(a,b).equals(C.div(a,b)),"exact division");
        check(RW[0]==CW[0],"all existing arithmetic charges unchanged");
    }
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
}
