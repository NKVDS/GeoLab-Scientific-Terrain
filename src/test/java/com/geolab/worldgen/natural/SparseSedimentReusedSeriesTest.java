package com.geolab.worldgen.natural;

import java.lang.reflect.*;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Bitwise reference recurrence plus independent rational pinch controls. */
public final class SparseSedimentReusedSeriesTest {
    private static long checks;
    private static final Arithmetic A=new Arithmetic(8192,n->{});
    public static void main(String[] args) throws Exception {
        coefficients();integrals();
        System.out.println("SEDIMENT_REUSED_SERIES_KERNEL_OK checks="+checks
                +" all_coefficients_raw_bits=true identical_rational_endpoints=true identical_logical_work=true independent_pinch_oracles=true synthetic_kernel=true accepted_history=false native=false publication=false");
    }
    private static void coefficients() throws Exception {
        String base=SparseSedimentSlabIntegrator.class.getName()+"$";
        var vector=Class.forName(base+"IntervalVector");var ref=Class.forName(base+"Poly");var candidate=Class.forName(base+"ReusedPoly");
        var vc=vector.getDeclaredConstructor(double[].class,double[].class);vc.setAccessible(true);
        var linear=ref.getDeclaredMethod("linear",vector);linear.setAccessible(true);
        var cc=candidate.getDeclaredConstructor(vector);cc.setAccessible(true);
        var rt=ref.getDeclaredMethod("times",vector,Arithmetic.class);rt.setAccessible(true);
        var ct=candidate.getDeclaredMethod("times",vector,Arithmetic.class);ct.setAccessible(true);
        var ri=ref.getDeclaredMethod("integral",Q.class,Arithmetic.class);ri.setAccessible(true);
        var ci=candidate.getDeclaredMethod("integral",Q.class,Arithmetic.class);ci.setAccessible(true);
        var rl=ref.getDeclaredField("lower");var ru=ref.getDeclaredField("upper");rl.setAccessible(true);ru.setAccessible(true);
        var cl=candidate.getDeclaredField("lower");var cu=candidate.getDeclaredField("upper");cl.setAccessible(true);cu.setAccessible(true);
        var random=new Random(0x10817L);
        for(int sample=0;sample<32;sample++) {
            double[] s=new double[3],h=new double[3];
            for(int j=0;j<3;j++) {s[j]=sample==0?0:sample==1?Double.MIN_VALUE:Math.scalb(random.nextDouble(),-random.nextInt(16));h[j]=sample==0?0:sample==2?1:random.nextDouble();}
            Object sv=vc.newInstance(s,s.clone()),hv=vc.newInstance(h,h.clone());
            Object old=linear.invoke(null,sv),now=cc.newInstance(sv);
            long[] rw={0},cw={0};var ra=new Arithmetic(8192,n->rw[0]+=n);var ca=new Arithmetic(8192,n->cw[0]+=n,true,true);
            for(int degree=1;degree<=26;degree++) {
                var low=(double[][])rl.get(old);var high=(double[][])ru.get(old);var flatLow=(double[])cl.get(now);var flatHigh=(double[])cu.get(now);int index=0;
                for(int i=0;i<=degree;i++)for(int j=0;j<=degree-i;j++) {
                    check(Double.doubleToRawLongBits(low[i][j])==Double.doubleToRawLongBits(flatLow[index]),"lower recurrence bit identity");
                    check(Double.doubleToRawLongBits(high[i][j])==Double.doubleToRawLongBits(flatHigh[index]),"upper recurrence bit identity");index++;
                }
                check(ri.invoke(old,A.of(.1875),ra).equals(ci.invoke(now,A.of(.1875),ca)),"complete exact integral bounds identical");
                check(rw[0]==cw[0],"work unchanged including coefficient traversal and exact endpoints");
                check(flatLow.length<=2*index&&flatHigh.length==flatLow.length,"geometric buffer growth bounded by active degree");
                if(degree<26) {old=rt.invoke(old,hv,ra);now=ct.invoke(now,hv,ca);}
            }
            check(Arrays.equals(s,(double[])vector.getDeclaredMethod("lower").invoke(sv)),"source vector never mutated by buffers");
        }
        Object huge=vc.newInstance(new double[]{Double.MAX_VALUE,Double.MAX_VALUE,Double.MAX_VALUE},new double[]{Double.MAX_VALUE,Double.MAX_VALUE,Double.MAX_VALUE});
        Object two=vc.newInstance(new double[]{2,2,2},new double[]{2,2,2});
        for(Object p:List.of(linear.invoke(null,huge),cc.newInstance(huge))) {
            try{(p.getClass()==ref?rt:ct).invoke(p,two,A);throw new AssertionError("overflow admitted");}
            catch(InvocationTargetException e){check(e.getCause() instanceof Refusal f&&f.reason.equals("NUMERICAL_UNRESOLVED"),"nonfinite recurrence refused, not clamped");}
        }
    }
    private static Vertex v(double x,double z,double lo,double h,double s,double m) {
        return new Vertex(A.of(x),A.of(z),A.of(lo),A.of(h),A.of(s),A.of(m));
    }
    private static void integrals() {
        Q error=A.of(1e-6);
        for(double offset:new double[]{0,30_000_000})for(int j=0;j<6;j++) {
            double s0=(j+1)/16d,s1=(9-j)/16d,m0=(j+3)/8d,m1=(13-j)/8d;
            var source=List.of(v(offset,offset,0,0,0,0),v(offset+1,offset,-.75,1,s0,m0),v(offset,offset+1,0,1,s1,m1));
            var w=new Window(A.of(offset),A.of(offset),A.of(offset+1),A.of(offset+1),ZERO,ONE);var geometry=prepare(source,w,A);
            long[] oldWork={0},newWork={0};
            var old=integratePreparedGroup(geometry,List.of(source),error,error,12,8,new Arithmetic(8192,n->oldWork[0]+=n));
            var now=integratePreparedGroup(geometry,List.of(source),error,error,12,8,new Arithmetic(8192,n->newWork[0]+=n,true,true));
            check(old.equals(now)&&oldWork[0]==newWork[0],"pinch exact complete result and work identical");
            // H=x+z,C=.25x+z; independently integrate in t=x+z,u=x/t.
            Q solid=oracle(A.of(s0),A.of(s1)),mass=oracle(A.of(m0),A.of(m1));
            encloses(now.getFirst().solid(),solid,error);encloses(now.getFirst().mass(),mass,error);
            for(boolean reused:new boolean[]{false,true}) {
                var a=new Arithmetic(8192,n->{},true,reused);
                try{integratePreparedGroup(geometry,List.of(source),A.of(1e-40),A.of(1e-40),0,1,a);throw new AssertionError("depth refusal missing");}
                catch(Refusal e){check(e.reason.equals("INTEGRATION_DEPTH_EXHAUSTED"),"same insufficient-depth negative");}
            }
        }
        var flat=List.of(v(0,0,0,1,.5,10),v(1,0,0,1,.5,10),v(0,1,0,1,.5,10));
        for(double high:new double[]{Double.MIN_VALUE,Math.ulp(1d),1,2}) {
            var geometry=prepare(flat,new Window(ZERO,ZERO,ONE,ONE,ZERO,A.of(high)),A);
            check(integratePreparedGroup(geometry,List.of(flat),error,error,12,8,A).equals(
                    integratePreparedGroup(geometry,List.of(flat),error,error,12,8,new Arithmetic(8192,n->{},true,true))),"subnormal/full/constant source identity");
        }
    }
    private static Q oracle(Q p,Q q){return A.div(A.add(A.mul(A.of(2),A.add(A.mul(p,A.of(.25)),q)),A.add(p,A.mul(q,A.of(.25)))),A.of(18));}
    private static void encloses(Bound b,Q q,Q error){check(b.lower().compareTo(q)<=0&&b.upper().compareTo(q)>=0&&A.sub(b.upper(),b.lower()).compareTo(error)<=0,"independent angular integral enclosed in original width");}
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
}
