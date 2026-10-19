package com.geolab.worldgen.natural;

import java.math.BigInteger;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Privately constructed mathematical bowl controls, NOT accepted history. */
public final class SparseConservativeSingleBasinWaterTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        var limits=new SparseConservativeSingleBasinWater.Limits(16,1_000_000);
        var bowl=bowl(fraction(1,6));var tree=bowl.prepareTopology(new SparseExactHydraulicTopology.Limits(100,1_000_000)).requireComplete();var profile=bowl.prepareStorageProfile(1_000_000).requireComplete();
        var exact=SparseConservativeSingleBasinWater.solve(bowl,tree,profile,limits).requireComplete();
        check(exact.rationalHeadProved()&&exact.lowerHeadY().equals(fraction(1,2))&&exact.waterM3().equals(fraction(1,6)),"closed form V=4*h^3/3, inventory1/6 => exact head1/2");
        check(exact.exteriorNotReachedByThisInventory()&&!exact.naturalPhysicalClosureProved()&&!exact.globalStockSpent()&&!exact.spatialWaterSourcePartitionResolved()&&!exact.publicationAuthorized(),"conditional finite solve grants no exterior influx/native/stock authority");
        var irrational=bowl(fraction(1,3));var it=irrational.prepareTopology(new SparseExactHydraulicTopology.Limits(100,1_000_000)).requireComplete();var ip=irrational.prepareStorageProfile(1_000_000).requireComplete();
        var root=SparseConservativeSingleBasinWater.solve(irrational,it,ip,limits).requireComplete();
        check(!root.rationalHeadProved()&&root.refinements()==16,"irrational cube root enclosed, not rounded into an exact rational head");
        var a=new Arithmetic(8192,n->{},true,false,true);Q low=q(root.lowerHeadY()),high=q(root.upperHeadY()),stock=a.div(ONE,a.of(3));
        check(volume(low,a).compareTo(stock)<0&&volume(high,a).compareTo(stock)>0,"independent cubic oracle brackets assigned exact stock strictly");
        check(a.sub(high,low).equals(a.div(ONE,a.of(65536))),"requested exact dyadic narrowing, no widened stopping tolerance");
        for(var water:List.of(fraction(4,3),fraction(2,1))) {
            var over=bowl(water);var ot=over.prepareTopology(new SparseExactHydraulicTopology.Limits(100,1_000_000)).requireComplete();var op=over.prepareStorageProfile(1_000_000).requireComplete();
            var result=SparseConservativeSingleBasinWater.solve(over,ot,op,limits);
            check(result.pool().isEmpty()&&result.reason().equals("BOUNDARY_UNKNOWN"),"touching or exceeding unknown exterior refuses, not a wall/forced shallow source");
        }
        check(SparseConservativeSingleBasinWater.solve(irrational,tree,ip,limits).reason().equals("FOREIGN_HYDRAULIC_INPUT"),"foreign forest rejected");
        check(SparseConservativeSingleBasinWater.solve(irrational,it,profile,limits).reason().equals("FOREIGN_HYDRAULIC_INPUT"),"foreign exact storage profile rejected");
        var split=bowl(fraction(1,6),true);var st=split.prepareTopology(new SparseExactHydraulicTopology.Limits(100,1_000_000)).requireComplete();var sp=split.prepareStorageProfile(1_000_000).requireComplete();
        check(st.basins().size()>1&&SparseConservativeSingleBasinWater.solve(split,st,sp,limits).reason().equals("MULTI_BASIN_ALLOCATION_UNRESOLVED"),"multiple minima and merge-region stock never fall back to one artificial pool");
        System.out.println("SPARSE_CONSERVATIVE_SINGLE_BASIN_WATER_OK checks="+checks+" independent_cubic_root=true exact_rational_head=true irrational_head_enclosed=true boundary_equality_refused=true boundary_excess_refused=true foreign_refused=true synthetic_kernel=true accepted_history=false spatial_partition=false native=false");
    }
    private static SparseConservativeHydraulicDomain.Domain bowl(ExactRational water) throws Exception {
        return bowl(water,false);
    }
    private static SparseConservativeHydraulicDomain.Domain bowl(ExactRational water,boolean split) throws Exception {
        var a=new Arithmetic(8192,n->{},true,false,true);var nodes=new TreeMap<String,SparseConservativeHydraulicDomain.Node>();
        nodes.put("centre",node("centre",0,0,split?2:0,water));
        int[][] corners={{-1,-1},{1,-1},{1,1},{-1,1}};
        for(int i=0;i<4;i++)nodes.put("c"+i,node("c"+i,corners[i][0],corners[i][1],split?i%2:1,fraction(0,1)));
        var patchType=Class.forName("com.geolab.worldgen.natural.SparseConservativeHydraulicDomain$Patch");
        var patchConstructor=patchType.getDeclaredConstructors()[0];patchConstructor.setAccessible(true);var patches=new ArrayList<Object>();var gaps=new ArrayList<SparseConservativeHydraulicDomain.BoundaryGap>();
        for(int i=0;i<4;i++) {
            var ids=List.of("centre","c"+i,"c"+((i+1)%4));var vertices=new ArrayList<Vertex>();var heights=new ArrayList<Q>();
            for(var id:ids){var n=nodes.get(id);vertices.add(new Vertex(q(n.x()),q(n.z()),ZERO,ZERO,ZERO,ZERO));heights.add(q(n.roofY()));}
            var horizontal=prepareHorizontal(vertices,new Window(a.of(-1),a.of(-1),ONE,ONE,ZERO,ONE),a);
            patches.add(patchConstructor.newInstance(new SparseConservativeHydraulicDomain.Face("face"+i,ids),prepareContact(horizontal,heights,a)));
            gaps.add(new SparseConservativeHydraulicDomain.BoundaryGap("c"+i,"c"+((i+1)%4),fraction(split?0:1,1)));
        }
        var constructor=SparseConservativeHydraulicDomain.Domain.class.getDeclaredConstructors()[0];constructor.setAccessible(true);
        var order=new ArrayList<>(nodes.keySet());order.sort((left,right)->{int c=q(nodes.get(left).roofY()).compareTo(q(nodes.get(right).roofY()));return c==0?left.compareTo(right):c;});
        return (SparseConservativeHydraulicDomain.Domain)constructor.newInstance("synthetic-bowl-"+water+"-split="+split,"synthetic-no-accepted-history",8192,nodes,patches,gaps,order,fraction(4,1),water,water,fraction(0,1));
    }
    private static Q volume(Q head,Arithmetic a){return a.div(a.mul(a.of(4),a.mul(a.mul(head,head),head)),a.of(3));}
    private static SparseConservativeHydraulicDomain.Node node(String id,int x,int z,int roof,ExactRational water){return new SparseConservativeHydraulicDomain.Node(id,fraction(x,1),fraction(z,1),fraction(roof,1),water);}
    private static ExactRational fraction(long n,long d){return new ExactRational(BigInteger.valueOf(n),BigInteger.valueOf(d));}
    private static Q q(ExactRational value){return new Q(value.numerator(),value.denominator());}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
