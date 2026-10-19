package com.geolab.worldgen.natural;

import java.util.ArrayList;
import java.util.List;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Mathematical capability controls, independent angular integrals, and full
 * affine stocks. These are not accepted natural history or native evidence. */
public final class SparseSedimentCompiledSourceGroupTest {
    private static int checks;
    private static final Arithmetic A=new Arithmetic(8192,n->{},true,false,true);
    private static Vertex vertex(double x,double z,double low,double h,double s,double m){return new Vertex(A.of(x),A.of(z),A.of(low),A.of(h),A.of(s),A.of(m));}
    private static Window window(double offset,double low,double high){return new Window(A.of(offset),A.of(offset),A.of(offset+1),A.of(offset+1),A.of(low),A.of(high));}
    public static void main(String[] args) {
        Q error=A.of(1e-6);
        for(double offset:new double[]{0,30_000_000}) {
            var sources=new ArrayList<List<Vertex>>();var expected=new ArrayList<Q[]>();
            for(int i=0;i<8;i++) {
                Q s0=A.of((i+1)/16d),s1=A.of((9-i)/16d),m0=A.of((i+3)/8d),m1=A.of((13-i)/8d);
                sources.add(List.of(vertex(offset,offset,0,0,0,0),new Vertex(A.of(offset+1),A.of(offset),A.of(-.75),ONE,s0,m0),new Vertex(A.of(offset),A.of(offset+1),ZERO,ONE,s1,m1)));
                // H=x+z, C=x/4+z; integrate in t=x+z, u=x/t.
                expected.add(new Q[]{angular(s0,s1),angular(m0,m1)});
            }
            var horizontal=prepareHorizontal(sources.getFirst(),window(offset,-10,10),A);var column=compileColumnGeometry(horizontal,sources.getFirst(),A);
            var compiled=compileSourceGroup(column,sources,error,error,A);var expanded=expandColumn(column,A);
            var tight=tightenClippedColumn(column,A);
            for(double[] slab:new double[][]{{0,1},{-10,10},{2,3},{-.75,0},{Double.MIN_VALUE,.25}}) {
                var geometry=prepareColumnSlab(expanded,window(offset,slab[0],slab[1]),A);
                if(columnDisjoint(tight,window(offset,slab[0],slab[1]),A))check(geometry.bulk().equals(ZERO),"exact clipped envelope never skips positive geometry");
                if(slab[0]==Double.MIN_VALUE) {
                    refuses("RATIONAL_BITS_EXHAUSTED",()->integrateCompiledGroup(geometry,compiled,12,8,A));
                    refuses("RATIONAL_BITS_EXHAUSTED",()->integratePreparedGroup(geometry,sources,error,error,12,8,A));
                    continue;
                }
                var actual=integrateCompiledGroup(geometry,compiled,12,8,A);var reference=integratePreparedGroup(geometry,sources,error,error,12,8,A);
                for(int i=0;i<sources.size();i++) {
                    check(actual.get(i).bulk().equals(reference.get(i).bulk()),"compiled and independent group have same exact geometry");
                    overlap(actual.get(i).solid(),reference.get(i).solid());overlap(actual.get(i).mass(),reference.get(i).mass());
                    if(slab[0]==0){encloses(actual.get(i).solid(),expected.get(i)[0]);encloses(actual.get(i).mass(),expected.get(i)[1]);}
                    if(slab[0]==-10)check(actual.get(i).equals(reference.get(i)),"full affine source stocks exact, no endpoint spending or approximation");
                }
                refuses("FOREIGN_SOURCE_POLICY",()->integrateCompiledGroup(geometry,compiled,12,8,new Arithmetic(128,n->{})));
            }
            var foreign=new ArrayList<>(sources.getFirst());var v=foreign.get(1);
            foreign.set(1,new Vertex(v.x(),v.z(),A.add(v.low(),ONE),v.height(),v.solid(),v.mass()));
            var foreignColumn=compileColumnGeometry(horizontal,foreign,A);
            refuses("FOREIGN_SLAB_GEOMETRY",()->integrateCompiledGroup(prepareColumnSlab(expandColumn(foreignColumn,A),window(offset,2,3),A),compiled,12,8,A));
            var late=new ArrayList<>(sources);late.add(foreign);refuses("FOREIGN_SLAB_GEOMETRY",()->compileSourceGroup(column,late,error,error,A));
            var bad=new ArrayList<>(sources.getFirst());v=bad.getFirst();bad.set(0,new Vertex(v.x(),v.z(),v.low(),ZERO,ONE,ZERO));
            var badGroup=new ArrayList<>(sources);badGroup.add(bad);refuses("SOURCE_MISMATCH",()->compileSourceGroup(column,badGroup,error,error,A));
            var mutable=sources.stream().map(ArrayList::new).map(s->(List<Vertex>)s).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
            var copied=compileSourceGroup(column,mutable,error,error,A);var geometry=prepareColumnSlab(expanded,window(offset,0,1),A);
            var before=integrateCompiledGroup(geometry,copied,12,8,A);mutable.getLast().clear();mutable.clear();
            check(integrateCompiledGroup(geometry,copied,12,8,A).equals(before),"caller-owned nested source lists defensively copied before capability escape");
            var original=sources.stream().map(ArrayList::new).map(s->(List<Vertex>)s).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
            var sites=new java.util.concurrent.atomic.AtomicInteger();compileSourceGroup(column,original,error,error,new Arithmetic(8192,n->sites.incrementAndGet()));
            var calls=new java.util.concurrent.atomic.AtomicInteger();
            var captured=compileSourceGroup(column,original,error,error,new Arithmetic(8192,n->{if(calls.incrementAndGet()==sites.get())original.getLast().set(1,foreign.get(1));}));
            check(integrateCompiledGroup(geometry,captured,12,8,A).equals(before),"late caller mutation cannot change the already-validated immutable source snapshot");
        }
        var flat=List.of(vertex(0,0,0,1,.5,1000),vertex(1,0,0,1,.5,1000),vertex(0,1,0,1,.5,1000));
        var column=compileColumnGeometry(prepareHorizontal(flat,window(0,0,1),A),flat,A);var compiled=compileSourceGroup(column,List.of(flat),error,error,A);
        var tiny=integrateCompiledGroup(prepareColumnSlab(expandColumn(column,A),window(0,0,Double.MIN_VALUE),A),compiled,0,1,A).getFirst();
        check(tiny.bulk().signum()>0&&tiny.solid().lower().signum()>0&&tiny.mass().lower().signum()>0,"positive subnormal volume/solid/mass retained");
        var subnormal=new ArrayList<>(flat);var first=flat.getFirst();subnormal.set(0,new Vertex(first.x(),first.z(),first.low(),first.height(),A.of(Double.MIN_VALUE),A.of(Double.MIN_VALUE)));
        refuses("RATIONAL_BITS_EXHAUSTED",()->compileSourceGroup(column,List.of(subnormal),error,error,new Arithmetic(128,n->{})));
        var slope=List.of(vertex(0,0,0,1,.5,1000),vertex(100,0,100,1,.5,1000),vertex(0,100,0,1,.5,1000));
        var clipped=compileColumnGeometry(prepareHorizontal(slope,window(0,-1,200),A),slope,A);var tight=tightenClippedColumn(clipped,A);
        check(!columnDisjoint(clipped,window(0,2,3),A)&&columnDisjoint(tight,window(0,2,3),A),"small-footprint exact envelope skips heights admitted by the loose 100m triangle bound");
        check(!columnDisjoint(tight,window(0,Math.nextDown(2d),2),A),"positive sloping contact-adjacent binary slab never pruned");
        check(prepareColumnSlab(expandColumn(tight,A),window(0,Math.nextDown(2d),2),A).bulk().signum()>0,"independent exact clipping confirms retained sloping thin volume");
        System.out.println("SEDIMENT_COMPILED_SOURCE_GROUP_KERNEL_OK checks="+checks+" translated_geometry=true exact_angular_oracle=true full_affine_exact=true foreign_empty_refused=true policy_bound=true subnormal=true extreme_pinched_subnormal_bit_refused=true defensive_copy=true synthetic_kernel=true accepted_history=false native=false publication=false");
    }
    private static Q angular(Q p,Q q){return A.div(A.add(A.mul(A.of(2),A.add(A.mul(p,A.of(.25)),q)),A.add(p,A.mul(q,A.of(.25)))),A.of(18));}
    private static void encloses(Bound b,Q value){check(b.lower().compareTo(value)<=0&&b.upper().compareTo(value)>=0,"independent exact angular source integral enclosed");}
    private static void overlap(Bound a,Bound b){check(a.lower().compareTo(b.upper())<=0&&b.lower().compareTo(a.upper())<=0,"independent numerical paths have overlapping certified bounds");}
    private static void refuses(String reason,Runnable action){try{action.run();}catch(Refusal r){check(r.reason.equals(reason),"expected "+reason+" got "+r.reason);return;}throw new AssertionError("expected "+reason);}
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
}
