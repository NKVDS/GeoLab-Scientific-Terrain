package com.geolab.worldgen.metre;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import static com.geolab.worldgen.metre.MetreGenerationEvents.Stage;
import static com.geolab.worldgen.metre.MetreGenerationEvents.Epoch;

/** Explicit historical succession without changing the native metre ledger. */
public final class MetreHistoricalEpochTest {
    private static int assertions;
    private static final StagedMetrePatch.Bounds BOUNDS=new StagedMetrePatch.Bounds(0,0,9,9);
    private static final int COLUMNS=81;
    private static double host(int x,int z){return x>=2&&x<=6&&z>=2&&z<=6?100:x==8&&z==4?105:x==7&&z==4?109:112;}
    private static MetreRegionalEnvironment environment(String id,int events){
        var controls=new ArrayList<MetreRegionalEnvironment.Control>();var reference=MetreRegionalEnvironment.Reference.scientific();
        for(int z=0;z<9;z++)for(int x=0;x<9;x++)controls.add(new MetreRegionalEnvironment.Control(reference.altitude(host(x,z)),.7,.4,.3,.2,.1,.8,20,.0065,1e-7,.3,2.8));
        return MetreRegionalEnvironment.freeze(87,id,reference,new MetreRegionalEnvironment.Grid(0,0,9,9,1),controls,events);
    }
    public static void main(String[] args){
        oldFixture();var scenario=successiveProcesses();strictEpochs(scenario);exactDerivation(scenario);freshFinalBindings(scenario);carryForward(scenario);determinismAndBudget(scenario);
        System.out.println("METRE_HISTORICAL_EPOCH_OK assertions="+assertions+" nodes="+scenario.candidate().nodes().size()+" actual_chunks=false");
    }
    private static void oldFixture(){
        var environment=environment("historical-epoch-fixture",128);var dry=environment.hostPatch(BOUNDS,COLUMNS);
        check(environment.lineage().fingerprint().equals("c8a6fb329e0f97ae520468a4ad9fc8b163443f9ba91d05a01748cbc5bcd55538"),"old root fingerprint remains byte-identical");
        check(dry.witness().patchFingerprint().equals("314356229b1cc2a60a38d2d628abc71d7b8c44315a58d2cb6767efd402432a2e"),"old dry fingerprint remains byte-identical");
        check(dry.lineage().orElseThrow().fingerprint().equals("0c90b5c7ccb7d97a2f93788727df16ae60b9b5e57f404c24abdce8efcc815e36"),"old host graph remains byte-identical");
        var node=dry.lineage().orElseThrow().current();
        check(new MetreGenerationEvents.Node(node.id(),node.stage(),node.parents(),node.artifactFingerprint()).equals(node),"four-argument node constructor keeps epoch zero");
        check(dry.lineage().orElseThrow().currentEpoch().equals(Epoch.initial()),"old entry remains in the initial epoch");
    }
    private static SpatialMetreMaterialLedger materials(StagedMetrePatch dry,String evidence){
        return SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone",evidence,COLUMNS,COLUMNS)));
    }
    private static StagedMetrePatch cut(StagedMetrePatch base,String identity,double amount){
        return StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(base.stagedHostHeight(x,z),base.stagedHeight(x,z)-(x==1&&z==4?amount:0)),identity,BOUNDS,COLUMNS);
    }
    private static StagedMetreHydrology water(StagedMetrePatch dry,SpatialMetreMaterialLedger materials,MetreGenerationEvents.Lineage settled){
        return StagedMetreHydrology.compile(dry,materials,new StagedMetreHydrology.Parent("observed-basin",dry.lineage().orElseThrow().environment().fingerprint(),
                dry.witness().patchFingerprint(),4,4,List.of(new StagedMetreHydrology.Outlet("observed-escape",8,4,105)),
                new com.geolab.worldgen.v3.StaticBasinSolver.WaterBudget(12,0,90)),COLUMNS).withMaterialTrace(settled);
    }
    private record Scenario(StagedMetrePatch base,SpatialMetreMaterialLedger priorMaterials,MetreGenerationEvents.Lineage prior,
                            StagedMetrePatch later,SpatialMetreMaterialLedger finalMaterials,MetreGenerationEvents.Lineage settled,
                            StagedMetreHydrology priorWater,StagedMetreHydrology finalWater,MetreGenerationEvents.Lineage candidate) {}
    private static Scenario successiveProcesses(){
        var base=environment("historical-epoch-fixture",128).hostPatch(BOUNDS,COLUMNS);var priorMaterials=materials(base,"original-bed");
        var firstSettlement=MetreGenerationEvents.append(base.lineage().orElseThrow(),Stage.MATERIAL_SETTLEMENT,priorMaterials.fingerprint());
        var priorWater=water(base,priorMaterials,firstSettlement);var prior=priorWater.lineage().orElseThrow();var epoch=new Epoch("later-detachment",1);
        var raw=cut(base,"independent-later-detachment",2);
        var later=MetreGenerationEvents.continueDryAtEpoch(base,priorMaterials,prior,raw,epoch,Stage.DETACHMENT,"observed-later-fracture");
        check(later.lineage().orElseThrow().currentEpoch().equals(epoch),"later solid process uses the explicitly supplied successor epoch");
        check(later.lineage().orElseThrow().contains(Stage.WATER)&&later.lineage().orElseThrow().contains(Stage.MATERIAL_SETTLEMENT),"later dry history retains prior settled materials and water");
        check(later.lineage().orElseThrow().nodes().stream().filter(n->n.stage()==Stage.MATERIAL_SETTLEMENT).count()==1,"dry continuation does not fabricate a later material receipt");
        for(int z=0;z<9;z++)for(int x=0;x<9;x++)check(later.stagedHostHeight(x,z)==base.stagedHostHeight(x,z)&&later.stagedHeight(x,z)==raw.stagedHeight(x,z),"epoch binding preserves actual sampled geometry and original host");
        var donor=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(base.stagedHeight(x,z),later.stagedHeight(x,z)),
                "independently-measured-incremental-donor",new StagedMetrePatch.Bounds(1,4,1,1),1);
        var source=new MetreErosionInventory.Source("later-fracture",donor);var inventory=new MetreErosionInventory(List.of(source));
        var route=MetreDebrisRouting.route(later,new MetreDebrisGeometry.Point(1,4),new MetreDebrisGeometry.Point(4,4),16,10000);
        check(route.status()==MetreDebrisRouting.Status.FOUND&&route.descentMetres()>0&&route.dryFingerprint().equals(later.witness().patchFingerprint()),"later transport has actual bounded downhill route evidence");
        var transport=MetreGenerationEvents.append(later.lineage().orElseThrow(),Stage.TRANSPORT,MetreGenerationEvents.digest(route.toString(),source.resource().toString()));
        var deposit=SpatialMetreMaterialLedger.sampleDeposit(later,"measured-later-settlement",source.resource(),SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE,0,
                (x,z)->later.stagedHeight(x,z)+(x==4&&z==4?2:0),COLUMNS);
        var finalMaterials=SpatialMetreMaterialLedger.forPatch(later,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone","final-observed-bed",COLUMNS,COLUMNS)),List.of(deposit));
        check(inventory.totalSolidCubicMetres()==2&&deposit.solidCubicMetres()==2&&finalMaterials.demand().get(source.resource())==2,"actual incremental donor exactly funds measured later deposit");
        var settled=MetreGenerationEvents.append(transport,Stage.MATERIAL_SETTLEMENT,finalMaterials.fingerprint());
        var finalWater=water(later,finalMaterials,settled);
        var candidate=MetreGenerationEvents.candidate(later,finalMaterials,finalWater,"slot/later-history",settled);
        var geometry=new SpatialMetrePlanCompiler.Geometry("slot","later-history",later,finalWater,finalMaterials,candidate);
        check(geometry.lineage().current().stage()==Stage.CANDIDATE&&geometry.materials().binds(later),"native final candidate binds exact later dry and actual material ledger");
        check(candidate.currentEpoch().equals(epoch)&&candidate.nodes().stream().filter(n->n.stage()==Stage.WATER).count()==2,"candidate retains historical water and independently recomputed final water");
        for(var n:prior.nodes())check(candidate.nodes().contains(n),"candidate retains each exact prior historical dependency");
        var secondRaw=cut(later,"independent-third-process",1);
        var third=MetreGenerationEvents.continueDryAtEpoch(later,finalMaterials,finalWater.lineage().orElseThrow(),secondRaw,new Epoch("third-process",2),Stage.GEOMORPHIC_DRY,"observed-third-process");
        check(third.lineage().orElseThrow().currentEpoch().order()==2&&third.stagedHeight(1,4)==109,"a third explicit period can continue without clipping or resetting the original host");
        var fromSettlement=MetreGenerationEvents.continueDryAtEpoch(base,priorMaterials,firstSettlement,raw,epoch,Stage.DETACHMENT,"observed-later-fracture");
        check(!fromSettlement.lineage().orElseThrow().contains(Stage.WATER)&&fromSettlement.lineage().orElseThrow().contains(Stage.MATERIAL_SETTLEMENT),"settlement alone is also a valid exact prior history");
        return new Scenario(base,priorMaterials,prior,later,finalMaterials,settled,priorWater,finalWater,candidate);
    }
    private static void strictEpochs(Scenario s){
        var epoch=s.later().lineage().orElseThrow().currentEpoch();var later=s.later().lineage().orElseThrow();
        rejects(()->MetreGenerationEvents.append(s.prior(),Stage.DETACHMENT,"backward"),"old append never advances on a backward dependency");
        rejects(()->MetreGenerationEvents.appendAtEpoch(s.prior(),Epoch.initial(),Stage.DETACHMENT,"backward"),"explicit same-epoch backward append is refused");
        rejects(()->MetreGenerationEvents.append(s.settled(),Stage.DETACHMENT,"backward-later"),"later epoch has the same strict internal phase ordering");
        rejects(()->MetreGenerationEvents.appendAtEpoch(later,Epoch.initial(),Stage.TRANSPORT,"regression"),"epoch regression is refused");
        rejects(()->MetreGenerationEvents.appendAtEpoch(s.prior(),new Epoch("skipped",2),Stage.DETACHMENT,"skip"),"historical orders must be successive");
        rejects(()->MetreGenerationEvents.appendAtEpoch(later,new Epoch("conflicting-name",1),Stage.TRANSPORT,"identity"),"same order cannot use another epoch identity");
        rejects(()->MetreGenerationEvents.appendAtEpoch(s.settled(),new Epoch(epoch.id(),2),Stage.DETACHMENT,"reused"),"epoch identity cannot be reused at another order");
        rejects(()->MetreGenerationEvents.appendAtEpoch(s.prior(),new Epoch("initial",1),Stage.DETACHMENT,"reused-initial"),"initial epoch identity cannot be reused");
        rejects(()->MetreGenerationEvents.appendAtEpoch(s.prior(),epoch,Stage.DATUM,"forged"),"successor period does not loosen the common-root prohibition");
        rejects(()->MetreGenerationEvents.appendAtEpoch(s.prior(),epoch,Stage.HOST,"replaced"),"successor period cannot replace the frozen original host");
        rejects(()->MetreGenerationEvents.appendAtEpoch(s.prior(),epoch,Stage.PUBLICATION,"unselected"),"publication still requires actual selection");
        rejects(()->MetreGenerationEvents.appendAtEpoch(s.prior(),epoch,Stage.TRANSPORT,"no-detachment"),"new epoch transport still requires measured detachment");
        var other=MetreGenerationEvents.appendAtEpoch(s.prior(),new Epoch("conflicting-name",1),Stage.DETACHMENT,"other");
        rejects(()->MetreGenerationEvents.appendAtEpoch(later,epoch,Stage.TRANSPORT,"conflicting-union",other),"union cannot hide a same-order conflicting identity");
        var differentPrior=MetreGenerationEvents.append(s.prior(),Stage.WATER,"different-exact-prior");
        var fork=MetreGenerationEvents.appendAtEpoch(differentPrior,epoch,Stage.DETACHMENT,"different-exact-start");
        rejects(()->MetreGenerationEvents.appendAtEpoch(later,epoch,Stage.TRANSPORT,"fork-union",fork),"same epoch identity cannot merge different exact predecessors");
        rejects(()->MetreGenerationEvents.appendAtEpoch(s.prior(),epoch,Stage.DETACHMENT,"retroactive",differentPrior),"new epoch must start from its exact complete prior lineage");
        rejects(()->MetreGenerationEvents.appendAtEpoch(later,epoch,Stage.TRANSPORT,"retroactive",differentPrior),"old history cannot be retroactively added after a period starts");
        var foreign=environment("foreign-history",128).hostPatch(BOUNDS,COLUMNS).lineage().orElseThrow();
        rejects(()->MetreGenerationEvents.appendAtEpoch(later,epoch,Stage.TRANSPORT,"foreign",foreign),"cross-epoch union still rejects mixed environments");
        rejects(()->new Epoch("bad",-1),"negative epochs are refused");rejects(()->new Epoch("not-initial",0),"initial epoch identity is fixed");
    }
    private static void exactDerivation(Scenario s){
        var epoch=new Epoch("later-detachment",1);var raw=cut(s.base(),"another-actual-cut",2);
        rejects(()->MetreGenerationEvents.continueDryAtEpoch(s.base(),s.priorMaterials(),s.base().lineage().orElseThrow(),raw,epoch,Stage.DETACHMENT,"no-settlement"),"no invented prior material receipt");
        rejects(()->MetreGenerationEvents.continueDryAtEpoch(s.base(),s.finalMaterials(),s.prior(),raw,epoch,Stage.DETACHMENT,"stale-ledger"),"prior ledger must bind the exact earlier dry witness");
        var unrelated=MetreGenerationEvents.derive(s.base(),cut(s.base(),"unrelated-prior-dry",1),Stage.GEOMORPHIC_DRY,"unrelated-prior");
        rejects(()->MetreGenerationEvents.continueDryAtEpoch(unrelated,materials(unrelated,"unrelated"),s.prior(),raw,epoch,Stage.DETACHMENT,"stale-history"),"a common environment alone does not prove the exact prior dry lineage");
        var forged=MetreGenerationEvents.append(s.base().lineage().orElseThrow(),Stage.MATERIAL_SETTLEMENT,"not-the-bound-ledger");
        rejects(()->MetreGenerationEvents.continueDryAtEpoch(s.base(),s.priorMaterials(),forged,raw,epoch,Stage.DETACHMENT,"fake-receipt"),"a material-stage name is not an exact prior material receipt");
        var replaced=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(host(x,z)+1,host(x,z)-(x==1&&z==4?2:0)),"replaced-original-host",BOUNDS,COLUMNS);
        rejects(()->MetreGenerationEvents.continueDryAtEpoch(s.base(),s.priorMaterials(),s.prior(),replaced,epoch,Stage.DETACHMENT,"host"),"later process cannot change original host heights");
        var rock=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(host(x,z),x==1&&z==4?111:s.later().stagedHeight(x,z)-(x==4&&z==4?1:0)),"invented-later-rock",BOUNDS,COLUMNS);
        rejects(()->MetreGenerationEvents.continueDryAtEpoch(s.later(),s.finalMaterials(),s.finalWater().lineage().orElseThrow(),rock,new Epoch("invented-rock-period",2),Stage.DETACHMENT,"rock"),"later process cannot raise existing dry geometry even below original host");
        var smaller=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(host(x,z),host(x,z)-1),"partial-later-support",new StagedMetrePatch.Bounds(1,1,7,7),49);
        rejects(()->MetreGenerationEvents.continueDryAtEpoch(s.base(),s.priorMaterials(),s.prior(),smaller,epoch,Stage.DETACHMENT,"bounds"),"later global dry result must retain exact prior bounds");
        rejects(()->MetreGenerationEvents.continueDryAtEpoch(s.base(),s.priorMaterials(),s.prior(),s.later(),epoch,Stage.DETACHMENT,"relabel"),"already tracked dry geometry cannot be relabeled");
        rejects(()->MetreGenerationEvents.continueDryAtEpoch(s.base(),s.priorMaterials(),s.prior(),cut(s.base(),"unchanged",0),epoch,Stage.DETACHMENT,"unchanged"),"unchanged geometry cannot acquire an invented later dry event");
        rejects(()->MetreGenerationEvents.continueDryAtEpoch(s.base(),s.priorMaterials(),s.prior(),raw,epoch,Stage.WATER,"not-dry"),"dry continuation cannot fabricate water");
        rejects(()->MetreGenerationEvents.continueDryAtEpoch(s.base(),s.priorMaterials(),s.prior(),cut(s.base(),"below-envelope",2000),epoch,Stage.DETACHMENT,"overcut"),"later dry result cannot leave the natural envelope");
        var original=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(host(x,z),host(x,z)),"untracked-original",BOUNDS,COLUMNS);
        rejects(()->MetreGenerationEvents.continueDryAtEpoch(original,materials(original,"untracked"),s.prior(),raw,epoch,Stage.DETACHMENT,"untracked"),"explicit historical continuation requires actual tracked prior geometry");
    }
    private static void freshFinalBindings(Scenario s){
        rejects(()->MetreGenerationEvents.candidate(s.later(),s.priorMaterials(),s.finalWater(),"stale-ledger",s.settled()),"later candidate rejects an earlier dry/material ledger");
        rejects(()->MetreGenerationEvents.candidate(s.later(),s.finalMaterials(),s.priorWater(),"stale-water",s.settled()),"later candidate rejects earlier water even when all prior water is retained in history");
        rejects(()->MetreGenerationEvents.candidate(s.later(),s.finalMaterials(),s.finalWater(),"stale-material-history",s.prior()),"historical material receipt is not the final current material receipt");
        var mismatch=MetreGenerationEvents.append(s.later().lineage().orElseThrow(),Stage.MATERIAL_SETTLEMENT,"fake-final-material-fingerprint");
        rejects(()->MetreGenerationEvents.candidate(s.later(),s.finalMaterials(),s.finalWater(),"fake-material-receipt",mismatch),"candidate checks exact final material artifact rather than historical material-stage presence");
        var otherDry=MetreGenerationEvents.continueDryAtEpoch(s.base(),s.priorMaterials(),s.prior(),cut(s.base(),"other-later-dry",3),new Epoch("later-detachment",1),Stage.DETACHMENT,"other-output");
        var unrelatedReceipt=MetreGenerationEvents.append(otherDry.lineage().orElseThrow(),Stage.MATERIAL_SETTLEMENT,s.finalMaterials().fingerprint());
        rejects(()->MetreGenerationEvents.candidate(s.later(),s.finalMaterials(),s.finalWater(),"same-ledger-wrong-dry",unrelatedReceipt),"matching ledger fingerprint alone cannot substitute another actual dry lineage");
        var bare=materials(s.later(),"later-bare-observation");var bareTrace=MetreGenerationEvents.append(s.later().lineage().orElseThrow(),Stage.MATERIAL_SETTLEMENT,bare.fingerprint());
        var onBare=water(s.later(),bare,bareTrace);
        rejects(()->MetreGenerationEvents.candidate(s.later(),s.finalMaterials(),onBare,"stale-final-bed",s.settled()),"final water must be solved on the exact deposited final bed");
    }
    private static void carryForward(Scenario s){
        var next=new Epoch("compiler-carry-forward",2);
        var carried=MetreGenerationEvents.beginDryEpoch(s.later(),s.finalMaterials(),s.finalWater().lineage().orElseThrow(),next);
        check(carried==s.later()&&carried.witness().patchFingerprint().equals(s.later().witness().patchFingerprint()),"unchanged native carry-forward returns the same physical patch fingerprint");
        var carryLineage=MetreGenerationEvents.beginDryEpochLineage(s.later(),s.finalMaterials(),s.finalWater().lineage().orElseThrow(),next);
        check(carryLineage.currentEpoch().equals(next)&&carryLineage.current().stage()==Stage.FINAL_DRY&&carryLineage.current().artifactFingerprint().equals(MetreGenerationEvents.digest("native-historical-dry-carry-v1",s.later().witness().patchFingerprint(),s.finalMaterials().fingerprint(),next.id(),Integer.toString(next.order()))),"carry-forward has deterministic explicit FINAL_DRY identity");
        for(var n:s.finalWater().lineage().orElseThrow().nodes())check(carryLineage.nodes().contains(n),"carry-forward retains all prior water/material/dry history");
        var nextSettlement=MetreGenerationEvents.append(carryLineage,Stage.MATERIAL_SETTLEMENT,s.finalMaterials().fingerprint());
        check(nextSettlement.currentEpoch().equals(next)&&nextSettlement.current().stage()==Stage.MATERIAL_SETTLEMENT&&nextSettlement.current().artifactFingerprint().equals(s.finalMaterials().fingerprint()),"new native compiler period must attach a fresh final material settlement");
        rejects(()->MetreGenerationEvents.beginDryEpoch(s.later(),s.priorMaterials(),s.finalWater().lineage().orElseThrow(),next),"carry-forward refuses stale earlier ledger");
        rejects(()->MetreGenerationEvents.beginDryEpoch(s.later(),s.finalMaterials(),s.prior(),next),"carry-forward refuses stale pre-water lineage when water is current history");
        rejects(()->MetreGenerationEvents.beginDryEpoch(s.later(),s.finalMaterials(),nextSettlement,new Epoch("skipped-carry",4)),"carry-forward requires exact immediate next epoch");
    }
    private static void determinismAndBudget(Scenario s){
        var repeated=MetreGenerationEvents.continueDryAtEpoch(s.base(),s.priorMaterials(),s.prior(),cut(s.base(),"independent-later-detachment",2),
                new Epoch("later-detachment",1),Stage.DETACHMENT,"observed-later-fracture");
        check(repeated.witness().equals(s.later().witness())&&repeated.lineage().orElseThrow().fingerprint().equals(s.later().lineage().orElseThrow().fingerprint()),"same explicit history is deterministic without object identities");
        var namedDifferently=MetreGenerationEvents.continueDryAtEpoch(s.base(),s.priorMaterials(),s.prior(),cut(s.base(),"independent-later-detachment",2),
                new Epoch("other-later-period",1),Stage.DETACHMENT,"observed-later-fracture");
        check(!namedDifferently.lineage().orElseThrow().fingerprint().equals(repeated.lineage().orElseThrow().fingerprint()),"epoch identity participates in new history fingerprints");
        var epoch=s.later().lineage().orElseThrow().currentEpoch();var p=s.later().lineage().orElseThrow();
        var a=MetreGenerationEvents.append(p,Stage.GEOMORPHIC_DRY,"branch-a");var b=MetreGenerationEvents.append(p,Stage.BASIN_DRY,"branch-b");
        var first=MetreGenerationEvents.appendAtEpoch(a,epoch,Stage.MATERIAL_SETTLEMENT,"branch-join",b,p);
        var reversed=MetreGenerationEvents.appendAtEpoch(a,epoch,Stage.MATERIAL_SETTLEMENT,"branch-join",p,b);
        check(first.fingerprint().equals(reversed.fingerprint())&&first.nodes().equals(reversed.nodes()),"branch enumeration cannot change topological order or history identity");
        var seen=new HashMap<String,MetreGenerationEvents.Node>();int order=-1,phase=-1;
        for(var n:s.candidate().nodes()){
            for(String parent:n.parents())check(seen.containsKey(parent),"every historical dependency precedes its consumer");
            check(n.epoch().order()>order||n.epoch().order()==order&&n.stage().phase()>=phase,"nodes are sorted by epoch then phase");
            order=n.epoch().order();phase=n.stage().phase();seen.put(n.id(),n);
        }
        var common=environment("bounded-history",10);var dry=common.hostPatch(BOUNDS,COLUMNS);var ledger=materials(dry,"bounded-material");
        var settlement=MetreGenerationEvents.append(dry.lineage().orElseThrow(),Stage.MATERIAL_SETTLEMENT,ledger.fingerprint());
        var next=MetreGenerationEvents.continueDryAtEpoch(dry,ledger,settlement,cut(dry,"bounded-incremental-cut",2),new Epoch("bounded-successor",1),Stage.DETACHMENT,"bounded-evidence");
        var transport=MetreGenerationEvents.append(next.lineage().orElseThrow(),Stage.TRANSPORT,"bounded-transport");
        check(transport.nodes().size()==10,"all historical nodes count against the unchanged event budget");
        rejectsContaining(()->MetreGenerationEvents.append(transport,Stage.MATERIAL_SETTLEMENT,materials(next,"one-more").fingerprint()),"SEARCH_EXHAUSTED_UNKNOWN","history budget exhaustion rejects rather than dropping prior nodes");
        check(settlement.nodes().size()==8&&next.lineage().orElseThrow().nodes().size()==9,"failed later graph append leaves immutable prior histories intact");
    }
    private static void check(boolean condition,String message){assertions++;if(!condition)throw new AssertionError(message);}
    private static void rejects(Runnable action,String message){assertions++;try{action.run();}catch(IllegalArgumentException|IllegalStateException expected){return;}throw new AssertionError(message);}
    private static void rejectsContaining(Runnable action,String text,String message){assertions++;try{action.run();}catch(IllegalArgumentException|IllegalStateException expected){if(expected.getMessage().contains(text))return;throw new AssertionError(message,expected);}throw new AssertionError(message);}
}
