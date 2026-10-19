package com.geolab.worldgen.natural;

import java.util.List;
import java.math.BigInteger;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Closed-form mathematical controls, NOT accepted physical history. */
public final class SparseExactRoofStorageTest {
    private static int checks;
    public static void main(String[] args) {
        var a=new Arithmetic(8192,n->{},true,false,true);
        for(double offset:new double[]{0,30_000_000}) {
            var vertices=List.of(v(offset,offset,a),v(offset+1,offset,a),v(offset,offset+1,a));
            var w=new Window(a.of(offset),a.of(offset),a.of(offset+1),a.of(offset+1),ZERO,ONE);
            var horizontal=prepareHorizontal(vertices,w,a);
            for(long translation:new long[]{-2000,0,2000}) {
                Q base=a.of(translation);var roof=prepareContact(horizontal,List.of(base,a.add(base,ONE),base),a);
                for(int n=0;n<=16;n++) {
                    Q h=a.div(a.of(n),a.of(16));
                    Q expected=a.sub(a.div(a.mul(h,h),a.of(2)),a.div(a.mul(a.mul(h,h),h),a.of(6)));
                    check(aboveContact(roof,a.add(base,h),a).equals(expected),"independent integral (h-x)*(1-x): h^2/2-h^3/6");
                    Q total=a.div(h,a.of(2));
                    if(n>0)check(a.add(belowContact(roof,base,a.add(base,h),a),aboveContact(roof,a.add(base,h),a)).equals(total),"exact substrate+open slab closure");
                }
                check(aboveContact(roof,a.sub(base,ONE),a).equals(ZERO),"strictly dry exact zero");
                check(aboveContact(roof,a.add(base,a.of(2)),a).equals(a.div(a.of(5),a.of(6))),"full-affine storage head*area-integral roof");
                Q third=a.div(ONE,a.of(3));check(aboveContact(roof,a.add(base,third),a).equals(a.div(a.of(4),a.of(81))),"nonbinary rational head never rounded");
                Q tiny=new Q(BigInteger.ONE,BigInteger.ONE.shiftLeft(1074));
                var flat=prepareContact(horizontal,List.of(base,base,base),a);
                check(aboveContact(flat,a.add(base,tiny),a).equals(a.div(tiny,a.of(2))),"positive sub-binary64 contact water not deleted");
            }
        }
        System.out.println("SPARSE_EXACT_ROOF_STORAGE_OK checks="+checks+" closed_form=true translated=true rational_head=true sub_ulp=true accepted_history=false water_allocation=false native=false");
    }
    private static Vertex v(double x,double z,Arithmetic a){return new Vertex(a.of(x),a.of(z),ZERO,ZERO,ZERO,ZERO);}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
