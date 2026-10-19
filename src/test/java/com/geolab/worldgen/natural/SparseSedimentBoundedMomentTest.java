package com.geolab.worldgen.natural;

import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Independent exact angular integrals, not a natural-history acceptance. */
public final class SparseSedimentBoundedMomentTest {
    private static int checks;
    private static boolean shared;
    private static final Arithmetic A=new Arithmetic(8192,n->{},true,false,true);
    private static Vertex v(double x,double z,double low,double h,double s,double m){return new Vertex(A.of(x),A.of(z),A.of(low),A.of(h),A.of(s),A.of(m));}
    private static Window window(double offset,double low,double high){return new Window(A.of(offset),A.of(offset),A.of(offset+1),A.of(offset+1),A.of(low),A.of(high));}
    public static void main(String[] args) {
        shared=args.length>0&&args[0].equals("shared");
        Q error=A.of(1e-7);
        for(double offset:new double[]{0,30_000_000}) {
            var sources=new ArrayList<List<Vertex>>();var expected=new ArrayList<Q[]>();
            for(int i=0;i<8;i++) {
                Q s0=A.of((i+1)/16d),s1=A.of((9-i)/16d),m0=A.of((i+3)/8d),m1=A.of((13-i)/8d);
                sources.add(List.of(v(offset,offset,0,0,0,0),new Vertex(A.of(offset+1),A.of(offset),A.of(-.75),ONE,s0,m0),new Vertex(A.of(offset),A.of(offset+1),ZERO,ONE,s1,m1)));
                expected.add(new Q[]{angular(s0,s1),angular(m0,m1)});
            }
            var column=compileColumnGeometry(prepareHorizontal(sources.getFirst(),window(offset,-10,10),A),sources.getFirst(),A);
            var group=compileSourceGroup(column,sources,error,error,A);var expanded=expandColumn(column,A);
            for(double[] slab:new double[][]{{0,1},{-10,10},{2,3},{-.75,0}}) {
                var geometry=prepareColumnSlab(expanded,window(offset,slab[0],slab[1]),A);
                var next=integrate(geometry,group,12,8,A);var old=integrateCompiledGroup(geometry,group,12,8,A);
                for(int i=0;i<next.size();i++) {
                    check(next.get(i).bulk().equals(old.get(i).bulk()),"same exact original clipped volume");
                    overlap(next.get(i).solid(),old.get(i).solid());overlap(next.get(i).mass(),old.get(i).mass());
                    width(next.get(i).solid(),error);width(next.get(i).mass(),error);
                    if(slab[0]==0){enclose(next.get(i).solid(),expected.get(i)[0]);enclose(next.get(i).mass(),expected.get(i)[1]);}
                    if(slab[0]==-10)check(next.get(i).equals(old.get(i)),"full affine stock remains EXACT, no recursive projection");
                }
            }
            var geometry=prepareColumnSlab(expanded,window(offset,0,1),A);
            refuses("FOREIGN_SOURCE_POLICY",()->integrate(geometry,group,12,8,new Arithmetic(128,n->{})));
            var foreign=new ArrayList<>(sources.getFirst());var f=foreign.get(1);foreign.set(1,new Vertex(f.x(),f.z(),A.add(f.low(),ONE),f.height(),f.solid(),f.mass()));
            var foreignGeometry=prepare( foreign,window(offset,2,3),A);
            refuses("FOREIGN_SLAB_GEOMETRY",()->integrate(foreignGeometry,group,12,8,A));
        }
        var flat=List.of(v(0,0,0,1,.5,1000),v(1,0,0,1,.5,1000),v(0,1,0,1,.5,1000));
        var column=compileColumnGeometry(prepareHorizontal(flat,window(0,0,1),A),flat,A);
        var group=compileSourceGroup(column,List.of(flat),error,error,A);
        var geometry=prepareColumnSlab(expandColumn(column,A),window(0,0,Double.MIN_VALUE),A);
        var tiny=integrate(geometry,group,0,1,A).getFirst();
        check(tiny.bulk().signum()>0&&tiny.solid().lower().signum()>0&&tiny.mass().lower().signum()>0,"positive exact subnormal volume, solid and mass retained");
        check(tiny.equals(integrateCompiledGroup(geometry,group,0,1,A).getFirst()),"nonrecursive exact tiny source unchanged");
        logarithmicControls();
        System.out.println("SEDIMENT_BOUNDED_MOMENTS_OK shared="+shared+" checks="+checks+" exact_angular_oracle=true independent_log_oracle=true translated=true mass_independent=true full_affine_exact=true positive_subnormal=true unchanged_policy=true synthetic_kernel=true accepted_history=false native=false");
    }
    private static List<Result> integrate(Prepared geometry,CompiledSourceGroup group,int depth,int terms,Arithmetic arithmetic) {
        return shared?integrateSharedCompiledGroup(geometry,group,depth,terms,arithmetic):integrateBoundedCompiledGroup(geometry,group,depth,terms,arithmetic);
    }
    private static void logarithmicControls() {
        var log2=logOracle(A.div(ONE,A.of(2)));var log3half=logOracle(A.div(ONE,A.of(3)));
        var log3=log2.plus(log3half,A);
        Bound[] integrals={
            shift(scale(log2,A.of(2)),A.of(-1)),
            shift(scale(log2,A.of(-1)),ONE),
            scale(log3,A.of(1.5)).plus(scale(log2,A.of(-2)),A)
        };
        double[][] heights={{1,2,1},{2,1,2},{1,2,3}};
        for(double offset:new double[]{0,30_000_000})for(int shape=0;shape<heights.length;shape++)
            for(double thickness:new double[]{.5,Math.scalb(1d,-200)})for(int rotation=0;rotation<3;rotation++) {
                var original=List.of(v(offset,offset,0,heights[shape][0],1,2),v(offset+1,offset,0,heights[shape][1],1,2),v(offset,offset+1,0,heights[shape][2],1,2));
                var vertices=new ArrayList<Vertex>();for(int i=0;i<3;i++)vertices.add(original.get((i+rotation)%3));
                Q error=A.of(1e-9);
                var window=window(offset,0,thickness);
                var column=compileColumnGeometry(prepareHorizontal(vertices,window,A),vertices,A);
                var group=compileSourceGroup(column,List.of(vertices),error,error,A);
                var geometry=prepareColumnSlab(expandColumn(column,A),window,A);
                var result=integrate(geometry,group,12,8,A).getFirst();
                var exact=scale(integrals[shape],A.of(thickness));
                check(result.solid().lower().compareTo(exact.lower())<=0&&result.solid().upper().compareTo(exact.upper())>=0,"independent binary-series logarithmic oracle enclosed");
                var mass=scale(exact,A.of(2));
                check(result.mass().lower().compareTo(mass.lower())<=0&&result.mass().upper().compareTo(mass.upper())>=0,"independent mass logarithmic oracle enclosed");
                check(result.solid().lower().signum()>0&&result.mass().lower().signum()>0,"positive thin logarithmic sources not dropped");
                width(result.solid(),error);width(result.mass(),error);
                if(thickness==.5) {
                    var old=integrateCompiledGroup(geometry,group,12,8,A).getFirst();
                    overlap(result.solid(),old.solid());overlap(result.mass(),old.mass());
                }
            }
        for(double offset:new double[]{0,30_000_000})for(int shape=0;shape<heights.length;shape++)for(int rotation=0;rotation<3;rotation++) {
            var original=new ArrayList<Vertex>();
            for(int i=0;i<3;i++) {
                double h=heights[shape][i],clipped=(h+1)/8;
                original.add(v(offset+(i==1?1:0),offset+(i==2?1:0),1-clipped,h,(h+1)/4,2*h+3));
            }
            var vertices=new ArrayList<Vertex>();for(int i=0;i<3;i++)vertices.add(original.get((i+rotation)%3));
            var w=window(offset,0,1);Q error=A.of(1e-9);
            var column=compileColumnGeometry(prepareHorizontal(vertices,w,A),vertices,A);
            var group=compileSourceGroup(column,List.of(vertices),error,error,A);
            var geometry=prepareColumnSlab(expandColumn(column,A),w,A);
            var result=integrate(geometry,group,12,8,A).getFirst();
            Q integralH=A.div(A.of(heights[shape][0]+heights[shape][1]+heights[shape][2]),A.of(6));
            var expectedSolid=shift(scale(integrals[shape],A.of(1d/32)),A.add(A.div(integralH,A.of(32)),A.of(1d/32)));
            var expectedMass=shift(scale(integrals[shape],A.of(3d/8)),A.add(A.div(integralH,A.of(4)),A.of(5d/16)));
            check(result.solid().lower().compareTo(expectedSolid.lower())<=0&&result.solid().upper().compareTo(expectedSolid.upper())>=0,"varying source AND clip independent polynomial/log oracle");
            check(result.mass().lower().compareTo(expectedMass.lower())<=0&&result.mass().upper().compareTo(expectedMass.upper())>=0,"varying mass AND clip independent polynomial/log oracle");
            var old=integrateCompiledGroup(geometry,group,12,8,A).getFirst();overlap(result.solid(),old.solid());overlap(result.mass(),old.mass());
        }
    }
    // Independent identity -log(1-u)=sum u^k/k, with exact positive tail.
    private static Bound logOracle(Q u) {
        Q power=ONE,sum=ZERO;int n=160;
        for(int k=1;k<=n;k++){power=A.mul(power,u);sum=A.add(sum,A.div(power,A.of(k)));}
        Q tail=A.div(A.mul(power,u),A.mul(A.of(n+1),A.sub(ONE,u)));
        return new Bound(sum,A.add(sum,tail));
    }
    private static Bound shift(Bound b,Q q){return new Bound(A.add(b.lower(),q),A.add(b.upper(),q));}
    private static Bound scale(Bound b,Q q){return q.signum()<0?new Bound(A.mul(b.upper(),q),A.mul(b.lower(),q)):b.times(q,A);}
    private static Q angular(Q p,Q q){return A.div(A.add(A.mul(A.of(2),A.add(A.mul(p,A.of(.25)),q)),A.add(p,A.mul(q,A.of(.25)))),A.of(18));}
    private static void enclose(Bound b,Q exact){check(b.lower().compareTo(exact)<=0&&b.upper().compareTo(exact)>=0,"independent exact angular integral enclosed");}
    private static void overlap(Bound a,Bound b){check(a.lower().compareTo(b.upper())<=0&&b.lower().compareTo(a.upper())<=0,"independent original observer overlaps");}
    private static void width(Bound b,Q error){check(b.lower().signum()>=0&&A.sub(b.upper(),b.lower()).compareTo(error)<=0,"nonnegative result within ORIGINAL allowance");}
    private static void refuses(String reason,Runnable action){try{action.run();}catch(Refusal r){check(r.reason.equals(reason),"expected "+reason+" got "+r.reason);return;}throw new AssertionError("expected "+reason);}
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
}
