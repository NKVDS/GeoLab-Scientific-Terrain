package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Independent stock/porosity checks for a DISTINCT conservative reconstruction. */
public final class CausalConservativeSedimentTest {
    private static long checks;
    private static final long WORK=8_000_000;
    private static final SparseSpatialSedimentStratigraphy.QueryLimits QUERY=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK);
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY=CausalSpatialJointColumnQueryTest.POLICY;
    public static void main(String[] args) throws Exception {
        var fixture=CausalSedimentStockProjectionTest.actual(CausalSedimentStockTraceTest.declaration());var source=fixture.program();
        var output=source.conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK));var p=output.requireComplete();
        validate(source,p);synthetic(fixture);analytic(fixture,false);analytic(fixture,true);budgets(source,p,output.workConsumed());queries(p);cost(source,p);
        System.out.println("CAUSAL_CONSERVATIVE_SEDIMENT_OK checks="+checks+" nodes="+p.columns().size()+" model="+p.model()
                +" exact_original_stocks=true exact_porosity_volumes=true old_model_unchanged=true phase_geometry_reused=false input_density_residuals_retained=true native=false saved_activation=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    static String snapshot(SparseConservativeSedimentStratigraphy.Program p){return p.model()+":"+p.fingerprint()+":"+p.columns()+":"+p.solidStockM3()+":"+p.massStockKg()+":"+p.bulkStockM3()+":"+p.poreStockM3();}
    private static void validate(CausalRockComponentCompiler.Program source,SparseConservativeSedimentStratigraphy.Program p) {
        var stock=source.sedimentStocks().orElseThrow();var old=source.spatialSedimentStratigraphy().orElseThrow();
        check(p.stockFingerprint().equals(stock.fingerprint())&&p.historicalSpatialFingerprint().equals(old.fingerprint())&&!p.fingerprint().equals(old.fingerprint()),"distinct scientific reconstruction binds exact input owners");
        check(p.wholeSupportStockConserved()&&!p.historicalPhaseGeometryReused()&&!p.naturalPhysicalClosureProved()&&!p.globalStockSpent()&&!p.nativeRepresentationResolved()&&!p.publicationAuthorized(),"local reconstruction not natural/native/debit authority");
        F solid=F.ZERO,mass=F.ZERO,bulk=F.ZERO,pore=F.ZERO;int entries=0,thin=0,changed=0,density=0;double maxOld=0,maxExecuted=0;
        for(var c:p.columns().values()) {
            var original=stock.columns().get(c.nodeId());F basis=F.of(c.basisAreaM2()),packing=F.ONE.sub(F.of(original.porosity())),low=F.of(original.bedrockY());
            check(c.layers().size()==original.layers().size(),"every positive arrival retained");
            check(F.of(c.porosity()).equals(F.of(original.porosity()))&&F.of(c.declaredAreaM2()).equals(F.of(original.areaSquareMetres())),"original porosity and declared area not replaced");
            for(int i=0;i<c.layers().size();i++) {
                var layer=c.layers().get(i);var oldLayer=original.layers().get(i);F layerSolid=F.ZERO;
                check(F.of(layer.lowY()).equals(low),"independent exact chronological contact accumulation");
                check(layer.sources().size()==oldLayer.components().size(),"no tiny or zero source metadata omitted");
                for(int j=0;j<layer.sources().size();j++) {
                    var s=layer.sources().get(j);var oldSource=oldLayer.components().get(j);entries++;
                    check(s.id().equals(oldSource.id())&&s.rock().equals(oldSource.sourceRock()),"full source identity preserved");
                    F ss=F.of(oldSource.solidM3()),mm=F.of(oldSource.massKg());
                    check(F.of(s.solidStockM3()).equals(ss)&&F.of(s.massStockKg()).equals(mm),"stocks never scaled to repair output");
                    check(F.of(s.solidPerM2()).mul(basis).equals(ss)&&F.of(s.massPerM2()).mul(basis).equals(mm),"independent exact integral of each source basis equals ORIGINAL stock");
                    var residual=mm.sub(ss.mul(F.of(s.rock().properties().grainDensityKgM3())));
                    check(residual.equals(F.of(s.inputDensityResidualKg())),"input density multiplication rounding not erased or credited");if(!residual.equals(F.ZERO))density++;
                    layerSolid=layerSolid.add(ss);solid=solid.add(ss);mass=mass.add(mm);
                }
                F b=layerSolid.div(packing),v=F.of(layer.heightM()).mul(basis);
                check(v.equals(b)&&v.equals(F.of(layer.bulkStockM3())),"exact bulk derives from original solid and original porosity");
                check(b.mul(F.of(original.porosity())).equals(F.of(layer.poreStockM3()))&&b.sub(layerSolid).equals(F.of(layer.poreStockM3())),"pore and solid volumes independently close");
                check(F.of(layer.heightM()).compareTo(F.ZERO)>0,"positive layer has positive exact height");
                double l=low.doubleValue(),h=F.of(layer.heightM()).doubleValue();if(l+h==l)thin++;
                low=low.add(F.of(layer.heightM()));bulk=bulk.add(b);pore=pore.add(F.of(layer.poreStockM3()));
            }
            check(low.equals(F.of(c.surfaceY()))&&low.sub(F.of(original.executedSurfaceY())).equals(F.of(c.executedSurfaceDifferenceM())),"executed geometry difference retained, never borrowed as new phase");
            if(!c.historicalSourceSurfaceDifferenceM().isZero())changed++;
            maxOld=Math.max(maxOld,Math.abs(F.of(c.historicalSourceSurfaceDifferenceM()).doubleValue()));maxExecuted=Math.max(maxExecuted,Math.abs(F.of(c.executedSurfaceDifferenceM()).doubleValue()));
        }
        check(solid.equals(F.of(p.solidStockM3()))&&mass.equals(F.of(p.massStockKg()))&&bulk.equals(F.of(p.bulkStockM3()))&&pore.equals(F.of(p.poreStockM3()))&&solid.add(pore).equals(bulk),"independent complete stock and pore accounts");
        check(entries==2237&&thin>0&&changed>0&&density>0,"actual mixed-density sub-ULP history exercises changed geometry and inherited numerical residuals");
        System.out.println("CONSERVATIVE_SEDIMENT_ACTUAL source_entries="+entries+" sub_double_ulp_layers="+thin+" changed_source_tops="+changed+" inherited_density_residuals="+density+" maximum_old_source_top_difference_m="+maxOld+" maximum_executed_surface_difference_m="+maxExecuted
                +" solid="+p.solidStockM3()+" mass="+p.massStockKg()+" bulk="+p.bulkStockM3()+" pore="+p.poreStockM3()+" natural_closure=false native=false");
    }
    private record Key(int event,String source) implements Comparable<Key> {public int compareTo(Key k){int c=Integer.compare(event,k.event);return c==0?source.compareTo(k.source):c;}}
    private static Map<Key,F[]> inventories(SparseConservativeSedimentStratigraphy.Program p) {
        var result=new TreeMap<Key,F[]>();
        for(var c:p.columns().values())for(var l:c.layers())for(var s:l.sources()) {
            var v=result.computeIfAbsent(new Key(l.event().firstAcceptedTransfer(),s.id()),k->new F[]{F.ZERO,F.ZERO});
            v[0]=v[0].add(F.of(s.solidStockM3()));v[1]=v[1].add(F.of(s.massStockKg()));
        }
        return result;
    }
    private static void queries(SparseConservativeSedimentStratigraphy.Program p) throws Exception {
        var full=p.slice(-64,-64,32,32,-10000,10000,QUERY,POLICY);var value=full.requireComplete();
        check(value.bulkM3().equals(p.bulkStockM3()),"full-support geometric integral exactly equals independent stock/porosity bulk");
        encloses(value.sources().solidM3(),F.of(p.solidStockM3()));encloses(value.sources().massKg(),F.of(p.massStockKg()));
        var remaining=new TreeMap<>(inventories(p));
        for(var layer:value.sources().layers())for(var source:layer.sources()) {
            var amount=remaining.remove(new Key(layer.event().firstAcceptedTransfer(),source.id()));check(amount!=null,"independent original event/source exists");encloses(source.solidM3(),amount[0]);encloses(source.massKg(),amount[1]);
        }
        check(remaining.isEmpty(),"whole-support query covers EVERY source stock, not aggregate cancellation only");
        var queryExact=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,full.workConsumed());
        check(p.slice(-64,-64,32,32,-10000,10000,queryExact,POLICY).requireComplete().equals(value),"query exact work bound includes result ownership");
        var oneShort=p.slice(-64,-64,32,32,-10000,10000,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,full.workConsumed()-1),POLICY);
        check(oneShort.slice().isEmpty()&&oneShort.reason().equals("WORK_EXHAUSTED"),"late query refusal exposes no successful layer prefix");
        var window=p.slice(-46,-48,-45,-47,1570,1580,QUERY,POLICY).requireComplete();F sum=F.ZERO;int positive=0;
        var cellSources=new TreeMap<Key,F[]>();
        F solidLo=F.ZERO,solidHi=F.ZERO,massLo=F.ZERO,massHi=F.ZERO;
        for(int y=1570;y<1580;y++) {
            var cell=p.slice(-46,-48,-45,-47,y,y+1,QUERY,POLICY).requireComplete();sum=sum.add(F.of(cell.bulkM3()));if(!cell.bulkM3().isZero())positive++;
            solidLo=solidLo.add(F.of(cell.sources().solidM3().lower()));solidHi=solidHi.add(F.of(cell.sources().solidM3().upper()));massLo=massLo.add(F.of(cell.sources().massKg().lower()));massHi=massHi.add(F.of(cell.sources().massKg().upper()));
            for(var layer:cell.sources().layers())for(var source:layer.sources()) {
                var amounts=cellSources.computeIfAbsent(new Key(layer.event().firstAcceptedTransfer(),source.id()),k->new F[]{F.ZERO,F.ZERO,F.ZERO,F.ZERO});
                amounts[0]=amounts[0].add(F.of(source.solidM3().lower()));amounts[1]=amounts[1].add(F.of(source.solidM3().upper()));amounts[2]=amounts[2].add(F.of(source.massKg().lower()));amounts[3]=amounts[3].add(F.of(source.massKg().upper()));
            }
        }
        check(sum.equals(F.of(window.bulkM3()))&&positive>0,"original exact contact slabs partition their independent parent geometry");
        overlap(solidLo,solidHi,window.sources().solidM3());overlap(massLo,massHi,window.sources().massKg());
        for(var layer:window.sources().layers())for(var source:layer.sources()) {
            var amounts=cellSources.remove(new Key(layer.event().firstAcceptedTransfer(),source.id()));check(amounts!=null,"partial window source survives the disjoint cell partition");
            overlap(amounts[0],amounts[1],source.solidM3());overlap(amounts[2],amounts[3],source.massKg());
        }
        check(cellSources.isEmpty(),"cell partitions invent no event/source identity absent from parent");
        check(p.slice(-65,-64,32,32,-10000,10000,QUERY,POLICY).reason().equals("SUPPORT_UNKNOWN"),"source reconstruction never extrapolates unknown support");
        check(p.slice(-46,-48,-45,-47,2000,2001,QUERY,POLICY).requireComplete().bulkM3().isZero(),"known disjoint query is genuinely empty");
        for(var cap:List.of(new SparseSpatialSedimentStratigraphy.QueryLimits(1,10000,200000,WORK),new SparseSpatialSedimentStratigraphy.QueryLimits(4000,1,200000,WORK),new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,1,WORK)))
            check(p.slice(-64,-64,32,32,-10000,10000,cap,POLICY).slice().isEmpty(),"structural query caps withhold full receipt");
        rejects(IllegalArgumentException.class,()->p.slice(0,0,0,1,0,1,QUERY,POLICY));
        cancel(()->p.slice(-46,-48,-45,-47,1570,1580,QUERY,POLICY));
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var f:pool.invokeAll(List.<java.util.concurrent.Callable<SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice>>of(()->p.slice(-46,-48,-45,-47,1570,1580,QUERY,POLICY).requireComplete(),()->p.slice(-46,-48,-45,-47,1570,1580,QUERY,POLICY).requireComplete())))check(f.get().equals(window),"concurrent exact source integration owns invocation-local scratch");
        }
        owner(value,Collections.newSetFromMap(new IdentityHashMap<>()));
        System.out.println("CONSERVATIVE_SEDIMENT_QUERY_OK complete_event_sources="+inventories(p).size()+" partial_positive_cells="+positive+" full_work="+full.workConsumed()+" actual_history=true partial_volume_integrated=true phase_geometry_reused=false publication=false");
    }
    private static void synthetic(CausalSedimentStockProjectionTest.Fixture fixture) throws Exception {
        var exact=CausalSedimentStockProjectionTest.synthetic(fixture,1,false,false,true);
        var p=exact.spatial().reconstructConservativeStocks(exact.stock(),CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        var full=p.slice(0,0,3,1,0,100,QUERY,POLICY).requireComplete();
        check(F.of(full.bulkM3()).equals(F.of(p.bulkStockM3())),"two-triangle exact-support independent full-volume integration");
        encloses(full.sources().solidM3(),F.of(p.solidStockM3()));encloses(full.sources().massKg(),F.of(p.massStockKg()));
        var tiny=CausalSedimentStockProjectionTest.synthetic(fixture,1,true,false,true);
        var tinyProgram=tiny.spatial().reconstructConservativeStocks(tiny.stock(),CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        check(tinyProgram.columns().values().stream().flatMap(c->c.layers().stream()).allMatch(l->!l.heightM().isZero()),"subnormal original stocks retain positive exact contact thickness");
        var bits=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(POLICY.maximumSolidWidthM3(),POLICY.maximumMassWidthKg(),POLICY.maximumDepth(),POLICY.maximumTerms(),128);
        check(tinyProgram.slice(0,0,3,1,2000,2001,QUERY,bits).reason().equals("RATIONAL_BITS_EXHAUSTED"),"known empty slab does not bypass captured subnormal-source bit admission");
        var bitLimit=new SparseSedimentStockProjection.Limits(4000,1000,10000,200000,128,WORK);
        check(tiny.spatial().reconstructConservativeStocks(tiny.stock(),bitLimit).reason().equals("RATIONAL_BITS_EXHAUSTED"),"subnormal low-bit policy refuses rather than deletes positive stock");
        var conflict=CausalSedimentStockProjectionTest.synthetic(fixture,1,false,true,true);
        check(conflict.spatial().reconstructConservativeStocks(conflict.stock(),CausalSedimentStockProjectionTest.limits(WORK)).program().isEmpty(),"conflicting late source material never becomes a partial reconstructed program");
        System.out.println("CONSERVATIVE_SEDIMENT_SYNTHETIC_OK positive_exact_support=true subnormal_retained=true conflicting_material_refused=true accepted_history=false natural_closure=false native=false");
    }
    record AnalyticFixture(SparseConservativeSedimentStratigraphy.Program program,Map<String,SparseSedimentStratigraphy.StockColumn> stocks) { }
    static AnalyticFixture analyticFixture(CausalSedimentStockProjectionTest.Fixture fixture,boolean variablePorosity) throws Exception {
        String prefix="com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy$";var columns=new TreeMap<String,Object>();var stocks=new TreeMap<String,SparseSedimentStratigraphy.StockColumn>();var vertices=new TreeMap<String,Object>();
        var rockA=CausalSpatialStratigraphyTest.analyticRock("conservative-analytic-a",2000);var rockB=CausalSpatialStratigraphyTest.analyticRock("conservative-analytic-b",3000);
        for(int i=0;i<4;i++) {
            double x=i==1||i==2?3:0,z=i>=2?1:0,area=i==0||i==2?1:.5,p=variablePorosity?(i==0?.25:i==2?.75:.5):.5;
            var layers=new ArrayList<Object>();var stockLayers=new ArrayList<SparseSedimentStratigraphy.StockLayer>();
            for(int event=0;event<2;event++) {
                double h=event==0?2:4,share=event==0?(x==0?.25:.5):(x==0?.5:.25),solid=h*(1-p),sa=solid*share,sb=solid-sa;
                var components=List.of(new SparseSedimentStratigraphy.Component("a",rockA,sa*area,sa*area*2000),new SparseSedimentStratigraphy.Component("b",rockB,sb*area,sb*area*3000));
                var sources=List.of(new SparseSpatialSedimentStratigraphy.ArealSource("a",rockA,sa,sa*2000),new SparseSpatialSedimentStratigraphy.ArealSource("b",rockB,sb,sb*3000));
                var identity=new SparseSpatialSedimentStratigraphy.Event("analytic",event,SparseLandscapeEvolution.TransferKind.DEPOSITION,event);
                layers.add(CausalSpatialStratigraphyTest.synthetic(prefix+"NodeLayer",identity,h,sources));
                stockLayers.add(new SparseSedimentStratigraphy.StockLayer(new SparseSedimentStratigraphy.Arrival("analytic",event,event,SparseLandscapeEvolution.TransferKind.DEPOSITION),components));
            }
            String id="v"+i;columns.put(id,CausalSpatialStratigraphyTest.synthetic(prefix+"NodeColumn",area,10d,layers));
            stocks.put(id,new SparseSedimentStratigraphy.StockColumn(id,area,p,10,16,stockLayers));
            vertices.put(id,CausalSpatialStratigraphyTest.synthetic("com.geolab.worldgen.natural.SparseHistoryReconstruction$Vertex",id,x,z,10d,6d,6*(1-p),0d,0d));
        }
        var field=CausalSpatialStratigraphyTest.synthetic("com.geolab.worldgen.natural.SparseHistoryReconstruction$FrozenField",List.of(new SparseHistoryReconstruction.Triangle("a","v0","v1","v2"),new SparseHistoryReconstruction.Triangle("b","v0","v2","v3")),vertices,"analytic-conservative-support/"+variablePorosity);
        var realStock=fixture.program().sedimentStocks().orElseThrow();
        var stock=(SparseSedimentStratigraphy.StockProgram)CausalSpatialStratigraphyTest.synthetic("com.geolab.worldgen.natural.SparseSedimentStratigraphy$StockProgram",fixture.execution(),stocks,Map.of(),Map.of(),realStock.ledger(),realStock.sourceInventoryEvidence());
        var spatial=(SparseSpatialSedimentStratigraphy.Program)CausalSpatialStratigraphyTest.synthetic(prefix+"Program",field,stock.fingerprint(),columns,1e-8,SparseSpatialSedimentStratigraphy.STOCK_EXECUTOR);
        return new AnalyticFixture(spatial.reconstructConservativeStocks(stock,CausalSedimentStockProjectionTest.limits(WORK)).requireComplete(),Map.copyOf(stocks));
    }
    private static void analytic(CausalSedimentStockProjectionTest.Fixture fixture,boolean variablePorosity) throws Exception {
        var analytic=analyticFixture(fixture,variablePorosity);var program=analytic.program();var stocks=analytic.stocks();
        var observed=program.slice(0,0,3,1,11,14,QUERY,POLICY).requireComplete();
        check(F.of(observed.bulkM3()).equals(F.of(9)),"closed-form 3m2 footprint times 3m clipped constant contacts");
        check(program.columns().values().stream().flatMap(c->c.layers().stream()).allMatch(l->F.of(l.heightM()).equals(F.of(l.event().step()==0?2:4))),"independent constant-contact analytic heights");
        for(var layer:observed.sources().layers()) {
            int event=layer.event().step();F fraction=F.ONE.div(F.of(2));
            for(var source:layer.sources()) {
                F expectedSolid=F.ZERO,expectedMass=F.ZERO;
                for(var c:stocks.values())for(var s:c.layers().get(event).components())if(s.id().equals(source.id())){expectedSolid=expectedSolid.add(F.of(s.solidM3()).mul(fraction));expectedMass=expectedMass.add(F.of(s.massKg()).mul(fraction));}
                encloses(source.solidM3(),expectedSolid);encloses(source.massKg(),expectedMass);
            }
        }
        if(!variablePorosity){
            encloses(observed.sources().solidM3(),F.of(4.5));encloses(observed.sources().massKg(),F.of(11812.5));
            var clipped=program.slice(.25,.125,2.5,.875,11,14,QUERY,POLICY).requireComplete();
            F area=F.of(2.25).mul(F.of(.75)),meanT=F.of(1.375).div(F.of(3)),sourceA=area.mul(F.of(.625).sub(F.of(.125).mul(meanT))),total=area.mul(F.of(1.5));
            check(F.of(clipped.bulkM3()).equals(area.mul(F.of(3))),"nonintegral rectangle clips BOTH original triangles with exact bulk");
            encloses(clipped.sources().solidM3(),total);encloses(clipped.sources().massKg(),sourceA.mul(F.of(2000)).add(total.sub(sourceA).mul(F.of(3000))));
        }
        for(var c:program.columns().values())for(var layer:c.layers())check(F.of(layer.bulkStockM3()).mul(F.ONE.sub(F.of(c.porosity()))).equals(layer.sources().stream().map(s->F.of(s.solidStockM3())).reduce(F.ZERO,F::add)),"variable porosity preserves each nodal constitutive packing, not a whole-column mean");
        System.out.println("CONSERVATIVE_SEDIMENT_ANALYTIC_PARTIAL_OK variable_porosity="+variablePorosity+" bulk_m3=9 every_event_source_closed_form=true synthetic_kernel=true accepted_history=false native=false");
    }
    private static void budgets(CausalRockComponentCompiler.Program source,SparseConservativeSedimentStratigraphy.Program p,long work) throws Exception {
        check(snapshot(source.conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(work)).requireComplete()).equals(snapshot(p)),"exact combined compile allowance includes support and source checks");
        var shortWork=source.conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(work-1));check(shortWork.program().isEmpty()&&shortWork.reason().equals("WORK_EXHAUSTED"),"late reconstruction refuses without earlier program prefix");
        cancel(()->source.conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)));
        check(snapshot(source.conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)).requireComplete()).equals(snapshot(p)),"cancelled reconstruction leaves source immutable for deterministic retry");
        rejects(UnsupportedOperationException.class,()->p.columns().clear());
        for(var c:p.columns().values())rejects(UnsupportedOperationException.class,()->c.layers().clear());
        var foreign=CausalSedimentStockProjectionTest.actual(CausalSpatialStratigraphyTest.fixture()).program();
        var mismatch=source.spatialSedimentStratigraphy().orElseThrow().reconstructConservativeStocks(foreign.sedimentStocks().orElseThrow(),CausalSedimentStockProjectionTest.limits(WORK));
        check(mismatch.program().isEmpty()&&mismatch.reason().equals("FOREIGN_STOCK_TRACE")&&mismatch.workConsumed()==0,"foreign exact source owner refuses before compile");
        for(var cap:List.of(new SparseSedimentStockProjection.Limits(1,1000,10000,200000,8192,WORK),new SparseSedimentStockProjection.Limits(4000,1,10000,200000,8192,WORK),
                new SparseSedimentStockProjection.Limits(4000,1000,1,200000,8192,WORK),new SparseSedimentStockProjection.Limits(4000,1000,10000,1,8192,WORK))) {
            var outcome=source.conservativeSedimentReconstruction(cap);check(outcome.program().isEmpty()&&outcome.reason().contains("LIMIT"),"compile structure caps cover independent support and original source walks");
        }
        var d=CausalSpatialStratigraphyTest.fixture();var old=CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSurfaceStratified(CausalRockComponentCompiler.Manifest.from(d,Optional.empty()),d.output(),new CausalWetCompiler.Exterior(){
            public String fingerprint(){return "conservative-absent-finite-lab";}
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite laboratory only");}
        },new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK)),List.of()).requireComplete();
        var absent=old.conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK));
        check(absent.program().isEmpty()&&absent.reason().equals("SPATIAL_STOCK_CAPABILITY_UNAVAILABLE")&&absent.workConsumed()==0,"absent capability never reconstructs a legacy or zero fallback");
    }
    private static void cost(CausalRockComponentCompiler.Program source,SparseConservativeSedimentStratigraphy.Program p) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();long[] compileNs=new long[8],compileBytes=new long[8],queryNs=new long[8],queryBytes=new long[8];long cw=0,qw=0;
        for(int i=-4;i<8;i++) {
            long b=bean.getThreadAllocatedBytes(thread),t=System.nanoTime();var compiled=source.conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK));compiled.requireComplete();long ns=System.nanoTime()-t,bytes=bean.getThreadAllocatedBytes(thread)-b;
            if(i>=0){compileNs[i]=ns;compileBytes[i]=bytes;cw=compiled.workConsumed();}
            b=bean.getThreadAllocatedBytes(thread);t=System.nanoTime();var query=p.slice(-46,-48,-45,-47,1570,1580,QUERY,POLICY);check(!query.requireComplete().bulkM3().isZero(),"cost includes positive partial-height sources");ns=System.nanoTime()-t;bytes=bean.getThreadAllocatedBytes(thread)-b;
            if(i>=0){queryNs[i]=ns;queryBytes[i]=bytes;qw=query.workConsumed();}
        }
        System.out.println("CONSERVATIVE_SEDIMENT_ABSOLUTE_COST compile_ns="+Arrays.toString(compileNs)+" compile_thread_bytes="+Arrays.toString(compileBytes)+" compile_work="+cw+" query_ns="+Arrays.toString(queryNs)+" query_thread_bytes="+Arrays.toString(queryBytes)+" query_work="+qw+" warmups=4 samples=8 upstream_history=false compile_includes_support_and_source_checks=true query_window=1x1x10 native=false retained_heap=UNMEASURED speedup=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void owner(Object o,Set<Object> seen) throws Exception {
        if(o==null||!seen.add(o))return;if(o instanceof Collection<?> c){for(var v:c)owner(v,seen);return;}
        if(!o.getClass().getName().startsWith("com.geolab."))return;
        check(!Set.of("Program","StockProgram","FrozenField","Arithmetic","Work","SourceSum","LayerSum","Group").contains(o.getClass().getSimpleName()),"receipt retains no solver or query scratch");
        for(var f:o.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())){check(Modifier.isFinal(f.getModifiers()),"immutable receipt fields");f.setAccessible(true);owner(f.get(o),seen);}
    }
    private static void cancel(Supplier<?> action){var n=new AtomicInteger();PlanningCancellation.run(()->{n.incrementAndGet();return false;},action);for(int at:new int[]{1,Math.max(1,n.get()/2),Math.max(1,n.get()-1)}){var count=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->count.incrementAndGet()>=at,action));}}
    private static void encloses(SparseSpatialSedimentStratigraphy.Enclosure b,F exact){check(F.of(b.lower()).compareTo(exact)<=0&&F.of(b.upper()).compareTo(exact)>=0,"independent exact source amount enclosed");}
    private static void overlap(F lo,F hi,SparseSpatialSedimentStratigraphy.Enclosure b){check(lo.compareTo(F.of(b.upper()))<=0&&hi.compareTo(F.of(b.lower()))>=0,"independent partial-volume partitions have overlapping source enclosures");}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable e){check(type.isInstance(e),"expected "+type+" got "+e);return;}throw new AssertionError("expected "+type);}
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    private record F(BigInteger n,BigInteger d) implements Comparable<F> {
        static final F ZERO=of(0),ONE=of(1);
        F {if(d.signum()<0){n=n.negate();d=d.negate();}var g=n.gcd(d);n=n.divide(g);d=d.divide(g);}
        static F of(long n){return new F(BigInteger.valueOf(n),BigInteger.ONE);}
        static F of(ExactRational v){return new F(v.numerator(),v.denominator());}
        static F of(double v){long bits=Double.doubleToRawLongBits(v);int e=(int)((bits>>>52)&2047);long s=bits&0xfffffffffffffL;if(e!=0)s|=1L<<52;int p=e==0?-1074:e-1075;BigInteger n=BigInteger.valueOf(s);if(bits<0)n=n.negate();return p>=0?new F(n.shiftLeft(p),BigInteger.ONE):new F(n,BigInteger.ONE.shiftLeft(-p));}
        F add(F b){return new F(n.multiply(b.d).add(b.n.multiply(d)),d.multiply(b.d));}
        F sub(F b){return new F(n.multiply(b.d).subtract(b.n.multiply(d)),d.multiply(b.d));}
        F mul(F b){return new F(n.multiply(b.n),d.multiply(b.d));}
        F div(F b){return new F(n.multiply(b.d),d.multiply(b.n));}
        double doubleValue(){return new java.math.BigDecimal(n).divide(new java.math.BigDecimal(d),java.math.MathContext.DECIMAL128).doubleValue();}
        public int compareTo(F b){return n.multiply(b.d).compareTo(b.n.multiply(d));}
    }
}
