package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Analytic y=x cut controls. Reflection creates geometry fixtures only,
 * never accepted world/source ownership. Selected-owner coverage is separate. */
public final class SparseOccupiedRockMeasureTest {
    private static final long WORK=8_000_000;
    private static int checks;
    public static void main(String[] args) throws Exception {
        var footprint=footprint(0);var base=GeologicalHistory.crossSection(17,0,0);
        for(double[] interval:List.of(new double[]{.125,.25},new double[]{.2,.3},new double[]{.2,Math.nextUp(.2)})) {
            double low=interval[0],high=interval[1];
            var history=GeologicalSourcePartitionTest.thinHistory(base,low,high,-1000,1000,-100,100,false);
            var program=GeologicalCubeMaterialQuery.compile(GeologicalMaterialQueryProgram.compile(history,WORK).requireComplete(),WORK).requireComplete();
            var partition=GeologicalSourcePartition.partitionContacts(program,0,0,0,
                    new GeologicalSourcePartition.ContactLimits(new GeologicalSourcePartition.Limits(2,3,WORK),8192)).requireComplete();
            var out=SparseOccupiedRockMeasure.measure(partition,footprint,3,8192,WORK);var result=out.requireComplete();
            check(result.allOccupiedSourcesResolved()&&result.substrateBulkM3().equals(fraction(1,2)),"independent integral of y=x over the unit square");
            BigDecimal solid=BigDecimal.ZERO,pore=BigDecimal.ZERO,mass=BigDecimal.ZERO,body=BigDecimal.ZERO;
            for(var part:result.portions()) {
                var box=part.source().properties().box();var volume=oracle(box);
                check(decimal(part.measure().bulkM3()).compareTo(volume)==0,"exact original-plane/source-box intersection, not global bulk fractions");
                var properties=part.source().properties().referenceMaterial().properties();
                var s=volume.multiply(BigDecimal.ONE.subtract(new BigDecimal(properties.porosity())));
                var p=volume.multiply(new BigDecimal(properties.porosity()));var m=s.multiply(new BigDecimal(properties.grainDensityKgM3()));
                check(decimal(part.measure().solidM3()).compareTo(s)==0&&decimal(part.measure().poreM3()).compareTo(p)==0
                        &&decimal(part.measure().massKg()).compareTo(m)==0,"independent per-source binary-density/porosity mass");
                solid=solid.add(s);pore=pore.add(p);mass=mass.add(m);
                if(part.source().properties().referenceMaterial().origin().equals(history.intrusions().getFirst().rock().origin()))body=body.add(volume);
            }
            check(decimal(result.resolved().solidM3()).compareTo(solid)==0&&decimal(result.resolved().poreM3()).compareTo(pore)==0
                    &&decimal(result.resolved().massKg()).compareTo(mass)==0,"all constitutive totals conserve the clipped sources");
            var expected=new BigDecimal(high).pow(2).subtract(new BigDecimal(low).pow(2)).divide(BigDecimal.TWO);
            check(body.compareTo(expected)==0&&body.signum()>0,"FULL non-dyadic/adjacent-double positive occupied dike retained");
            check(body.compareTo(new BigDecimal(high).subtract(new BigDecimal(low)).multiply(new BigDecimal(.5)))!=0,
                    "negative control: source fraction times total cut volume gives a different wrong answer");
            check(SparseOccupiedRockMeasure.measure(partition,footprint,3,8192,out.workConsumed()).requireComplete().resolved().equals(result.resolved()),"exact shared geometry/constitutive/owner allowance");
            for(long cap:new long[]{1,out.workConsumed()/2,out.workConsumed()-1}) {
                var refused=SparseOccupiedRockMeasure.measure(partition,footprint,3,8192,cap);
                check(refused.measure().isEmpty()&&refused.workConsumed()<=cap,"no partial source owner on any late work exhaustion");
            }
            check(SparseOccupiedRockMeasure.measure(partition,footprint,2,8192,WORK).reason().equals("STRUCTURE_LIMIT"),"source cardinality admitted before geometry");
            var unknown=GeologicalSourcePartition.partitionContacts(program,0,0,0,
                    new GeologicalSourcePartition.ContactLimits(new GeologicalSourcePartition.Limits(0,1,WORK),8192)).requireComplete();
            var cut=SparseOccupiedRockMeasure.measure(unknown,footprint,1,8192,WORK).requireComplete();
            check(!cut.allOccupiedSourcesResolved()&&cut.unresolvedOccupiedBulkM3().equals(fraction(1,2))&&cut.resolved().massKg().isZero(),
                    "only occupied half of unresolved source box is unknown; no invented mass");
            var empty=SparseOccupiedRockMeasure.measure(unknown,footprint(-2),1,8192,WORK).requireComplete();
            check(empty.allOccupiedSourcesResolved()&&empty.substrateBulkM3().isZero()&&empty.resolved().massKg().isZero()
                    &&!unknown.allSourcePropertiesResolved(),"unproved geology outside the substrate does not create a false occupied-source obligation");
            cancellation(()->SparseOccupiedRockMeasure.measure(partition,footprint,3,8192,WORK));
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
                for(var r:pool.invokeAll(List.<java.util.concurrent.Callable<SparseHomogeneousRockMeasure.Measure>>of(
                        ()->SparseOccupiedRockMeasure.measure(partition,footprint,3,8192,WORK).requireComplete().resolved(),
                        ()->SparseOccupiedRockMeasure.measure(partition,footprint,3,8192,WORK).requireComplete().resolved())))
                    check(r.get().equals(result.resolved()),"immutable contacts and source owner safely shared across isolated queries");
            }
            rejects(UnsupportedOperationException.class,()->result.portions().clear());
            check(!result.globalStockSpent()&&!result.nativeQuantizationPerformed()&&!result.publicationAuthorized(),"no global/native/publication authority");
        }
        var boxes=new ArrayList<GeologicalHistory.Box>();
        for(double a:new double[]{0,.125,.2,.5})for(double b:new double[]{.5,.75,1})if(a<b)
            for(double lo:new double[]{0,.25,.5})for(double hi:new double[]{.5,.75,1})if(lo<hi)
                boxes.add(new GeologicalHistory.Box(a,b,lo,hi,.125,.875));
        var measured=footprint.measureSubstrateBoxes(boxes,1000,WORK);
        for(var value:measured.requireComplete())check(decimal(value.substrateBulkM3()).compareTo(oracle(value.box()))==0,"clipped vertical and XZ windows match positive-part antiderivative");
        check(footprint.measureSubstrateBoxes(boxes,1000,measured.workConsumed()).requireComplete().equals(measured.requireComplete()),"exact box geometry allowance");
        check(footprint.measureSubstrateBoxes(boxes,1000,measured.workConsumed()-1).boxes().isEmpty(),"no partial geometry list on final ownership failure");
        var poison=new AbstractList<GeologicalHistory.Box>(){public int size(){return 2;}public GeologicalHistory.Box get(int i){throw new AssertionError("access before admission");}};
        check(footprint.measureSubstrateBoxes(poison,1,WORK).reason().equals("STRUCTURE_LIMIT"),"box count checked before element access");
        check(footprint.measureSubstrateBoxes(List.of(new GeologicalHistory.Box(-.01,1,0,1,0,1)),1,WORK).reason().equals("BOX_OUTSIDE_FOOTPRINT"),"cannot extrapolate unknown solved support");
        check(footprint.measureSubstrateBoxes(List.of(),1,WORK).requireComplete().isEmpty(),"empty admitted observation stays empty");
        cancellation(()->footprint.measureSubstrateBoxes(boxes,1000,WORK));
        System.out.println("SPARSE_OCCUPIED_ROCK_MEASURE_OK checks="+checks+" exact_plane_source_intersection=true adjacent_double_body=true source_proportional_negative_control=true occupied_unknown_retained=true synthetic_kernel=true native=false");
    }
    private static BigDecimal oracle(GeologicalHistory.Box b){
        var x0=new BigDecimal(b.minX());var x1=new BigDecimal(b.maxX());
        return positive(x0,x1,new BigDecimal(b.minY())).subtract(positive(x0,x1,new BigDecimal(b.maxY())))
                .multiply(new BigDecimal(b.maxZ()).subtract(new BigDecimal(b.minZ())));
    }
    private static BigDecimal positive(BigDecimal a,BigDecimal b,BigDecimal t){
        return b.subtract(t).max(BigDecimal.ZERO).pow(2).subtract(a.subtract(t).max(BigDecimal.ZERO).pow(2)).divide(BigDecimal.TWO);
    }
    private static SparseConservativeSedimentStratigraphy.Footprint footprint(double offset) throws Exception {
        var a=new Arithmetic(8192,n->{},true,false,true);var vertices=List.of(
                new Vertex(ZERO,ZERO,ZERO,ZERO,ZERO,ZERO),new Vertex(ONE,ZERO,ZERO,ZERO,ZERO,ZERO),
                new Vertex(ONE,ONE,ZERO,ZERO,ZERO,ZERO),new Vertex(ZERO,ONE,ZERO,ZERO,ZERO,ZERO));
        var contact=Class.forName("com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy$Contacts").getDeclaredConstructors()[0];
        contact.setAccessible(true);var contacts=new ArrayList<Object>();
        for(int[] ids:new int[][]{{0,1,2},{0,2,3}}) {
            var points=new ArrayList<Vertex>();var bed=new ArrayList<Q>();
            for(int id:ids){var v=vertices.get(id);points.add(v);bed.add(a.add(v.x(),a.of(offset)));}
            var horizontal=prepareHorizontal(points,new Window(ZERO,ZERO,ONE,ONE,ZERO,ONE),a);
            contacts.add(contact.newInstance("plane/"+contacts.size(),prepareContact(horizontal,bed,a),prepareContact(horizontal,bed,a)));
        }
        var constructor=SparseConservativeSedimentStratigraphy.Footprint.class.getDeclaredConstructors()[0];constructor.setAccessible(true);
        return (SparseConservativeSedimentStratigraphy.Footprint)constructor.newInstance(SparseConservativeSedimentStratigraphy.FOOTPRINT,
                "synthetic-original-plane-"+offset,0d,0d,1d,1d,new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,8192),ONE,0,List.of(),contacts,Map.of());
    }
    private static void cancellation(java.util.function.Supplier<?> action){
        var count=new AtomicInteger();PlanningCancellation.run(()->{count.incrementAndGet();return false;},action::get);
        for(int at:new int[]{1,count.get()/2,count.get()-1}) {
            var calls=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->calls.incrementAndGet()>=at,action::get));
        }
        action.get();
    }
    private static ExactRational fraction(long n,long d){return new ExactRational(BigInteger.valueOf(n),BigInteger.valueOf(d));}
    private static BigDecimal decimal(ExactRational q){return new BigDecimal(q.numerator()).divide(new BigDecimal(q.denominator()));}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable e){if(type.isInstance(e)){checks++;return;}throw e;}throw new AssertionError("Expected "+type);}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
