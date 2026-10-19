package com.geolab.worldgen.natural;

import java.util.ArrayList;
import java.util.List;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Geometry-only mathematical controls, not natural-history acceptance. */
public final class SparseSedimentCompiledColumnTest {
    private static int checks;
    private static final Arithmetic A=new Arithmetic(8192,n -> {});
    private static Vertex vertex(double x,double z,double low,double h,double s,double m) {
        return new Vertex(A.of(x),A.of(z),A.of(low),A.of(h),A.of(s),A.of(m));
    }
    private static Window window(double x,double z,double y0,double y1) {
        return new Window(A.of(x+.25),A.of(z+.5),A.of(x+2.5),A.of(z+2.25),A.of(y0),A.of(y1));
    }
    public static void main(String[] args) throws Exception {
        int nonempty=0,disjoint=0;
        for(double offset:new double[]{0,30_000_000})for(int layer=0;layer<6;layer++) {
            double shift=layer/8d;
            var original=List.of(vertex(offset,offset,-.75+shift,0,0,0),
                    vertex(offset+3,offset,-1.5+shift,2,.5,5),vertex(offset,offset+3,.25+shift,1,.125,7));
            var w=window(offset,offset,-10,10);validateSourceGroup(List.of(original),A);
            var horizontal=prepareHorizontal(original,w,A);var column=compileColumnGeometry(horizontal,original,A);
            var expanded=expandColumn(column,A);
            for(double y:new double[]{-10,-1.5+shift,Math.nextDown(-1.5+shift),-.25,0,.5,1,1.5,Math.nextDown(1.25+shift),1.25+shift,10}) {
                var slab=window(offset,offset,y,Math.nextUp(y+.75));
                var reference=prepareOnFootprint(horizontal,original,slab,A);
                if(columnDisjoint(column,slab,A)) {
                    check(reference.empty()&&reference.bulk().equals(ZERO),"exact original-node envelope never skips positive volume");disjoint++;
                } else {
                    var candidate=prepareColumnSlab(expanded,slab,A);
                    for(String name:new String[]{"nodes","fans","bulk"}) {
                        var f=Prepared.class.getDeclaredField(name);f.setAccessible(true);
                        check(f.get(reference).equals(f.get(candidate)),"full exact prepared "+name+" equal with compiled original-barycentric column");
                    }
                    if(!candidate.empty())nonempty++;
                }
            }
            var foreign=new Window(A.add(w.minX(),ONE),w.minZ(),w.maxX(),w.maxZ(),w.minY(),w.maxY());
            refuses("FOREIGN_HORIZONTAL_FOOTPRINT",()->columnDisjoint(column,foreign,A));
            refuses("FOREIGN_HORIZONTAL_FOOTPRINT",()->prepareColumnSlab(expanded,foreign,A));
            var changed=new ArrayList<>(original);var v=changed.getFirst();
            changed.set(0,new Vertex(A.add(v.x(),ONE),v.z(),v.low(),v.height(),v.solid(),v.mass()));
            refuses("FOREIGN_HORIZONTAL_FOOTPRINT",()->compileColumnGeometry(horizontal,changed,A));
            changed.set(0,new Vertex(v.x(),v.z(),v.low(),A.of(-1),v.solid(),v.mass()));
            refuses("SOURCE_MISMATCH",()->compileColumnGeometry(horizontal,changed,A));
            changed.set(0,new Vertex(v.x(),v.z(),v.low(),v.height(),ONE,ZERO));
            refuses("SOURCE_MISMATCH",()->validateSourceGroup(List.of(original,changed),A));
            changed.set(0,new Vertex(A.add(v.x(),ONE),v.z(),v.low(),v.height(),v.solid(),v.mass()));
            refuses("FOREIGN_SLAB_GEOMETRY",()->validateSourceGroup(List.of(original,changed),A));
        }
        var flat=List.of(vertex(0,0,0,1,.5,1000),vertex(3,0,0,1,.5,1000),vertex(0,3,0,1,.5,1000));
        var w=window(0,0,0,1);var column=compileColumnGeometry(prepareHorizontal(flat,w,A),flat,A);
        check(columnDisjoint(column,window(0,0,-1,0),A),"lower tangency is zero volume");
        check(columnDisjoint(column,window(0,0,1,2),A),"upper tangency is zero volume");
        check(!columnDisjoint(column,window(0,0,Math.nextDown(1d),1),A),"adjacent binary thin upper slice retained");
        var tiny=window(0,0,0,Double.MIN_VALUE);
        check(!columnDisjoint(column,tiny,A),"subnormal positive demand not empty");
        var prepared=prepareColumnSlab(expandColumn(column,A),tiny,A);
        check(prepared.bulk().signum()>0,"positive subnormal exact bulk retained");
        check(integratePrepared(prepared,flat,A.of(1e-7),A.of(1e-3),12,8,A).equals(
                integratePrepared(prepareOnFootprint(prepareHorizontal(flat,tiny,A),flat,tiny,A),flat,A.of(1e-7),A.of(1e-3),12,8,A)),"tiny independent source/mass enclosures unchanged");
        check(nonempty>0&&disjoint>0,"both bound pruning and exact fallback exercised");
        System.out.println("SEDIMENT_COMPILED_COLUMN_KERNEL_OK checks="+checks+" observations=132 nonempty="+nonempty+" disjoint="+disjoint
                +" complete_exact_prepared_records=true tangency=true subnormal=true foreign_refused=true zero_height_law=true synthetic_kernel=true accepted_history=false native=false publication=false");
    }
    private static void refuses(String reason,Runnable action) {
        try{action.run();}catch(Refusal e){check(e.reason.equals(reason),"expected "+reason+" got "+e.reason);return;}
        throw new AssertionError("expected "+reason);
    }
    private static void check(boolean value,String reason){checks++;if(!value)throw new AssertionError(reason);}
}
