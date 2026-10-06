package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.v3.StaticBasinSolver;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.Point;
import static com.geolab.worldgen.metre.MetreGenerationEvents.Stage;

/** Native V4 synthetic geometry/stock/water regressions. No game chunks,
 * Minecraft build, calibrated landscape or 79-group acceptance is claimed. */
public final class NativeMetreLakeBatchTest {
    private static int assertions;
    private static final int N=65*65;
    private static final StagedMetrePatch.Bounds B=new StagedMetrePatch.Bounds(-32,-32,65,65);
    private static final ArrayList<String> report=new ArrayList<>();
    @FunctionalInterface private interface Host {double y(int x,int z);}
    private static MetreRegionalEnvironment environment(String id,int width,Host h){
        var g=new MetreRegionalEnvironment.Grid(-32,-32,width,65,1);var controls=new ArrayList<MetreRegionalEnvironment.Control>();var r=MetreRegionalEnvironment.Reference.scientific();
        for(int z=-32;z<=32;z++)for(int x=-32;x<-32+width;x++)controls.add(new MetreRegionalEnvironment.Control(r.altitude(h.y(x,z)),.7,.4,.3,.2,.1,.8,20,.0065,1e-7,.3,2.8));
        return MetreRegionalEnvironment.freeze(81,id,r,g,controls,1024);
    }
    private static double hill(int x,int z){return x<=32?100+4*Math.max(0,35-4*Math.abs(x+26)-4*Math.abs(z)):(x<98?100+.5*(x-33):100);}
    private static MetreLakeBasinCompiler.Cut cut(StagedMetrePatch base,String id,MetreLakeBasinCompiler.Kind kind,int x,int z,double length,double width,double removal,double skew){
        var common=base.lineage().orElseThrow().environment();return new MetreLakeBasinCompiler.Cut(id,base.witness().patchFingerprint(),kind==MetreLakeBasinCompiler.Kind.OUTLET_NOTCH?common.fingerprint():common.ancientIceEvidence(),kind,new Point(x,z),new Point(x-1,z),new Point(x+(kind==MetreLakeBasinCompiler.Kind.OUTLET_NOTCH?3:1),z),length,width,removal,skew);
    }
    private static StagedMetreHydrology.Parent parent(StagedMetrePatch dry,SpatialMetreMaterialLedger m,String id,int sx,int sz,double recharge,double leak,double receiving){
        var b=dry.bounds();var outlets=new ArrayList<StagedMetreHydrology.Outlet>();for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++)if(x==0||z==0||x==b.width()-1||z==b.depth()-1){int ax=b.minX()+x,az=b.minZ()+z;outlets.add(new StagedMetreHydrology.Outlet("port/"+x+"/"+z,ax,az,m==null?dry.stagedHeight(ax,az):m.finalSurfaceY(dry,ax,az)));}
        return new StagedMetreHydrology.Parent(id,dry.lineage().orElseThrow().environment().fingerprint(),dry.witness().patchFingerprint(),sx,sz,outlets,new StaticBasinSolver.WaterBudget(recharge,leak,receiving));
    }
    private static MetreLakeFloorCompiler.Result floor(StagedMetrePatch dry,MetreErosionInventory inventory,List<MetreLakeFloorCompiler.Body> bodies,List<MetreLakeFloorCompiler.ProtectedChannel> channels){
        var exports=inventory.sources().stream().filter(source->source.solidCubicMetres()>0).map(source->new MetreLakeFloorCompiler.ExportIntent(source.id(),new Point(-26,0),new Point(32,5),new Point(33,5),dry.lineage().orElseThrow().environment().height(33,5),dry.lineage().orElseThrow().environment().fingerprint())).toList();
        return MetreLakeFloorCompiler.compile(dry,inventory,bodies,channels,exports,N,16,200,2_000_000,2_000_000);
    }
    private static MetreLakeFloorCompiler.Body body(StagedMetrePatch dry,String id,MetreLakeFloorCompiler.Kind kind,int x,int z,double thickness,Optional<MetreLakeFloorCompiler.Inflow> inflow){
        var e=dry.lineage().orElseThrow().environment();return new MetreLakeFloorCompiler.Body(id,dry.witness().patchFingerprint(),kind,"donor",new Point(-26,0),
                new MetreDebrisGeometry.Footprint(new Point(x,z),0,5,4,kind==MetreLakeFloorCompiler.Kind.CONE_INTRUSION?MetreDebrisGeometry.Shape.CONE:MetreDebrisGeometry.Shape.APRON),thickness,.2,
                kind==MetreLakeFloorCompiler.Kind.FINE_SHALLOWS||kind==MetreLakeFloorCompiler.Kind.INFLOW_FAN?SpatialMetreMaterialLedger.DepositMaterial.CLAY:SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE,
                kind==MetreLakeFloorCompiler.Kind.MORAINE_CONTROL?e.ancientIceEvidence():e.fingerprint(),inflow);
    }
    private record Funded(MetreRegionalEnvironment common,StagedMetrePatch dry,MetreErosionInventory inventory){}
    private static Funded funded(boolean outlet){
        var common=environment("funded-native-lakes/"+outlet,325,(x,z)->outlet&&z==0&&x>=20&&x<=32?70:hill(x,z));var host=common.hostPatch(B,N);
        var channelRaw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(host.stagedHostHeight(x,z),host.stagedHeight(x,z)-(z==0&&x>=-12&&x<=12?2:0)),"pre-existing-channel",B,N);
        var valley=MetreGenerationEvents.derive(host,channelRaw,Stage.VALLEY,"pre-existing-channel");
        var basin=MetreLakeBasinCompiler.compile(valley,List.of(cut(valley,"broad-real-bed",MetreLakeBasinCompiler.Kind.BROAD,0,0,18,14,30,0)),N,8,N*8L);
        var donorBounds=new StagedMetrePatch.Bounds(-28,-2,5,5);
        var raw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(basin.dry().stagedHostHeight(x,z),basin.dry().stagedHeight(x,z)-(MetreDebrisGeometry.contains(donorBounds,new Point(x,z))?10:0)),"measured-independent-donor",B,N);
        var dry=MetreGenerationEvents.derive(basin.dry(),raw,Stage.GEOMORPHIC_DRY,"measured-independent-donor");
        var stockRaw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(basin.dry().stagedHeight(x,z),dry.stagedHeight(x,z)),"incremental-stock",donorBounds,25);
        var stock=MetreGenerationEvents.incrementalSource(basin.dry(),stockRaw);
        return new Funded(common,dry,new MetreErosionInventory(List.of(new MetreErosionInventory.Source("donor",stock))));
    }
    public static void main(String[] args)throws Exception{
        basinAxes();wetDryAndMultiple();fundedFloorsAndShore();controlsAndNecks();channels();history();approval();largeAndNegative();
        Files.createDirectories(Path.of("build/metre-lakes"));Files.write(Path.of("build/metre-lakes/observations.txt"),report);
        System.out.println("NATIVE_METRE_LAKE_BATCH_OK assertions="+assertions+" synthetic_native_geometry=true actual_chunks=false");
    }
    private static void basinAxes(){
        var common=environment("basin-axes",65,(x,z)->100);var base=common.hostPatch(B,N);
        for(var kind:MetreLakeBasinCompiler.Kind.values()){
            double width=kind==MetreLakeBasinCompiler.Kind.BROAD?14:kind==MetreLakeBasinCompiler.Kind.SHALLOW?12:5;double removal=kind==MetreLakeBasinCompiler.Kind.SHALLOW?3:24;
            var proposal=cut(base,"axis/"+kind,kind,kind==MetreLakeBasinCompiler.Kind.OFFSET_TROUGH?5:0,0,18,width,removal,kind==MetreLakeBasinCompiler.Kind.UNEQUAL_ENDS?.45:0);
            var result=MetreLakeBasinCompiler.compile(base,List.of(proposal),N,8,N*8L);
            check(result.addedRemovedBlocks()>0&&result.dry().stagedHostHeight(0,0)==100,"actual subtractive "+kind);
            check(result.dry().stagedHeight(proposal.centre().x()+18,0)==base.stagedHeight(proposal.centre().x()+18,0),"smooth compact unchanged edge "+kind);
            if(kind==MetreLakeBasinCompiler.Kind.UNEQUAL_ENDS)check(result.dry().stagedHeight(-5,0)!=result.dry().stagedHeight(5,0),"actual unequal ends");
            if(kind==MetreLakeBasinCompiler.Kind.OFFSET_TROUGH)check(result.dry().stagedHeight(5,0)<result.dry().stagedHeight(-5,0),"offset is in surviving bed");
            var water=StagedMetreHydrology.compile(result.dry(),parent(result.dry(),null,"axes-water",proposal.centre().x(),0,10,0,50),N);
            check(water.witness().quantizedWaterBlocks()>0,"independent water on cut "+kind);report.add(kind+" removed="+result.addedRemovedBlocks()+" water="+water.witness().quantizedWaterBlocks());
        }
        var flat=StagedMetreHydrology.compile(base,parent(base,null,"ordinary-flat",0,0,10,0,50),N);check(flat.witness().state()==StaticBasinSolver.State.OPEN_DRAINAGE&&flat.witness().quantizedWaterBlocks()==0,"ordinary shallow host is not deepened to fulfill a lake quota");
        var duplicate=cut(base,"same",MetreLakeBasinCompiler.Kind.BROAD,0,0,18,14,20,0);
        rejects(()->MetreLakeBasinCompiler.compile(base,List.of(duplicate,duplicate),N,8,N*8L),"duplicate cut stock");
        rejects(()->MetreLakeBasinCompiler.compile(base,List.of(duplicate),N-1,8,N*8L),"no partial basin survey");
        var result=MetreLakeBasinCompiler.compile(base,List.of(duplicate),N,8,N*8L);var source=result.measuredSource("new-removal",new StagedMetrePatch.Bounds(-18,-14,37,29),2000);
        check(source.solidCubicMetres()==result.addedRemovedBlocks(),"new erosion is measured once, without prior removal credit");
        var nested=new MetreLakeBasinCompiler.Cut("local-subbasin",result.dry().witness().patchFingerprint(),common.ancientIceEvidence(),MetreLakeBasinCompiler.Kind.SUBBASIN,new Point(5,0),new Point(6,0),new Point(4,0),6,3,8,0);
        var local=MetreLakeBasinCompiler.compile(result.dry(),List.of(nested),N,8,N*8L);var newStock=local.measuredSource("local-increment-only",new StagedMetrePatch.Bounds(-1,-3,13,7),100);
        check(newStock.solidCubicMetres()==local.addedRemovedBlocks()&&local.dry().witness().removedCubicMetres()>newStock.solidCubicMetres(),"real local subbasin credits only new cuts inside older broader bed");
        var eccentric=MetreLakeBasinCompiler.compile(base,List.of(cut(base,"eccentric-basin",MetreLakeBasinCompiler.Kind.OFFSET_TROUGH,5,0,18,5,24,0)),N,8,N*8L).dry();
        var shifted=StagedMetreHydrology.compile(eccentric,parent(eccentric,null,"eccentric-water",5,0,10,0,50),N);double sum=0;long columns=0;
        for(int z=-32;z<=32;z++)for(int x=-32;x<=32;x++)if(shifted.stagedColumn(x,z).waterFirstAirY().isPresent()){sum+=x;columns++;}
        check(sum/columns>4.9,"eccentric lake position is observed from realized wet cells");
    }
    private static void wetDryAndMultiple(){
        var common=environment("saddle-basins",65,(x,z)->100);var base=common.hostPatch(B,N);
        var cuts=List.of(cut(base,"west",MetreLakeBasinCompiler.Kind.BROAD,-9,0,16,12,30,0),cut(base,"east",MetreLakeBasinCompiler.Kind.BROAD,9,0,16,12,30,0));
        var dry=MetreLakeBasinCompiler.compile(base,cuts,N,8,N*8L).dry();var zeroRaw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(dry.stagedHeight(x,z),dry.stagedHeight(x,z)),"zero-stock",new StagedMetrePatch.Bounds(-30,-30,1,1),1);var empty=new MetreErosionInventory(List.of(new MetreErosionInventory.Source("zero-stock",MetreGenerationEvents.incrementalSource(dry,zeroRaw))));var floor=floor(dry,empty,List.of(),List.of());
        var high=floor.solve(List.of(parent(dry,floor.materials(),"shared",-9,0,20,0,50)),N,4,N*4L);var highObs=MetreLakeObservation.observe(floor,high,N,100000);
        check(highObs.lakes().size()==1&&!highObs.shores().isEmpty(),"double bays share one actual lake head above saddle");
        var west=parent(dry,floor.materials(),"separate-west",-9,0,10,1,75);var east=parent(dry,floor.materials(),"separate-east",9,0,10,1,75);
        var low=floor.solve(List.of(west,east),N,4,N*4L);var lowObs=MetreLakeObservation.observe(floor,low,N,100000);
        check(lowObs.lakes().size()==2&&low.witness().state()==StaticBasinSolver.State.COMPOSITE,"real dry saddle separates independently supplied basins");
        rejects(()->floor.solve(List.of(parent(dry,floor.materials(),"double-west",-9,0,20,0,50),parent(dry,floor.materials(),"double-east",9,0,20,0,50)),N,4,N*4L),"connected lake cannot count two budgets");
        var dryWater=floor.solve(List.of(parent(dry,floor.materials(),"dry-state",-9,0,0,0,50)),N,4,N*4L);check(dryWater.witness().state()==StaticBasinSolver.State.DRY_BASIN&&dryWater.witness().quantizedWaterBlocks()==0,"no recharge is a dry basin");
        var absorbed=floor.solve(List.of(parent(dry,floor.materials(),"absorbed",-9,0,1,1,50)),N,4,N*4L);check(absorbed.witness().quantizedWaterBlocks()==0&&absorbed.witness().groundwaterOutflow()==1,"leakage can consume recharge without creating lake blocks");
        var wetFloor=floor.solve(List.of(parent(dry,floor.materials(),"thin-wet",-9,0,.5,1,80)),N,4,N*4L);check(MetreLakeObservation.observe(floor,wetFloor,N,100000).subVoxelWetColumns()>0&&wetFloor.witness().continuousWaterVolume()>0&&wetFloor.witness().quantizedWaterBlocks()==0,"sub-block wet floor does not manufacture a full water voxel");
        check(low.witness().surfaceOutflow()==0&&low.witness().groundwaterOutflow()==20,"separate leaking lakes have no surface outflow and conserve recharge");
        report.add("saddle connected="+highObs.lakes().size()+" separate="+lowObs.lakes().size()+" highWater="+high.witness().quantizedWaterBlocks()+" lowWater="+low.witness().quantizedWaterBlocks());
    }
    private static void fundedFloorsAndShore(){
        var f=funded(false);var before=StagedMetreHydrology.compile(f.dry(),parent(f.dry(),null,"diagnostic",0,0,40,0,50),N);
        for(var kind:MetreLakeFloorCompiler.Kind.values()){
            var inflow=kind==MetreLakeFloorCompiler.Kind.INFLOW_FAN?Optional.of(new MetreLakeFloorCompiler.Inflow(before,5,50,10)):Optional.<MetreLakeFloorCompiler.Inflow>empty();
            var body=body(f.dry(),"floor/"+kind,kind,-13,0,kind==MetreLakeFloorCompiler.Kind.THIN_COVER?2:5,inflow);
            var floor=floor(f.dry(),f.inventory(),List.of(body),List.of());var water=floor.solve(List.of(parent(f.dry(),floor.materials(),"final",0,0,40,0,50)),N,4,N*4L);
            var observed=MetreLakeObservation.observe(floor,water,N,100000);
            check(floor.balances().values().stream().allMatch(balance->balance.measuredSolid()==balance.depositedSolid()+balance.exportedSolid()),"all released solid is deposited or transferred through observed outlet");
            check(!floor.materials().deposits().isEmpty()&&floor.materials().demand().values().stream().mapToLong(Long::longValue).sum()<=250,"actual funded "+kind);
            check(observed.shores().stream().anyMatch(edge->edge.actualDepositId().equals(body.id()))&&water.witness().quantizedWaterBlocks()<before.witness().quantizedWaterBlocks(),"water intersects actual deposited bed "+kind);
            check(observed.lakes().get(0).maximumDepth()>5&&observed.bareColumns()>0,"deep residual and bare counterexample remain "+kind);
            if(kind==MetreLakeFloorCompiler.Kind.INFLOW_FAN){
                check(water.lineage().orElseThrow().contains(Stage.BASIN_WATER_DIAGNOSTIC),"inlet diagnostic precedes executed sediment and final water");
                var replayWater=StagedMetreHydrology.compile(f.dry(),before.parent(),N);var replayBody=body(f.dry(),body.id(),kind,-13,0,5,Optional.of(new MetreLakeFloorCompiler.Inflow(replayWater,5,50,10)));
                check(floor(f.dry(),f.inventory(),List.of(replayBody),List.of()).materialTrace().fingerprint().equals(floor.materialTrace().fingerprint()),"recreated numeric inlet diagnostic has stable identity across objects");
            }
            if(kind==MetreLakeFloorCompiler.Kind.FINE_SHALLOWS||kind==MetreLakeFloorCompiler.Kind.INFLOW_FAN)check(observed.wetFineColumns()>0,"actual wet clay floor");
            if(kind==MetreLakeFloorCompiler.Kind.THIN_COVER) {
                var actualControls=com.geolab.worldgen.natural.RegionalLakeControls.observeNativeFloor(water,floor);
                check(actualControls.complete()&&actualControls.controls().stream().allMatch(c->c.kind()==com.geolab.worldgen.natural.RegionalLakeControls.Kind.BEDROCK),"unrelated shoreline sediment does not become an untyped dam obligation");
            }
            rejects(()->MetreLakeFloorCompiler.compile(f.dry(),f.inventory(),List.of(body),List.of(),N,16,200,2_000_000,2_000_000),"unplaced solid requires an independently observed export");
            rejects(()->before.requireMaterials(floor.materials()),"bare-bed water cannot approve post-fill solids");
            report.add(kind+" stock=250 deposit="+floor.materials().deposits().get(0).bulkCubicMetres()+" finalWater="+water.witness().quantizedWaterBlocks()+" shores="+observed.shores().size());
        }
        var tooMuch=body(f.dry(),"overfunded",MetreLakeFloorCompiler.Kind.THICK_COVER,-7,0,50,Optional.empty());rejects(()->floor(f.dry(),f.inventory(),List.of(tooMuch),List.of()),"independent stock cap");
        var underFlux=body(f.dry(),"under-flux",MetreLakeFloorCompiler.Kind.INFLOW_FAN,-7,0,5,Optional.of(new MetreLakeFloorCompiler.Inflow(before,5,.01,1)));rejects(()->floor(f.dry(),f.inventory(),List.of(underFlux),List.of()),"independent sediment flux cap");
        var downStart=new MetreLakeFloorCompiler.Body("wrong-source",f.dry().witness().patchFingerprint(),MetreLakeFloorCompiler.Kind.THIN_COVER,"donor",new Point(0,0),body(f.dry(),"x",MetreLakeFloorCompiler.Kind.THIN_COVER,-7,0,2,Optional.empty()).footprint(),2,.2,SpatialMetreMaterialLedger.DepositMaterial.CLAY,f.common().fingerprint(),Optional.empty());rejects(()->floor(f.dry(),f.inventory(),List.of(downStart),List.of()),"source provenance is actual geometry");
    }
    private static void controlsAndNecks(){
        var common=environment("actual-funding-control",325,(x,z)->{
            double y=Math.abs(x)<=14&&Math.abs(z)<=14?80+.5*Math.max(Math.abs(x),Math.abs(z)):110;
            if(x>=14&&x<=32&&z==0)y=90-.5*(x-14);
            if(x<-16)y=Math.max(y,hill(x,z));return y;
        });
        var host=common.hostPatch(B,N);var sourceBounds=new StagedMetrePatch.Bounds(-28,-2,5,5);
        var raw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(host.stagedHeight(x,z),host.stagedHeight(x,z)-(MetreDebrisGeometry.contains(sourceBounds,new Point(x,z))?10:0)),"actual-control-donor",B,N);
        var dry=MetreGenerationEvents.derive(host,raw,Stage.GEOMORPHIC_DRY,"actual-control-donor");
        var stockRaw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(host.stagedHeight(x,z),dry.stagedHeight(x,z)),"control-stock",sourceBounds,25);
        var stock=new MetreErosionInventory(List.of(new MetreErosionInventory.Source("donor",MetreGenerationEvents.incrementalSource(host,stockRaw))));
        var bare=floor(dry,stock,List.of(),List.of());var original=bare.solve(List.of(parent(dry,bare.materials(),"rock-control",0,0,20,0,50)),N,4,N*4L);
        check(MetreLakeObservation.observe(bare,original,N,100000).controls().stream().allMatch(c->c.proposedOrigin().equals("BEDROCK")),"unfilled control is actual bedrock");
        var rockReceipt=com.geolab.worldgen.natural.RegionalLakeControls.observeNativeFloor(original,bare);
        check(rockReceipt.complete()&&rockReceipt.controls().stream().allMatch(c->c.kind()==com.geolab.worldgen.natural.RegionalLakeControls.Kind.BEDROCK),"regional audit consumes actual bare escape controls");
        for(var kind:List.of(MetreLakeFloorCompiler.Kind.MORAINE_CONTROL,MetreLakeFloorCompiler.Kind.DEBRIS_CONTROL)){
            var settled=floor(dry,stock,List.of(body(dry,"real-control/"+kind,kind,14,0,5,Optional.empty())),List.of());
            var water=settled.solve(List.of(parent(dry,settled.materials(),"deposited-control",0,0,20,0,50)),N,4,N*4L);var observed=MetreLakeObservation.observe(settled,water,N,100000);
            check(water.solution().spillLevel()>original.solution().spillLevel()&&observed.controls().stream().anyMatch(c->c.proposedOrigin().equals(kind.name())&&!c.sourceIdentity().isBlank()),"actual funded controlling sill "+kind);
            var receipt=com.geolab.worldgen.natural.RegionalLakeControls.observeNativeFloor(water,settled);
            check(receipt.complete()&&receipt.addedConductance()>0&&receipt.controls().stream().anyMatch(c->!c.sourceId().isBlank()&&c.kind().name().equals(kind==MetreLakeFloorCompiler.Kind.MORAINE_CONTROL?"MORAINE":"DEBRIS")),"regional dam receipt binds native history, source, porosity and actual sill "+kind);
            var physicalBudget=com.geolab.worldgen.natural.RegionalLakeControls.budget(receipt,20,1e-10,50);
            check(physicalBudget.receivingHead()>50&&physicalBudget.leakConductance()>1e-10,"through-dam leakage uses local toe rather than sea datum");
            var finalWater=settled.solve(List.of(parent(dry,settled.materials(),"final-physical-control",0,0,
                    physicalBudget.netRecharge(),physicalBudget.leakConductance(),physicalBudget.receivingHead())),N,4,N*4L);
            var finalReceipt=com.geolab.worldgen.natural.RegionalLakeControls.observeNativeFloor(finalWater,settled);
            check(finalReceipt.complete()&&finalReceipt.controls().equals(receipt.controls())&&finalReceipt.addedConductance()==receipt.addedConductance(),"actual dam controls survive final permeability solve "+kind);
            check(Math.abs(finalWater.witness().netRecharge()-finalWater.witness().surfaceOutflow()-finalWater.witness().groundwaterOutflow())<1e-9,"final dam-water balance "+kind);
            for(var b:settled.balances().values())check(b.measuredSolid()==b.depositedSolid()+b.exportedSolid(),"complete dam source/deposit/remaining receiver balance "+kind);
            check(!com.geolab.worldgen.natural.RegionalLakeControls.observe(water,null,settled.inventory().sources()).complete(),"funded deposit without typed native history cannot certify dam origin");
            var leaking=settled.solve(List.of(parent(dry,settled.materials(),"permeable-control",0,0,5,1,80)),N,4,N*4L);check(leaking.solution().state()==StaticBasinSolver.State.LEAKING_LAKE&&leaking.witness().surfaceOutflow()==0,"independently supplied permeability counterexample "+kind);
            report.add(kind+" rockSpill="+original.solution().spillLevel()+" depositedSpill="+water.solution().spillLevel()+" control="+observed.controls());
        }
        var first=body(dry,"composite-moraine",MetreLakeFloorCompiler.Kind.MORAINE_CONTROL,14,0,5,Optional.empty());var second=body(dry,"composite-debris",MetreLakeFloorCompiler.Kind.DEBRIS_CONTROL,17,0,5,Optional.empty());
        second=new MetreLakeFloorCompiler.Body(second.id(),second.dryFingerprint(),second.kind(),second.sourceId(),second.deliveryStart(),second.footprint(),second.maximumThickness(),second.porosity(),SpatialMetreMaterialLedger.DepositMaterial.ANDESITE,second.historyEvidence(),second.inflow());
        var compound=floor(dry,stock,List.of(first,second),List.of());var compoundWater=compound.solve(List.of(parent(dry,compound.materials(),"composite-water",0,0,20,0,50)),N,4,N*4L);
        check(compound.materials().deposits().size()==2&&compoundWater.solution().spillLevel()>original.solution().spillLevel(),"adjacent mixed control bodies survive with disjoint material ownership and one source balance");
        report.add("composite-control bodies="+compound.materials().deposits().size()+" spill="+compoundWater.solution().spillLevel());
        var neckEnv=environment("actual-neck-contour",65,(x,z)->x==-8&&z>=2&&z<=5?110:(x+8)*(x+8)+z*z<36||(x-8)*(x-8)+z*z<36?80:z==0&&Math.abs(x)<=8?90:110);
        var neck=neckEnv.hostPatch(B,N);var zeroRaw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(neck.stagedHeight(x,z),neck.stagedHeight(x,z)),"no-neck-stock",new StagedMetrePatch.Bounds(-30,-30,1,1),1);
        var bareNeck=floor(neck,new MetreErosionInventory(List.of(new MetreErosionInventory.Source("zero",MetreGenerationEvents.incrementalSource(neck,zeroRaw)))),List.of(),List.of());
        var high=bareNeck.solve(List.of(parent(neck,bareNeck.materials(),"neck-water",-8,0,20,0,50)),N,4,N*4L);var observed=MetreLakeObservation.observe(bareNeck,high,N,100000);
        check(observed.lakes().size()==1&&observed.oneMetreNecks()>0,"narrow neck comes from final wet contour");
        check(observed.convexLandCorners()>0&&observed.concaveLandCorners()>0,"cape/bay corner observations come from actual wet/dry intersection");
        check(observed.shores().stream().anyMatch(edge->edge.solidGradientMetres()>10),"actual steep bedrock shore gradient");
    }
    private static void channels(){
        var f=funded(false);var points=new ArrayList<Point>();for(int x=-8;x<=-3;x++)points.add(new Point(x,0));
        var protectedPath=new MetreLakeFloorCompiler.ProtectedChannel(f.dry().witness().patchFingerprint(),points);
        var proposal=body(f.dry(),"preserved-floor",MetreLakeFloorCompiler.Kind.THICK_COVER,-7,0,5,Optional.empty());
        var open=floor(f.dry(),f.inventory(),List.of(proposal),List.of(protectedPath));var covered=floor(f.dry(),f.inventory(),List.of(proposal),List.of());
        for(var p:points)check(open.materials().layersAt(p.x(),p.z()).isEmpty(),"existing incised channel is kept open");
        check(open.protectedChannelColumns()==points.size()&&open.materials().deposits().get(0).bulkCubicMetres()<covered.materials().deposits().get(0).bulkCubicMetres(),"channel preservation changes actual cover geometry and debit");
        var reversed=new ArrayList<>(points);java.util.Collections.reverse(reversed);rejects(()->floor(f.dry(),f.inventory(),List.of(proposal),List.of(new MetreLakeFloorCompiler.ProtectedChannel(f.dry().witness().patchFingerprint(),reversed))),"protected path must already descend");
    }
    private static void history(){
        var f=funded(true);var oldFloor=floor(f.dry(),f.inventory(),List.of(body(f.dry(),"fine-old-bed",MetreLakeFloorCompiler.Kind.FINE_SHALLOWS,-5,0,3,Optional.empty())),List.of());
        var oldWater=oldFloor.solve(List.of(parent(f.dry(),oldFloor.materials(),"old",0,0,20,0,50)),N,4,N*4L);
        var notch=MetreLakeBasinCompiler.compile(f.dry(),List.of(cut(f.dry(),"lower-real-sill",MetreLakeBasinCompiler.Kind.OUTLET_NOTCH,17,0,15,3,80,0)),N,8,N*8L);
        var newFloor=floor(notch.dry(),f.inventory(),List.of(body(notch.dry(),"fine-old-bed",MetreLakeFloorCompiler.Kind.FINE_SHALLOWS,-5,0,3,Optional.empty())),List.of());
        var newWater=newFloor.solve(List.of(parent(notch.dry(),newFloor.materials(),"current",0,0,20,0,50)),N,4,N*4L);
        var history=MetreLakeHistory.observe(oldWater,newWater,N,100000);
        check(history.exposedBedColumns()>0&&!history.formerShore().isEmpty()&&!history.loweredFormerOutlet().isEmpty(),"old shore/exposed bed/outlet derive from executed recession");
        check(history.exposedFineColumns()>0&&history.fullyDrained(),"actual fine terrace and fully drained basin");
        var historyBatch=new MetreLakeBatchCompiler.Result(newFloor,newWater,MetreLakeObservation.observe(newFloor,newWater,N,100000));check(historyBatch.candidate("old-lake-slot","drained",history).lineage().contains(Stage.LAKE_HISTORY),"actual old lake history enters native candidate dependencies");
        rejects(()->MetreLakeHistory.observe(oldWater,oldWater,N,100000),"same lake is not historical drainage");
        var ordinary=StagedMetreHydrology.compile(f.dry(),parent(f.dry(),null,"ordinary-dry",0,0,0,0,50),N);rejects(()->MetreLakeHistory.observe(ordinary,newWater,N,100000),"ordinary dry basin is not an old lake");
        report.add("history formerlyWet="+history.formerlyWetColumns()+" exposed="+history.exposedBedColumns()+" fine="+history.exposedFineColumns()+" shore="+history.formerShore().size()+" outlet="+history.loweredFormerOutlet().size());
    }
    private static void approval(){
        var f=funded(false);var floor=floor(f.dry(),f.inventory(),List.of(body(f.dry(),"approved-fill",MetreLakeFloorCompiler.Kind.FINE_SHALLOWS,-7,0,5,Optional.empty())),List.of());
        var water=floor.solve(List.of(parent(f.dry(),floor.materials(),"approved-water",0,0,20,0,50)),N,4,N*4L);
        var observation=MetreLakeObservation.observe(floor,water,N,100000);var batch=new MetreLakeBatchCompiler.Result(floor,water,observation);
        var slots=new ArrayList<SpatialMetrePlanCompiler.Slot>();var candidates=new ArrayList<SpatialMetrePlanCompiler.Geometry>();
        for(int i=0;i<5;i++){
            var b=new StagedMetrePatch.Bounds(-32+i*65,-32,65,65);String id="lake-slot/"+i;slots.add(new SpatialMetrePlanCompiler.Slot(id,b));
            if(i==0)candidates.add(batch.candidate(id,"funded-lake"));else{var dry=f.common().hostPatch(b,N);candidates.add(new SpatialMetrePlanCompiler.Geometry(id,"host",dry,null,SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone","bare/"+i,N,N)))));}
        }
        var domain=new SpatialMetrePlanCompiler.Parent("finite-lake-domain",new StagedMetrePatch.Bounds(-32,-32,325,65),"explicit-complete-support","independent-parent-recharge",slots);
        var frozen=SpatialMetrePlanCompiler.freeze(f.common(),10000,"lake-batch",new SpatialMetrePlanCompiler.Criteria(20,1),List.of(domain),f.inventory());var result=frozen.compile(candidates);
        check(result.result().status()==ExhibitSelection.Status.FEASIBLE_FOR_POOL,"lake batch reaches existing finite 3:2 approval");
        var source=NativeMetreColumnSource.bind(result.world(),result.contract(),result.provider(),result.bindings());boolean coexist=false;
        for(int z=-32;z<=32;z++)for(int x=-32;x<=32;x++){var c=source.column(x,z);if(!c.deposits().isEmpty()&&c.waterFirstAirY().isPresent()){coexist=true;check(c.solidTopY()>c.substrateTopY(),"deposits stay distinct from original bedrock");check(c.waterAt(c.solidTopY()+1),"water occupies blocks immediately above final material bed");}}
        check(coexist,"approved native output carries water and funded sediment together");
        var tree=result.eventTree().orElseThrow();for(var s:List.of(Stage.BASIN_DRY,Stage.BASIN_SEDIMENT_TRANSPORT,Stage.MATERIAL_SETTLEMENT,Stage.WATER,Stage.OBSERVATION,Stage.CANDIDATE,Stage.SELECTION))check(tree.contains(s),"executed lake DAG contains "+s);
        var ordered=new java.util.HashSet<String>();for(var node:tree.nodes()){for(String p:node.parents())check(ordered.contains(p),"all consumers follow actual parents");ordered.add(node.id());}
        var reversed=new ArrayList<>(candidates);java.util.Collections.reverse(reversed);check(frozen.compile(reversed).eventTree().orElseThrow().fingerprint().equals(tree.fingerprint()),"lake approvals replay independently of candidate order");
        result.provider().publishFailure(result.world(),result.contract(),new ExhibitSelection.Result(ExhibitSelection.Status.MODEL_INVALID,Map.of(),null,0,"revoked"),"revoked");rejects(()->source.column(-7,0),"live revocation blocks further lake reads");report.add("approval="+tree.fingerprint()+" nodes="+tree.nodes().size());
    }
    private static void largeAndNegative(){
        var common=environment("negative-bed",65,(x,z)->-1100);var base=common.hostPatch(B,N);var dry=MetreLakeBasinCompiler.compile(base,List.of(cut(base,"below-sea",MetreLakeBasinCompiler.Kind.BROAD,0,0,18,14,24,0)),N,8,N*8L).dry();
        var water=StagedMetreHydrology.compile(dry,parent(dry,null,"negative-water",0,0,20,0,-1200),N);check(water.stagedColumn(0,0).waterFirstAirY().orElseThrow()==-1100&&water.witness().quantizedWaterBlocks()>0,"negative raw Y retains one-metre water occupancy");
        var r=MetreRegionalEnvironment.Reference.scientific();var c=new MetreRegionalEnvironment.Control(r.altitude(100),.7,.4,.3,.2,.1,.8,20,.0065,1e-7,.3,2.8);
        var large=MetreRegionalEnvironment.freeze(81,"513m-native-basin",r,new MetreRegionalEnvironment.Grid(0,0,2,2,512),List.of(c,c,c,c),1024);
        int total=513*513;var largeHost=large.hostPatch(new StagedMetrePatch.Bounds(0,0,513,513),total);var largeDry=MetreLakeBasinCompiler.compile(largeHost,List.of(cut(largeHost,"large-broad",MetreLakeBasinCompiler.Kind.BROAD,256,256,160,100,30,0)),total,4,total*4L).dry();
        var largeParent=parent(largeDry,null,"large-water",256,256,20,0,50);var largeWater=StagedMetreHydrology.compile(largeDry,largeParent,total);
        check(largeWater.witness().columns()==263169&&largeWater.witness().quantizedWaterBlocks()>0,"513m native basin exceeds old 256m grid ceiling without rescaling");
        rejects(()->StagedMetreHydrology.compile(largeDry,largeParent,total-1),"large basin still requires complete explicit work budget");
        report.add("large-basin columns="+largeWater.witness().columns()+" water="+largeWater.witness().quantizedWaterBlocks());
        check(common.reference().seaLevelY()==-1024&&common.reference().world().maxYExclusive()-common.reference().world().minY()==8192,"adopted sea datum and V4 height unchanged");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);assertions++;}
    private static void rejects(Runnable action,String message){try{action.run();throw new AssertionError("Accepted: "+message);}catch(IllegalArgumentException|IllegalStateException expected){assertions++;}}
}
