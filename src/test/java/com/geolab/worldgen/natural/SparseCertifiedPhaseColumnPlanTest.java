package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Closed-form bowl/flat controls use independent rational arithmetic, not the
 * production clipper. Prescribed fixtures do NOT establish natural closure. */
public final class SparseCertifiedPhaseColumnPlanTest {
    private static long checks;
    private static final SparseCertifiedPhaseColumnPlan.Limits LIMITS=new SparseCertifiedPhaseColumnPlan.Limits(100,8192,2_000_000);
    private record F(BigInteger n,BigInteger d) {
        F { if(d.signum()<0){n=n.negate();d=d.negate();}var g=n.gcd(d);n=n.divide(g);d=d.divide(g); }
        F add(F b){return new F(n.multiply(b.d).add(b.n.multiply(d)),d.multiply(b.d));}
        F sub(F b){return add(new F(b.n.negate(),b.d));}
        F mul(F b){return new F(n.multiply(b.n),d.multiply(b.d));}
        F min(F b){return n.multiply(b.d).compareTo(b.n.multiply(d))<=0?this:b;}
    }
    private static F f(long n){return new F(BigInteger.valueOf(n),BigInteger.ONE);}
    private static F f(double value){var d=new BigDecimal(value);return d.scale()<0?new F(d.unscaledValue().multiply(BigInteger.TEN.pow(-d.scale())),BigInteger.ONE)
            :new F(d.unscaledValue(),BigInteger.TEN.pow(d.scale()));}
    private static F f(ExactRational value){return new F(value.numerator(),value.denominator());}
    private static F bowl(F head){return head.n.signum()<=0?f(0):head.min(f(4)).equals(head)
            ?head.mul(head).mul(head).mul(new F(BigInteger.ONE,BigInteger.valueOf(48))):head.sub(new F(BigInteger.valueOf(8),BigInteger.valueOf(3)));}
    public static void main(String[] args)throws Exception {
        contactCompilerParity();analytic();oddSlope();tinyProjection();cancellingProjection();multipleLakes();boundsCancellationConcurrency();cost();
        System.out.println("SPARSE_CERTIFIED_PHASE_COLUMN_OK checks="+checks+" independent_exact_oracles=true original_binary_nodes=true exact_partition=true projection_residual_retained=true atomic_batch=true native=false stock_alignment=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void analytic() {
        for(boolean flat:new boolean[]{true,false})for(int datum:new int[]{-32,0,1600})for(double sediment:new double[]{0,.125,1.5}) {
            var fixture=SparseFinalPhaseColumnPlanTest.reshape(SparseFinalHydrologyTest.square(-2,-2,4,0,0,false),0,0,datum,sediment,flat);
            for(double depth:new double[]{0,.5,2,6.5}) {
                double input=depth==0?0:4*(flat?depth:toDouble(bowl(f(depth))));
                var water=SparseFinalPhaseColumnPlanTest.solve(fixture,input,datum+20);
                F head=depth==0?f(datum):f(water.lakes().getFirst().surfaceYMetres());
                for(int z=-2;z<0;z++)for(int x=-2;x<0;x++) {
                    var plan=SparseCertifiedPhaseColumnPlan.compile(water,x,z,LIMITS).requireComplete();
                    var heights=new ArrayList<Integer>();for(int y=datum-1;y<=datum+9;y++)heights.add(y);
                    heights.add(TallWorldSpec.MIN_Y);heights.add(TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT-1);
                    var cells=plan.measureCubes(heights,32,2_000_000).requireComplete();
                    for(int i=0;i<cells.size();i++) {
                        var c=cells.get(i);F low=f(c.y()-datum),top=low.add(f(1));
                        F bedAir=flat?flatAbove(top).sub(flatAbove(low)):bowl(top).sub(bowl(low));
                        F coverAir=flat?flatAbove(top.sub(f(sediment))).sub(flatAbove(low.sub(f(sediment))))
                                :bowl(top.sub(f(sediment))).sub(bowl(low.sub(f(sediment))));
                        F liquid=f(0);
                        if(depth>0) {
                            F relativeHead=head.sub(f(datum));
                            liquid=flat?flatAbove(top.min(relativeHead).sub(f(sediment))).sub(flatAbove(low.min(relativeHead).sub(f(sediment))))
                                    :bowl(top.min(relativeHead).sub(f(sediment))).sub(bowl(low.min(relativeHead).sub(f(sediment))));
                        }
                        exact(c.rockBulkM3(),f(1).sub(bedAir),"independent exact rock cut");
                        exact(c.sedimentBulkM3(),bedAir.sub(coverAir),"independent exact sediment cut");
                        exactWater(c,liquid);exact(c.airM3(),coverAir.sub(liquid),"independent exact air cut");partition(c);
                        check(c.x()==x&&c.z()==z&&c.y()==heights.get(i)&&c.planFingerprint().equals(plan.fingerprint()),"bound original coordinate/order");
                    }
                    exact(plan.contactProjectionResidualM3(),f(0),"dyadic fixture has zero nodal projection residual");
                    exact(plan.nodalAbsoluteProjectionBoundM3(),f(0),"zero signed fixture also has zero absolute bound");
                    check(!plan.sourceStockAlignmentProved()&&!plan.publicationAuthorized()&&!plan.nativeBlockQuantizationPerformed(),"exact phases do not establish grains/source stock/native permission");
                }
            }
        }
    }
    private static F flatAbove(F value){return value.n.signum()<0?f(0):value;}
    private static double toDouble(F value){return value.n.doubleValue()/value.d.doubleValue();}
    private static void oddSlope() {
        for(int slope:new int[]{3,7}) {
            var original=SparseFinalHydrologyTest.square(-2,-2,4,0,0,false);
            var nodes=original.mesh().nodes().stream().map(n->new SparseLandscapeEvolution.Node(n.id(),n.xMetres(),n.zMetres(),n.areaSquareMetres(),
                    n.bedrockYMetres()*slope/4,.125,.25,0,1,n.parameters())).toList();
            var old=original.mesh();var mesh=new SparseLandscapeEvolution.Mesh(old.context(),nodes,old.edges(),old.boundaryNodeIds(),old.ports(),
                    old.disjointAreaEvidence(),true,old.completeBoundaryEvidence());
            var execution=SparseLandscapeEvolution.evolve(mesh,original.plan());execution.requireComplete();
            var frozen=SparseHistoryReconstruction.freeze(mesh,original.plan(),execution,original.frozen().triangles());
            var fixture=new SparseFinalHydrologyTest.Fixture("odd-slope-analytic/"+slope,mesh,original.plan(),execution,frozen);
            var water=SparseFinalPhaseColumnPlanTest.solve(fixture,.7,20);var head=f(water.lakes().getFirst().surfaceYMetres());
            var plan=SparseCertifiedPhaseColumnPlan.compile(water,-2,-2,LIMITS).requireComplete();
            var heights=new ArrayList<Integer>();for(int y=-1;y<=slope+2;y++)heights.add(y);
            var cells=plan.measureCubes(heights,32,2_000_000).requireComplete();
            boolean nonDyadic=false;
            for(var c:cells) {
                F low=f(c.y()),top=low.add(f(1)),ba=oddBowl(top,slope).sub(oddBowl(low,slope));
                F ca=oddBowl(top.sub(f(.125)),slope).sub(oddBowl(low.sub(f(.125)),slope));
                F liquid=oddBowl(top.min(head).sub(f(.125)),slope).sub(oddBowl(low.min(head).sub(f(.125)),slope));
                exact(c.rockBulkM3(),f(1).sub(ba),"odd-slope rational rock oracle");exact(c.sedimentBulkM3(),ba.sub(ca),"odd-slope rational sediment oracle");
                exactWater(c,liquid);exact(c.airM3(),ca.sub(liquid),"odd-slope rational air oracle");partition(c);
                nonDyadic|=c.rockBulkM3().exact().denominator().bitCount()>1;
            }
            check(nonDyadic,"actual phase oracle exercises odd denominators, not only binary flat cuts");
        }
    }
    private static F oddBowl(F h,int slope) {
        return h.n.signum()<=0?f(0):h.min(f(slope)).equals(h)?h.mul(h).mul(h).mul(new F(BigInteger.ONE,BigInteger.valueOf(3L*slope*slope)))
                :h.sub(new F(BigInteger.valueOf(2L*slope),BigInteger.valueOf(3)));
    }
    private static void tinyProjection() {
        for(double multiple:new double[]{.125,.75}) {
            double tiny=Math.ulp(1600.0)*multiple;
            var fixture=SparseFinalPhaseColumnPlanTest.reshape(SparseFinalHydrologyTest.square(-2,-2,4,0,0,false),0,0,1600,tiny,true);
            var water=SparseFinalPhaseColumnPlanTest.solve(fixture,0,1620);
            var plan=SparseCertifiedPhaseColumnPlan.compile(water,-2,-2,LIMITS).requireComplete();
            F residual=f(1600+tiny).sub(f(1600)).sub(f(tiny));
            exact(plan.contactProjectionResidualM3(),residual,"positive stored thickness retains signed contact residual in BOTH rounding directions");
            exact(plan.nodalAbsoluteProjectionBoundM3(),new F(residual.n.abs(),residual.d),"absolute projection bound retains displacement despite signed cancellation");
            check(multiple==.125?residual.n.signum()<0:residual.n.signum()>0,"both signed projection losses/gains actually exercised");
            var c=plan.measureCubes(List.of(1599,1600),2,100000).requireComplete();
            exact(c.getFirst().rockBulkM3(),f(1),"projected bed below datum");
            exact(c.getLast().sedimentBulkM3(),f(1600+tiny).sub(f(1600)),"contact geometry remains distinct from preserved bulk stock");
        }
    }
    private static void multipleLakes() {
        var fixture=SparseFinalPhaseColumnPlanTest.reshape(SparseFinalHydrologyTest.doubleBowl(),.5,.5,0,0,false);
        double each=(1.0/60+1.0/12+1.0/60+1.0/300)*1.5*1.5*1.5;
        var water=SparseFinalHydrology.solveBound(fixture.id(),fixture.mesh(),fixture.plan(),fixture.execution(),fixture.frozen(),
                List.of(SparseFinalHydrologyTest.receipt(fixture,"a","c/0/0",each),SparseFinalHydrologyTest.receipt(fixture,"b","c/1/0",each)),List.of(),
                new SparseFinalHydrology.Limits(2000,4000,2_000_000,96,1e-10,6143));water.requireComplete();
        var plan=SparseCertifiedPhaseColumnPlan.compile(water,-2,-1,LIMITS).requireComplete();
        var cells=plan.measureCubes(List.of(0,1,2),3,2_000_000).requireComplete();
        boolean distinct=false;
        for(var c:cells){partition(c);if(c.waterByLakeM3().size()==2){distinct=true;check(c.completePhase().isEmpty(),"separate equal-head lakes cannot create uniform water authority");}}
        check(distinct,"actual double-bowl retains two independent lake IDs");
    }
    private static void cancellingProjection() {
        var original=SparseFinalHydrologyTest.square(-2,-2,4,0,0,false);var old=original.mesh();double ulp=Math.ulp(1600.0);
        var nodes=old.nodes().stream().map(n->new SparseLandscapeEvolution.Node(n.id(),n.xMetres(),n.zMetres(),n.areaSquareMetres(),1600,
                (n.id().startsWith("c/")?.5:.75)*ulp,.25,0,1,n.parameters())).toList();
        var mesh=new SparseLandscapeEvolution.Mesh(old.context(),nodes,old.edges(),old.boundaryNodeIds(),old.ports(),old.disjointAreaEvidence(),true,old.completeBoundaryEvidence());
        var execution=SparseLandscapeEvolution.evolve(mesh,original.plan());execution.requireComplete();
        var frozen=SparseHistoryReconstruction.freeze(mesh,original.plan(),execution,original.frozen().triangles());
        var fixture=new SparseFinalHydrologyTest.Fixture("cancelling-nodal-contact-projection",mesh,original.plan(),execution,frozen);
        var water=SparseFinalPhaseColumnPlanTest.solve(fixture,0,1620);var plan=SparseCertifiedPhaseColumnPlan.compile(water,-2,-2,LIMITS).requireComplete();
        exact(plan.contactProjectionResidualM3(),f(0),"opposite nodal projection errors actually cancel in signed integrated residual");
        exact(plan.nodalAbsoluteProjectionBoundM3(),f(ulp).mul(new F(BigInteger.ONE,BigInteger.valueOf(3))),"absolute nodal interpolation bound exposes cancelling displacement");
        check(!plan.sourceStockAlignmentProved(),"zero signed total can NEVER certify local stock alignment");
    }
    private static void boundsCancellationConcurrency()throws Exception {
        var fixture=SparseFinalPhaseColumnPlanTest.reshape(SparseFinalHydrologyTest.square(-2,-2,4,0,0,false),0,0,0,.5,false);
        var water=SparseFinalPhaseColumnPlanTest.solve(fixture,4*toDouble(bowl(f(2))),20);
        var compiled=SparseCertifiedPhaseColumnPlan.compile(water,-2,-2,LIMITS);var plan=compiled.requireComplete();
        check(SparseCertifiedPhaseColumnPlan.compile(water,-3,-2,LIMITS).reason()==SparseCertifiedPhaseColumnPlan.Reason.SUPPORT_UNKNOWN,"no exterior extrapolation");
        check(SparseCertifiedPhaseColumnPlan.compile(water,-2,-2,new SparseCertifiedPhaseColumnPlan.Limits(1,8192,2_000_000)).reason()==SparseCertifiedPhaseColumnPlan.Reason.STRUCTURE_LIMIT,"candidate cap before retention including tangents");
        for(long work:new long[]{1,compiled.workConsumed()/2,compiled.workConsumed()-1}) {
            var failed=SparseCertifiedPhaseColumnPlan.compile(water,-2,-2,new SparseCertifiedPhaseColumnPlan.Limits(100,8192,work));
            check(failed.plan().isEmpty()&&failed.reason()==SparseCertifiedPhaseColumnPlan.Reason.WORK_EXHAUSTED&&failed.workConsumed()<=work,"bounded compile gives no prefix");
        }
        check(SparseCertifiedPhaseColumnPlan.compile(water,-2,-2,new SparseCertifiedPhaseColumnPlan.Limits(100,8192,compiled.workConsumed())).requireComplete().fingerprint().equals(plan.fingerprint()),"exact compile allowance");
        var heights=List.of(2000,0,1,2,1,-32);var batch=plan.measureCubes(heights,8,2_000_000);var expected=batch.requireComplete();
        check(expected.get(2).equals(expected.get(4)),"repeated heights retain output identity");
        for(long work:new long[]{1,batch.workConsumed()/2,batch.workConsumed()-1}) {
            var failed=plan.measureCubes(heights,8,work);
            check(failed.cubes().isEmpty()&&failed.reason()==SparseCertifiedPhaseColumnPlan.Reason.WORK_EXHAUSTED&&failed.workConsumed()<=work,"late total shortage returns no earlier air/partial prefix");
        }
        check(plan.measureCubes(heights,8,batch.workConsumed()).requireComplete().equals(expected),"exact batch allowance");
        var reads=new AtomicInteger();var huge=new java.util.AbstractList<Integer>() {
            public int size(){return Integer.MAX_VALUE;}public Integer get(int i){reads.incrementAndGet();throw new AssertionError("oversize read");}
        };
        var capped=plan.measureCubes(huge,8,2_000_000);check(capped.reason()==SparseCertifiedPhaseColumnPlan.Reason.STRUCTURE_LIMIT&&reads.get()==0&&capped.workConsumed()==0,"demand cap before copy");
        var narrow=SparseCertifiedPhaseColumnPlan.compile(water,-2,-2,new SparseCertifiedPhaseColumnPlan.Limits(100,64,2_000_000)).requireComplete();
        var lateBits=narrow.measureCubes(List.of(2000,2),2,2_000_000);
        check(lateBits.cubes().isEmpty()&&lateBits.reason()==SparseCertifiedPhaseColumnPlan.Reason.RATIONAL_BITS_EXHAUSTED,"late cut denominator growth returns no prior successful air cube");
        for(Runnable op:List.<Runnable>of(()->SparseCertifiedPhaseColumnPlan.compile(water,-2,-2,LIMITS),()->plan.measureCubes(heights,8,2_000_000))) {
            var count=new AtomicInteger();PlanningCancellation.run(()->{count.incrementAndGet();return false;},()->{op.run();return true;});
            for(int at:new int[]{1,count.get()/2,count.get()-1}) {
                var calls=new AtomicInteger();reject(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->calls.incrementAndGet()>=at,()->{op.run();return true;}));
            }
        }
        check(plan.measureCubes(heights,8,2_000_000).requireComplete().equals(expected),"clean deterministic retry after cancellation");
        try(var pool=Executors.newFixedThreadPool(2)) {
            for(var future:pool.invokeAll(List.<java.util.concurrent.Callable<List<SparseCertifiedPhaseColumnPlan.Cube>>>of(
                    ()->plan.measureCubes(heights,8,2_000_000).requireComplete(),()->plan.measureCubes(heights,8,2_000_000).requireComplete())))
                check(future.get().equals(expected),"concurrent geometry uses invocation-local arithmetic and no shared spending");
        }
        reject(UnsupportedOperationException.class,()->expected.clear());reject(UnsupportedOperationException.class,()->expected.get(2).waterByLakeM3().clear());
        reject(IllegalArgumentException.class,()->plan.measureCubes(List.of(TallWorldSpec.MIN_Y-1),1,1000));
        reject(IllegalArgumentException.class,()->plan.measureCubes(List.of(TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT),1,1000));
        reject(IllegalArgumentException.class,()->plan.measureCubes(List.of(0),1,0));
        // A legal tiny binary input exceeds a deliberately64-bit rational cap.
        var thin=SparseFinalPhaseColumnPlanTest.reshape(SparseFinalHydrologyTest.square(-2,-2,4,0,0,false),0,0,0,Double.MIN_NORMAL,true);
        var thinWater=SparseFinalPhaseColumnPlanTest.solve(thin,0,20);
        check(SparseCertifiedPhaseColumnPlan.compile(thinWater,-2,-2,new SparseCertifiedPhaseColumnPlan.Limits(100,64,2_000_000)).reason()==SparseCertifiedPhaseColumnPlan.Reason.RATIONAL_BITS_EXHAUSTED,"input rational cap explicit, no tolerance widening");
        var unknown=SparseFinalHydrology.solveBound(fixture.id(),fixture.mesh(),fixture.plan(),fixture.execution(),fixture.frozen(),
                List.of(SparseFinalHydrologyTest.receipt(fixture,"unclosed","c/0/0",100)),List.of(),new SparseFinalHydrology.Limits(2000,4000,2_000_000,96,1e-10,6143));
        check(SparseCertifiedPhaseColumnPlan.compile(unknown,-2,-2,LIMITS).reason()==SparseCertifiedPhaseColumnPlan.Reason.WATER_UNKNOWN,"unknown finite water is not treated as dry");
        ownership(plan,java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));
    }
    private record Cost(long ns,long bytes,long work) { }
    private static void contactCompilerParity() {
        int queries=0;
        for(int slope:new int[]{3,4,7})for(int datum:new int[]{-32,0,1600})for(double translation:new double[]{0,.25}) {
            var a=new SparseSedimentSlabIntegrator.Arithmetic(8192,count->{});
            var contacts=List.of(a.of(datum),a.of(datum+slope),a.of(datum+slope));
            var vertices=new ArrayList<SparseSedimentSlabIntegrator.Vertex>();
            double[][] xy={{-2+translation,-2+translation},{0+translation,-2+translation},{-1+translation,-1+translation}};
            for(int i=0;i<3;i++)vertices.add(new SparseSedimentSlabIntegrator.Vertex(a.of(xy[i][0]),a.of(xy[i][1]),a.of(TallWorldSpec.MIN_Y),
                    a.sub(contacts.get(i),a.of(TallWorldSpec.MIN_Y)),SparseSedimentSlabIntegrator.ZERO,SparseSedimentSlabIntegrator.ZERO));
            var w=new SparseSedimentSlabIntegrator.Window(a.of(-2),a.of(-2),a.of(-1),a.of(-1),a.of(datum),a.of(datum+1));
            var horizontal=SparseSedimentSlabIntegrator.prepareHorizontal(vertices,w,a);
            var field=SparseSedimentSlabIntegrator.prepareContact(horizontal,contacts,a);
            for(int dy=-1;dy<=slope+1;dy++) {
                var slab=new SparseSedimentSlabIntegrator.Window(w.minX(),w.minZ(),w.maxX(),w.maxZ(),a.of(datum+dy),a.of(datum+dy+1));
                var expected=SparseSedimentSlabIntegrator.prepareOnFootprint(horizontal,vertices,slab,a).bulk();
                var observed=SparseSedimentSlabIntegrator.belowContact(field,slab.minY(),slab.maxY(),a);
                check(observed.equals(expected),"contact-only positive-part identity equals independently split source-free layer bulk");queries++;
            }
        }
        System.out.println("EXACT_CONTACT_COMPILER_PARITY_OK queries="+queries+" independent_vertical_decomposition=true odd_denominators=true translated_original_geometry=true synthetic_kernel=true");
    }
    private static volatile long checksum;
    private static void cost() {
        var fixture=SparseFinalPhaseColumnPlanTest.reshape(SparseFinalHydrologyTest.square(-2,-2,4,0,0,false),0,0,1600,.5,false);
        var water=SparseFinalPhaseColumnPlanTest.solve(fixture,4*toDouble(bowl(f(2))),1620);
        var exact=SparseCertifiedPhaseColumnPlan.compile(water,-2,-2,LIMITS).requireComplete();
        var raw=SparseFinalPhaseColumnPlan.compile(water,-2,-2,new SparseFinalPhaseColumnPlan.Limits(100,2_000_000)).requireComplete();
        var heights=List.of(1599,1600,1601,1602,1603,1604,1605,2000);
        for(int i=0;i<4;i++){costOne(raw,exact,heights,false);costOne(raw,exact,heights,true);}
        var old=new ArrayList<Cost>();var candidate=new ArrayList<Cost>();
        for(int i=0;i<8;i++)if(i%2==0){old.add(costOne(raw,exact,heights,false));candidate.add(costOne(raw,exact,heights,true));}
            else {candidate.add(costOne(raw,exact,heights,true));old.add(costOne(raw,exact,heights,false));}
        System.out.println("EXACT_PHASE_PAIRED_COST reference_ns="+old.stream().map(Cost::ns).toList()+" exact_ns="+candidate.stream().map(Cost::ns).toList()
                +" reference_thread_bytes="+old.stream().map(Cost::bytes).toList()+" exact_thread_bytes="+candidate.stream().map(Cost::bytes).toList()
                +" reference_work="+old.getFirst().work+" exact_work="+candidate.getFirst().work
                +" cells=8 warmup_pairs=4 measured_pairs=8 alternating=true same_original_pl=true exact_and_raw_records_distinct=true plans_precompiled=true upstream=false sources=false native=false full=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static Cost costOne(SparseFinalPhaseColumnPlan.Plan raw,SparseCertifiedPhaseColumnPlan.Plan exact,List<Integer> heights,boolean useExact) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
        long id=Thread.currentThread().threadId(),bytes=bean.getThreadAllocatedBytes(id),start=System.nanoTime(),work=0,hash=0;
        if(useExact){var batch=exact.measureCubes(heights,8,2_000_000);work=batch.workConsumed();for(var c:batch.requireComplete())hash+=c.hashCode();}
        else for(int y:heights){var cell=raw.measureCube(y,2_000_000);work+=cell.workConsumed();hash+=cell.requireComplete().hashCode();}
        long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(id)-bytes;checksum=hash;return new Cost(elapsed,allocated,work);
    }
    private static void ownership(Object o,java.util.Set<Object> seen)throws Exception {
        if(o==null||!seen.add(o))return;
        check(!(o instanceof SparseFinalHydrology.Result)&&!(o instanceof SparseHistoryReconstruction.FrozenField)&&!(o instanceof SparseLandscapeEvolution.Result),"plan retains no solver/history/water owner");
        if(o instanceof Optional<?> p){if(p.isPresent())ownership(p.get(),seen);return;}
        if(o instanceof Iterable<?> i){for(var v:i)ownership(v,seen);return;}
        if(!o.getClass().getName().startsWith("com.geolab.worldgen.natural."))return;
        for(var field:o.getClass().getDeclaredFields())if(!java.lang.reflect.Modifier.isStatic(field.getModifiers())){field.setAccessible(true);ownership(field.get(o),seen);}
    }
    private static void partition(SparseCertifiedPhaseColumnPlan.Cube c) {
        F total=f(c.rockBulkM3().exact()).add(f(c.sedimentBulkM3().exact())).add(f(c.airM3().exact()));
        for(var v:c.waterByLakeM3().values())total=total.add(f(v.exact()));
        check(total.equals(f(1)),"exact algebraic partition without normalized doubles");
        for(var e:List.of(c.rockBulkM3(),c.sedimentBulkM3(),c.airM3()))check(e.exact().numerator().signum()>=0,"nonnegative exact physical phase");
        c.completePhase().ifPresent(p->{var e=switch(p){case ROCK->c.rockBulkM3();case SEDIMENT->c.sedimentBulkM3();case AIR->c.airM3();case WATER->c.waterByLakeM3().values().iterator().next();};check(f(e.exact()).equals(f(1)),"full label derives from exact integral, not centre ray");});
    }
    private static void exactWater(SparseCertifiedPhaseColumnPlan.Cube c,F expected) {
        F sum=f(0);for(var e:c.waterByLakeM3().values()){enclosed(e);check(e.exact().numerator().signum()>0,"positive per-lake output");sum=sum.add(f(e.exact()));}
        check(sum.equals(expected),"independent exact finite head/water cut");
    }
    private static void exact(SparseCertifiedPhaseColumnPlan.Enclosure actual,F expected,String message){enclosed(actual);check(f(actual.exact()).equals(expected),message+" expected="+expected+" actual="+actual);}
    private static void enclosed(SparseCertifiedPhaseColumnPlan.Enclosure e) {
        var n=new BigDecimal(e.exact().numerator());var d=new BigDecimal(e.exact().denominator());
        check(new BigDecimal(e.lower()).multiply(d).compareTo(n)<=0&&new BigDecimal(e.upper()).multiply(d).compareTo(n)>=0,"directed endpoints enclose exact fraction independently");
    }
    private static void reject(Class<? extends Throwable> type,Runnable operation){try{operation.run();}catch(Throwable t){if(type.isInstance(t)){checks++;return;}throw t;}throw new AssertionError("Expected "+type);}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);checks++;}
}
