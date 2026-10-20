package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.geology.*;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Real selected conservative owners, analytic cut cubes and independent
 * BigInteger source/residual oracles. No synthetic owner grants authority. */
public final class CausalNativeRepresentationTest {
    private static final long WORK=128_000_000;
    private static long checks;
    private static final CausalNativeRepresentation.Declaration UNSORTED=new CausalNativeRepresentation.Declaration(CausalNativeRepresentation.VERSION,
            CausalNativeRepresentation.SedimentDeclaration.unsortedProxy("explicit-unsorted-laboratory-display-v1","geolab:unsorted_sediment"));
    private static final CausalNativeRepresentation.Declaration NONE=new CausalNativeRepresentation.Declaration(CausalNativeRepresentation.VERSION,
            CausalNativeRepresentation.SedimentDeclaration.absent());
    private static final CausalJointGeologicalCompiler.Exterior LAB=new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint(){return "native-representation-prescribed-whole-history-laboratory-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Explicit laboratory enclosure, not natural closure");}
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q){return new NaturalSparseParentPlan.BoundaryWitness(
                NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,q.fingerprint(),"Prescribed laboratory primal boundary",true,0,false,false,0,0,0);}
    };
    private static CausalNativeRepresentation.Limits limits(long work,int cells,int entries) {
        return new CausalNativeRepresentation.Limits(new CausalConservativeJointColumnQuery.Limits(new CausalSpatialJointColumnQuery.Limits(64,4000,10000,10000,200000,
                new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,8192),WORK),new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,WORK)),
                new CausalConservativeJointColumnQuery.SourceRefinement(12,4096),cells,entries,8192,work);
    }
    private static CausalJointCapabilityCompiler.Program compile(CausalRockComponentCompiler.Manifest m) {
        return compile(m,List.of(new NaturalJointGeologicalSupport.Tile("whole",-3,-3,2,2)));
    }
    private static CausalJointCapabilityCompiler.Program compile(CausalRockComponentCompiler.Manifest m,List<NaturalJointGeologicalSupport.Tile> support) {
        var scientific=new CausalJointGeologicalCompiler.Limits(new NaturalJointGeologicalSupport.Limits(100,1000,4000,10000,WORK),2,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK),
                new CausalConservativeWaterCompiler.Limits(new SparseSedimentStockProjection.Limits(4000,1000,10000,200000,8192,WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK),new SparseExactHydraulicTopology.Limits(4000,WORK),
                        new SparseExactBasinStorage.Limits(4000,10000,WORK),new SparseConservativeBasinWater.Limits(4000,4000,32,WORK)));
        return CausalJointCapabilityCompiler.compileWithIntactRock(m,support,LAB,
                new CausalJointCapabilityCompiler.Declaration(CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE_AND_FINITE_WATER,ActivationProfile.forScope(WorldScope.REGIONAL_ALPINE)),
                new CausalJointCapabilityCompiler.Limits(scientific,new PlanningWorkGraph.Limits(20,20)),new CausalJointCapabilityCompiler.IntactRockLimits(10000,10000)).requireComplete();
    }
    static CausalJointCapabilityCompiler.Program actual() {
        var m=CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty());
        // Use the complete established selected-history laboratory; the small
        // four-square fixture excludes X=0's 2700kg/m3 source intrusion.
        return compile(new CausalRockComponentCompiler.Manifest(m.geology(),m.epoch(),m.approvalEpoch(),m.minimumSourcedY(),m.forcing(),m.evolution(),m.parentLimits(),
                m.maximumSegments(),m.particleLimits(),m.finalWater(),WORK),List.of(new NaturalJointGeologicalSupport.Tile("whole",-4,-4,14,6)));
    }
    private static CausalJointCapabilityCompiler.Program flat(double fractional,boolean thin) {
        var m=CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty());
        var d=m.geology().declaration();var h=d.history();var s=d.stripping();
        List<GeologicalHistory.Intrusion> intrusions=List.of();
        if(thin) {
            var old=h.intrusions().getFirst();var b=old.body();var body=new GeologicalHistory.Box(-34.875,-34.75,b.minY(),1600,b.minZ(),b.maxZ());
            var half=(body.maxX()-body.minX())/2;var face=(body.maxY()-body.minY())*(body.maxZ()-body.minZ());
            intrusions=List.of(new GeologicalHistory.Intrusion(old.id(),body,
                    new GeologicalHistory.MagmaSupply(old.supply().id(),body.volume()*2650*1.1,2400,.71),
                    new GeologicalHistory.Accommodation(-half,half,half*face,half*face,"explicit-lab-opening"),
                    new GeologicalHistory.Cooling(950,150,1e-6,3.15576e13,2000,"finite-sensible-heat-equal-diffusivity-slab-v1"),
                    old.emplacementOrder(),old.coolingOrder(),old.rock()));
        }
        var history=new GeologicalHistory(h.parent(),h.layers(),intrusions,h.paleoSurfaceY(),GeologicalFrame.unchanged(),List.of(),List.of());
        var geology=CausalDryCompiler.compile(new CausalDryCompiler.Declaration(d.seed(),d.epoch(),history,d.historicalSupport(),d.outputDomain(),
                new CausalDryCompiler.Stripping(s.id(),s.order(),h.paleoSurfaceY()-(1600+fractional),1,s.receiverId(),s.receiverCapacityKg()),d.requiredCapabilities()));
        return compile(new CausalRockComponentCompiler.Manifest(geology,m.epoch(),m.approvalEpoch(),m.minimumSourcedY(),
                new CausalRockEvolutionCompiler.Forcing(0,1,.35,new SparseLandscapeEvolution.Parameters(0,0,0,0)),m.evolution(),m.parentLimits(),m.maximumSegments(),m.particleLimits(),Optional.empty(),WORK));
    }
    public static void main(String[] args)throws Exception {
        codec();
        for(double fraction:new double[]{.25,.5,.75}) {
            var p=flat(fraction,false);var out=CausalNativeRepresentation.compileWindow(p,-34,-34,1600,1,NONE,limits(WORK,64,100000));var plan=out.requireComplete();var cell=plan.cells().getFirst();
            check(F.of(cell.phases().substrateM3()).equals(F.of(fraction)),"analytic horizontal cut has exact independently declared substrate volume");
            check(cell.visual().material()==(fraction<.5?CausalNativeRepresentation.Material.AIR:CausalNativeRepresentation.Material.ROCK),"integral majority and exact solid tie policy");
            check(!cell.phases().substrateM3().equals(q(0))&&!cell.phases().substrateM3().equals(q(1)),"actual mixed cube now has a complete game representation");
            check(cell.rockSources().size()==1,"source-homogeneous physical portion independently accounted");
            var source=cell.rockSources().getFirst();var props=source.material().properties();
            var physical=F.of(fraction).mul(F.ONE.sub(F.of(props.porosity())));var mass=physical.mul(F.of(props.grainDensityKgM3()));
            check(F.of(source.solidM3()).equals(physical)&&F.of(source.massKg()).equals(mass),"independent BigInteger binary-porosity/density physical source oracle");
            verifyCell(cell);
            check(!plan.publicationAuthorized()&&!plan.globalStockSpent()&&!plan.residualsSpendable()&&!cell.nativeStockTransferred()&&!cell.grainSortingResolved(),"representation grants no physical stock/grain/world authority");
            budgets(p,out,1600,1,NONE);if(fraction==.75){cancel(p,1600,1,NONE);owner(plan,Collections.newSetFromMap(new IdentityHashMap<>()));batch(p);}
        }
        heterogeneous();positiveSediment();
        System.out.println("CAUSAL_NATIVE_REPRESENTATION_OK checks="+checks+" real_selected_sources=true mixed_cell_representation=true exact_signed_residuals=true explicit_unsorted_proxy=true residual_stock_credit=false publication=false");
    }
    private static void positiveSediment()throws Exception {
        var p=actual();var result=CausalNativeRepresentation.compileWindow(p,-34,-34,1568,16,UNSORTED,limits(WORK,64,100000));
        var plan=result.requireComplete();int positive=0,proxies=0;var densities=new HashSet<Double>();
        var independent=p.conservativeJointCellsWithIntactPortions(-34,-34,java.util.stream.IntStream.range(1568,1584).boxed().toList(),limits(WORK,64,100000).query()).requireComplete();
        for(int i=0;i<plan.cells().size();i++) {
            var cell=plan.cells().get(i);verifyCell(cell);
            check(cell.sourceReceipt().phaseAndSources().equals(independent.cells().get(i).phaseAndSources()),"original current conservative source/phase facts retained without projection or scalar sampling");
            if(!cell.phases().sedimentM3().isZero()) {
                positive++;check(!cell.sedimentSources().isEmpty(),"positive deposited geometry has explicit actual source bounds");
                for(var source:cell.sedimentSources())densities.add(source.sourceRock().properties().grainDensityKgM3());
            }
            if(cell.visual().material()==CausalNativeRepresentation.Material.SEDIMENT_PROXY) {
                proxies++;check(cell.visual().sedimentBlockId().equals(UNSORTED.sediment().blockId()),"uses explicit unsorted proxy, no gravel/grain fallback");
                F factor=F.ONE.div(F.of(cell.phases().sedimentM3()));
                for(var s:cell.sedimentSources()) {
                    check(F.of(s.representedSolidM3().lower()).equals(F.of(s.solidM3().lower()).mul(factor))
                            &&F.of(s.representedMassKg().upper()).equals(F.of(s.massKg().upper()).mul(factor)),"represented mixture scales original same-parcel bounds, no default density");
                    F residual=factor.sub(F.ONE);
                    check(F.of(s.solidResidualM3().lower()).equals(F.of(s.solidM3().lower()).mul(residual))
                            &&F.of(s.massResidualKg().upper()).equals(F.of(s.massKg().upper()).mul(residual)),"correlated source residual is factor-minus-one times original amount");
                }
            }
        }
        check(positive>0&&densities.size()>1,"real three-epoch positive mixed-density deposition, no empty owner fixture");
        // The source trace fixture has deliberately tiny arrivals in several
        // cells; source-accounted representation must retain them even where
        // they do not win the full-cube appearance vote.
        check(plan.cells().stream().anyMatch(c->!c.phases().sedimentM3().isZero()&&c.visual().material()!=CausalNativeRepresentation.Material.SEDIMENT_PROXY),"subvoxel material is retained as a signed unrepresented remainder");
        var undeclared=CausalNativeRepresentation.compileWindow(p,-34,-34,1568,16,NONE,limits(WORK,64,100000));
        check(undeclared.plan().isEmpty()&&undeclared.reason().equals("SEDIMENT_REPRESENTATION_UNDECLARED"),"explicit appearance declaration required before admitting positive sediment");
        check(plan.observedPools().equals(independent.phases().observedPools())&&plan.headVectorCorrelationFingerprint().equals(independent.phases().headVectorCorrelationFingerprint()),"finite-pool head vector and original pool stocks retained");
        budgets(p,result,1568,16,UNSORTED);cancel(p,1568,16,UNSORTED);
        rejects(UnsupportedOperationException.class,()->plan.cells().clear());rejects(UnsupportedOperationException.class,()->plan.observedPools().clear());
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var future:executor.invokeAll(List.<java.util.concurrent.Callable<String>>of(
                    ()->CausalNativeRepresentation.compileWindow(p,-34,-34,1568,16,UNSORTED,limits(WORK,64,100000)).requireComplete().fingerprint(),
                    ()->CausalNativeRepresentation.compileWindow(p,-34,-34,1568,16,UNSORTED,limits(WORK,64,100000)).requireComplete().fingerprint())))check(future.get().equals(plan.fingerprint()),"concurrent plans have independent scratch and deterministic complete identity");
        }
        owner(plan,Collections.newSetFromMap(new IdentityHashMap<>()));
        System.out.println("CAUSAL_NATIVE_POSITIVE_SEDIMENT positive="+positive+" visual_proxies="+proxies+" densities="+densities.size()+" work="+result.workConsumed()+" retained_estimate="+plan.retainedBytesEstimate());
    }
    private static void heterogeneous() {
        var p=flat(.75,true);var result=CausalNativeRepresentation.compileWindow(p,-35,-34,1100,1,NONE,limits(WORK,64,100000));var cell=result.requireComplete().cells().getFirst();
        check(cell.rockSources().size()>1&&cell.sourceReceipt().partitionedIntact().orElseThrow().measure().allOccupiedSourcesResolved(),"subcell intrusion represented only after true source-box intersections prove EVERY occupied source");
        var intrusion=cell.rockSources().stream().filter(v->v.material().origin().contains("intrus")||v.material().lithology()==GeologicalMaterial.Lithology.GRANITIC_INTRUSIVE).toList();
        check(cell.rockSources().stream().anyMatch(v->F.of(v.bulkM3()).equals(F.of(.125))),"independent declared 0.125m-wide dike has exact positive source amount");
        verifyCell(cell);
        var old=limits(WORK,64,100000);var coarse=new CausalNativeRepresentation.Limits(old.query(),new CausalConservativeJointColumnQuery.SourceRefinement(0,1),64,100000,8192,WORK);
        var unknown=CausalNativeRepresentation.compileWindow(p,-35,-34,1100,1,NONE,coarse);
        check(unknown.plan().isEmpty()&&unknown.reason().equals("OCCUPIED_ROCK_SOURCE_UNRESOLVED"),"positive unknown source remains refusal, never center-source substitution");
        var depth=CausalNativeRepresentation.compileWindow(p,-35,-34,999,1,NONE,limits(WORK,64,100000));
        check(depth.plan().isEmpty()&&depth.reason().equals("OCCUPIED_ROCK_SOURCE_UNRESOLVED"),"tall construction reserve cannot mint underground geological source");
    }
    private static void batch(CausalJointCapabilityCompiler.Program p) {
        var out=CausalNativeRepresentation.compileChunkSections(p,-3,new int[]{100},-3,NONE,limits(WORK,4096,100000));var plan=out.requireComplete();
        check(plan.windows().stream().mapToInt(v->v.cells().size()).sum()==4096&&plan.sectionYs().equals(List.of(100)),"complete all-column all-cell immutable section batch");
        for(var window:plan.windows())for(var cell:window.cells())verifyCell(cell);
        check(CausalNativeRepresentation.compileChunkSections(p,-3,new int[]{100},-3,NONE,limits(out.workConsumed(),4096,100000)).requireComplete().fingerprint().equals(plan.fingerprint()),"exact whole-batch allowance includes every final owner");
        check(CausalNativeRepresentation.compileChunkSections(p,-3,new int[]{100},-3,NONE,limits(out.workConsumed()-1,4096,100000)).plan().isEmpty(),"late batch exhaustion exposes no prefix");
        check(CausalNativeRepresentation.compileChunkSections(p,-3,new int[]{100},-3,NONE,limits(WORK,4095,100000)).reason().equals("CELL_LIMIT"),"whole native cell admission before query");
        rejects(IllegalArgumentException.class,()->CausalNativeRepresentation.compileChunkSections(p,-3,new int[]{100,100},-3,NONE,limits(WORK,8192,100000)));
    }
    private static void verifyCell(CausalNativeRepresentation.Cell cell) {
        var p=cell.phases();var r=cell.residuals();var m=cell.visual().material();
        check(F.of(p.substrateM3()).add(F.of(p.sedimentM3())).add(F.of(p.openM3())).equals(F.ONE),"independent exact phase partition");
        check(F.of(r.substrateM3()).equals(F.of(m==CausalNativeRepresentation.Material.ROCK?1:0).sub(F.of(p.substrateM3())))
                &&F.of(r.sedimentM3()).equals(F.of(m==CausalNativeRepresentation.Material.SEDIMENT_PROXY?1:0).sub(F.of(p.sedimentM3()))),"independent signed native-minus-physical solid phase residuals");
        check(F.of(r.waterM3().lower()).equals(F.of(m==CausalNativeRepresentation.Material.WATER?1:0).sub(F.of(p.waterM3().upper())))
                &&F.of(r.airM3().upper()).equals(F.of(m==CausalNativeRepresentation.Material.AIR?1:0).sub(F.of(p.airM3().lower()))),"water/air signed bounds retain shared-head uncertainty");
        F bulk=F.ZERO;
        for(var s:cell.rockSources()) {
            bulk=bulk.add(F.of(s.bulkM3()));check(F.of(s.solidResidualM3()).equals(F.of(s.representedSolidM3()).sub(F.of(s.solidM3())))
                    &&F.of(s.massResidualKg()).equals(F.of(s.representedMassKg()).sub(F.of(s.massKg()))),"per-source signed solid AND independent mass residual");
        }
        check(bulk.equals(F.of(p.substrateM3())),"all actual occupied rock sources retained");
        check(!r.stockCredit()&&cell.sourceAccountedRepresentationResolved()&&!cell.globalStockSpent()&&!cell.publicationAuthorized(),"native display decision cannot spend material or grant publication");
    }
    private static void budgets(CausalJointCapabilityCompiler.Program p,CausalNativeRepresentation.Outcome result,int y,int count,CausalNativeRepresentation.Declaration declaration) {
        var expected=result.requireComplete();
        check(CausalNativeRepresentation.compileWindow(p,-34,-34,y,count,declaration,limits(result.workConsumed(),64,100000)).requireComplete().fingerprint().equals(expected.fingerprint()),"exact outer shared preparation/query/arithmetic/result budget");
        for(long cap:new long[]{1,result.workConsumed()/2,result.workConsumed()-1}) {
            var refused=CausalNativeRepresentation.compileWindow(p,-34,-34,y,count,declaration,limits(cap,64,100000));
            check(refused.plan().isEmpty()&&refused.workConsumed()<=cap,"no prefix or uncharged work on early/middle/late exhaustion");
        }
    }
    private static void cancel(CausalJointCapabilityCompiler.Program p,int y,int count,CausalNativeRepresentation.Declaration declaration) {
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},()->CausalNativeRepresentation.compileWindow(p,-34,-34,y,count,declaration,limits(WORK,64,100000)));
        for(int cutoff:new int[]{1,sites.get()/2,sites.get()-1}) {
            var calls=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->calls.incrementAndGet()>=cutoff,
                    ()->CausalNativeRepresentation.compileWindow(p,-34,-34,y,count,declaration,limits(WORK,64,100000))));
        }
        check(CausalNativeRepresentation.compileWindow(p,-34,-34,y,count,declaration,limits(WORK,64,100000)).plan().isPresent(),"clean retry after cancellation retains no spending/scratch");
    }
    private static void codec() {
        for(var d:List.of(NONE,UNSORTED)) {
            byte[] encoded=CausalNativeRepresentation.encodeDeclaration(d);check(CausalNativeRepresentation.decodeDeclaration(encoded).equals(d),"exact explicit model/appearance declaration codec");
            check(Arrays.equals(encoded,CausalNativeRepresentation.encodeDeclaration(CausalNativeRepresentation.decodeDeclaration(encoded))),"canonical byte roundtrip");
            for(int i=0;i<encoded.length;i++){byte[] truncated=Arrays.copyOf(encoded,i);rejects(IllegalArgumentException.class,()->CausalNativeRepresentation.decodeDeclaration(truncated));}
            byte[] extra=Arrays.copyOf(encoded,encoded.length+1);rejects(IllegalArgumentException.class,()->CausalNativeRepresentation.decodeDeclaration(extra));
        }
        rejects(IllegalArgumentException.class,()->new CausalNativeRepresentation.Declaration("unknown",UNSORTED.sediment()));
        rejects(IllegalArgumentException.class,()->CausalNativeRepresentation.SedimentDeclaration.unsortedProxy("", "minecraft:gravel"));
        rejects(IllegalArgumentException.class,()->CausalNativeRepresentation.SedimentDeclaration.unsortedProxy("bad","minecraft:water"));
        rejects(IllegalArgumentException.class,()->new CausalNativeRepresentation.SedimentDeclaration(CausalNativeRepresentation.SedimentMode.ABSENT,"hidden", "minecraft:gravel"));
    }
    private static void owner(Object value,Set<Object> seen)throws Exception {
        if(value==null||!seen.add(value))return;
        check(!(value instanceof CausalJointCapabilityCompiler.Program)&&!(value instanceof SparseLandscapeEvolution.Result)&&!(value instanceof SparseLandscapeEvolution.Mesh)
                &&!(value instanceof NaturalJointGeologicalSupport.Prepared)&&!(value instanceof NaturalJointGeologicalSupport.Executed)
                &&!(value instanceof CausalJointGeologicalCompiler.Exterior)&&!(value instanceof SparseConservativeStockOwnership.Session),"completed representation retains no program/solver/callback/mutable stock owner");
        if(value instanceof Map<?,?> map){for(var e:map.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        if(value instanceof Iterable<?> values){for(var v:values)owner(v,seen);return;}
        if(value instanceof Optional<?> v){if(v.isPresent())owner(v.orElseThrow(),seen);return;}
        if(value.getClass().isEnum()||!value.getClass().getName().startsWith("com.geolab."))return;
        for(var field:value.getClass().getDeclaredFields())if(!Modifier.isStatic(field.getModifiers())&&!field.getType().isPrimitive()){field.setAccessible(true);owner(field.get(value),seen);}
    }
    private static ExactRational q(long n){return new ExactRational(BigInteger.valueOf(n),BigInteger.ONE);}
    private record F(BigInteger n,BigInteger d) implements Comparable<F> {
        static final F ZERO=new F(BigInteger.ZERO,BigInteger.ONE),ONE=new F(BigInteger.ONE,BigInteger.ONE);
        F {var gcd=n.gcd(d);n=n.divide(gcd);d=d.divide(gcd);if(d.signum()<0){n=n.negate();d=d.negate();}}
        static F of(ExactRational q){return new F(q.numerator(),q.denominator());}
        static F of(double v){var decimal=new BigDecimal(v);var scale=decimal.scale();return scale>=0?new F(decimal.unscaledValue(),BigInteger.TEN.pow(scale)):new F(decimal.unscaledValue().multiply(BigInteger.TEN.pow(-scale)),BigInteger.ONE);}
        F add(F b){return new F(n.multiply(b.d).add(b.n.multiply(d)),d.multiply(b.d));}F sub(F b){return add(new F(b.n.negate(),b.d));}
        F mul(F b){return new F(n.multiply(b.n),d.multiply(b.d));}F div(F b){return new F(n.multiply(b.d),d.multiply(b.n));}
        public int compareTo(F b){return n.multiply(b.d).compareTo(b.n.multiply(d));}
    }
    private static void check(boolean okay,String reason){checks++;if(!okay)throw new AssertionError(reason);}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable e){if(type.isInstance(e)){checks++;return;}throw e;}throw new AssertionError("Expected "+type);}
}
