package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Accepted stock tracing without compulsory absolute-double height projection. */
public final class CausalSedimentStockTraceTest {
    private static long checks;
    private static final SparseSedimentStratigraphy.Limits STOCK = new SparseSedimentStratigraphy.Limits(1000,100000,4000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.Limits SPATIAL = new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.QueryLimits QUERY = new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY = new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,8192);
    private static final SparseFinalHydrology.Limits WATER = new SparseFinalHydrology.Limits(1000,4000,4_000_000,96,1e-10,1800);
    private static final AtomicInteger EXTERIOR_CALLS = new AtomicInteger();
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "stock-trace-finite-prescribed-history-wall-v1"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            EXTERIOR_CALLS.incrementAndGet();
            return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite laboratory, not natural closure");
        }
    };
    private record Witness(String node, SparseSedimentStratigraphy.StockLayer layer, double low, double thickness) { }
    private record Observation(NaturalSparseParentPlan.Result parent, SparseSedimentStratigraphy.StockOutcome stocks,
                               SparseSpatialSedimentStratigraphy.Outcome<SparseSpatialSedimentStratigraphy.Program> spatial,
                               Witness witness, SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice slice) { }
    public static void main(String[] args) throws Exception {
        if(args.length==2) {
            var path=Path.of(args[1]);var qa=Path.of(args[1]+".qa.txt");var pid=Path.of(args[1]+".pid");
            if(args[0].equals("write")) {
                var encoded=CausalRockManifestArchive.write(inputs());Files.createDirectories(path.getParent());Files.write(path,encoded);
                Files.writeString(qa,archiveSnapshot(CausalRockManifestArchive.read(encoded)),StandardCharsets.UTF_8);
                Files.writeString(pid,Long.toString(ProcessHandle.current().pid()),StandardCharsets.UTF_8);
            }
            else if(args[0].equals("read")) {
                int calls=EXTERIOR_CALLS.get();var decoded=CausalRockManifestArchive.read(Files.readAllBytes(path));
                check(EXTERIOR_CALLS.get()==calls,"decoding FORMAT5 executes no exterior or solver");
                check(Long.parseLong(Files.readString(pid,StandardCharsets.UTF_8))!=ProcessHandle.current().pid(),"separate reader JVM");
                check(Files.readString(qa,StandardCharsets.UTF_8).equals(archiveSnapshot(decoded)),"FORMAT5 reconstructs actual stock/layer/source/phase enclosure records in a separate JVM");
            }
            else throw new IllegalArgumentException("write or read required");
            System.out.println("SEDIMENT_STOCK_TRACE_CROSS_JVM_OK mode="+args[0]+" format5=true sub_ulp_sources=true actual_moment_joint_cells=true exact_occupancy_alignment=true local_aligned=2 local_mismatch=4 reduced_arithmetic_parity=true continuous_source_partitions=3 partitioned_joint_receipts=true whole_support_stock_projection=true stock_conservation_refused=true explicit_conservative_reconstruction=true conservative_saved_selection=false live_exterior_required=true world_reopen=false saved_activation=false publication=false"); return;
        }
        var o=observe(); var parent=o.parent(); var stock=o.stocks().requireComplete(); var spatial=o.spatial().requireComplete();
        var old=SparseSedimentStratigraphy.compile(parent.evolution(),parent.plan(),STOCK);
        check(old.program().isEmpty()&&old.reason().equals("HEIGHT_UNRESOLVED"),"legacy projection continues to reject same accepted positive stock");
        check(old.detail().contains("node="+o.witness().node()),"new trace reaches the actual legacy blocker node");
        check(spatial.executor().equals(SparseSpatialSedimentStratigraphy.STOCK_EXECUTOR)
                &&spatial.nodalFingerprint().equals(stock.fingerprint()),"explicit independent stock-based spatial executor binds selected trace");
        check(!stock.absoluteHeightProjectionResolved()&&!stock.publicationAuthorized()&&!spatial.publicationAuthorized(),"no point contact or native authority manufactured");
        check(!stock.columns().get(o.witness().node()).layers().isEmpty(),"thin layer remains owned in immutable trace");
        droppedLayerNegativeControl(o);
        double total=0,mass=0; int layers=0;
        for(var c:stock.columns().values()) {
            double node=0;
            for(var l:c.layers()) {
                layers++; check(!l.components().isEmpty(),"positive arrival has retained source components");
                for(var s:l.components()) {
                    check(s.solidM3()>0&&s.massKg()>0&&Double.isFinite(s.solidM3())&&Double.isFinite(s.massKg()),"no positive component dropped or replaced by empty geometry");
                    check(s.massKg()==s.solidM3()*s.sourceRock().properties().grainDensityKgM3(),"source-specific density remains independent");
                    node+=s.solidM3(); total+=s.solidM3(); mass+=s.massKg();
                }
            }
            close(node,parent.evolution().sedimentSolidCubicMetres(c.nodeId()),"node stock equals accepted execution within executed tolerance");
        }
        close(total,stock.ledger().sedimentSolidM3(),"retained layers cover sediment solid ledger");
        close(mass,stock.ledger().sedimentMassKg(),"retained layers cover independent source mass ledger");
        check(stock.columns().values().stream().flatMap(c->c.layers().stream()).flatMap(l->l.components().stream())
                .map(c->c.sourceRock().properties().grainDensityKgM3()).distinct().count()>1,"actual three-epoch mixed-density history, not easier single-epoch replacement");
        budgets(o); cancellation(parent); parity(); component(); archive(); traceCost();
        var other=CausalRockEvolutionCompiler.prepare(CausalSpatialStratigraphyTest.fixture(),LAB).parent();
        check(SparseSpatialSedimentStratigraphy.compileStocks(other,stock,SPATIAL).reason().equals("FOREIGN_OR_INCOMPLETE"),"foreign physical execution cannot borrow stock chronology");
        check(snapshot(observe()).equals(snapshot(o)),"repeated rebuild preserves exact accepted stock and certified observer records");
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(3)) {
            var jobs=new ArrayList<java.util.concurrent.Callable<String>>();
            for(int i=0;i<6;i++)jobs.add(()->SparseSedimentStratigraphy.compileStocks(parent.evolution(),parent.plan(),STOCK).requireComplete().fingerprint());
            for(var future:pool.invokeAll(jobs))check(future.get().equals(stock.fingerprint()),"no mutable stock scratch shared across callers");
        }
        System.out.println("CAUSAL_SEDIMENT_STOCK_TRACE_OK checks="+checks+" layers="+layers+" legacy_refusal="+old.reason()
                +" stock_work="+o.stocks().workConsumed()+" spatial_work="+o.spatial().workConsumed()
                +" actual_three_epoch_mixed_density=true sub_ulp_stock_retained=true certified_source_integrals=true discarded_layers=false widened_layers=false native=false saved_activation=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    static CausalRockEvolutionCompiler.Declaration declaration() {
        var d=CausalSpatialStratigraphyTest.fixture(); var declaration=d.geology().declaration(); var h=declaration.history(); var old=h.intrusions().getFirst();
        var r=old.rock(); var p=r.properties();
        var rock=new GeologicalMaterial(r.unitId(),r.lithology(),r.origin(),new GeologicalMaterial.Properties(2700,p.porosity(),p.conductivityMPerS(),p.resistance(),p.jointDensity(),p.calibration()),r.structure(),r.alteration());
        var intrusion=new GeologicalHistory.Intrusion(old.id(),old.body(),old.supply(),old.accommodation(),old.cooling(),old.emplacementOrder(),old.coolingOrder(),rock);
        var history=new GeologicalHistory(h.parent(),h.layers(),List.of(intrusion),h.paleoSurfaceY(),h.frame(),List.of(),List.of());
        var s=declaration.stripping(); var geology=CausalDryCompiler.compile(new CausalDryCompiler.Declaration(declaration.seed(),declaration.epoch(),history,
                declaration.historicalSupport(),declaration.outputDomain(),new CausalDryCompiler.Stripping(s.id(),s.order(),.099875,s.years(),s.receiverId(),s.receiverCapacityKg()),declaration.requiredCapabilities()));
        return new CausalRockEvolutionCompiler.Declaration(geology,d.epoch(),d.approvalEpoch(),d.output(),d.minimumSourcedY(),
                new CausalRockEvolutionCompiler.Forcing(.25,.8,.35,new SparseLandscapeEvolution.Parameters(0,1000,.1,0)),
                d.evolution(),d.parentLimits(),d.maximumSegments(),d.particleLimits(),d.maximumCombinedWork());
    }
    private static Observation observe() {
        var parent=CausalRockEvolutionCompiler.prepare(declaration(),LAB).parent();
        check(parent.status()==NaturalSparseParentPlan.Status.COMPLETE,"accepted sourced physical execution completed before new stock route");
        var stocks=SparseSedimentStratigraphy.compileStocks(parent.evolution(),parent.plan(),STOCK);var program=stocks.requireComplete(); Witness witness=null;
        for(var c:program.columns().values()) {
            double low=c.bedrockY();
            for(var l:c.layers()) {
                double solid=0;for(var s:l.components())solid+=s.solidM3(); double thickness=solid/(c.areaSquareMetres()*(1-c.porosity()));
                if(thickness>0&&low+thickness==low) {witness=new Witness(c.nodeId(),l,low,thickness);break;}
                low+=thickness;
            }
            if(witness!=null)break;
        }
        check(witness!=null,"actual retained positive layer cannot be represented as an absolute-double contact");
        var spatial=SparseSpatialSedimentStratigraphy.compileStocks(parent,program,SPATIAL);var s=spatial.requireComplete();
        var node=parent.evolution().node(witness.node());
        double x=node.xMetres(),z=node.zMetres();
        var slice=s.certifiedFootprintSlice(x,z,x+1,z+1,-10000,10000,QUERY,POLICY).requireComplete();
        var w=witness;
        var integrated=slice.layers().stream().filter(l->l.event().epoch().equals(w.layer().arrival().epoch())
                &&l.event().step()==w.layer().arrival().step()&&l.event().kind()==w.layer().arrival().kind()).findFirst().orElseThrow();
        check(integrated.bulkM3().lower()>0,"exact geometry retains positive sub-ULP event volume rather than a zero-width contact");
        for(var source:w.layer().components()) {
            var actual=integrated.sources().stream().filter(c->c.id().equals(source.id())).findFirst().orElseThrow();
            check(actual.solidM3().lower()>0&&actual.massKg().lower()>0,"original thin-event source solid and independent mass reach certified spatial integral");
        }
        System.out.println("STOCK_TRACE_SUB_ULP_WITNESS node="+w.node()+" transfer="+w.layer().arrival().transferIndex()+" thickness="+Double.toHexString(w.thickness())
                +" low="+Double.toHexString(w.low())+" ulp="+Double.toHexString(Math.ulp(w.low()))+" event_bulk="+integrated.bulkM3()+" actual_accepted_history=true");
        return new Observation(parent,stocks,spatial,witness,slice);
    }
    private static String snapshot(Observation o) {
        var s=o.stocks().requireComplete(); return SparseSedimentStratigraphy.STOCK_EXECUTOR+"\n"+s.fingerprint()+"\n"+s.columns()+"\n"+s.mobileByNode()+"\n"+s.exportsByPort()
                +"\n"+s.ledger()+"\n"+s.sourceInventoryEvidence()+"\n"+o.spatial().requireComplete().fingerprint()+"\n"+o.slice()+"\n";
    }
    /** Test-only malformed spatial program: removing one retained tiny nodal
     * event must change the exact integral, even when neighboring nodes carry it. */
    private static void droppedLayerNegativeControl(Observation o) throws Exception {
        var original=o.spatial().requireComplete();var w=o.witness();
        var columnsField=original.getClass().getDeclaredField("columns");columnsField.setAccessible(true);
        var columns=new TreeMap<String,Object>();
        ((Map<?,?>)columnsField.get(original)).forEach((id,column)->columns.put((String)id,column));
        var column=columns.get(w.node());var layersField=column.getClass().getDeclaredField("layers");layersField.setAccessible(true);
        var layers=new ArrayList<>((List<?>)layersField.get(column));boolean removed=false;
        for(int i=0;i<layers.size();i++) {
            var f=layers.get(i).getClass().getDeclaredField("event");f.setAccessible(true);
            var e=(SparseSpatialSedimentStratigraphy.Event)f.get(layers.get(i));
            if(e.epoch().equals(w.layer().arrival().epoch())&&e.step()==w.layer().arrival().step()&&e.kind()==w.layer().arrival().kind()) {layers.remove(i);removed=true;break;}
        }
        check(removed,"malformed negative removes exactly the positive sub-ULP nodal event");
        var c=o.stocks().requireComplete().columns().get(w.node());
        var ctor=column.getClass().getDeclaredConstructor(double.class,double.class,List.class);ctor.setAccessible(true);
        columns.put(w.node(),ctor.newInstance(c.areaSquareMetres(),c.bedrockY(),layers));
        var programCtor=original.getClass().getDeclaredConstructor(SparseHistoryReconstruction.FrozenField.class,String.class,Map.class,double.class,String.class);programCtor.setAccessible(true);
        var malformed=(SparseSpatialSedimentStratigraphy.Program)programCtor.newInstance(o.parent().reconstruction().finalField(),"test-only/dropped-tiny-event",columns,
                o.parent().plan().limits().relativeBalanceTolerance(),SparseSpatialSedimentStratigraphy.STOCK_EXECUTOR);
        var node=o.parent().evolution().node(w.node());double x=node.xMetres(),z=node.zMetres();
        var wrong=malformed.certifiedFootprintSlice(x,z,x+1,z+1,-10000,10000,QUERY,POLICY).requireComplete();
        var expected=o.slice().layers().stream().filter(l->same(l.event(),w.layer().arrival())).findFirst().orElseThrow();
        var dropped=wrong.layers().stream().filter(l->same(l.event(),w.layer().arrival())).findFirst().orElseThrow();
        check(expected.bulkM3().lower()>dropped.bulkM3().upper(),"certified event bulk excludes counterfactual discarded tiny-layer volume, not merely positive neighboring stock");
        int distinguished=0;
        for(var e:expected.sources()) {
            var d=dropped.sources().stream().filter(s->s.id().equals(e.id())).findFirst().orElseThrow();
            if(e.solidM3().lower()>d.solidM3().upper()&&e.massKg().lower()>d.massKg().upper())distinguished++;
        }
        check(distinguished>0,"independent source solid AND mass exclude dropped-tiny-layer control");
        System.out.println("STOCK_TRACE_DROPPED_LAYER_NEGATIVE_OK correct_event_bulk="+expected.bulkM3()+" dropped_event_bulk="+dropped.bulkM3()+" distinguished_sources="+distinguished+" test_only_malformed_program=true publication=false");
    }
    private static boolean same(SparseSpatialSedimentStratigraphy.Event e,SparseSedimentStratigraphy.Arrival a) {
        return e.epoch().equals(a.epoch())&&e.step()==a.step()&&e.kind()==a.kind();
    }
    private static void budgets(Observation o) {
        var p=o.parent();long work=o.stocks().workConsumed();var s=o.stocks().requireComplete();
        check(SparseSedimentStratigraphy.compileStocks(p.evolution(),p.plan(),new SparseSedimentStratigraphy.Limits(1000,100000,4000,work)).requireComplete().fingerprint().equals(s.fingerprint()),"thin trace exact total allowance");
        var shortStock=SparseSedimentStratigraphy.compileStocks(p.evolution(),p.plan(),new SparseSedimentStratigraphy.Limits(1000,100000,4000,work-1));
        check(shortStock.program().isEmpty()&&shortStock.reason().equals("WORK_EXHAUSTED"),"late trace identity failure exposes no partial layers");
        work=o.spatial().workConsumed();
        check(SparseSpatialSedimentStratigraphy.compileStocks(p,s,new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,work)).requireComplete().fingerprint().equals(o.spatial().requireComplete().fingerprint()),"spatial stock exact work allowance");
        var shortSpatial=SparseSpatialSedimentStratigraphy.compileStocks(p,s,new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,work-1));
        check(shortSpatial.value().isEmpty()&&shortSpatial.reason().equals("WORK_EXHAUSTED"),"late spatial stock freeze failure exposes no prefix");
        for(var limit:List.of(new SparseSpatialSedimentStratigraphy.Limits(1,10000,200000,4_000_000),
                new SparseSpatialSedimentStratigraphy.Limits(1000,1,200000,4_000_000),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,1,4_000_000))) {
            var failed=SparseSpatialSedimentStratigraphy.compileStocks(p,s,limit);check(failed.value().isEmpty()&&failed.reason().equals("STRUCTURE_LIMIT"),"spatial stock ownership bounded");
        }
    }
    private static void cancellation(NaturalSparseParentPlan.Result p) {
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},()->SparseSedimentStratigraphy.compileStocks(p.evolution(),p.plan(),STOCK));
        for(int at:new int[]{1,sites.get()/2,sites.get()-2}) {
            var calls=new AtomicInteger();boolean cancelled=false;
            try {PlanningCancellation.run(()->calls.incrementAndGet()>=at,()->SparseSedimentStratigraphy.compileStocks(p.evolution(),p.plan(),STOCK));}
            catch(PlanningCancellation.Cancelled expected){cancelled=true;}
            check(cancelled,"thin-stock replay/freeze/identity cancellation propagates");
        }
    }
    private static void parity() {
        var p=CausalRockEvolutionCompiler.prepare(CausalSpatialStratigraphyTest.fixture(),LAB).parent();
        var projected=SparseSedimentStratigraphy.compile(p.evolution(),p.plan(),STOCK).requireComplete();
        var stocks=SparseSedimentStratigraphy.compileStocks(p.evolution(),p.plan(),STOCK).requireComplete();
        var legacy=SparseSpatialSedimentStratigraphy.compile(p,projected,SPATIAL).requireComplete();
        var candidate=SparseSpatialSedimentStratigraphy.compileStocks(p,stocks,SPATIAL).requireComplete();
        check(!candidate.fingerprint().equals(legacy.fingerprint())&&candidate.executor().equals(SparseSpatialSedimentStratigraphy.STOCK_EXECUTOR),"explicit new spatial executor identity, not silent legacy fallback");
        for(double[] rect:new double[][]{{-16,-16,-15,-15},{-48,-48,16,16},{0,0,1,1}}) {
            var a=legacy.inventory(rect[0],rect[1],rect[2],rect[3],QUERY).requireComplete();var b=candidate.inventory(rect[0],rect[1],rect[2],rect[3],QUERY).requireComplete();
            check(a.layers().equals(b.layers())&&a.bulkM3()==b.bulkM3()&&a.solidM3()==b.solidM3()&&a.massKg()==b.massKg(),"same original-PL source inventories where old projection succeeds");
            for(double[] slab:new double[][]{{-10000,10000},{1600,1601},{2000,2001}}) {
                var ao=legacy.certifiedFootprintSlice(rect[0],rect[1],rect[2],rect[3],slab[0],slab[1],QUERY,POLICY);
                var bo=candidate.certifiedFootprintSlice(rect[0],rect[1],rect[2],rect[3],slab[0],slab[1],QUERY,POLICY);
                check(ao.reason().equals(bo.reason())&&ao.workConsumed()==bo.workConsumed(),"same bounded observer refusals/work");
                if(ao.value().isPresent()) {
                    var x=ao.requireComplete();var y=bo.requireComplete();
                    check(x.layers().equals(y.layers())&&x.bulkM3().equals(y.bulkM3())&&x.solidM3().equals(y.solidM3())&&x.massKg().equals(y.massKg()),"exact certified per-event/source interval parity, not point or stock approximation");
                }
            }
        }
    }
    private static void component() {
        var d=declaration();var manifest=CausalRockComponentCompiler.Manifest.from(d,Optional.of(WATER));
        var prepared=CausalRockComponentCompiler.prepareSpatialStock(manifest,d.output(),LAB,STOCK,SPATIAL);
        var outcome=CausalRockComponentCompiler.finish(prepared,List.of());var p=outcome.requireComplete();
        check(p.recipe().algorithmVersion().equals(CausalRockComponentCompiler.SPATIAL_STOCK_MODEL)
                &&p.recipe().modules().get("sediment-stock-trace").equals(SparseSedimentStratigraphy.STOCK_EXECUTOR)
                &&!p.recipe().modules().containsKey("nodal-sediment-stratigraphy"),"selected component never claims unexecuted nodal-height projection");
        check(p.sedimentStratigraphy().isEmpty()&&p.sedimentStocks().isPresent()&&p.finalWater().isPresent(),"same component joins accepted stock, spatial wedges, intact rock and optional water");
        check(!p.publicationAuthorized()&&!p.nativeBlockQuantizationPerformed(),"selected stock component is not native publication");
        var original=CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSpatialStratified(manifest,d.output(),LAB,STOCK,SPATIAL),List.of());
        check(original.program().isEmpty()&&original.reason().equals("ROCK_STRATIGRAPHY_HEIGHT_UNRESOLVED"),"old selected spatial component still refuses, no hidden stock fallback");
        var spatial=p.spatialSedimentStratigraphy().orElseThrow();int found=0;var refusals=new TreeMap<String,Integer>();
        var limits=new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,4_000_000);
        outer:for(int z=-48;z<16;z++)for(int x=-48;x<16;x++) {
            var inv=spatial.inventory(x,z,x+1,z+1,QUERY).requireComplete();if(inv.solidM3()==0)continue;
            int y=(int)Math.floor(p.sample(x+.5,z+.5).terrain().bedrockYMetres());
            for(int h=y-1;h<=y+2;h++) {
                var query=p.spatialJointCells(x,z,List.of(2000,h),limits);
                if(query.batch().isEmpty()) {refusals.merge(query.reason(),1,Integer::sum);continue;}
                var cell=query.requireComplete().cells().get(1);
                if(cell.sediment().solidM3().upper()==0)continue;
                var independent=spatial.certifiedFootprintSlice(x,z,x+1,z+1,h,h+1,QUERY,POLICY).requireComplete();
                check(cell.sediment().equals(independent),"selected three-epoch stock history reaches actual independent per-cell source integral");
                check(!cell.publicationAuthorized()&&!cell.nativeSourceAllocationsKnown(),"joined sources retain mixed native allocation obligations");
                found++;if(found==3)break outer;
            }
        }
        check(found>0,"three-epoch stock component yields positive joint source cells; refusals="+refusals);
        var modules=new TreeMap<>(prepared.recipe().modules());modules.remove("sediment-stock-trace");
        var forged=com.geolab.worldgen.contract.ResolvedRecipe.resolve(prepared.recipe().scope(),prepared.recipe().seed(),prepared.recipe().algorithmVersion(),
                prepared.recipe().legacyProfile(),modules,prepared.recipe().options());
        boolean refused=false;try{CausalRockEvolutionCompiler.prepareShared(d,LAB,forged,Optional.of(STOCK));}catch(IllegalArgumentException expected){refused=true;}
        check(refused,"stock recipe without its actual executor is rejected before preparation");
        for(long budget:new long[]{outcome.workConsumed(),outcome.workConsumed()-1}) {
            var bounded=new CausalRockComponentCompiler.Manifest(manifest.geology(),manifest.epoch(),manifest.approvalEpoch(),manifest.minimumSourcedY(),manifest.forcing(),
                    manifest.evolution(),manifest.parentLimits(),manifest.maximumSegments(),manifest.particleLimits(),manifest.finalWater(),budget);
            var result=CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSpatialStock(bounded,d.output(),LAB,STOCK,SPATIAL),List.of());
            check(result.workConsumed()<=budget,"stock/rock/water/spatial share one total allowance");
            check(result.complete()==(budget==outcome.workConsumed()),"exact vs one-short entire selected component allowance; reason="+result.reason());
        }
        System.out.println("CAUSAL_STOCK_COMPONENT_OK positive_joint_cells="+found+" bounded_refusals="+refusals+" combined_work="+outcome.workConsumed()+" nodal_projection_executed=false old_recipe_unchanged=true publication=false");
    }
    private static CausalRockManifestArchive.Inputs inputs() {
        return CausalRockManifestArchive.Inputs.spatialStock(CausalRockComponentCompiler.Manifest.from(declaration(),Optional.of(WATER)),STOCK,SPATIAL);
    }
    private static String archiveSnapshot(CausalRockManifestArchive.Inputs inputs) {
        var prepared=inputs.prepare(new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(-48,-48,64,64),LAB);
        var p=CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete();var s=p.sedimentStocks().orElseThrow();
        check(p.sedimentStratigraphy().isEmpty()&&p.recipe().algorithmVersion().equals(CausalRockComponentCompiler.SPATIAL_STOCK_MODEL),"saved inputs select stock executor, never optional absolute projection");
        var out=new StringBuilder().append(p.fingerprint()).append('\n').append(p.recipe().fingerprint()).append('\n')
                .append(s.fingerprint()).append('\n').append(s.columns()).append('\n').append(s.mobileByNode()).append('\n').append(s.exportsByPort())
                .append('\n').append(s.ledger()).append('\n').append(s.sourceInventoryEvidence()).append('\n').append(p.finalWater().orElseThrow().fingerprint()).append('\n');
        var spatial=p.spatialSedimentStratigraphy().orElseThrow();out.append(spatial.fingerprint()).append('\n');
        var projection=p.sedimentStockProjection(CausalSedimentStockProjectionTest.limits(4_000_000)).requireComplete();
        check(!projection.nodeSources().isEmpty()&&!projection.exactNodeStocksPreserved()&&!projection.exactEventSourceStocksPreserved(),"FORMAT5 reconstructs actual positive nonconservative full-support projection");
        var conservation=p.conservedSedimentStockProjection(CausalSedimentStockProjectionTest.limits(4_000_000));
        check(conservation.conserved().isEmpty()&&conservation.reason().equals("NONCONSERVATIVE_STOCK_PROJECTION"),"FORMAT5 rebuild cannot upgrade signed projection surplus to stock authority");
        out.append("stock-projection:").append(CausalSedimentStockProjectionTest.snapshot(projection)).append('\n')
                .append("stock-conservation:").append(conservation.reason()).append(':').append(conservation.workConsumed()).append('\n');
        var conservative=p.conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(4_000_000)).requireComplete();
        check(conservative.wholeSupportStockConserved()&&!conservative.historicalPhaseGeometryReused()&&!conservative.publicationAuthorized(),"FORMAT5 inputs explicitly reconstruct distinct conservative model, not saved executor dispatch");
        out.append("explicit-conservative:").append(CausalConservativeSedimentTest.snapshot(conservative)).append('\n');
        for(int[] xz:new int[][]{{-46,-48},{-45,-48},{-33,-48}}) {
            var slice=conservative.slice(xz[0],xz[1],xz[0]+1d,xz[1]+1d,1570,1580,QUERY,POLICY).requireComplete();
            check(!slice.bulkM3().isZero(),"FORMAT5 explicit reconstruction retains positive partial-height material");
            out.append("conservative-slab:").append(slice).append('\n');
            var footprint=conservative.prepareFootprint(xz[0],xz[1],xz[0]+1d,xz[1]+1d,QUERY,POLICY).requireComplete();
            var joint=footprint.measureSlabs(List.of(new SparseConservativeSedimentStratigraphy.Slab(1570,1580),
                    new SparseConservativeSedimentStratigraphy.Slab(1573,1574),new SparseConservativeSedimentStratigraphy.Slab(2000,2001)),3,4_000_000).requireComplete();
            check(!joint.getFirst().waterAirClassificationProved()&&joint.getFirst().sediment().bulkM3().equals(slice.bulkM3()),"FORMAT5 explicit shared exact contacts do not inherit saved old-water authority");
            out.append("explicit-conservative-footprint:").append(footprint.fingerprint()).append(':').append(joint).append('\n');
        }
        var thin=s.columns().get("global/centre/-2/-4");var n=prepared.parent().evolution().node(thin.nodeId());
        out.append(spatial.certifiedFootprintSlice(n.xMetres(),n.zMetres(),n.xMetres()+1,n.zMetres()+1,-10000,10000,QUERY,POLICY).requireComplete()).append('\n');
        var limits=new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,4_000_000);int found=0;
        outer:for(int z=-48;z<16;z++)for(int x=-48;x<16;x++) {
            if(spatial.inventory(x,z,x+1,z+1,QUERY).requireComplete().solidM3()==0)continue;
            int y=(int)Math.floor(p.sample(x+.5,z+.5).terrain().bedrockYMetres());
            for(int h=y-1;h<=y+2;h++) {
                var query=p.spatialJointCells(x,z,List.of(h),limits);if(query.batch().isEmpty())continue;
                var cell=query.requireComplete().cells().getFirst();if(cell.sediment().solidM3().upper()==0)continue;
                out.append(x).append('/').append(h).append('/').append(z).append(':').append(query.requireComplete().jointPlanFingerprint())
                        .append(':').append(cell.phases()).append(':').append(cell.sediment()).append(':').append(cell.materialResolution())
                        .append(':').append(new TreeSet<>(cell.unresolvedObligations())).append('\n');
                var moment=p.spatialJointCellsMoments(x,z,List.of(h),limits).requireComplete();var momentCell=moment.cells().getFirst();
                check(CausalSpatialJointColumnQueryTest.snapshot(p.spatialJointCellsPreparedMoments(x,z,List.of(h),limits).requireComplete()).equals(CausalSpatialJointColumnQueryTest.snapshot(moment)),"restart snapshot's same original positive moment cell exactly survives horizontal basis reuse");
                CausalSpatialSourceMomentTest.compare(cell.sediment(),momentCell.sediment());
                check(momentCell.phases().equals(cell.phases())&&momentCell.geometryResidual().equals(cell.geometryResidual())
                        &&momentCell.unresolvedObligations().equals(cell.unresolvedObligations()),"archive moment query preserves raw phase/residual/native obligations");
                out.append("moments:").append(moment.observerFingerprint()).append(':').append(momentCell.phases()).append(':').append(momentCell.sediment())
                        .append(':').append(momentCell.geometryResidual()).append(':').append(new TreeSet<>(momentCell.unresolvedObligations())).append('\n');
                if(++found==3)break outer;
            }
        }
        check(found==3,"FORMAT5 snapshot includes three actual positive joined-cell source records");
        int locallyAligned=0;
        for(int[] cell:new int[][]{{-46,1576,-48},{-46,1577,-48},{-45,1575,-48},{-45,1576,-48},{-45,1577,-48},{-33,1572,-48}}) {
            var batch=p.exactSpatialJointCellsAlignedSources(cell[0],cell[2],List.of(2000,cell[1],cell[1]),limits).requireComplete();
            var reduced=p.exactSpatialJointCellsReducedAlignedSources(cell[0],cell[2],List.of(2000,cell[1],cell[1]),limits).requireComplete();
            check(CausalExactSpatialJointColumnQueryTest.snapshot(batch).equals(CausalExactSpatialJointColumnQueryTest.snapshot(reduced)),"FORMAT5 rebuilt reduced arithmetic preserves complete joint records and observer identity");
            for(int i=0;i<batch.cells().size();i++) {
                var a=batch.cells().get(i).sourceOccupancyAlignment().orElseThrow();var b=reduced.cells().get(i).sourceOccupancyAlignment().orElseThrow();
                check(a.model().equals(b.model())&&a.phaseOnlyM3().equals(b.phaseOnlyM3())&&a.sourceOnlyM3().equals(b.sourceOnlyM3())
                        &&a.pointwiseSedimentOccupancyAligned()==b.pointwiseSedimentOccupancyAligned(),"FORMAT5 rebuilt directional occupancy certificate exactly unchanged");
            }
            var observed=batch.cells().get(1);var alignment=observed.sourceOccupancyAlignment().orElseThrow();
            check(!observed.sediment().bulkM3().isZero(),"FORMAT5 alignment reconstruction retains positive source geometry");
            if(alignment.pointwiseSedimentOccupancyAligned())locallyAligned++;
            out.append("occupancy:").append(cell[0]).append('/').append(cell[1]).append('/').append(cell[2])
                    .append(':').append(batch.observerFingerprint()).append(':').append(observed.phases()).append(':').append(observed.sediment())
                    .append(':').append(observed.geometryResidual()).append(':').append(alignment.model())
                    .append(':').append(alignment.phaseOnlyM3()).append(':').append(alignment.sourceOnlyM3())
                    .append(':').append(alignment.pointwiseSedimentOccupancyAligned()).append(':').append(observed.unresolvedObligations()).append('\n');
        }
        check(locallyAligned==2,"FORMAT5 rebuild independently proves two local alignments and preserves four actual mismatches");
        var partitionLimits=new SparseSedimentSourcePartition.Limits(16,200000,QUERY);int partitions=0,mixedPartitions=0;
        for(int[] xz:new int[][]{{-46,-48},{-45,-48},{-33,-48}}) {
            var partition=p.partitionSedimentSources(xz[0],xz[1],1570,10,partitionLimits,POLICY).requireComplete();
            check(!partition.parent().bulkM3().isZero()&&partition.continuousSourcePartitionProved()
                    &&!partition.globalStockSpent()&&!partition.nativeQuantizationPerformed()&&!partition.publicationAuthorized(),"FORMAT5 partition retains positive history and continuous-only authority");
            var direct=SparseSedimentSourcePartition.compile(spatial,xz[0],xz[1],xz[0]+1d,xz[1]+1d,1570,10,partitionLimits,POLICY).requireComplete();
            check(CausalSedimentSourcePartitionTest.snapshot(partition).equals(CausalSedimentSourcePartitionTest.snapshot(direct)),"FORMAT5 component partition exactly matches direct source route");
            if(partition.sources().stream().filter(sv->!sv.solidM3().parent().upper().isZero())
                    .map(sv->sv.sourceRock().properties().grainDensityKgM3()).distinct().count()>1)mixedPartitions++;
            out.append(xz[0]).append('/').append(xz[1]).append(':').append(CausalSedimentSourcePartitionTest.snapshot(partition)).append('\n');partitions++;
            var allocated=p.partitionedSpatialJointCells(xz[0],xz[1],1570,10,limits).requireComplete();
            CausalSedimentSourcePartitionTest.validateJoint(p,xz[0],xz[1],allocated);
            out.append(CausalSedimentSourcePartitionTest.jointSnapshot(allocated)).append('\n');
        }
        check(partitions==3&&mixedPartitions>0,"FORMAT5 rebuild includes complete nonempty mixed-density source partitions");
        return out.toString();
    }
    private static void archive() {
        var input=inputs();int calls=EXTERIOR_CALLS.get();var encoded=CausalRockManifestArchive.write(input);var decoded=CausalRockManifestArchive.read(encoded);
        check(EXTERIOR_CALLS.get()==calls,"input encode/decode has no hidden scientific execution");
        check(ByteBuffer.wrap(encoded).getInt(4)==CausalRockManifestArchive.SPATIAL_STOCK_FORMAT&&decoded.stockTrace(),"FORMAT5 records explicit new source executor choice");
        check(Arrays.equals(encoded,CausalRockManifestArchive.write(decoded)),"canonical FORMAT5 roundtrip");
        check(archiveSnapshot(input).equals(archiveSnapshot(decoded)),"same-JVM archive rebuild matches actual source and phase facts");
        var wrong=encoded.clone();ByteBuffer.wrap(wrong).putInt(4,CausalRockManifestArchive.SPATIAL_STRATIFIED_FORMAT);
        rejects(()->CausalRockManifestArchive.read(wrong),"stock executor cannot masquerade as FORMAT4");
        for(int n:new int[]{0,7,encoded.length-1})rejects(()->CausalRockManifestArchive.read(Arrays.copyOf(encoded,n)),"truncated stock archive");
        rejects(()->CausalRockManifestArchive.read(Arrays.copyOf(encoded,encoded.length+1)),"trailing stock archive data");
        rejects(()->CausalRockManifestArchive.read(new byte[CausalRockManifestArchive.MAX_BYTES+1]),"byte-bound before copy");
        boolean downgrade=false;try{decoded.recompileGeology();}catch(IllegalStateException expected){downgrade=true;}check(downgrade,"selected stock cannot downgrade through old manifest API");
        boolean cancelled=false;try{PlanningCancellation.run(()->true,()->CausalRockManifestArchive.read(encoded));}catch(PlanningCancellation.Cancelled expected){cancelled=true;}
        check(cancelled,"stock archive cancellation propagates before decode");
        System.out.println("CAUSAL_STOCK_MANIFEST_OK format5=true bytes="+encoded.length+" actual_joined_sources=true decode_no_execution=true live_exterior_required=true world_reopen=false publication=false");
    }
    private static void traceCost() {
        var p=CausalRockEvolutionCompiler.prepare(CausalSpatialStratigraphyTest.fixture(),LAB).parent();
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
        check(bean.isThreadAllocatedMemorySupported(),"thread allocation supported for local paired control");
        if(!bean.isThreadAllocatedMemoryEnabled())bean.setThreadAllocatedMemoryEnabled(true);
        long id=Thread.currentThread().threadId();var oldNs=new long[8];var newNs=new long[8];var oldBytes=new long[8];var newBytes=new long[8];
        for(int pair=-4;pair<8;pair++)for(int order=0;order<2;order++) {
            boolean stock=((pair+4+order)&1)==1;long bytes=bean.getThreadAllocatedBytes(id),start=System.nanoTime();
            Object result=stock?SparseSedimentStratigraphy.compileStocks(p.evolution(),p.plan(),STOCK).requireComplete()
                    :SparseSedimentStratigraphy.compile(p.evolution(),p.plan(),STOCK).requireComplete();
            long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(id)-bytes;
            check(result!=null,"paired trace result consumed");
            if(pair>=0) {if(stock){newNs[pair]=elapsed;newBytes[pair]=allocated;}else{oldNs[pair]=elapsed;oldBytes[pair]=allocated;}}
        }
        System.out.println("SEDIMENT_STOCK_TRACE_PAIRED_COST projected_ns="+Arrays.toString(oldNs)+" stock_ns="+Arrays.toString(newNs)
                +" projected_thread_bytes="+Arrays.toString(oldBytes)+" stock_thread_bytes="+Arrays.toString(newBytes)
                +" warmup_pairs=4 measured_pairs=8 alternating=true same_accepted_history=true different_executor=true upstream_parent=false spatial_integration=false native=false full=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void rejects(Runnable action,String label) {boolean refused=false;try{action.run();}catch(IllegalArgumentException expected){refused=true;}check(refused,label);}
    private static void close(double a,double b,String label) {check(Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a-b)<=1e-8*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),label);}
    private static void check(boolean value,String label) {checks++;if(!value)throw new AssertionError(label);}
}
