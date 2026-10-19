package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.*;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.ScientificGenerationOptions;
import java.util.*;

public final class SeasonalSurfaceCoverTest {
    private static int checks;
    private static void check(boolean c,String why){checks++;if(!c)throw new AssertionError(why);}
    private static void blocked(Runnable r,String why){try{r.run();}catch(IllegalArgumentException|IllegalStateException expected){checks++;return;}throw new AssertionError(why);}
    public static void main(String[] args){
        coldSeasonForcingOracle();
        long seed=84;var field=new GeologicalField(seed,GeologicalField.Mode.SEDIMENTARY_STRUCTURE);
        var bounds=new StagedMetrePatch.Bounds(-16,-16,32,32);
        var climateReads=new java.util.concurrent.atomic.AtomicInteger();
        MetreRegionalEnvironment.ContinuousFields fields=new MetreRegionalEnvironment.ContinuousFields(){
            public Optional<GeologicalField> geology(){return Optional.of(field);}
            public MetreRegionalEnvironment.Control at(double x,double z){climateReads.incrementAndGet();return new MetreRegionalEnvironment.Control(1924,.6,.2,0,.1,0,0,-20,.006,1e-8,.7,0);}
        };
        var grid=new MetreRegionalEnvironment.Grid(-32,-32,5,5,16);
        var controls=new ArrayList<MetreRegionalEnvironment.Control>();
        for(int i=0;i<25;i++)controls.add(fields.at(0,0));
        var common=MetreRegionalEnvironment.freezeContinuous(seed,"cold-snow",field.fingerprint(),MetreRegionalEnvironment.Reference.scientific(),grid,controls,100,fields);
        var dry=common.hostPatch(bounds,1024);
        var ledger=SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("geolab:geological-substrate",field.fingerprint(),1024,1024)));
        int frozenReads=climateReads.get();
        for(int i=0;i<100;i++)ledger.finalSurfaceY(dry,-1,-1);
        check(climateReads.get()==frozenReads,"Bed queries replan snow climate");
        var snow=ledger.seasonalAt(-1,-1).orElseThrow();
        check(snow.snowLayers()>0&&snow.snowLayers()<8,"No finite partial snow");
        check(Math.abs(snow.priorWaterM3()-snow.retainedSnowWaterM3()-snow.exportedWaterM3()-snow.unallocatedWaterM3())<1e-12,"Season water not closed");
        check(snow.poreIceWaterM3()==0,"Dry prior season invented pore ice");
        check(ledger.mineralSurfaceY(dry,-1,-1)==900,"Snow moves the mineral debit surface");
        check(ledger.finalSurfaceY(dry,-1,-1)==901+snow.snowLayers()/8d,"Snow face differs from vanilla geometry");
        var neighbor=new SeasonalSurfaceCover(common,new StagedMetrePatch.Bounds(-8,-8,16,16),(x,z)->900);
        check(neighbor.at(-1,-1).equals(snow),"Absolute shared column differs by observation bounds");
        var steep=new SeasonalSurfaceCover(common,bounds,(x,z)->900+x);
        check(steep.at(-1,-1).snowLayers()==0,"Steep slope creates snow");
        var slot=new SpatialMetrePlanCompiler.Slot("snow",bounds);
        var parent=new SpatialMetrePlanCompiler.Parent("snow-fixture",bounds,field.fingerprint(),"no-liquid",List.of(slot),ExhibitSelection.Mode.PRODUCTION_NATURAL);
        var classifier=new SpatialMetrePlanCompiler.FinalGeometryClassifier(){
            public String version(){return "snow-fixture-v1";}
            public SpatialMetrePlanCompiler.FinalClassification observe(SpatialMetrePlanCompiler.Geometry g,int n){return new SpatialMetrePlanCompiler.FinalClassification(SpatialMetrePlanCompiler.FinalRole.ORDINARY,"cold",g.materials().fingerprint(),"independent prior water");}
        };
        var frozen=SpatialMetrePlanCompiler.freezeNaturalSoftTarget(common,100,field.fingerprint(),new SpatialMetrePlanCompiler.Criteria(24,32),List.of(parent),List.of(),classifier,ScientificGenerationOptions.REGIONAL_ALPINE_MATERIAL_MODEL);
        var compiled=frozen.compile(List.of(new SpatialMetrePlanCompiler.Geometry("snow","dry",dry,null,ledger)));
        var source=NativeMetreColumnSource.bind(compiled.world(),compiled.contract(),compiled.provider(),compiled.bindings());
        var snapshot=source.chunkSnapshot(-1,-1);var column=snapshot.column(15,15);
        check(column.snowLayers()==snow.snowLayers()&&column.solidTopY()==901,"Snow missing from approved columns");
        check(snapshot.intervals(15,15).stream().anyMatch(i->i.occupancy()==ChunkColumnSnapshot.Occupancy.SNOW&&i.minY()==901&&i.maxY()==901),"Snow occupancy lost");
        int[] state={0},writes={0},leases={0};
        NativeSnowBlockWriter.Access access=new NativeSnowBlockWriter.Access(){
            public boolean matches(int y,int layers){return state[0]==layers;}
            public boolean placeholder(int y){return state[0]==0;}
            public boolean setSnow(int y,int layers){state[0]=layers;writes[0]++;return true;}
        };
        snapshot.withWriteLease(()->NativeSnowBlockWriter.write(column,-2048,6143,access,()->leases[0]++));
        check(state[0]==snow.snowLayers()&&writes[0]==1&&leases[0]==1,"Wrong snow layers or missing authorization");
        snapshot.withWriteLease(()->NativeSnowBlockWriter.write(column,-2048,6143,access,()->leases[0]++));
        check(writes[0]==1,"Snow re-realization is not idempotent");
        state[0]=-1;blocked(()->NativeSnowBlockWriter.write(column,-2048,6143,access,()->{}),"Snow overwrites an edit");
        blocked(()->new NativeMetreColumnSource.Column(column.surfaceY(),column.solidTopY(),OptionalInt.of(905),"bad","bad",column.substrateTopY(),column.deposits(),0,column.rocks(),column.seasonal()),"Snow shares liquid current phase");
        System.out.println("SEASONAL_SURFACE_COVER_OK checks="+checks+" snowLayers="+snow.snowLayers()+" negative_column=true actual_game=false");
    }
    private static void near(double actual,double expected,String why){check(Math.abs(actual-expected)<1e-12,why);}
    private static void coldSeasonForcingOracle(){
        var field=new GeologicalField(84,GeologicalField.Mode.SEDIMENTARY_STRUCTURE);
        var bounds=new StagedMetrePatch.Bounds(-1,-1,3,3);
        var grid=new MetreRegionalEnvironment.Grid(-2,-2,5,5,1);
        var control=new MetreRegionalEnvironment.Control(1924,.6,.2,0,.1,0,0,-5,0,1e-8,1,0);
        var common=MetreRegionalEnvironment.freezeContinuous(84,"cold-season-oracle",field.fingerprint(),
                MetreRegionalEnvironment.Reference.scientific(),grid,Collections.nCopies(25,control),100,
                new MetreRegionalEnvironment.ContinuousFields(){
                    public Optional<GeologicalField> geology(){return Optional.of(field);}
                    public MetreRegionalEnvironment.Control at(double x,double z){return control;}
                });
        // Independent per-column water account: 1e-8 * 180 * 86400, retained at 250 kg/m3.
        var cold=CryosphereMaterial.allocate(1e-8,180*86400d,-5,0,.6,0,false,SeasonalSurfaceCover.EPOCH);
        check(cold.snowLayers()==2,"Independent cold-season layer count");
        near(cold.priorWaterM3(),.15552,"Independent prior-season source");
        near(cold.retainedSnowWaterM3(),.0625,"Independent retained water");
        near(cold.exportedWaterM3(),.062208,"Independent exported water");
        near(cold.unallocatedWaterM3(),.030812,"Independent unallocated water");
        var cover=new SeasonalSurfaceCover(common,bounds,(x,z)->900);
        for(int z=-1;z<=1;z++)for(int x=-1;x<=1;x++){
            near(common.climateAtHeight(x,900,z).temperatureC(),-5,"Unshifted fixture temperature");
            var shifted=cover.at(x,z);
            // Characterize the known v2 semantic defect, not a scientific acceptance assertion.
            near(shifted.temperatureC(),10,"Current warm-season offset is still present");
            check(shifted.snowLayers()==0,"Current shifted cover has no cold-season snow");
            near(shifted.exportedWaterM3(),.15552,"Current shifted cover exports the entire source");
        }
        System.out.println("SEASONAL_FORCING_AUDIT cold_layers=2 current_cover_layers=0 cold_season_semantics_consistent=false production_recipe_changed=false");
    }
}
