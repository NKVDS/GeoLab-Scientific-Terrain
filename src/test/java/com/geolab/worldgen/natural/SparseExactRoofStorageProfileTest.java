package com.geolab.worldgen.natural;

import java.math.BigInteger;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Exact profile versus independent polygon clipping; mathematical controls. */
public final class SparseExactRoofStorageProfileTest {
    private static int checks;
    public static void main(String[] args) {
        var a=new Arithmetic(8192,n->{},true,false,true);
        for(double offset:new double[]{0,30_000_000})for(int translation:new int[]{-2000,0,2000}) {
            for(int[] levels:new int[][]{{0,1,3},{3,1,0},{1,3,0},{0,0,3},{3,0,0},{0,3,3},{3,3,0},{2,2,2}}) {
                var vertices=List.of(v(offset,offset,a),v(offset+3,offset,a),v(offset,offset+2,a));
                var window=new Window(a.of(offset),a.of(offset),a.of(offset+3),a.of(offset+2),ZERO,ONE);
                var heights=new ArrayList<Q>();for(int l:levels)heights.add(a.of(translation+l));
                var contact=prepareContact(prepareHorizontal(vertices,window,a),heights,a);
                var profile=profile(vertices,heights,8192).requireComplete();
                for(int n=-2;n<=18;n++) {
                    Q head=a.add(a.of(translation),a.div(a.of(n),a.of(4)));
                    var actual=profile.storageAt(exact(head),1_000_000).requireComplete();
                    check(actual.volumeM3().equals(exact(aboveContact(contact,head,a))),"every analytic branch including repeated heights agrees with independent exact polygon clip");
                    check(!actual.waterAllocated()&&!actual.spatialDistributionResolved()&&!actual.publicationAuthorized(),"whole-support storage is not spatial water or source allocation");
                }
            }
        }
        var vertices=List.of(v(0,0,a),v(1,0,a),v(0,1,a));
        Q tiny=new Q(BigInteger.ONE,BigInteger.ONE.shiftLeft(1074));
        var heights=List.of(ONE,a.add(ONE,tiny),ONE);var contact=prepareContact(prepareHorizontal(vertices,new Window(ZERO,ZERO,ONE,ONE,ZERO,ONE),a),heights,a);
        var subnormal=profile(vertices,heights,8192).requireComplete();
        Q h=a.add(ONE,a.div(tiny,a.of(3)));var positive=subnormal.storageAt(exact(h),1_000_000).requireComplete();
        check(!positive.volumeM3().isZero()&&positive.volumeM3().equals(exact(aboveContact(contact,h,a))),"positive rational subnormal water preserved at sub-ULP roof");
        check(profile(vertices,heights,128).reason().equals("RATIONAL_BITS_EXHAUSTED"),"all captured roofs bit-admitted before dry dispatch");
        var unit=profile(vertices,List.of(ZERO,ONE,ZERO),8192).requireComplete();
        check(unit.storageAt(exact(a.div(ONE,a.of(3))),1_000_000).requireComplete().volumeM3().equals(exact(a.div(a.of(4),a.of(81)))),"independent rational-head closed form 4/81");
        System.out.println("SPARSE_EXACT_ROOF_STORAGE_PROFILE_OK checks="+checks+" polygon_reference=true repeated_heights=true permutations=true translated=true exact_rational_heads=true positive_subnormal=true synthetic_kernel=true accepted_history=false native=false");
    }
    private static SparseExactRoofStorageProfile.Outcome profile(List<Vertex> vertices,List<Q> heights,int bits) {
        var nodes=new TreeMap<String,SparseConservativeHydraulicDomain.Node>();
        for(int i=0;i<3;i++)nodes.put("n"+i,new SparseConservativeHydraulicDomain.Node("n"+i,exact(vertices.get(i).x()),exact(vertices.get(i).z()),exact(heights.get(i)),exact(ZERO)));
        return SparseExactRoofStorageProfile.compile("synthetic-triangle-"+nodes,nodes,List.of(new SparseConservativeHydraulicDomain.Face("triangle",List.of("n0","n1","n2"))),bits,1_000_000);
    }
    private static Vertex v(double x,double z,Arithmetic a){return new Vertex(a.of(x),a.of(z),ZERO,ZERO,ZERO,ZERO);}
    private static ExactRational exact(Q value){return new ExactRational(value.n(),value.d());}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
