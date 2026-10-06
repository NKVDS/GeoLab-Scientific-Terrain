package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.metre.*;
import java.util.*;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.Point;

/** Scientific and publication contracts, not a Minecraft fluid-tick claim. */
public final class RegionalWaterContractsTest {
    private static int checks;
    private record Fixture(MetreRegionalEnvironment common,StagedMetrePatch dry,SpatialMetreMaterialLedger materials,MetreSurfaceFlowCompiler.Result flow) {}
    public static void main(String[] args) {
        profiles();visibleWater();nativePublicationAndWrites();projectionAndStaleBed();scopeAndMissingSupply();parentConservationAndNeighbours();physicalBoundaryAndOrder();
        System.out.println("REGIONAL_WATER_CONTRACTS_OK checks="+checks+" minecraft_runtime=false");
    }
    private static void profiles() {
        var old=NaturalExtensionRegistry.regionalAlpineOptions(Map.of());var next=NaturalExtensionRegistry.regionalAlpineDefaults();
        check(old.modelId().equals(ScientificGenerationOptions.REGIONAL_ALPINE_MODEL),"saved V1 preserved");check(next.isRegionalAlpineLake(),"new choice is V3");
        var v2=ScientificGenerationOptions.regionalAlpineWater(next.naturalSelections(),next.definitionsFingerprint());
        check(v2.isRegionalAlpineWater()&&!v2.isRegionalAlpineLake()&&ScientificGenerationOptions.fromProfile(v2.profile()).equals(v2),"saved V2 roundtrip and route preserved");
        check(ScientificGenerationOptions.fromProfile(old.profile()).equals(old)&&ScientificGenerationOptions.fromProfile(next.profile()).equals(next),"both saved profiles roundtrip independently");
        reject(()->new NaturalMetrePlanSource(next),"V2 cannot enter global source");
    }
    private static Fixture fixture(double q) {
        var b=new StagedMetrePatch.Bounds(-80,-16,81,33);var grid=new MetreRegionalEnvironment.Grid(-80,-16,81,33,1);var controls=new ArrayList<MetreRegionalEnvironment.Control>();
        for(int z=-16;z<=16;z++)for(int x=-80;x<=0;x++)controls.add(new MetreRegionalEnvironment.Control(4024-.08*(x+80)+4*Math.abs(z),.7,.4,.2,.5,.1,.8,6,.0065,1e-7,.3,2.8));
        var common=MetreRegionalEnvironment.freeze(91,"negative-high-alpine-river-fixture",MetreRegionalEnvironment.Reference.scientific(),grid,controls,4096);var dry=common.hostPatch(b,2673);
        var material=SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone",common.fingerprint(),2673,2673)));
        var flow=MetreSurfaceFlowCompiler.compile(dry,material,null,List.of(new MetreSurfaceFlowCompiler.Supply("numeric-test-supply",MetreSurfaceFlowCompiler.Origin.BOUNDARY_INFLOW,new Point(-80,0),null,q,"fixture-only-not-scientific-admission",common.fingerprint())),new MetreSurfaceFlowCompiler.Parameters(.04,0,8,.2,1,6),new MetreSurfaceFlowCompiler.Limits(2673,1,1000,2_000_000));
        return new Fixture(common,dry,material,flow);
    }
    private static void visibleWater() {
        var f=fixture(.3);var old=StagedMetreHydrology.flowOnly(f.flow(),false);var visible=StagedMetreHydrology.flowOnly(f.flow(),true);
        check(visible.parents().isEmpty()&&visible.solutions().isEmpty(),"river has no dummy lake");check(visible.witness().continuousWaterVolume()==0,"throughput is not lake storage");
        for(var sample:f.flow().reaches().get(0).samples()) {
            int x=sample.point().x();check(old.stagedColumn(x,0).waterFirstAirY().isEmpty(),"legacy quantization preserved");
            var c=visible.stagedColumn(x,0);check(c.waterFirstAirY().isPresent()&&c.topWaterLevel()>0,"every shallow route station has a vanilla partial-water state");
            var voxel=f.flow().visibleColumn(x,0).orElseThrow();check(Math.abs(voxel.depthError())<=1.0/9+1e-9&&Math.abs(voxel.headError())<=1+1.0/9+1e-9,"discretization error explicit and bounded");
        }
        check(visible.witness().netRecharge()==.3&&visible.witness().surfaceOutflow()==.3,"visible blocks do not increase physical discharge");
        var dry=StagedMetreHydrology.flowOnly(fixture(0).flow(),true);check(dry.witness().quantizedWaterBlocks()==0,"zero discharge never paints water");
        reject(()->visible.solution(),"flow-only cannot be mistaken for a lake");
    }
    private static void nativePublicationAndWrites() {
        var f=fixture(.3);var water=StagedMetreHydrology.flowOnly(f.flow(),true);var g=new SpatialMetrePlanCompiler.Geometry("river","flow-only",f.dry(),water,f.materials());
        var parent=new SpatialMetrePlanCompiler.Parent("numeric-water-fixture",f.dry().bounds(),"fixture","fixture",List.of(new SpatialMetrePlanCompiler.Slot("river",f.dry().bounds())),ExhibitSelection.Mode.PRODUCTION_NATURAL);
        var classifier=new SpatialMetrePlanCompiler.FinalGeometryClassifier(){public String version(){return "test-binding-only";}public SpatialMetrePlanCompiler.FinalClassification observe(SpatialMetrePlanCompiler.Geometry ignored,int n){return new SpatialMetrePlanCompiler.FinalClassification(SpatialMetrePlanCompiler.FinalRole.ORDINARY,"fixture","fixture","not scientific supply admission");}};
        var frozen=SpatialMetrePlanCompiler.freezeNaturalSoftTarget(f.common(),10000,"flow-only-fixture",new SpatialMetrePlanCompiler.Criteria(20,1),List.of(parent),List.of(),classifier,"fixture");var compiled=frozen.compile(List.of(g));
        check(compiled.result().status()==ExhibitSelection.Status.FEASIBLE_FOR_POOL,"flow-only publication reaches approved binding");
        var nativeColumns=NativeMetreColumnSource.bind(compiled.world(),compiled.contract(),compiled.provider(),compiled.bindings());
        var column=nativeColumns.column(-40,0);check(column.topWaterLevel()==water.stagedColumn(-40,0).topWaterLevel(),"approved reader retains partial state");
        var chunk=nativeColumns.chunkSnapshot(-3,0);check(chunk.column(8,0).topWaterLevel()==column.topWaterLevel(),"negative chunk snapshot retains state");
        var states=new HashMap<Integer,Integer>();int[] permits={0};
        var access=new NativeWaterBlockWriter.Access(){public boolean canContainWater(int y){return !states.containsKey(y)||states.get(y)>=0;}public boolean matchesWater(int y,int level){return Objects.equals(states.get(y),level);}public boolean setWater(int y,int level){states.put(y,level);return true;}};
        int count=NativeWaterBlockWriter.write(column,-2048,6143,access,()->{nativeColumns.column(-40,0);permits[0]++;});
        check(count==1&&permits[0]==1&&states.get(column.solidTopY()+1)==column.topWaterLevel(),"shared runtime writer places the exact approved vanilla state");
        check(NativeWaterBlockWriter.write(column,-2048,6143,access,()->permits[0]++)==0,"repeat write is idempotent");
        states.put(column.solidTopY()+1,-1);reject(()->NativeWaterBlockWriter.write(column,-2048,6143,access,()->permits[0]++),"solid conflicts reject before writes");
        compiled.provider().publishFailure(compiled.world(),compiled.contract(),new ExhibitSelection.Result(ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,Map.of(),null,0,"test revoke"),"test revoke");reject(()->chunk.column(8,0),"revoked approval invalidates cached water state");
    }
    private static void projectionAndStaleBed() {
        var f=fixture(.3);var b=new StagedMetrePatch.Bounds(-40,-16,20,33);var patch=f.common().hostPatch(b,660);var material=SpatialMetreMaterialLedger.forPatch(patch,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone",f.common().fingerprint(),660,660)));
        var projected=MetreSurfaceFlowCompiler.project(patch,material,List.of(f.flow()));
        for(int x=-40;x<-20;x++)check(projected.visibleColumn(x,0).orElseThrow().equals(f.flow().visibleColumn(x,0).orElseThrow()),"window crop preserves complete process solve");
        var raw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(patch.stagedHostHeight(x,z),patch.stagedHeight(x,z)-(x==-30&&z==0?1:0)),"actual-later-cut",b,660);var changed=MetreGenerationEvents.derive(patch,raw,MetreGenerationEvents.Stage.VALLEY,"changed-bed");var changedMaterial=SpatialMetreMaterialLedger.forPatch(changed,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone",f.common().fingerprint(),660,660)));
        reject(()->MetreSurfaceFlowCompiler.project(changed,changedMaterial,List.of(f.flow())),"changed final bed requires recompute");
        reject(()->MetreSurfaceFlowCompiler.project(patch,material,List.of(f.flow(),f.flow())),"physical source cannot be cropped twice into one candidate");
    }
    private static void scopeAndMissingSupply() {
        var f=fixture(.3);var parent=new RegionalTerrainValidator.Parent(RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK,f.common(),512,List.of());var g=new SpatialMetrePlanCompiler.Geometry("fixture","dry",f.dry(),null,f.materials());
        var dry=RegionalChecks.inspect(new RegionalChecks.Context(parent,g,RegionalTerrainValidator.Evidence.inherited(),null,null,2673));
        check(dry.audit().accepted()&&!dry.executed().contains(RegionalChecks.Check.RUNOFF_CHANNEL)&&!dry.executed().contains(RegionalChecks.Check.DAM_CONTROL),"dry topic loads only required checks");
        var water=StagedMetreHydrology.flowOnly(f.flow(),true);var wet=new SpatialMetrePlanCompiler.Geometry("fixture","unreceipted-river",f.dry(),water,f.materials());
        var result=RegionalChecks.inspect(new RegionalChecks.Context(parent,wet,RegionalTerrainValidator.Evidence.inherited(),null,null,2673));
        check(!result.audit().accepted()&&result.audit().reasons().contains("UPSTREAM_AND_RECEIVER_PARENT_TRANSFER_RECEIPT"),"numeric flow without parent evidence cannot pass science");
        check(result.executed().contains(RegionalChecks.Check.RUNOFF_CHANNEL)&&!result.executed().contains(RegionalChecks.Check.LAKE_RECHARGE),"river check does not require lake");
    }
    private static void parentConservationAndNeighbours() {
        long seed=440088799599254137L;var left=RegionalParentDrainage.discover(seed,new StagedMetrePatch.Bounds(-32,-32,64,64));var right=RegionalParentDrainage.discover(seed,new StagedMetrePatch.Bounds(0,-32,64,64));
        check(left.graph().status()==InitialDrainageGraph.Status.COMPLETE,"real seeded upstream closure");
        double supplied=0,retained=0;
        for(var node:left.budgets().values()){supplied+=node.localRunoff()*3600;retained+=node.retainedCubicMetres();check(Math.abs(node.localRunoff()+node.incoming()-node.forwarded()-node.retainedCubicMetres()/3600)<1e-9,"parent node conserves water");}
        check(Math.abs(supplied-retained)<=1e-8*Math.max(1,supplied),"complete parent graph conserves event rainfall once");
        for(int z=-32;z<32;z++)for(int x=0;x<32;x++)check(Double.compare(left.height(x,z),right.height(x,z))==0,"overlapping negative-coordinate requests inherit identical final host");
        for(var transfer:left.transfers().values())if(right.transfers().containsKey(transfer.id()))check(transfer.equals(right.transfers().get(transfer.id())),"upstream and receiver transfer independent of observation request");
        var transfer=left.transfers().values().iterator().next();reject(()->left.requireTransfer(new RegionalParentDrainage.Transfer(transfer.id(),transfer.basinFingerprint(),transfer.upstream(),transfer.downstream(),transfer.localRunoff(),transfer.upstreamDischarge()+1,transfer.downstreamDischarge(),transfer.upstreamCells(),transfer.upstreamFingerprint())),"altered parent quantity rejected");
        var disabled=RegionalParentDrainage.discover(seed,new StagedMetrePatch.Bounds(-32,-32,64,64),false);var host=new NaturalTerrainField(seed);
        for(int x=-32;x<32;x++)check(disabled.height(x,0)==(host.height(x,0)+1024)-1024,"disabled fluvial module cannot carve parent channels");
        reject(()->disabled.compile(disabled.transfers().values().iterator().next()),"disabled module cannot emit water");
        var support=left.physicalSupport(transfer);int columns=Math.multiplyExact(support.width(),support.depth());
        var common=new RegionalAlpineEnvironment(seed,left).freeze(seed,support,"upper-drainage-conflict");var hostPatch=common.hostPatch(support,columns);
        int nx=(int)transfer.upstream().xMetres(RegionalParentDrainage.SPACING),nz=(int)transfer.upstream().zMetres(RegionalParentDrainage.SPACING);
        var raw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(hostPatch.stagedHostHeight(x,z),hostPatch.stagedHeight(x,z)-(x==nx&&z==nz?1:0)),"changed-upper-node",support,columns);
        var cut=MetreGenerationEvents.derive(hostPatch,raw,MetreGenerationEvents.Stage.VALLEY,"requires-parent-replan");
        var cutMaterial=SpatialMetreMaterialLedger.forPatch(cut,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone",common.fingerprint(),columns,columns)));
        var upper=new RegionalTerrainValidator.Parent(RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK,common,512,List.of());
        var conflict=RegionalChecks.inspect(new RegionalChecks.Context(upper,new SpatialMetrePlanCompiler.Geometry("upper","cut",cut,null,cutMaterial),RegionalTerrainValidator.Evidence.inherited(),left,null,columns));
        check(conflict.audit().parentFailures().contains("UPPER_DRAINAGE_NODE_CHANGED_REQUIRES_PARENT_REPLAN"),"child cannot silently change the parent's coarse drainage node");
    }
    private static void physicalBoundaryAndOrder() {
        long seed=440088799599254137L;var a=RegionalParentDrainage.discover(seed,NaturalMetrePlanSource.SUPPORT);
        var other=NaturalMetrePlanSource.support(new NaturalMetrePlanSource.RegionKey(0,1));var b=RegionalParentDrainage.discover(seed,other);
        var t=a.transfers().values().stream().filter(item->b.transfers().containsKey(item.id())&&a.physicalSupport(item).minZ()<512&&(long)a.physicalSupport(item).minZ()+a.physicalSupport(item).depth()>512).findFirst().orElseThrow();
        var first=a.compile(t);var second=b.compile(b.transfers().get(t.id()));
        check(a.verifies(first)&&b.verifies(second),"both neighbouring parents independently verify the physical boundary transfer");
        var support=first.dry().bounds();for(int z=support.minZ();z<(long)support.minZ()+support.depth();z++)for(int x=support.minX();x<(long)support.minX()+support.width();x++) {
            check(Double.compare(first.dry().stagedHeight(x,z),second.dry().stagedHeight(x,z))==0,"same absolute metre bed across publication requests");
            check(first.visibleColumn(x,z).equals(second.visibleColumn(x,z)),"same actual vanilla water state across requests");
        }
        var repeated=RegionalParentDrainage.discover(seed,NaturalMetrePlanSource.SUPPORT);check(a.fingerprint().equals(repeated.fingerprint()),"reverse request order does not change parent identity");
        var route=a.route(t);check(first.visibleColumn(route.get(route.size()-1).x(),route.get(route.size()-1).z()).isEmpty(),"delivery node has a single downstream owner");
    }
    private static void check(boolean value,String detail){checks++;if(!value)throw new AssertionError(detail);}
    private static void reject(Runnable action,String detail){checks++;try{action.run();}catch(IllegalArgumentException|IllegalStateException expected){return;}throw new AssertionError(detail);}
}
