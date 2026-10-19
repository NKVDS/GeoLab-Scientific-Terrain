package com.geolab.worldgen.natural;

import java.math.BigInteger;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.*;

/** Private-constructor analytic geometry controls, NOT accepted natural history. */
public final class SparseConservativePhaseFootprintTest {
    private static int checks;
    private static final long WORK=1_000_000;
    public static void main(String[] args) throws Exception {
        for(var stock:List.of(fraction(1,6),fraction(1,3))) {
            var domain=bowl(stock);var tree=domain.prepareTopology(new SparseExactHydraulicTopology.Limits(100,WORK)).requireComplete();var profile=domain.prepareStorageProfile(WORK).requireComplete();
            var pool=SparseConservativeSingleBasinWater.solve(domain,tree,profile,new SparseConservativeSingleBasinWater.Limits(16,WORK)).requireComplete();
            var footprint=footprint(domain);var bound=SparseConservativePhaseFootprint.bind(domain,pool,footprint,WORK).requireComplete();
            var slabs=List.of(new Slab(-2,2),new Slab(0,.25),new Slab(.25,.75),new Slab(.75,1.5),new Slab(-2,-1),new Slab(1,2));
            var result=bound.measureGeometry(slabs,16,WORK).requireComplete();var a=new Arithmetic(8192,n->{},true,false,true);
            for(int i=0;i<slabs.size();i++) {
                var s=slabs.get(i);var value=result.slices().get(i);var open=value.open();
                Q low=q(pool.lowerHeadY()),high=q(pool.upperHeadY()),bottom=a.of(s.minY()),top=a.of(s.maxY());
                Q expectedLow=a.sub(volume(a.max(bottom,a.min(top,low)),a),volume(bottom,a));
                Q expectedHigh=a.sub(volume(a.max(bottom,a.min(top,high)),a),volume(bottom,a));
                check(q(open.lowerWaterM3()).equals(expectedLow)&&q(open.upperWaterM3()).equals(expectedHigh),"independent V(h)=4*h^3/3 cubic bowl oracle on clipped vertical slab");
                check(a.add(q(open.lowerWaterM3()),q(open.upperAirM3())).equals(q(open.openM3()))&&a.add(q(open.upperWaterM3()),q(open.lowerAirM3())).equals(q(open.openM3())),"exact complementary anticorrelation at both shared heads");
                check(!value.sedimentSourcesIntegrated()&&!value.globalStockSpent()&&!value.publicationAuthorized(),"synthetic geometry invents no source/native authority");
                if(pool.rationalHeadProved())check(open.exactVolumesProved(),"proved exact rational head gives exact spatial geometry");
            }
            var full=result.slices().getFirst();check(full.geometry().substrateBulkM3().equals(fraction(4,1))&&full.geometry().sedimentBulkM3().equals(fraction(20,3))&&full.open().openM3().equals(fraction(16,3)),"independent exact signed-datum bed/roof integral");
            if(pool.rationalHeadProved())check(full.open().lowerWaterM3().equals(stock)&&result.slices().get(1).open().lowerWaterM3().equals(fraction(1,48))&&result.slices().get(2).open().lowerWaterM3().equals(fraction(7,48)),"finite exact stock and independently known rational partial volumes");
            else check(!full.open().exactVolumesProved(),"known irrational root is not forced into an exact rational phase stock");
            check(result.slices().get(1).open().exactVolumesProved()&&result.slices().get(3).open().exactVolumesProved(),"fully submerged/dry slab can be exact even when the shared head itself is irrational");
            var clipped=footprint(domain,new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,8192),.25);
            var clippedBound=SparseConservativePhaseFootprint.bind(domain,pool,clipped,WORK).requireComplete();
            var clip=clippedBound.measureGeometry(List.of(new Slab(0,1)),1,WORK).requireComplete().slices().getFirst().open();
            Q expectedLow=a.sub(a.div(q(pool.lowerHeadY()),a.of(4)),a.div(ONE,a.of(24)));
            Q expectedHigh=a.sub(a.div(q(pool.upperHeadY()),a.of(4)),a.div(ONE,a.of(24)));
            check(q(clip.lowerWaterM3()).equals(expectedLow)&&q(clip.upperWaterM3()).equals(expectedHigh),"independent clipped original square roof: integral=h/4-1/24, not centre/corner averaging");
            var limited=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,128);
            var tinyPolicyFootprint=footprint(domain,limited);
            var huge=new ExactRational(BigInteger.ONE.shiftLeft(128),BigInteger.ONE);
            check(tinyPolicyFootprint.measureWaterContacts(List.of(new Slab(-4,-3)),1,WORK,huge,huge).reason().equals("RATIONAL_BITS_EXHAUSTED"),"all original head operands admitted before provably dry branch");
        }
        var tinyStock=new ExactRational(BigInteger.ONE,BigInteger.valueOf(3).shiftLeft(178));var tiny=bowl(tinyStock);
        var tree=tiny.prepareTopology(new SparseExactHydraulicTopology.Limits(100,WORK)).requireComplete();var profile=tiny.prepareStorageProfile(WORK).requireComplete();
        var pool=SparseConservativeSingleBasinWater.solve(tiny,tree,profile,new SparseConservativeSingleBasinWater.Limits(60,WORK)).requireComplete();
        check(pool.rationalHeadProved()&&pool.lowerHeadY().equals(new ExactRational(BigInteger.ONE,BigInteger.ONE.shiftLeft(60))),"exact sub-ULP positive finite head, no epsilon/coalescing");
        var bound=SparseConservativePhaseFootprint.bind(tiny,pool,footprint(tiny),WORK).requireComplete();
        var value=bound.measureGeometry(List.of(new Slab(0,1)),1,WORK).requireComplete().slices().getFirst();
        check(value.open().lowerWaterM3().equals(tinyStock)&&!value.open().lowerWaterM3().isZero(),"positive thin water retained exactly, never dropped or made shallow full-cell water");
        System.out.println("SPARSE_CONSERVATIVE_PHASE_FOOTPRINT_OK checks="+checks+" independent_cubic_partial_volumes=true exact_rational_and_irrational_heads=true positive_thin_water=true shared_anticorrelation=true original_input_bits_admitted=true synthetic_kernel=true accepted_history=false source_integration=false native=false");
    }
    private static SparseConservativeHydraulicDomain.Domain bowl(ExactRational water) throws Exception {
        var method=SparseConservativeSingleBasinWaterTest.class.getDeclaredMethod("bowl",ExactRational.class);method.setAccessible(true);
        return (SparseConservativeHydraulicDomain.Domain)method.invoke(null,water);
    }
    private static Footprint footprint(SparseConservativeHydraulicDomain.Domain domain) throws Exception {return footprint(domain,new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,8192));}
    private static Footprint footprint(SparseConservativeHydraulicDomain.Domain domain,SparseSpatialSedimentStratigraphy.IntegrationPolicy policy) throws Exception {return footprint(domain,policy,1);}
    private static Footprint footprint(SparseConservativeHydraulicDomain.Domain domain,SparseSpatialSedimentStratigraphy.IntegrationPolicy policy,double radius) throws Exception {
        var a=new Arithmetic(8192,n->{},true,false,true);var type=Class.forName("com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy$Contacts");var contact=type.getDeclaredConstructors()[0];contact.setAccessible(true);var contacts=new ArrayList<Object>();
        for(var face:domain.faces()) {
            var vertices=new ArrayList<Vertex>();var roof=new ArrayList<Q>();
            for(var id:face.nodes()){var n=domain.nodes().get(id);vertices.add(new Vertex(q(n.x()),q(n.z()),ZERO,ZERO,ZERO,ZERO));roof.add(q(n.roofY()));}
            var horizontal=prepareHorizontal(vertices,new Window(a.of(-radius),a.of(-radius),a.of(radius),a.of(radius),ZERO,ONE),a);
            contacts.add(contact.newInstance(face.id(),prepareContact(horizontal,List.of(a.of(-1),a.of(-1),a.of(-1)),a),prepareContact(horizontal,roof,a)));
        }
        var constructor=Footprint.class.getDeclaredConstructors()[0];constructor.setAccessible(true);
        return (Footprint)constructor.newInstance(FOOTPRINT,domain.geometryFingerprint(),-radius,-radius,radius,radius,policy,a.mul(a.of(4),a.mul(a.of(radius),a.of(radius))),0,List.of(),contacts,Map.of());
    }
    private static Q volume(Q head,Arithmetic a){if(head.signum()<=0)return ZERO;if(head.compareTo(ONE)>0)return a.sub(a.mul(a.of(4),head),a.div(a.of(8),a.of(3)));return a.div(a.mul(a.of(4),a.mul(a.mul(head,head),head)),a.of(3));}
    private static ExactRational fraction(long n,long d){return new ExactRational(BigInteger.valueOf(n),BigInteger.valueOf(d));}
    private static Q q(ExactRational value){return new Q(value.numerator(),value.denominator());}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
