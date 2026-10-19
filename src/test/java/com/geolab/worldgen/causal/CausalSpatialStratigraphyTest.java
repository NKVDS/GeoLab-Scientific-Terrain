package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.geology.GeologicalContinuousProfile;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Independent geometric/source queries of actual multi-epoch deposition.
 * Finite prescribed boundary; not native cut-cell or natural-science approval. */
public final class CausalSpatialStratigraphyTest {
    private static long checks;
    private static final SparseSedimentStratigraphy.Limits NODAL = new SparseSedimentStratigraphy.Limits(1000, 100000, 4000, 4_000_000);
    private static final SparseSpatialSedimentStratigraphy.Limits SPATIAL = new SparseSpatialSedimentStratigraphy.Limits(1000, 10000, 200000, 4_000_000);
    private static final SparseSpatialSedimentStratigraphy.QueryLimits QUERY = new SparseSpatialSedimentStratigraphy.QueryLimits(4000, 10000, 200000, 4_000_000);
    private static final AtomicInteger WITNESSES = new AtomicInteger();
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "spatial-strata-finite-prescribed-history-wall-v1"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            WITNESSES.incrementAndGet(); return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Finite laboratory, not natural closure");
        }
    };
    static CausalRockEvolutionCompiler.Declaration fixture() {
        var d = CausalRockEvolutionTest.fixture(20_000_000, 1, 4096);
        var epochs = List.of(new SparseLandscapeEvolution.Epoch("rain-one", 1, 1, Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION)),
                new SparseLandscapeEvolution.Epoch("rain-two", 1, 1, Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION, SparseLandscapeEvolution.Process.STREAM_EROSION)),
                new SparseLandscapeEvolution.Epoch("rain-three", 1, 1, Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION)));
        return new CausalRockEvolutionCompiler.Declaration(d.geology(), d.epoch(), d.approvalEpoch(), d.output(), d.minimumSourcedY(),
                new CausalRockEvolutionCompiler.Forcing(1, .8, .35, new SparseLandscapeEvolution.Parameters(1, 1, .1, 0)),
                new SparseLandscapeEvolution.Plan(epochs, d.evolution().limits()), d.parentLimits(), d.maximumSegments(), d.particleLimits(), d.maximumCombinedWork());
    }
    public static void main(String[] args) throws Exception {
        var d = fixture(); var manifest = CausalRockComponentCompiler.Manifest.from(d, Optional.empty());
        var prepared = CausalRockComponentCompiler.prepareSpatialStratified(manifest, d.output(), LAB, NODAL, SPATIAL);
        var completed = CausalRockComponentCompiler.finish(prepared, List.of()); var p = completed.requireComplete();
        var spatial = p.spatialSedimentStratigraphy().orElseThrow(); var nodal = p.sedimentStratigraphy().orElseThrow(); var parent = prepared.parent();
        check(p.recipe().algorithmVersion().equals(CausalRockComponentCompiler.SPATIAL_STRATIFIED_MODEL), "explicit new spatial scientific recipe");
        check(p.recipe().modules().get("spatial-sediment-stratigraphy").equals(SparseSpatialSedimentStratigraphy.MODEL + "/" + SparseSpatialSedimentStratigraphy.EXECUTOR), "actual selected lateral executor");
        check(spatial.nodalFingerprint().equals(nodal.fingerprint()) && spatial.finalGeometryFingerprint().equals(parent.reconstruction().finalField().fingerprint()), "same accepted strata and final field");
        check(!p.publicationAuthorized() && !spatial.publicationAuthorized() && !spatial.grainSortingResolved(), "discretized wedges do not claim natural sorting/native authority");
        check(nodal.columns().values().stream().anyMatch(c -> c.layers().size() >= 3), "actual positive multi-epoch stratigraphy");
        pointOracles(parent, nodal, spatial);
        footprintOracles(parent, nodal, spatial);
        partialHeightOracles(parent, spatial);
        horizontalAnalyticFixture();
        certifiedSlabQueries(parent,spatial);
        pointCandidateLimits(parent, spatial);
        lifecycleAndBudgets(parent, nodal, spatial, manifest, d, prepared, p, completed.workConsumed());
        ownership(p, Collections.newSetFromMap(new IdentityHashMap<>()));
        nonuniformPacking(d);
        emptySediment(d);
        cost(parent, nodal);
        System.out.println("CAUSAL_SPATIAL_STRATIGRAPHY_OK checks=" + checks + " original_pl_basis=true actual_multi_epoch_sources=true nodal_layer_order=true"
                + " per_source_layer_footprint_integrals=true point_slabs=true partial_height_footprint=legacy_exact_subset_and_explicit_certified_general_observer grains=false native=false publication=false natural_closure=false"
                + " combined_work=" + completed.workConsumed() + " full_visible_chunks_per_second=UNMEASURED");
    }
    private static void pointOracles(NaturalSparseParentPlan.Result parent, SparseSedimentStratigraphy.Program nodal, SparseSpatialSedimentStratigraphy.Program spatial) {
        var states = new TreeMap<String, SparseLandscapeEvolution.NodeState>(); parent.evolution().nodes().forEach(n -> states.put(n.id(), n));
        int positive = 0; double largestWrong = 0;
        for (var t : parent.triangles()) {
            var a = states.get(t.a()); var b = states.get(t.b()); var c = states.get(t.c());
            for (double[] weights : new double[][] {{.2,.3,.5},{.5,.25,.25},{1,0,0},{.5,.5,0}}) {
                double x = weights[0]*a.xMetres()+weights[1]*b.xMetres()+weights[2]*c.xMetres();
                double z = weights[0]*a.zMetres()+weights[1]*b.zMetres()+weights[2]*c.zMetres();
                var queried = spatial.column(x, z, QUERY); var column = queried.requireComplete();
                double bed = weights[0]*a.bedrockYMetres()+weights[1]*b.bedrockYMetres()+weights[2]*c.bedrockYMetres();
                close(column.bedrockY(), bed, "independent original triangle bed");
                var expected = new TreeMap<String, double[]>();
                for (int i = 0; i < 3; i++) {
                    var state = i == 0 ? a : i == 1 ? b : c;
                    for (var layer : nodal.columns().get(state.id()).layers()) {
                        String event = key(layer.arrival());
                        for (var source : layer.components()) {
                            var sums = expected.computeIfAbsent(event + "/" + source.id(), id -> new double[2]);
                            sums[0] += weights[i]*source.solidM3()/state.areaSquareMetres(); sums[1] += weights[i]*source.massKg()/state.areaSquareMetres();
                        }
                    }
                }
                double solid = 0;
                for (var layer : column.layers()) {
                    positive++;
                    for (var source : layer.sources()) {
                        var values = expected.remove(key(layer.event()) + "/" + source.id());
                        check(values != null, "spatial source comes from same chronological layer"); close(source.solidMetres(), values[0], "independent barycentric source solid"); close(source.massKgPerSquareMetre(), values[1], "independent barycentric source mass"); solid += source.solidMetres();
                        double wholeSource = column.layers().stream().flatMap(l -> l.sources().stream()).filter(s -> s.id().equals(source.id())).mapToDouble(SparseSpatialSedimentStratigraphy.ArealSource::solidMetres).sum();
                        double layerSolid = layer.sources().stream().mapToDouble(SparseSpatialSedimentStratigraphy.ArealSource::solidMetres).sum();
                        double homogeneous = wholeSource / column.sourcedSolidMetres() * layerSolid;
                        largestWrong = Math.max(largestWrong, Math.abs(homogeneous - source.solidMetres()));
                    }
                    double middle = layer.minY() + (layer.maxY()-layer.minY())/2;
                    if (middle == layer.minY() || middle == layer.maxY()) continue;
                    var low = spatial.slice(x, z, layer.minY(), middle, QUERY).requireComplete();
                    var high = spatial.slice(x, z, middle, layer.maxY(), QUERY).requireComplete();
                    double total = layer.sources().stream().mapToDouble(SparseSpatialSedimentStratigraphy.ArealSource::solidMetres).sum();
                    close(low.solidMetres()+high.solidMetres(), total, "point slab partition preserves each actual layer");
                    check(!low.wholeFootprintResolved() && !low.publicationAuthorized(), "point slab cannot authorize footprint/native mass");
                    rejects(UnsupportedOperationException.class, () -> low.layers().clear(), "immutable point-slice layers");
                }
                expected.values().forEach(v -> { close(v[0], 0, "only zero-basis sources can be omitted"); close(v[1], 0, "only zero-basis source mass omitted"); });
                close(solid, column.geometricSolidMetres(), "layer sum/actual final geometric solid");
                close(column.surfaceResidualMetres(), 0, "actual final surface residual retained");
            }
        }
        check(positive > 0 && largestWrong > 1e-8, "positive geometry distinguishes actual layer/source allocation from whole-column homogeneous mixture: " + largestWrong);
        System.out.println("SPATIAL_STRATA_POINT_NEGATIVE_CONTROL positive_layer_observations=" + positive + " max_wrong_homogeneous_solid_metres=" + largestWrong + " actual_original_triangles=true");
    }
    private static String key(SparseSedimentStratigraphy.Arrival event) { return event.epoch()+":"+event.step()+":"+event.kind(); }
    private static String key(SparseSpatialSedimentStratigraphy.Event event) { return event.epoch()+":"+event.step()+":"+event.kind(); }
    private record Point(double x, double z) { }
    private static double cross(Point a, Point b) { return a.x()*b.z()-a.z()*b.x(); }
    private static List<Point> clip(List<Point> input, boolean x, double bound, boolean greater) {
        if (input.isEmpty()) return input; var result = new ArrayList<Point>(); var a = input.getLast();
        for (var b : input) {
            double da = (x ? a.x() : a.z())-bound, db = (x ? b.x() : b.z())-bound;
            boolean ai = greater ? da >= 0 : da <= 0, bi = greater ? db >= 0 : db <= 0;
            if (ai != bi) { double f = da/(da-db); result.add(new Point(a.x()+f*(b.x()-a.x()), a.z()+f*(b.z()-a.z()))); }
            if (bi) result.add(b); a=b;
        } return result;
    }
    /** Shoelace centroid of clipped polygons, then independent affine fields.
     * No production basis/clipping/inventory helpers are used. */
    private static Map<String, double[]> reference(NaturalSparseParentPlan.Result parent, SparseSedimentStratigraphy.Program nodal, double[] r) {
        var nodes = new TreeMap<String, SparseLandscapeEvolution.NodeState>(); parent.evolution().nodes().forEach(n -> nodes.put(n.id(), n));
        var result = new TreeMap<String, double[]>();
        for (var t : parent.triangles()) {
            var states = List.of(nodes.get(t.a()), nodes.get(t.b()), nodes.get(t.c()));
            var vertices = states.stream().map(n -> new Point(n.xMetres(),n.zMetres())).toList();
            var polygon = clip(clip(clip(clip(vertices,true,r[0],true),true,r[2],false),false,r[1],true),false,r[3],false);
            if (polygon.size() < 3) continue;
            double area2=0, cx=0, cz=0; var previous = polygon.getLast();
            for(var point:polygon) { double s=cross(previous,point); area2+=s; cx+=(previous.x()+point.x())*s; cz+=(previous.z()+point.z())*s; previous=point; }
            if(area2==0) continue; cx/=3*area2; cz/=3*area2;
            var a=vertices.get(0); var b=vertices.get(1); var c=vertices.get(2);
            double den=(b.z()-c.z())*(a.x()-c.x())+(c.x()-b.x())*(a.z()-c.z());
            double wa=((b.z()-c.z())*(cx-c.x())+(c.x()-b.x())*(cz-c.z()))/den;
            double wb=((c.z()-a.z())*(cx-c.x())+(a.x()-c.x())*(cz-c.z()))/den;
            double[] weights={wa,wb,1-wa-wb};
            for(int i=0;i<3;i++) for(var layer:nodal.columns().get(states.get(i).id()).layers()) for(var s:layer.components()) {
                var amount=result.computeIfAbsent(key(layer.arrival())+"/"+s.id(), id -> new double[2]); double factor=area2/2*weights[i]/states.get(i).areaSquareMetres();
                amount[0]+=factor*s.solidM3(); amount[1]+=factor*s.massKg();
            }
        } return result;
    }
    private static void footprintOracles(NaturalSparseParentPlan.Result parent, SparseSedimentStratigraphy.Program nodal, SparseSpatialSedimentStratigraphy.Program spatial) {
        double[][] rectangles={{-64,-64,32,32},{-48,-48,16,16},{-15.25,-17.125,9.75,12.625},{-.25,-.75,.75,.25}};
        for(var r:rectangles) {
            var actual=spatial.inventory(r[0],r[1],r[2],r[3],QUERY).requireComplete(); var expected=reference(parent,nodal,r);
            for(var layer:actual.layers()) for(var s:layer.sources()) {
                var amount=expected.remove(key(layer.event())+"/"+s.id()); check(amount!=null,"footprint has independent source/event");
                close(s.solidM3(),amount[0],"independent polygon-centroid affine source integral"); close(s.massKg(),amount[1],"independent source-density layer mass integral");
            }
            expected.values().forEach(v->{close(v[0],0,"outside-supported source integral is zero");close(v[1],0,"outside-supported source mass is zero");});
            close(actual.bulkResidualM3(),0,"full-layer bulk closes actual final field"); close(actual.solidResidualM3(),0,"full-layer solid closes actual final field");
            check(!actual.partialHeightFootprintResolved(),"linear inventory cannot falsely approve partial-height footprint");
        }
        var full=spatial.inventory(-64,-64,32,32,QUERY).requireComplete();
        close(full.solidM3(),nodal.ledger().sedimentSolidM3(),"complete support closes nodal control volumes");
        close(full.massKg(),nodal.ledger().sedimentMassKg(),"complete support closes density-dependent mass");
        double sumSolid=0,sumMass=0,sumBulk=0;
        for(int z=-64;z<32;z+=16)for(int x=-64;x<32;x+=16){var part=spatial.inventory(x,z,x+16,z+16,QUERY).requireComplete();sumSolid+=part.solidM3();sumMass+=part.massKg();sumBulk+=part.bulkM3();}
        close(sumSolid,full.solidM3(),"36 footprint partitions source solid");close(sumMass,full.massKg(),"36 footprint partitions source mass");close(sumBulk,full.bulkM3(),"36 footprint partitions bulk");
    }
    private static void partialHeightOracles(NaturalSparseParentPlan.Result parent, SparseSpatialSedimentStratigraphy.Program spatial) throws Exception {
        var full = spatial.inventory(-64,-64,32,32,QUERY).requireComplete();
        var all = spatial.footprintSlice(-64,-64,32,32,-1e6,1e6,QUERY).requireComplete();
        close(all.bulkM3(),full.bulkM3(),"real-history broad slab/full-layer bulk closure");
        close(all.solidM3(),full.solidM3(),"real-history broad slab/full-layer solid closure");
        close(all.massKg(),full.massKg(),"real-history broad slab/full-layer mass closure");
        check(all.layers().equals(full.layers()),"real-history broad slab retains exact source/event records");
        var above = spatial.footprintSlice(-64,-64,32,32,1e6,1e6+1,QUERY).requireComplete();
        check(above.bulkM3()==0 && above.solidM3()==0 && above.massKg()==0 && above.layers().isEmpty(),"known sediment intersection above support is zero, not whole-cube air ownership");
        var positive = parent.evolution().nodes().stream().filter(n->n.sedimentBulkThicknessMetres()>0).findFirst().orElseThrow();
        double cut = positive.bedrockYMetres()+positive.sedimentBulkThicknessMetres()/2;
        var refused = spatial.footprintSlice(-64,-64,32,32,cut,cut+1,QUERY);
        check(refused.value().isEmpty() && refused.reason().equals("PARTIAL_HEIGHT_UNRESOLVED"),"real sloping/wedge history cannot masquerade as analytic partial cube stock");
        check(spatial.footprintSlice(-65,-64,32,32,0,1,QUERY).reason().equals("SUPPORT_UNKNOWN"),"partial-height rectangle cannot extrapolate support");
        var measured = spatial.footprintSlice(-64,-64,32,32,-1e6,1e6,QUERY);
        var exact = new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,measured.workConsumed());
        check(spatial.footprintSlice(-64,-64,32,32,-1e6,1e6,exact).requireComplete().equals(all),"exact slab query work allowance");
        var shortWork = new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,measured.workConsumed()-1);
        var shortResult = spatial.footprintSlice(-64,-64,32,32,-1e6,1e6,shortWork);
        check(shortResult.value().isEmpty() && shortResult.reason().equals("WORK_EXHAUSTED"),"one-short slab returns no partial ownership");
        for(var cap:List.of(new SparseSpatialSedimentStratigraphy.QueryLimits(1,10000,200000,4_000_000),
                new SparseSpatialSedimentStratigraphy.QueryLimits(4000,1,200000,4_000_000),
                new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,1,4_000_000)))
            check(spatial.footprintSlice(-64,-64,32,32,-1e6,1e6,cap).reason().equals("STRUCTURE_LIMIT"),"slab candidate/layer/source admission caps");
        cancel(()->spatial.footprintSlice(-64,-64,32,32,-1e6,1e6,QUERY));
        check(spatial.footprintSlice(-64,-64,32,32,-1e6,1e6,QUERY).requireComplete().equals(all),"retry after slab cancellation is deterministic");
        try(var pool=Executors.newFixedThreadPool(3)) {
            var jobs=new ArrayList<java.util.concurrent.Callable<Object>>();
            for(int i=0;i<9;i++)jobs.add(()->spatial.footprintSlice(-64,-64,32,32,-1e6,1e6,QUERY).requireComplete());
            for(var future:pool.invokeAll(jobs))check(future.get().equals(all),"immutable concurrent slab intersection");
        }
        rejects(IllegalArgumentException.class,()->spatial.footprintSlice(0,0,1,1,1,1,QUERY),"empty vertical slab");
        rejects(IllegalArgumentException.class,()->spatial.footprintSlice(0,0,1,1,Double.NaN,2,QUERY),"nonfinite vertical slab");
        rejects(IllegalArgumentException.class,()->spatial.footprintSlice(0,0,0,1,0,2,QUERY),"empty horizontal slab");
    }
    /** Reflection is confined to a synthetic analytic kernel fixture. It bypasses
     * accepted-history construction ONLY here, never supplies publication proof,
     * and uses matching PL geometry/stocks, not real-history performance evidence. */
    static Object synthetic(String nested, Object... args) throws Exception {
        var type=Class.forName(nested);
        for(var constructor:type.getDeclaredConstructors())if(constructor.getParameterCount()==args.length){
            constructor.setAccessible(true);return constructor.newInstance(args);
        }
        throw new AssertionError("Missing synthetic constructor: "+nested);
    }
    static GeologicalMaterial analyticRock(String id,double density) {
        return new GeologicalMaterial(id,GeologicalMaterial.Lithology.MUDSTONE,"synthetic analytic kernel only",
                new GeologicalMaterial.Properties(density,.1,1e-10,.7,.2,"synthetic"),
                new GeologicalMaterial.Structure(0,1,0,false,.0002,"synthetic"),"unmodified");
    }
    static SparseSpatialSedimentStratigraphy.Program analyticProgram(double bedSlope,double thicknessSlope,boolean pinch,boolean oneUlp) throws Exception {
        String base="com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy$";
        var vertices=new TreeMap<String,Object>();var columns=new TreeMap<String,Object>();
        var rockA=analyticRock("analytic-a",2000);var rockB=analyticRock("analytic-b",3000);
        for(int i=0;i<4;i++){
            double x=i==1||i==2?2:0,z=i>=2?2:0,bed=10+bedSlope*x;
            double upper=pinch?2*x:4+thicknessSlope*x;
            if(oneUlp && i==2)bed=Math.nextUp(bed);
            double[] h={2,upper};var layers=new ArrayList<Object>();
            for(int event=0;event<2;event++){
                if(h[event]==0)continue;
                double share=event==0?.125+.0625*x:.25-.0625*x;
                double a=h[event]*share,b=h[event]*(.5-share);
                var sources=List.of(new SparseSpatialSedimentStratigraphy.ArealSource("a",rockA,a,a*2000),
                        new SparseSpatialSedimentStratigraphy.ArealSource("b",rockB,b,b*3000));
                layers.add(synthetic(base+"NodeLayer",new SparseSpatialSedimentStratigraphy.Event("synthetic",event,SparseLandscapeEvolution.TransferKind.DEPOSITION,event),h[event],sources));
            }
            String id="v"+i;
            columns.put(id,synthetic(base+"NodeColumn",1d,bed,layers));
            vertices.put(id,synthetic("com.geolab.worldgen.natural.SparseHistoryReconstruction$Vertex",id,x,z,bed,2+upper,(2+upper)*.5,0d,0d));
        }
        var triangles=List.of(new SparseHistoryReconstruction.Triangle("a","v0","v1","v2"),new SparseHistoryReconstruction.Triangle("b","v0","v2","v3"));
        var field=synthetic("com.geolab.worldgen.natural.SparseHistoryReconstruction$FrozenField",triangles,vertices,"synthetic-analytic-field");
        return (SparseSpatialSedimentStratigraphy.Program)synthetic(base+"Program",field,"synthetic-not-accepted-history",columns,1e-8);
    }
    private static void horizontalAnalyticFixture() throws Exception {
        var program=analyticProgram(0,0,false,false);
        double[][] rectangles={{0,0,2,2},{.25,.125,1.5,1.75},{.1,.1,.5,.4},{1.1,.1,1.9,.5}};
        double[][] slabs={{9,11},{10,12},{11,14},{12,16},{15,18},{0,100},{16,17},{11,Math.nextUp(11d)}};
        for(var r:rectangles)for(var slab:slabs){
            var actual=program.footprintSlice(r[0],r[1],r[2],r[3],slab[0],slab[1],QUERY).requireComplete();
            double area=(r[2]-r[0])*(r[3]-r[1]),meanX=(r[0]+r[2])/2,bulk=0,solid=0,mass=0;int layers=0;
            for(int event=0;event<2;event++){
                double low=event==0?10:12,high=event==0?12:16;
                double clipped=Math.max(0,Math.min(slab[1],high)-Math.max(slab[0],low));
                if(clipped==0)continue;
                var layer=actual.layers().get(layers++);check(layer.event().step()==event,"analytic source layer chronology");
                double share=event==0?.125+.0625*meanX:.25-.0625*meanX;
                double a=area*clipped*share,b=area*clipped*(.5-share);
                close(layer.bulkM3(),area*clipped,"closed-form rectangle/clipped contact volume");
                check(layer.sources().size()==2,"independent affine source mixture retained");
                close(layer.sources().get(0).solidM3(),a,"affine varying source A exact area integral");
                close(layer.sources().get(1).solidM3(),b,"affine varying source B exact area integral");
                close(layer.sources().get(0).massKg(),a*2000,"independent A density integral");
                close(layer.sources().get(1).massKg(),b*3000,"independent B density integral");
                bulk+=area*clipped;solid+=a+b;mass+=a*2000+b*3000;
            }
            check(actual.layers().size()==layers,"no layers outside analytic slab");close(actual.areaM2(),area,"full horizontal support");
            close(actual.bulkM3(),bulk,"analytic slab bulk");close(actual.solidM3(),solid,"analytic slab solid");close(actual.massKg(),mass,"analytic slab mass");
            check(actual.partialHeightFootprintResolved()&&!actual.nativeRepresentationResolved()&&!actual.publicationAuthorized(),"analytic subset cannot authorize native cube/publication");
            check(actual.queryModel().equals(SparseSpatialSedimentStratigraphy.FOOTPRINT_SLAB_QUERY),"explicit observer law identity");
            rejects(UnsupportedOperationException.class,()->actual.layers().clear(),"immutable footprint layers");
            if(!actual.layers().isEmpty())rejects(UnsupportedOperationException.class,()->actual.layers().getFirst().sources().clear(),"immutable footprint sources");
        }
        var whole=program.inventory(0,0,2,2,QUERY).requireComplete();double bulk=0,solid=0,mass=0;
        for(int y=10;y<16;y++){var s=program.footprintSlice(0,0,2,2,y,y+1,QUERY).requireComplete();bulk+=s.bulkM3();solid+=s.solidM3();mass+=s.massKg();}
        close(bulk,whole.bulkM3(),"six analytic slabs close complete bulk");close(solid,whole.solidM3(),"six analytic slabs close complete solid");close(mass,whole.massKg(),"six analytic slabs close complete mass");
        for(var bad:List.of(analyticProgram(0,.5,false,false),analyticProgram(.25,0,false,false),analyticProgram(0,0,true,false),analyticProgram(0,0,false,true))){
            var refused=bad.footprintSlice(0,0,2,2,13,14,QUERY);
            check(refused.value().isEmpty()&&refused.reason().equals("PARTIAL_HEIGHT_UNRESOLVED"),"variable thickness/sloping constant thickness/pinch-out/one-ulp nonflat contact all refuse");
            var full=bad.footprintSlice(0,0,2,2,0,100,QUERY).requireComplete();var inventory=bad.inventory(0,0,2,2,QUERY).requireComplete();
            close(full.solidM3(),inventory.solidM3(),"unresolved partial geometry still allows proven full layers");
            check(bad.footprintSlice(0,0,2,2,30,31,QUERY).requireComplete().solidM3()==0,"proven disjoint slab does not need rational integration");
        }
        System.out.println("SPATIAL_STRATA_ANALYTIC_SLAB_OK synthetic_kernel=true accepted_history=false horizontal_contacts_only=true varying_source_concentration=true rational_wedges_refused=true native=false");
    }
    private static void encloses(SparseSpatialSedimentStratigraphy.Enclosure interval,double expected,String reason) {
        check(interval.lower()<=expected+1e-10*Math.max(1,Math.abs(expected))
                &&interval.upper()>=expected-1e-10*Math.max(1,Math.abs(expected)),reason);
    }
    private static void certifiedSlabQueries(NaturalSparseParentPlan.Result parent,SparseSpatialSedimentStratigraphy.Program spatial) throws Exception {
        var policy=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,8192);
        var all=spatial.certifiedFootprintSlice(-64,-64,32,32,-1e6,1e6,QUERY,policy).requireComplete();
        check(all.equals(spatial.certifiedFootprintSliceReference(-64,-64,32,32,-1e6,1e6,QUERY,policy).requireComplete()),"actual full-support same-JAR reference/candidate exact records");
        var inventory=spatial.inventory(-64,-64,32,32,QUERY).requireComplete();
        encloses(all.bulkM3(),inventory.bulkM3(),"actual history full bulk against earlier independent footprint oracle");
        encloses(all.solidM3(),inventory.solidM3(),"actual history full sourced solid");
        encloses(all.massKg(),inventory.massKg(),"actual history full sourced mass");
        check(!all.publicationAuthorized()&&!all.nativeRepresentationResolved(),"bounded mathematical observer cannot authorize publication/native");
        check(all.queryModel().equals(SparseSpatialSedimentStratigraphy.CERTIFIED_SLAB_QUERY),"explicit certified numerical law identity");
        check(all.policy().equals(policy)&&all.programFingerprint().equals(spatial.fingerprint()),"exact program and accuracy binding");
        var outside=spatial.certifiedFootprintSlice(-65,-64,32,32,0,1,QUERY,policy);
        check(outside.value().isEmpty()&&outside.reason().equals("SUPPORT_UNKNOWN"),"certified exact-area support cannot extrapolate");
        var absent=spatial.certifiedFootprintSlice(-64,-64,32,32,1e6,1e6+1,QUERY,policy).requireComplete();
        check(absent.layers().isEmpty()&&absent.bulkM3().upper()==0,"actual disjoint query contains no sediment");
        int positives=0;var states=new TreeMap<String,SparseLandscapeEvolution.NodeState>();parent.evolution().nodes().forEach(n -> states.put(n.id(),n));
        for(var triangle:parent.triangles()) {
            var v=states.get(triangle.a());var column=spatial.column(v.xMetres(),v.zMetres(),QUERY).requireComplete();
            if(column.layers().isEmpty())continue;
            double x=Math.min(31,Math.max(-64,v.xMetres())),z=Math.min(31,Math.max(-64,v.zMetres()));
            double y=column.layers().getLast().minY();
            var observed=spatial.certifiedFootprintSlice(x,z,x+1,z+1,y,y+1,QUERY,policy).requireComplete();
            check(observed.equals(spatial.certifiedFootprintSliceReference(x,z,x+1,z+1,y,y+1,QUERY,policy).requireComplete()),"actual partial source enclosures identical to unshared reference");
            if(observed.solidM3().upper()==0)continue;
            check(observed.solidM3().upper()-observed.solidM3().lower()<=policy.maximumSolidWidthM3(),"actual partial footprint solid width");
            check(observed.massKg().upper()-observed.massKg().lower()<=policy.maximumMassWidthKg(),"actual partial footprint mass width");
            if(positives==0) {
                certifiedQueryCost(spatial,x,z,y,policy,observed);
                certifiedBatchQueries(spatial,x,z,y,policy);
                certifiedBatchCost(spatial,x,z,y,policy);
            }
            positives++;
            if(positives==3)break;
        }
        check(positives>0,"actual accepted-history partial sediment observations exist");
        for(var program:List.of(analyticProgram(0,.5,false,false),analyticProgram(.25,0,false,false),
                analyticProgram(0,0,true,false),analyticProgram(0,0,false,true))) {
            var query=program.certifiedFootprintSlice(0,0,2,2,13,14,QUERY,policy);
            var value=query.requireComplete();
            check(value.equals(program.certifiedFootprintSliceReference(0,0,2,2,13,14,QUERY,policy).requireComplete()),"slope/thickness/pinch/one-ULP reference enclosure records unchanged");
            check(value.solidM3().upper()>0,"slopes/thickness/pinch/one-ULP now have bounded partial inventory");
            var full=program.inventory(0,0,2,2,QUERY).requireComplete();
            double bulkLow=0,bulkHigh=0,solidLow=0,solidHigh=0,massLow=0,massHigh=0;
            for(int y=9;y<21;y++) {
                var slab=program.certifiedFootprintSlice(0,0,2,2,y,y+1,QUERY,policy).requireComplete();
                check(slab.equals(program.certifiedFootprintSliceReference(0,0,2,2,y,y+1,QUERY,policy).requireComplete()),"all partition slabs identical to independent unshared clip route");
                bulkLow+=slab.bulkM3().lower();bulkHigh+=slab.bulkM3().upper();
                solidLow+=slab.solidM3().lower();solidHigh+=slab.solidM3().upper();
                massLow+=slab.massKg().lower();massHigh+=slab.massKg().upper();
            }
            encloses(new SparseSpatialSedimentStratigraphy.Enclosure(bulkLow,bulkHigh),full.bulkM3(),"partitioned clipped bulk closure");
            encloses(new SparseSpatialSedimentStratigraphy.Enclosure(solidLow,solidHigh),full.solidM3(),"partitioned clipped source solid closure");
            encloses(new SparseSpatialSedimentStratigraphy.Enclosure(massLow,massHigh),full.massKg(),"partitioned clipped source mass closure");
            var exactLimits=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,query.workConsumed());
            check(program.certifiedFootprintSlice(0,0,2,2,13,14,exactLimits,policy).requireComplete().equals(value),"certified exact work budget deterministic");
            var shortLimits=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,query.workConsumed()-1);
            check(program.certifiedFootprintSlice(0,0,2,2,13,14,shortLimits,policy).reason().equals("WORK_EXHAUSTED"),"certified one-short work exposes no partial result");
            for(var cap:List.of(new SparseSpatialSedimentStratigraphy.QueryLimits(1,10000,200000,4_000_000),
                    new SparseSpatialSedimentStratigraphy.QueryLimits(4000,1,200000,4_000_000),
                    new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,1,4_000_000)))
                check(program.certifiedFootprintSlice(0,0,2,2,13,14,cap,policy).reason().equals("STRUCTURE_LIMIT"),"certified candidate/layer/job admission caps");
            cancel(()->program.certifiedFootprintSlice(0,0,2,2,13,14,QUERY,policy));
            check(program.certifiedFootprintSlice(0,0,2,2,13,14,QUERY,policy).requireComplete().equals(value),"certified retry after cancellation");
            try(var executor=Executors.newFixedThreadPool(2)) {
                var jobs=new ArrayList<java.util.concurrent.Callable<SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice>>();
                for(int i=0;i<3;i++)jobs.add(()->program.certifiedFootprintSlice(0,0,2,2,13,14,QUERY,policy).requireComplete());
                for(var future:executor.invokeAll(jobs))check(future.get().equals(value),"concurrent certified observations immutable");
            }
            var changed=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(2e-7,2e-3,12,8,8192);
            check(!program.certifiedFootprintSlice(0,0,2,2,13,14,QUERY,changed).requireComplete().observerFingerprint().equals(value.observerFingerprint()),"accuracy changes observer identity, not saved geology");
            rejects(UnsupportedOperationException.class,()->value.layers().clear(),"immutable certified layers");
            certifiedBatchQueries(program,0,0,13,policy);
        }
        var flat=analyticProgram(0,0,false,false);
        var tooPrecise=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-40,1e-40,0,1,8192);
        var roundingRefused=flat.certifiedFootprintSlice(.1,.1,.5,.4,11,Math.nextUp(11d),QUERY,tooPrecise);
        check(roundingRefused.value().isEmpty()&&roundingRefused.reason().equals("OUTPUT_PRECISION_UNRESOLVED"),"public double enclosure must satisfy declared width after rounding");
        var wedge=analyticProgram(0,.5,false,false);
        var depthRefused=wedge.certifiedFootprintSlice(0,0,2,2,13,14,QUERY,tooPrecise);
        check(depthRefused.value().isEmpty()&&depthRefused.reason().equals("INTEGRATION_DEPTH_EXHAUSTED"),"unsatisfied rational integration depth never falls back to point stock");
        int[] cancellationChecks={0};
        rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->++cancellationChecks[0]>100,
                ()->flat.certifiedFootprintSlice(0,0,2,2,13,14,QUERY,policy)),"mid-query cancellation propagates without partial result");
        check(cancellationChecks[0]>100&&flat.certifiedFootprintSlice(0,0,2,2,13,14,QUERY,policy).value().isPresent(),"mid-query cancellation leaves immutable source usable");
        var strictBatch=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(4,QUERY);
        var precisionBatch=flat.certifiedFootprintSlices(.1,.1,.5,.4,List.of(
                new SparseSpatialSedimentStratigraphy.VerticalSlab(100,101),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(11,Math.nextUp(11d))),strictBatch,tooPrecise);
        check(precisionBatch.value().isEmpty()&&precisionBatch.reason().equals("OUTPUT_PRECISION_UNRESOLVED"),"later output-width failure withholds prior successful slab");
        var depthBatch=wedge.certifiedFootprintSlices(0,0,2,2,List.of(
                new SparseSpatialSedimentStratigraphy.VerticalSlab(100,101),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(13,14)),strictBatch,tooPrecise);
        check(depthBatch.value().isEmpty()&&depthBatch.reason().equals("INTEGRATION_DEPTH_EXHAUSTED"),"later integration-depth failure withholds prior disjoint slab");
        var smallBits=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,128);
        var bitBatch=flat.certifiedFootprintSlices(0,0,1,1,List.of(
                new SparseSpatialSedimentStratigraphy.VerticalSlab(100,101),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(Double.MIN_VALUE,1)),strictBatch,smallBits);
        check(bitBatch.value().isEmpty()&&bitBatch.reason().equals("RATIONAL_BITS_EXHAUSTED"),"later rational-bit admission withholds entire batch");
        System.out.println("SPATIAL_STRATA_CERTIFIED_SLAB_OK actual_history_partial_positives="+positives
                +" exact_original_binary_geometry=true per_source_enclosures=true synthetic_partition_closure=true native=false publication=false full_visible_chunks_per_second=UNMEASURED");
    }
    private static void certifiedBatchQueries(SparseSpatialSedimentStratigraphy.Program p,double x,double z,double y,
            SparseSpatialSedimentStratigraphy.IntegrationPolicy policy) throws Exception {
        var slabs=new ArrayList<>(List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(y,y+1),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(1e6,1e6+1),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(y-.5,y+1.5),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(y,y+1),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(-1e6,1e6)));
        var limits=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(16,QUERY);
        var query=p.certifiedFootprintSlices(x,z,x+1,z+1,slabs,limits,policy);var batch=query.requireComplete();
        check(batch.programFingerprint().equals(p.fingerprint())&&batch.policy().equals(policy)
                &&!batch.publicationAuthorized()&&!batch.nativeRepresentationResolved(),"batch retains observer-only program/policy identity");
        for(int i=0;i<slabs.size();i++) {
            var s=slabs.get(i);var value=batch.slices().get(i);
            check(value.equals(p.certifiedFootprintSlice(x,z,x+1,z+1,s.minY(),s.maxY(),QUERY,policy).requireComplete()),"batch equals independent shared single records");
            check(value.equals(p.certifiedFootprintSliceReference(x,z,x+1,z+1,s.minY(),s.maxY(),QUERY,policy).requireComplete()),"batch equals independent reference source enclosure records");
        }
        check(batch.slices().get(0).equals(batch.slices().get(3)),"repeated slab is not consumed or accumulated twice");
        Collections.reverse(slabs);var reversed=p.certifiedFootprintSlices(x,z,x+1,z+1,slabs,limits,policy).requireComplete();
        check(reversed.slices().equals(batch.slices().reversed()),"query order is preserved without physical reordering");
        slabs.clear();check(batch.slices().size()==5,"returned batch retains no caller mutable list");
        rejects(UnsupportedOperationException.class,()->batch.slices().clear(),"immutable batch results");
        var request=batch.slices().stream().map(s->new SparseSpatialSedimentStratigraphy.VerticalSlab(s.minY(),s.maxY())).toList();
        var exact=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(16,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,query.workConsumed()));
        check(p.certifiedFootprintSlices(x,z,x+1,z+1,request,exact,policy).requireComplete().equals(batch),"batch exact total allowance includes preparation and all slabs");
        var shortLimits=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(16,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,query.workConsumed()-1));
        var shortResult=p.certifiedFootprintSlices(x,z,x+1,z+1,request,shortLimits,policy);
        check(shortResult.value().isEmpty()&&shortResult.reason().equals("WORK_EXHAUSTED"),"one-short late batch failure cannot publish completed prefix");
        var first=p.certifiedFootprintSlices(x,z,x+1,z+1,request.subList(0,1),limits,policy);
        check(first.value().isPresent()&&first.workConsumed()<query.workConsumed(),"late total-work failure occurs after positive first-slab allowance");
        var prefixLimits=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(16,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,first.workConsumed()));
        var prefix=p.certifiedFootprintSlices(x,z,x+1,z+1,request,prefixLimits,policy);
        check(prefix.value().isEmpty()&&prefix.reason().equals("WORK_EXHAUSTED"),"single-slab allowance is not reset for later slabs");
        for(var cap:List.of(new SparseSpatialSedimentStratigraphy.QueryLimits(1,10000,200000,4_000_000),
                new SparseSpatialSedimentStratigraphy.QueryLimits(4000,1,200000,4_000_000),
                new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,1,4_000_000))) {
            var single=p.certifiedFootprintSlice(x,z,x+1,z+1,y,y+1,cap,policy);
            var candidate=p.certifiedFootprintSlices(x,z,x+1,z+1,request,new SparseSpatialSedimentStratigraphy.SliceBatchLimits(16,cap),policy);
            if(single.value().isEmpty())check(candidate.value().isEmpty()&&candidate.reason().equals(single.reason()),"batch cannot evade independent structural admission");
        }
        int[] reads={0};var oversized=new AbstractList<SparseSpatialSedimentStratigraphy.VerticalSlab>() {
            @Override public int size(){return Integer.MAX_VALUE;}
            @Override public SparseSpatialSedimentStratigraphy.VerticalSlab get(int i){reads[0]++;throw new AssertionError("unbounded caller list read");}
        };
        var rejected=p.certifiedFootprintSlices(x,z,x+1,z+1,oversized,limits,policy);
        check(rejected.value().isEmpty()&&rejected.reason().equals("SLICE_LIMIT")&&reads[0]==0&&rejected.workConsumed()==0,"oversized batch rejected before copying or reading elements");
        check(p.certifiedFootprintSlices(x,z,x+1,z+1,List.of(),limits,policy).reason().equals("SLICE_LIMIT"),"empty batch not a successful partial result");
        check(p.certifiedFootprintSlices(x-1e6,z,x+1,z+1,request,limits,policy).reason().equals("SUPPORT_UNKNOWN"),"batch cannot extrapolate missing footprint support");
        int[] checkpoints={0};
        rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->++checkpoints[0]>250,
                ()->p.certifiedFootprintSlices(x,z,x+1,z+1,request,limits,policy)),"mid-batch cancellation propagates without partial output");
        check(checkpoints[0]>250&&p.certifiedFootprintSlices(x,z,x+1,z+1,request,limits,policy).requireComplete().equals(batch),"cancelled batch leaves reusable immutable source");
        try(var executor=Executors.newFixedThreadPool(2)) {
            var jobs=new ArrayList<java.util.concurrent.Callable<SparseSpatialSedimentStratigraphy.CertifiedFootprintBatch>>();
            for(int i=0;i<3;i++)jobs.add(()->p.certifiedFootprintSlices(x,z,x+1,z+1,request,limits,policy).requireComplete());
            for(var future:executor.invokeAll(jobs))check(future.get().equals(batch),"concurrent batches retain no shared mutable scratch");
        }
    }
    private static void certifiedBatchCost(SparseSpatialSedimentStratigraphy.Program p,double x,double z,double y,
            SparseSpatialSedimentStratigraphy.IntegrationPolicy policy) {
        var slabs=new ArrayList<SparseSpatialSedimentStratigraphy.VerticalSlab>();
        for(int i=-2;i<6;i++)slabs.add(new SparseSpatialSedimentStratigraphy.VerticalSlab(y+i,y+i+1));
        var limits=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(16,QUERY);
        var expected=p.certifiedFootprintSlices(x,z,x+1,z+1,slabs,limits,policy).requireComplete().slices();
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        for(int i=0;i<4;i++) {
            certifiedBatchSample(p,x,z,slabs,limits,policy,false,bean,thread);
            certifiedBatchSample(p,x,z,slabs,limits,policy,true,bean,thread);
        }
        long[] singleNs=new long[8],batchNs=new long[8],singleBytes=new long[8],batchBytes=new long[8];long singleWork=0,batchWork=0;
        for(int i=0;i<8;i++) {
            BatchCost single,batch;
            if(i%2==0){single=certifiedBatchSample(p,x,z,slabs,limits,policy,false,bean,thread);batch=certifiedBatchSample(p,x,z,slabs,limits,policy,true,bean,thread);}
            else{batch=certifiedBatchSample(p,x,z,slabs,limits,policy,true,bean,thread);single=certifiedBatchSample(p,x,z,slabs,limits,policy,false,bean,thread);}
            check(single.values.equals(expected)&&batch.values.equals(expected),"paired batch samples include setup and identical eight slab results");
            singleNs[i]=single.ns;batchNs[i]=batch.ns;singleBytes[i]=single.bytes;batchBytes[i]=batch.bytes;singleWork=single.work;batchWork=batch.work;
        }
        System.out.println("SPATIAL_STRATA_CERTIFIED_BATCH_PAIRED_COST single_ns="+Arrays.toString(singleNs)+" batch_ns="+Arrays.toString(batchNs)
                +" single_thread_bytes="+Arrays.toString(singleBytes)+" batch_thread_bytes="+Arrays.toString(batchBytes)
                +" single_work="+singleWork+" batch_work="+batchWork+" slices=8 warmup_pairs=4 measured_pairs=8 alternating=true same_result=true"
                +" includes_footprint_preparation=true actual_accepted_history=true native=false full=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private record BatchCost(long ns,long bytes,long work,List<SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice> values) { }
    private static BatchCost certifiedBatchSample(SparseSpatialSedimentStratigraphy.Program p,double x,double z,
            List<SparseSpatialSedimentStratigraphy.VerticalSlab> slabs,SparseSpatialSedimentStratigraphy.SliceBatchLimits limits,
            SparseSpatialSedimentStratigraphy.IntegrationPolicy policy,boolean batch,com.sun.management.ThreadMXBean bean,long thread) {
        long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime(),work=0;
        List<SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice> values;
        if(batch){var result=p.certifiedFootprintSlices(x,z,x+1,z+1,slabs,limits,policy);work=result.workConsumed();values=result.requireComplete().slices();}
        else {var result=new ArrayList<SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice>();
            for(var slab:slabs){var value=p.certifiedFootprintSlice(x,z,x+1,z+1,slab.minY(),slab.maxY(),QUERY,policy);work+=value.workConsumed();result.add(value.requireComplete());}
            values=List.copyOf(result);
        }
        return new BatchCost(System.nanoTime()-start,bean.getThreadAllocatedBytes(thread)-before,work,values);
    }
    private static void certifiedQueryCost(SparseSpatialSedimentStratigraphy.Program p,double x,double z,double y,
            SparseSpatialSedimentStratigraphy.IntegrationPolicy policy,SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice expected) {
        for(int i=0;i<4;i++) {
            p.certifiedFootprintSliceReference(x,z,x+1,z+1,y,y+1,QUERY,policy).requireComplete();
            p.certifiedFootprintSlice(x,z,x+1,z+1,y,y+1,QUERY,policy).requireComplete();
        }
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
        long thread=Thread.currentThread().threadId();long[] ns=new long[8],bytes=new long[8],refNs=new long[8],refBytes=new long[8];long queryWork=0,refWork=0;
        for(int i=0;i<8;i++) {
            CertifiedCost reference,candidate;
            if(i%2==0) {
                reference=certifiedCost(p,x,z,y,policy,true,bean,thread);candidate=certifiedCost(p,x,z,y,policy,false,bean,thread);
            } else {
                candidate=certifiedCost(p,x,z,y,policy,false,bean,thread);reference=certifiedCost(p,x,z,y,policy,true,bean,thread);
            }
            ns[i]=candidate.ns;bytes[i]=candidate.bytes;queryWork=candidate.work;
            refNs[i]=reference.ns;refBytes[i]=reference.bytes;refWork=reference.work;
            check(candidate.value.equals(expected)&&reference.value.equals(expected),"paired query samples materialize identical source enclosures");
        }
        System.out.println("SPATIAL_STRATA_CERTIFIED_QUERY_PAIRED_COST reference_ns="+Arrays.toString(refNs)+" candidate_ns="+Arrays.toString(ns)
                +" reference_thread_bytes="+Arrays.toString(refBytes)+" candidate_thread_bytes="+Arrays.toString(bytes)
                +" warmup_pairs=4 measured_pairs=8 alternating=true candidate_work="+queryWork+" reference_work="+refWork
                +" footprint=1x1x1 actual_accepted_history=true same_jvm=true same_result=true upstream_compile=false native=false full=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private record CertifiedCost(long ns,long bytes,long work,SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice value) { }
    private static CertifiedCost certifiedCost(SparseSpatialSedimentStratigraphy.Program p,double x,double z,double y,
            SparseSpatialSedimentStratigraphy.IntegrationPolicy policy,boolean reference,com.sun.management.ThreadMXBean bean,long thread) {
        long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
        var value=reference?p.certifiedFootprintSliceReference(x,z,x+1,z+1,y,y+1,QUERY,policy):p.certifiedFootprintSlice(x,z,x+1,z+1,y,y+1,QUERY,policy);
        long ns=System.nanoTime()-start,bytes=bean.getThreadAllocatedBytes(thread)-before;
        return new CertifiedCost(ns,bytes,value.workConsumed(),value.requireComplete());
    }
    private static void pointCandidateLimits(NaturalSparseParentPlan.Result parent, SparseSpatialSedimentStratigraphy.Program spatial) {
        var nodes = new TreeMap<String, SparseLandscapeEvolution.NodeState>(); parent.evolution().nodes().forEach(n -> nodes.put(n.id(), n));
        int multiple = 0;
        for (var triangle : parent.triangles()) {
            var a = nodes.get(triangle.a()); var b = nodes.get(triangle.b()); var c = nodes.get(triangle.c());
            double x = .2*a.xMetres()+.3*b.xMetres()+.5*c.xMetres(), z = .2*a.zMetres()+.3*b.zMetres()+.5*c.zMetres();
            int[] count = {0}; long[] work = {0}; var field = parent.reconstruction().finalField();
            var basis = field.pointBasis(x,z,amount -> work[0] += amount, n -> count[0] = n);
            check(count[0] > 0 && basis.equals(field.pointBasis(x,z,amount -> { })), "metered candidate admission preserves canonical point basis");
            var expected = spatial.column(x,z,QUERY).requireComplete();
            var exact = new SparseSpatialSedimentStratigraphy.QueryLimits(count[0],QUERY.maximumLayers(),QUERY.maximumEntries(),QUERY.maximumWork());
            check(spatial.column(x,z,exact).requireComplete().equals(expected), "exact actual point candidate allowance");
            if (count[0] <= 1) continue;
            multiple++;
            var shortLimit = new SparseSpatialSedimentStratigraphy.QueryLimits(count[0]-1,QUERY.maximumLayers(),QUERY.maximumEntries(),QUERY.maximumWork());
            var refused = spatial.column(x,z,shortLimit);
            check(refused.value().isEmpty() && refused.reason().equals("STRUCTURE_LIMIT"), "point candidate cap cannot be bypassed by index traversal");
            check(spatial.slice(x,z,expected.bedrockY(),expected.bedrockY()+1,shortLimit).reason().equals("STRUCTURE_LIMIT"), "point slice shares the same early candidate admission");
            int[] visits = {0}; long[] stoppedWork = {0};
            rejects(IllegalStateException.class, () -> field.pointBasis(x,z,amount -> stoppedWork[0] += amount, n -> {
                visits[0] = n; if (n == count[0]) throw new IllegalStateException("candidate refusal");
            }), "candidate callback refuses before final basis result");
            check(visits[0] == count[0] && stoppedWork[0] < work[0], "refusal propagates before final point interpolation/output work");
        }
        check(multiple > 0, "actual overlapping-box fixture exercises nontrivial point candidate refusal");
        System.out.println("SPATIAL_STRATA_POINT_CANDIDATE_CAP_OK triangles="+parent.triangles().size()+" multiple_candidate_points="+multiple+" canonical_basis_unchanged=true");
    }
    private static void lifecycleAndBudgets(NaturalSparseParentPlan.Result parent,SparseSedimentStratigraphy.Program nodal,SparseSpatialSedimentStratigraphy.Program spatial,
                                            CausalRockComponentCompiler.Manifest manifest,CausalRockEvolutionCompiler.Declaration d,CausalRockComponentCompiler.Prepared prepared,
                                            CausalRockComponentCompiler.Program p,long combinedWork) throws Exception {
        var compiled=SparseSpatialSedimentStratigraphy.compile(parent,nodal,SPATIAL);
        check(compiled.requireComplete().fingerprint().equals(spatial.fingerprint()),"actual selected shared compilation, no hidden alternate source");
        check(SparseSpatialSedimentStratigraphy.compile(parent,nodal,new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,compiled.workConsumed())).requireComplete().fingerprint().equals(spatial.fingerprint()),"exact compile allowance");
        check(SparseSpatialSedimentStratigraphy.compile(parent,nodal,new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,compiled.workConsumed()-1)).value().isEmpty(),"one-short compile exposes no program");
        for(var cap:List.of(new SparseSpatialSedimentStratigraphy.Limits(1,10000,200000,4_000_000),new SparseSpatialSedimentStratigraphy.Limits(1000,1,200000,4_000_000),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,1,4_000_000)))
            check(SparseSpatialSedimentStratigraphy.compile(parent,nodal,cap).reason().equals("STRUCTURE_LIMIT"),"node/event/entry cap before retained output");
        var query=spatial.inventory(-64,-64,32,32,QUERY);
        check(spatial.inventory(-64,-64,32,32,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,query.workConsumed())).requireComplete().equals(query.requireComplete()),"exact query allowance");
        check(spatial.inventory(-64,-64,32,32,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,query.workConsumed()-1)).value().isEmpty(),"one-short query exposes no partial layers");
        for(var cap:List.of(new SparseSpatialSedimentStratigraphy.QueryLimits(1,10000,200000,4_000_000),new SparseSpatialSedimentStratigraphy.QueryLimits(4000,1,200000,4_000_000),new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,1,4_000_000)))
            check(spatial.inventory(-64,-64,32,32,cap).reason().equals("STRUCTURE_LIMIT"),"candidate/layer/source cap");
        check(spatial.column(1_000_000,0,QUERY).reason().equals("SUPPORT_UNKNOWN"),"no extrapolation");
        check(spatial.column(-64-1e-12,-64,QUERY).reason().equals("NONCONVEX_BASIS"),"legacy padded membership cannot invent negative source mixture");
        check(spatial.column(Double.MIN_VALUE-64,-65,QUERY).value().isEmpty(),"no fake edge extrapolation");
        rejects(IllegalArgumentException.class,()->spatial.column(Double.NaN,0,QUERY),"nonfinite point");
        rejects(IllegalArgumentException.class,()->spatial.slice(0,0,1,1,QUERY),"empty point slab");
        cancel(()->SparseSpatialSedimentStratigraphy.compile(parent,nodal,SPATIAL));cancel(()->spatial.inventory(-64,-64,32,32,QUERY));
        cancel(()->CausalRockComponentCompiler.finish(prepared,List.of()));
        check(spatial.inventory(-64,-64,32,32,QUERY).requireComplete().equals(query.requireComplete()),"query retry immutable");
        int witnesses=WITNESSES.get();var first=p.realize(-1,-1);p.realize(0,0);check(first.equals(p.realize(-1,-1)),"A-B-A shared frozen program");
        try(var executor=Executors.newFixedThreadPool(2)){var jobs=new ArrayList<java.util.concurrent.Callable<String>>();for(int i=0;i<6;i++)jobs.add(()->spatial.inventory(-64,-64,32,32,QUERY).requireComplete().toString());for(var future:executor.invokeAll(jobs))check(future.get().equals(query.requireComplete().toString()),"concurrent immutable lateral queries");}
        check(witnesses==WITNESSES.get(),"observer reads do not re-run source/boundary planning");
        var failed=CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSpatialStratified(manifest,d.output(),LAB,NODAL,new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,1)),List.of());
        check(failed.program().isEmpty()&&failed.reason().equals("SPATIAL_WORK_EXHAUSTED"),"no nodal fallback after selected spatial exhaustion");
        var tight=new CausalRockComponentCompiler.Manifest(manifest.geology(),manifest.epoch(),manifest.approvalEpoch(),manifest.minimumSourcedY(),manifest.forcing(),manifest.evolution(),manifest.parentLimits(),manifest.maximumSegments(),manifest.particleLimits(),manifest.finalWater(),combinedWork-1);
        var shortTotal=CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSpatialStratified(tight,d.output(),LAB,NODAL,SPATIAL),List.of());
        check(shortTotal.program().isEmpty()&&shortTotal.workConsumed()<=tight.maximumCombinedWork(),"one combined scientific allowance");
        var old=CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSurfaceStratified(manifest,d.output(),LAB,NODAL),List.of()).requireComplete();
        check(old.spatialSedimentStratigraphy().isEmpty()&&!old.fingerprint().equals(p.fingerprint()),"old nodal-only identity and capability unchanged");
        check(old.solids().equals(p.solids())&&old.historicalWater().equals(p.historicalWater()),"spatial discretization does not silently rerun scalar physics");
        check(CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete().fingerprint().equals(p.fingerprint()),"repeat shared compile identity");
        var modules=new TreeMap<>(p.recipe().modules());modules.remove("spatial-sediment-stratigraphy");
        var foreign=com.geolab.worldgen.contract.ResolvedRecipe.resolve(p.recipe().scope(),p.recipe().seed(),p.recipe().algorithmVersion(),p.recipe().legacyProfile(),modules,p.recipe().options());
        rejects(IllegalArgumentException.class,()->CausalRockEvolutionCompiler.prepareShared(d,LAB,foreign,Optional.of(NODAL)),"spatial model without actual module refuses before preparation");
        var other=CausalRockComponentCompiler.prepareSpatialStratified(manifest,new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(48,-48,64,64),LAB,NODAL,SPATIAL);
        check(other.recipe().fingerprint().equals(prepared.recipe().fingerprint())&&other.parent().identity().equals(parent.identity()),"shared physical identity excludes support seed request");
        check(SparseSpatialSedimentStratigraphy.compile(other.parent(),nodal,SPATIAL).reason().equals("FOREIGN_OR_INCOMPLETE"),"foreign executed support cannot borrow nodal layer history");
    }
    private static void nonuniformPacking(CausalRockEvolutionCompiler.Declaration d) {
        var history=d.geology().declaration().history();int spacing=d.parentLimits().spacingMetres();
        var source=new NaturalSparseParentPlan.GeologicalSource(){
            @Override public String fingerprint(){return "qa-spatial-nonuniform-packing/"+d.geology().fingerprint();}
            @Override public String hostFingerprint(){return d.geology().fingerprint();}
            @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key,java.util.function.LongConsumer work){work.accept(1);return new NaturalSparseParentPlan.NodeData(d.geology().surfaceY(key.xMetres(spacing),key.zMetres(spacing)),0,key.kind()==NaturalSparseParentPlan.NodeKind.CENTRE?.3:.4,1,.8,d.forcing().parameters());}
            @Override public SparseRockModel.Profile rockProfile(SparseLandscapeEvolution.Node node,int maximum,java.util.function.LongConsumer work){var profile=GeologicalContinuousProfile.compile(history,node.xMetres(),node.zMetres(),d.minimumSourcedY(),node.bedrockYMetres(),maximum,work);work.accept(profile.intervals().size());return new SparseRockModel.Profile(node.id(),profile.intervals().stream().map(i->new SparseRockModel.Segment(i.lowY(),i.highY(),i.rock())).toList());}
            @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery q){return LAB.witness(q);}
        };
        var parent=NaturalSparseParentPlan.compileGeological(new NaturalSparseParentPlan.Identity(d.geology().declaration().seed(),"qa-spatial-nonuniform-packing",source.fingerprint(),d.geology().fingerprint(),1),List.of(new NaturalSparseParentPlan.Window("support",d.output())),source,d.evolution(),d.parentLimits(),d.maximumSegments());
        check(parent.status()==NaturalSparseParentPlan.Status.COMPLETE,"actual nonuniform-packing evolution");
        var nodal=SparseSedimentStratigraphy.compile(parent.evolution(),parent.plan(),NODAL).requireComplete();
        var spatial=SparseSpatialSedimentStratigraphy.compile(parent,nodal,SPATIAL).requireComplete();
        footprintOracles(parent,nodal,spatial);pointOracles(parent,nodal,spatial);
    }
    private static void cost(NaturalSparseParentPlan.Result parent,SparseSedimentStratigraphy.Program nodal){
        for(int i=0;i<3;i++)SparseSpatialSedimentStratigraphy.compile(parent,nodal,SPATIAL).requireComplete();
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();long[] ns=new long[8],bytes=new long[8];
        for(int i=0;i<8;i++){long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var p=SparseSpatialSedimentStratigraphy.compile(parent,nodal,SPATIAL).requireComplete();ns[i]=System.nanoTime()-start;bytes[i]=bean.getThreadAllocatedBytes(thread)-before;check(!p.fingerprint().isBlank(),"cost compile materialized");}
        System.out.println("SPATIAL_STRATA_COMPILE_COST elapsed_ns="+Arrays.toString(ns)+" thread_bytes="+Arrays.toString(bytes)+" warmups=3 samples=8 upstream_parent_and_nodal=false native=false full=false client=false retained_heap=UNMEASURED speedup=UNMEASURED");
    }
    private static void emptySediment(CausalRockEvolutionCompiler.Declaration base){
        var d=new CausalRockEvolutionCompiler.Declaration(base.geology(),base.epoch(),base.approvalEpoch(),base.output(),base.minimumSourcedY(),
                new CausalRockEvolutionCompiler.Forcing(0,.8,.35,new SparseLandscapeEvolution.Parameters(0,0,0,0)),base.evolution(),base.parentLimits(),base.maximumSegments(),base.particleLimits(),base.maximumCombinedWork());
        var p=CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSpatialStratified(CausalRockComponentCompiler.Manifest.from(d,Optional.empty()),d.output(),LAB,NODAL,SPATIAL),List.of()).requireComplete();
        var spatial=p.spatialSedimentStratigraphy().orElseThrow();var c=spatial.column(0,0,QUERY).requireComplete();
        check(c.layers().isEmpty()&&c.sourcedSolidMetres()==0&&c.representedSurfaceY()==c.bedrockY(),"executed empty layer support stays empty, not invented soil");
        var inventory=spatial.inventory(-64,-64,32,32,QUERY).requireComplete();check(inventory.layers().isEmpty()&&inventory.solidM3()==0&&inventory.massKg()==0&&inventory.bulkM3()==0,"positive-area empty-sediment integral");
        check(spatial.slice(0,0,c.bedrockY(),c.bedrockY()+1,QUERY).reason().equals("OUTSIDE_SOURCED_COLUMN"),"empty column cannot provide fake sourced slab");
    }
    private static void ownership(Object value,Set<Object> seen)throws Exception{
        if(value==null||!seen.add(value))return;
        check(!(value instanceof NaturalSparseParentPlan.Result)&&!(value instanceof SparseLandscapeEvolution.Result)&&!(value instanceof SparseLandscapeEvolution.Mesh)&&!(value instanceof SparseLandscapeEvolution.NodeState)&&!(value instanceof CausalRockComponentCompiler.Prepared)&&!(value instanceof CausalRockComponentCompiler.Manifest)&&!(value instanceof CausalRockEvolutionCompiler.Prepared)&&!(value instanceof CausalRockEvolutionCompiler.Declaration)&&!(value instanceof CausalDryProgram)&&!(value instanceof com.geolab.worldgen.geology.GeologicalHistory)&&!(value instanceof CausalWetCompiler.Exterior),"completed output retains no solver/source/history "+value.getClass());
        if(value instanceof Optional<?> o)ownership(o.orElse(null),seen);else if(value instanceof Map<?,?> map)for(var e:map.entrySet()){ownership(e.getKey(),seen);ownership(e.getValue(),seen);}else if(value instanceof Iterable<?> list)for(var e:list)ownership(e,seen);else if(value instanceof Object[] array)for(var e:array)ownership(e,seen);else if(value.getClass().getName().startsWith("com.geolab."))for(var f:value.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())){f.setAccessible(true);ownership(f.get(value),seen);}
    }
    private static void cancel(java.util.function.Supplier<?> action){var total=new AtomicInteger();PlanningCancellation.run(()->{total.incrementAndGet();return false;},action);for(int site:new int[]{1,total.get()/2,total.get()-1}){var n=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->n.incrementAndGet()>=site,action),"early/mid/late cancellation");}}
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    private static void close(double a,double b,String message){check(Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a-b)<=1e-8*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),message+": "+a+"/"+b);}
    private static void rejects(Class<? extends Throwable> type,Runnable action,String message){try{action.run();throw new AssertionError(message);}catch(Throwable t){if(!type.isInstance(t))throw t;checks++;}}
}
