package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Full exact endpoints, including the stopping boundary, not FP overlap. */
public final class SparseSedimentScaledSeriesTest {
    private static long checks;
    private static final Arithmetic A=new Arithmetic(8192,n->{},true,false,true);
    private static final Method SOURCE;
    static {
        try {
            SOURCE=SparseSedimentSlabIntegrator.class.getDeclaredMethod("source",Q[].class,Q[].class,Q[].class,Q.class,Q.class,
                    int.class,int.class,int.class,Arithmetic.class,boolean.class);
            SOURCE.setAccessible(true);
        } catch(ReflectiveOperationException e){throw new ExceptionInInitializerError(e);}
    }
    private record Input(Q[] h,Q[] s,Q[] c,Q area,Q error,int depth,int terms,boolean marginal) { }
    private static Bound run(Input p,Arithmetic a) {
        try{return (Bound)SOURCE.invoke(null,p.h,p.s,p.c,p.area,p.error,0,p.depth,p.terms,a,p.marginal);}
        catch(InvocationTargetException e){throw (RuntimeException)e.getCause();}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Arithmetic arithmetic(boolean scaled,java.util.function.LongConsumer work) {
        return new Arithmetic(8192,work,true,false,true,scaled);
    }
    private static Arithmetic arithmetic(boolean scaled,boolean reuse,java.util.function.LongConsumer work) {
        return new Arithmetic(8192,work,true,false,true,scaled,reuse);
    }
    private static Input input(double[] h,double[] s,double[] c,Q area,Q error,int depth,int terms,boolean marginal) {
        return new Input(Arrays.stream(h).mapToObj(A::of).toArray(Q[]::new),Arrays.stream(s).mapToObj(A::of).toArray(Q[]::new),
                Arrays.stream(c).mapToObj(A::of).toArray(Q[]::new),area,error,depth,terms,marginal);
    }
    public static void main(String[] args) throws Exception {
        var random=new Random(0x5ca1ed18L);
        for(int i=0;i<96;i++) {
            double[] h={1+random.nextDouble(),1+random.nextDouble(),1+random.nextDouble()};
            double[] s={random.nextDouble(),random.nextDouble(),random.nextDouble()};
            double[] c={h[0]*random.nextDouble(),h[1]*random.nextDouble(),h[2]*random.nextDouble()};
            Q area=A.div(A.of(1+random.nextInt(1024)),A.of(3+2*random.nextInt(1024)));
            if(i%4==0)area=A.mul(area,A.of(Math.scalb(1d,-200)));
            if(i%4==1)area=A.mul(area,A.of(Math.scalb(1d,200)));
            Q error=A.mul(area,A.of(1e-7));
            var p=input(h,s,c,area,error,12,24,(i&1)==0);
            parity(p);
            if(i<12)stoppingBoundary(p);
        }
        pinch();budgets(false);budgets(true);
        System.out.println("SEDIMENT_SCALED_SERIES_OK checks="+checks+" complete_canonical_endpoints=true exact_stopping_boundary=true"
                +" independent_pinch_oracle=true mass_independent=true original_precision=true original_route_preserved=true"
                +" reused_product_integrals=true changed_admission=true synthetic_kernel=true native=false publication=false");
    }
    private static void parity(Input p) {
        var old=run(p,arithmetic(false,n->{}));var candidate=run(p,arithmetic(true,n->{}));
        check(old.equals(candidate),"all canonical endpoint integers and selected final interval equal");
        for(boolean buffers:new boolean[]{false,true}) {
            var reused=run(p,new Arithmetic(8192,n->{},true,buffers,true,true,true));
            check(reused.equals(candidate),"reuse immutable exact integral endpoints with reference OR ping-pong coefficient buffers");
        }
        check(candidate.lower().signum()>=0&&A.sub(candidate.upper(),candidate.lower()).compareTo(p.error)<=0,"original positive width obligation");
    }
    private static void stoppingBoundary(Input p) {
        var loose=new Input(p.h,p.s,p.c,p.area,A.mul(p.area,A.of(100)),p.depth,p.terms,p.marginal);
        var first=run(loose,arithmetic(false,n->{}));Q width=A.sub(first.upper(),first.lower());
        check(width.signum()>0,"nontrivial geometric tail in boundary fixture");
        parity(new Input(p.h,p.s,p.c,p.area,width,p.depth,p.terms,p.marginal));
        parity(new Input(p.h,p.s,p.c,p.area,A.sub(width,A.div(width,A.of(1L<<40))),p.depth,p.terms,p.marginal));
    }
    private static Vertex v(double x,double z,double low,double h,double s,double m) {
        return new Vertex(A.of(x),A.of(z),A.of(low),A.of(h),A.of(s),A.of(m));
    }
    private static void pinch() {
        Q error=A.of(1e-6);
        for(double offset:new double[]{0,30_000_000})for(int j=0;j<4;j++) {
            double s=(j+1)/16d,t=(9-j)/16d,m=(j+3)/8d,n=(13-j)/8d;
            var source=List.of(v(offset,offset,0,0,0,0),v(offset+1,offset,-.75,1,s,m),v(offset,offset+1,0,1,t,n));
            var geometry=prepare(source,new Window(A.of(offset),A.of(offset),A.of(offset+1),A.of(offset+1),ZERO,ONE),A);
            var old=integratePreparedGroup(geometry,List.of(source),error,error,12,8,arithmetic(false,k->{}));
            var candidate=integratePreparedGroup(geometry,List.of(source),error,error,12,8,arithmetic(true,k->{}));
            check(old.equals(candidate),"recursive zero-height pinch, translated clipping, independent mass all exact");
            check(candidate.equals(integratePreparedGroup(geometry,List.of(source),error,error,12,8,arithmetic(true,true,k->{}))),"reused product integral preserves recursive pinch endpoints");
            encloses(candidate.getFirst().solid(),oracle(A.of(s),A.of(t)),error);
            encloses(candidate.getFirst().mass(),oracle(A.of(m),A.of(n)),error);
        }
        for(boolean marginal:new boolean[]{false,true}) {
            parity(input(new double[]{1,1.25,1.5},new double[]{.2,.3,.4},new double[]{Double.MIN_VALUE,Double.MIN_VALUE,Double.MIN_VALUE},
                    A.div(ONE,A.of(7)),A.of(1e-6),12,24,marginal));
        }
        parity(input(new double[]{1,2,3},new double[]{.2,.3,.4},new double[]{.25,.5,.75},
                A.div(ONE,A.of(7)),A.of(1e-9),12,8,true));
        var flat=List.of(v(0,0,0,1,.5,1000),v(1,0,0,1,.5,1000),v(0,1,0,1,.5,1000));
        var geometry=prepare(flat,new Window(ZERO,ZERO,ONE,ONE,ZERO,A.of(Double.MIN_VALUE)),A);
        var tiny=integratePreparedGroup(geometry,List.of(flat),error,error,0,1,arithmetic(true,k->{}));
        check(tiny.equals(integratePreparedGroup(geometry,List.of(flat),error,error,0,1,arithmetic(false,k->{})))
                &&tiny.getFirst().bulk().signum()>0&&tiny.getFirst().solid().upper().signum()>0,"noncompiled legacy subnormal enclosure unchanged,not a strict-positive-lower guarantee");
        check(tiny.getFirst().solid().lower().signum()==0,"old uncompiled moment dyadic widening includes zero at subnormal thickness");
        var w=new Window(ZERO,ZERO,ONE,ONE,ZERO,A.of(Double.MIN_VALUE));
        var column=compileColumnGeometry(prepareHorizontal(flat,w,A),flat,A);
        var group=compileSourceGroup(column,List.of(flat),error,error,A);
        var prepared=prepareColumnSlab(expandColumn(column,A),w,A);
        var exactTiny=integrateSharedCompiledGroup(prepared,group,0,1,arithmetic(true,k->{}));
        check(exactTiny.equals(integrateSharedCompiledGroup(prepared,group,0,1,arithmetic(false,k->{})))
                &&exactTiny.getFirst().bulk().signum()>0&&exactTiny.getFirst().solid().lower().signum()>0
                &&exactTiny.getFirst().mass().lower().signum()>0,"actual compiled observer preserves exact positive subnormal source and independent mass");
        var p=input(new double[]{1,2,3},new double[]{.2,.3,.4},new double[]{.25,.5,.75},A.div(ONE,A.of(7)),A.of(1e-40),0,1,false);
        for(boolean scaled:new boolean[]{false,true}) {
            try{run(p,arithmetic(scaled,k->{}));throw new AssertionError("missing depth refusal");}
            catch(Refusal e){check(e.reason.equals("INTEGRATION_DEPTH_EXHAUSTED"),"original insufficient-depth refusal");}
            try{run(p,new Arithmetic(8,k->{},true,false,true,scaled));throw new AssertionError("missing bit refusal");}
            catch(Refusal e){check(e.reason.equals("RATIONAL_BITS_EXHAUSTED"),"neither route bypasses rational bit ceilings");}
        }
    }
    private static final class Exhausted extends RuntimeException { }
    private static void budgets(boolean reuse) throws Exception {
        var p=input(new double[]{1,1.25,1.5},new double[]{.2,.3,.4},new double[]{.25,.5,.75},A.div(ONE,A.of(7)),A.of(1e-9),12,24,true);
        long[] work={0};var expected=run(p,arithmetic(true,reuse,n->work[0]+=n));
        if(reuse) {
            long[] reference={0};var old=run(p,arithmetic(true,false,n->reference[0]+=n));
            check(old.equals(expected)&&work[0]<reference[0],"positive multi-term series removes actually repeated integration work,not precision");
        }
        for(long cap:new long[]{work[0]-1,work[0]}) {
            long[] used={0};boolean completed=false;
            try {var result=run(p,arithmetic(true,reuse,n->{if(n>cap-used[0])throw new Exhausted();used[0]+=n;}));completed=true;check(result.equals(expected),"own exact budget result");}
            catch(Exhausted e){check(used[0]<=cap,"never charge beyond admitted work");}
            check(completed==(cap==work[0]),"candidate exact/one-short total allowance");
        }
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},()->run(p,arithmetic(true,reuse,n->{})));
        var seen=new AtomicInteger();
        try{PlanningCancellation.run(()->seen.incrementAndGet()>sites.get()/2,()->run(p,arithmetic(true,reuse,n->{})));throw new AssertionError("missing cancellation");}
        catch(PlanningCancellation.Cancelled e){checks++;}
        check(run(p,arithmetic(true,reuse,n->{})).equals(expected),"retry after cancellation has no stale scratch");
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(3)) {
            var jobs=new ArrayList<java.util.concurrent.Callable<Bound>>();for(int i=0;i<6;i++)jobs.add(()->run(p,arithmetic(true,reuse,n->{})));
            for(var result:pool.invokeAll(jobs))check(result.get().equals(expected),"parallel invocations retain no shared mutable series scratch");
        }
    }
    private static Q oracle(Q p,Q q){return A.div(A.add(A.mul(A.of(2),A.add(A.mul(p,A.of(.25)),q)),A.add(p,A.mul(q,A.of(.25)))),A.of(18));}
    private static void encloses(Bound b,Q q,Q error){check(b.lower().compareTo(q)<=0&&b.upper().compareTo(q)>=0&&A.sub(b.upper(),b.lower()).compareTo(error)<=0,"independent exact angular integral within original width");}
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
}
