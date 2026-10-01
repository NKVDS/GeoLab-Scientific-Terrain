package com.geolab.worldgen.metre;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.ToDoubleBiFunction;
import static com.geolab.worldgen.metre.MetreGenerationEvents.Stage;

/** Synthetic regional/one-metre witnesses; no Minecraft chunk or player claim. */
public final class NativeMetreRegionalOrganisationTest {
    private static int assertions;
    private static MetreRegionalEnvironment environment(String id,MetreRegionalEnvironment.Grid grid,
                                                         ToDoubleBiFunction<Integer,Integer> altitude) {
        var controls=new ArrayList<MetreRegionalEnvironment.Control>();
        for(int z=0;z<grid.depth();z++)for(int x=0;x<grid.width();x++){
            int ax=Math.toIntExact(grid.minX()+(long)x*grid.stepMetres()),az=Math.toIntExact(grid.minZ()+(long)z*grid.stepMetres());
            controls.add(new MetreRegionalEnvironment.Control(altitude.applyAsDouble(ax,az),.7,.4,.3,.2,.1,.8,20,.0065,1e-7,.3,2.8));
        }
        return MetreRegionalEnvironment.freeze(87,id,MetreRegionalEnvironment.Reference.scientific(),grid,controls,512);
    }
    public static void main(String[] args)throws Exception {
        datum();macroAndWindows();crossWindowDrainage();largeRegionalScan();
        System.out.println("NATIVE_METRE_REGIONAL_ORGANISATION_OK assertions="+assertions+" synthetic_region=true actual_chunks=false");
    }
    private static void datum() {
        var r=MetreRegionalEnvironment.Reference.scientific();
        check(r.seaLevelY()==-1024&&r.metresPerBlock()==1,"approved datum and exact native scale");
        check(r.worldY(0)==-1024&&r.worldY(-476)==-1500&&r.worldY(5024)==4000,"full sea and land allocation");
        check(r.worldY(600)==-424&&r.worldY(1500)==476,"valley search altitude maps to world coordinates");
        rejects(()->new MetreRegionalEnvironment.Reference(r.world(),0,1,r.valleySearch(),r.ridgeSearch(),r.focalPeakSearch()),"old sea-zero reference cannot enter new common V4");
        var common=environment("sea-to-highland",new MetreRegionalEnvironment.Grid(-10,-10,3,2,100),(x,z)->x==-10?-476:x==90?0:5024);
        check(common.height(-10,0)==-1500&&common.height(90,0)==-1024&&common.height(190,0)==4000,"actual controls preserve one-metre elevation without clipping");
        check(common.sample(90,0).temperatureC()==20,"sea-level climate temperature is evaluated at altitude zero");
        var survey=common.survey(r.valleySearch(),new StagedMetrePatch.Bounds(-10,0,201,1),201);
        check(!survey.eligible().isEmpty()&&survey.eligible().stream().allMatch(p->p.groundY()>=-424&&p.groundY()<=476),"fine eligibility uses altitude, not world Y");
    }
    private static void macroAndWindows() {
        var common=environment("interior-control-peak",new MetreRegionalEnvironment.Grid(-100,-100,5,5,100),
                (x,z)->x==100&&z==100?3500:200);
        var domain=new StagedMetrePatch.Bounds(-99,-99,299,299);
        var settings=new MetreRegionalOrganisation.Settings(256,16,4,2000);
        var region=MetreRegionalOrganisation.freeze(common,domain,settings);
        check(region.controlCells().size()==9&&region.windows().size()==4,"macro cells and globally anchored work windows are distinct");
        var core=region.windows().stream().filter(w->w.column()==0&&w.row()==0).findFirst().orElseThrow();
        check(core.altitude().maximumMetres()==3500,"interior control knot cannot be missed by window-corner screening");
        check(region.windows(common.reference().focalPeakSearch()).contains(core),"macro range retains potential focal peak support");
        var ownership=new HashSet<MetreCatchmentDiscovery.Point>();
        for(var window:region.windows()){
            var b=window.columns();
            for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++)
                check(ownership.add(new MetreCatchmentDiscovery.Point(b.minX()+x,b.minZ()+z)),"one owner per native column, including negative coordinates");
        }
        check(ownership.size()==299*299,"work windows cover the complete requested domain without gaps");
        check(region.windows().stream().anyMatch(w->w.column()==-1&&w.row()==-1),"negative coordinates use floor division");
        var replay=MetreRegionalOrganisation.freeze(common,domain,new MetreRegionalOrganisation.Settings(256,32,8,4000));
        check(region.fingerprint().equals(replay.fingerprint())&&region.windows().equals(replay.windows()),"nonbinding budget changes do not change organisation identity");
        var host=region.hostPatch(new StagedMetrePatch.Bounds(0,0,5,5),25);
        check(host.lineage().orElseThrow().contains(Stage.REGIONAL_ORGANISATION)&&host.stagedHostHeight(0,0)==common.height(0,0),"existing and future dry processes inherit real organisation");
        rejects(()->region.survey(core,common.reference().focalPeakSearch(),1),"partial fine survey cannot declare eligibility or absence");
        rejects(()->MetreRegionalOrganisation.freeze(common,domain,new MetreRegionalOrganisation.Settings(256,16,3,2000)),"window budget fails rather than returning a partial plan");
        rejects(()->MetreRegionalOrganisation.freeze(common,domain,new MetreRegionalOrganisation.Settings(256,8,4,2000)),"complete control-cell budget");
        rejects(()->MetreRegionalOrganisation.freeze(common,domain,new MetreRegionalOrganisation.Settings(256,16,4,1)),"complete macro field sample budget");
        rejects(()->MetreRegionalOrganisation.freeze(common,new StagedMetrePatch.Bounds(-100,-100,300,300),settings),"missing outer halo cannot be fabricated");
        rejects(()->MetreRegionalOrganisation.freeze(common,new StagedMetrePatch.Bounds(Integer.MAX_VALUE-3,0,3,3),settings),"coordinate/support overflow remains rejected");
    }
    private static double smallTerrain(int x,int z) {
        int r=Math.max(Math.abs(x),Math.abs(z));double y=r<=3?100+8*x*x+4*(z+3):500-10*(Math.abs(x)+Math.abs(z))+x*.001+z*.002;
        if(x==0&&z>=-6&&z<=-3)y=100+5*(z+3);return y;
    }
    private static void crossWindowDrainage()throws Exception {
        var common=environment("cross-window-basin",new MetreRegionalEnvironment.Grid(-9,-9,19,19,1),(x,z)->smallTerrain(x,z));
        var domain=new StagedMetrePatch.Bounds(-7,-7,15,15);
        var settings=new MetreCatchmentDiscovery.TopographicSettings(289,100000,3);
        var region=MetreRegionalOrganisation.freeze(common,domain,new MetreRegionalOrganisation.Settings(3,300,36,4000));
        var drainage=region.discoverTopographic(settings);var found=drainage.catchment();
        var alternate=MetreRegionalOrganisation.freeze(common,domain,new MetreRegionalOrganisation.Settings(7,300,16,4000)).discoverTopographic(settings);
        check(found.evidence().fingerprint().equals(alternate.catchment().evidence().fingerprint())&&found.cells().equals(alternate.catchment().cells()),"work-window size cannot change actual D8 support or outlet");
        check(found.evidence().integratedRechargeCubicMetresPerSecond()==0&&!found.evidence().authorizesWaterBudget(),"regional geometry never credits climate as recharge");
        int crosses=0;
        for(var p:found.cells()){
            var q=found.downstream(p.x(),p.z());
            if(Math.floorDiv(p.x(),3)!=Math.floorDiv(q.x(),3)||Math.floorDiv(p.z(),3)!=Math.floorDiv(q.z(),3))crosses++;
        }
        check(crosses>0,"actual selected flow crosses internal work windows");
        var compiled=drainage.compile("regional-basin","real-port",new MetreCatchmentCompiler.Settings(3,.01,1,289,289));
        check(compiled.evidence().drainage().contributingAreaSquareMetres()==found.cells().size(),"each actual mask square metre credited exactly once");
        var dry=compiled.stage(new StagedMetrePatch.Bounds(0,0,1,1),1);
        var tree=dry.lineage().orElseThrow();
        for(var stage:List.of(Stage.REGIONAL_ORGANISATION,Stage.REGIONAL_DRAINAGE,Stage.CATCHMENT,Stage.VALLEY))check(tree.contains(stage),"existing valley stage consumes regional evidence: "+stage);
        check(dry.stagedHostHeight(0,0)==common.height(0,0)&&dry.stagedHeight(0,0)<=common.height(0,0),"valley retains the original common host");
        check(compiled.withGrades(java.util.Map.of()).stage(new StagedMetrePatch.Bounds(0,0,1,1),1).lineage().orElseThrow().contains(Stage.REGIONAL_DRAINAGE),"profile continuation retains regional parent");
        rejects(()->region.discoverTopographic(new MetreCatchmentDiscovery.TopographicSettings(288,100000,3)),"fine regional sample budget is unknown");
        rejects(()->region.discoverTopographic(new MetreCatchmentDiscovery.TopographicSettings(289,10,3)),"fine regional work budget is unknown");
        var flat=environment("unobserved-outer-flat",common.grid(),(x,z)->100);
        var flatRegion=MetreRegionalOrganisation.freeze(flat,domain,new MetreRegionalOrganisation.Settings(3,300,36,4000));
        rejects(()->flatRegion.discoverTopographic(settings),"outer connected flat cannot be closed by internal windows");
        Files.createDirectories(Path.of("build/metre-region"));
        var lines=new ArrayList<String>();lines.add("seaLevelY="+common.reference().seaLevelY());lines.add("windows="+region.windows().size()+" crossedRoutingEdges="+crosses);lines.add(found.evidence().toString());
        for(var node:tree.nodes())lines.add(node.stage()+" "+node.id()+" parents="+node.parents()+" artifact="+node.artifactFingerprint());
        Files.write(Path.of("build/metre-region/organisation-witness.txt"),lines);
    }
    private static void largeRegionalScan() {
        // Exact 1km-square regional scan around a 601m-wide enclosed
        // basin with a sampled short downhill outlet. Its true mask exceeds
        // the old local sample cap; outward drainage surrounds the divide.
        var search=new MetreCatchmentDiscovery.Search(-500,-500,1001,1001);
        int samples=1003*1003;var reads=new AtomicInteger();
        var budget=new MetreCatchmentDiscovery.TopographicSettings(samples,100000000,3);
        MetreCatchmentDiscovery.Host host=(x,z)->{
            reads.incrementAndGet();
            int r=Math.max(Math.abs(x),Math.abs(z));
            double y=r<=300?100+.01*x*x+.1*(z+300):1700-Math.abs(x)-Math.abs(z)+x*.0001+z*.0002;
            if(x==0&&z>=-306&&z<=-300)y=100+.2*(z+300);
            return MetreCatchmentDiscovery.Sample.dry(y,0);
        };
        var found=MetreCatchmentDiscovery.discoverRegionalTopographic(search,host,budget,256);
        check(reads.get()==samples&&found.evidence().sampledCells()==samples,"1,006,009 real one-metre samples including halo, no scale reduction");
        check(found.evidence().areaSquareMetres()==found.cells().size()&&found.boundary().stream().filter(b->b.kind()==MetreCatchmentDiscovery.EdgeKind.OUTLET).count()==1,"regional scan produces an actual single-outlet mask instead of declaring the square a watershed");
        check(found.contains(0,0)&&found.evidence().areaSquareMetres()>262144&&found.evidence().areaSquareMetres()<1001L*1001,"real closed basin exceeds local cap without claiming the observation square");
        rejects(()->MetreCatchmentDiscovery.discoverTopographic(search,host,budget),"legacy local entry remains bounded at 262144 samples");
        var before=reads.get();
        rejects(()->MetreCatchmentDiscovery.discoverRegionalTopographic(search,host,new MetreCatchmentDiscovery.TopographicSettings(samples-1,100000000,3),256),"regional insufficient sample budget fails before reads");
        check(reads.get()==before,"no partial large regional scan returned on preflight failure");
        System.out.println("REGIONAL_ONE_METRE_SCAN samples="+samples+" selectedMaskCells="+found.cells().size()+" outlet="+found.outlet().cell()+" waterAuthority=false");
    }
    private static void check(boolean ok,String message){assertions++;if(!ok)throw new AssertionError(message);}
    private static void rejects(Runnable operation,String message){
        try{operation.run();throw new AssertionError("Expected rejection: "+message);}catch(IllegalArgumentException|IllegalStateException expected){assertions++;}
    }
}
