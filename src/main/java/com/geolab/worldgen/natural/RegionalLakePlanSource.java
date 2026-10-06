package com.geolab.worldgen.natural;

import com.geolab.worldgen.*;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.metre.*;
import java.util.*;

/** V3: canonical complete physical domains are published whole. The former
 * 410m accounting strips do not cut source/transport/deposit/catchment proofs.
 * Missing support still withholds a process; neighbouring domains are never
 * treated as impermeable walls. Older saved V1/V2 recipes retain their routes. */
public final class RegionalLakePlanSource {
    public static final String VERSION=ScientificGenerationOptions.REGIONAL_ALPINE_LAKE_MODEL;
    private final ScientificGenerationOptions options;
    private final String recipeVersion;
    private record State(SpatialMetrePlanCompiler.Geometry geometry,RegionalTerrainValidator.Evidence evidence,
            RegionalLakeControls.Receipt controls,RegionalLakeClosure.Receipt closure,RegionalChecks.Result audit) {}
    public RegionalLakePlanSource(ScientificGenerationOptions options){this.options=Objects.requireNonNull(options);if(!options.isRegionalAlpineLake()&&!options.isRegionalAlpineMaterials())throw new IllegalArgumentException("Regional lake/material recipe required");recipeVersion=options.modelId();}
    public RegionalAlpinePlanSource.Diagnostics diagnose(long seed,NaturalMetrePlanSource.RegionKey region) {
        var bounds=NaturalMetrePlanSource.support(region);var reasons=new ArrayList<String>();
        var original=options.enabled(ScientificGenerationOptions.Module.FLUVIAL)?RegionalParentDrainage.discover(seed,bounds):null;
        MetreRegionalEnvironment common;String fieldFingerprint;
        if(options.isRegionalAlpineMaterials()){
            var fields=new com.geolab.worldgen.geology.GeologicalEnvironment(seed,original);fieldFingerprint=fields.fingerprint();common=fields.freeze(seed,bounds,recipeVersion+"/"+options.fingerprint()+"/"+region);
        }else{var fields=new RegionalAlpineEnvironment(seed,original);fieldFingerprint=fields.fingerprint();common=fields.freeze(seed,bounds,recipeVersion+"/"+options.fingerprint()+"/"+region);}
        var parent=new RegionalTerrainValidator.Parent(RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK,common,512,List.of());
        var slots=new ArrayList<SpatialMetrePlanCompiler.Slot>();var states=new ArrayList<State>();var receipts=new ArrayList<RegionalLakeClosure.Receipt>();
        for(int z=bounds.minZ();z<(long)bounds.minZ()+bounds.depth();z+=512)for(int x=bounds.minX();x<(long)bounds.minX()+bounds.width();x+=512) {
            String id="regional/physical/512/"+Math.floorDiv(x,512)+"/"+Math.floorDiv(z,512);
            var support=new StagedMetrePatch.Bounds(x,z,512,512);int n=512*512;slots.add(new SpatialMetrePlanCompiler.Slot(id,support));
            var host=common.hostPatch(support,n);var materials=SpatialMetreMaterialLedger.forPatch(host,List.of(new SpatialMetreMaterialLedger.Entry(options.isRegionalAlpineMaterials()?"geolab:geological-substrate":"minecraft:stone",fieldFingerprint,n,n)));
            var g=new SpatialMetrePlanCompiler.Geometry(id,"inherited-alpine",host,null,materials);
            State state=inspect(parent,original,g,RegionalTerrainValidator.Evidence.inherited(),null,null,n);
            requireAccepted(state);
            if(options.enabled(ScientificGenerationOptions.Module.MOUNTAIN)||options.enabled(ScientificGenerationOptions.Module.PEAK_RIDGE))try {
                var mountain=SeededV4MountainAssembler.assemble(common,host,options,seed);
                reasons.addAll(mountain.rejectedProposals());reasons.addAll(mountain.unavailableEvidence());
                var next=inspect(parent,original,new SpatialMetrePlanCompiler.Geometry(id,"local-mountain",mountain.dry(),null,mountain.materials()),new RegionalTerrainValidator.Evidence(mountain,null,null,List.of()),null,null,n);
                if(next.audit().audit().accepted())state=next;else reasons.add(id+"/mountain: "+next.audit().audit().reasons());
            }catch(IllegalArgumentException|IllegalStateException failure){reasons.add(id+"/mountain: "+failure.getMessage());}
            var choices=new ArrayList<SeededV4SolidAssembler.SolidModule>();
            if(options.enabled(ScientificGenerationOptions.Module.DEBRIS))choices.add(SeededV4SolidAssembler.SolidModule.DEBRIS);
            if(options.enabled(ScientificGenerationOptions.Module.ANCIENT_ICE))choices.add(SeededV4SolidAssembler.SolidModule.ANCIENT_ICE);
            if(options.enabled(ScientificGenerationOptions.Module.RELICT_TONGUE))reasons.add(id+"/relict: complete lake-compatible receiver account unavailable; withheld");
            if(!choices.isEmpty())try {
                var choice=choices.get((int)Long.remainderUnsigned(Long.parseUnsignedLong(NaturalDigests.digest(recipeVersion,Long.toString(seed),id).substring(0,16),16),choices.size()));
                var solid=choice==SeededV4SolidAssembler.SolidModule.ANCIENT_ICE?SeededV4SolidAssembler.assembleRegionalIce(common,state.geometry().dry(),options,seed)
                        :SeededV4SolidAssembler.assembleEligible(common,state.geometry().dry(),options,seed,choice);
                reasons.addAll(solid.rejectedProposals());reasons.addAll(solid.unavailableEvidence());
                var balances=RegionalMaterialClosure.inspect(solid);
                var next=inspect(parent,original,solidGeometry(id,solid),new RegionalTerrainValidator.Evidence(state.evidence().mountain(),solid,null,solid.sources()),null,null,n);
                if(next.audit().audit().accepted()){state=next;reasons.add(id+"/physical-material="+balances);}else reasons.add(id+"/solid: "+next.audit().audit().reasons());
            }catch(IllegalArgumentException|IllegalStateException failure){reasons.add(id+"/solid: "+failure.getMessage());}
            if(options.enabled(ScientificGenerationOptions.Module.LAKES)) {
                // A second eligible ice history is an alternative, not another
                // source credit stacked on the already selected candidate.
                var alternatives=new ArrayList<State>();alternatives.add(state);
                if(options.enabled(ScientificGenerationOptions.Module.ANCIENT_ICE)&&(state.evidence().solid()==null
                        ||state.evidence().solid().selectedModule()!=SeededV4SolidAssembler.SolidModule.ANCIENT_ICE))try {
                    var solid=SeededV4SolidAssembler.assembleRegionalIce(common,host,options,seed);RegionalMaterialClosure.inspect(solid);
                    var next=inspect(parent,original,solidGeometry(id,solid),new RegionalTerrainValidator.Evidence(null,solid,null,solid.sources()),null,null,n);
                    if(next.audit().audit().accepted())alternatives.add(next);
                }catch(IllegalArgumentException|IllegalStateException failure){reasons.add(id+"/lake-ice: "+failure.getMessage());}
                for(var alternative:alternatives)try {
                    var next=lake(common,parent,original,alternative,seed,id,n,reasons);
                    if(next.closure()==null)continue;
                    if(original!=null){next.closure().requireInternalReturn(original,bounds);var proposed=new ArrayList<>(receipts);proposed.add(next.closure());original.rebudget(proposed);}
                    state=next;receipts.add(next.closure());break;
                }catch(IllegalArgumentException|IllegalStateException failure){reasons.add(id+"/lake: "+failure.getMessage());}
            }
            if(Boolean.getBoolean("geolab.materialsPlanningDiagnostics")&&options.isRegionalAlpineMaterials()){
                System.out.println("MATERIAL_DOMAIN "+id+" sources="+state.evidence().sources().size()+" deposits="+state.geometry().materials().deposits().size()+" lake="+(state.closure()!=null));
                for(var reason:reasons)if(reason.startsWith(id)||reason.startsWith("ancient-ice:")||reason.startsWith("debris:")||reason.startsWith("lake:"))System.out.println("MATERIAL_DOMAIN_REASON "+reason);
            }
            states.add(state);
        }
        var drainage=original==null?null:original.rebudget(receipts);var physical=new ArrayList<MetreSurfaceFlowCompiler.Result>();
        if(drainage!=null)for(var transfer:drainage.intersecting(bounds))if(transfer.upstreamDischarge()>0)try {
            var flow=drainage.compile(transfer);if(!drainage.verifies(flow))throw new IllegalArgumentException("Parent transfer conservation");physical.add(flow);
        }catch(IllegalArgumentException|IllegalStateException failure){reasons.add(transfer.id()+"/river: "+failure.getMessage());}
        reasons.add("physical-parent-rivers="+physical.size()+"; accepted-physical-lakes="+receipts.size()+"; groundwater-received-m3="+receipts.stream().mapToDouble(RegionalLakeClosure.Receipt::receivedGroundwaterCubicMetres).sum());
        var selected=new ArrayList<SpatialMetrePlanCompiler.Geometry>();var sources=new ArrayList<MetreErosionInventory.Source>();var audits=new TreeMap<String,RegionalTerrainValidator.Audit>();var directory=new HashMap<String,State>();
        for(var initial:states) {
            State state=initial;var g=state.geometry();int n=Math.multiplyExact(g.dry().bounds().width(),g.dry().bounds().depth());
            if(drainage!=null) {
                var eligible=new ArrayList<MetreSurfaceFlowCompiler.Result>();
                for(var flow:physical)try{if(overlaps(g.dry().bounds(),flow.dry().bounds())&&!MetreSurfaceFlowCompiler.project(g.dry(),g.materials(),List.of(flow)).reaches().isEmpty())eligible.add(flow);}
                    catch(IllegalArgumentException|IllegalStateException failure){reasons.add(g.slotId()+"/final-river-bed: "+failure.getMessage());}
                if(!eligible.isEmpty())try {
                    var flow=MetreSurfaceFlowCompiler.project(g.dry(),g.materials(),eligible);
                    var water=g.water()==null?StagedMetreHydrology.flowOnly(flow,true):g.water().withParentFlow(flow);
                    var combined=new SpatialMetrePlanCompiler.Geometry(g.slotId(),"physical-lake-parent-water",g.dry(),water,g.materials(),MetreGenerationEvents.candidate(g.dry(),g.materials(),water,g.slotId()+"/physical-water",materialTrace(state)));
                    var e=state.evidence();var wet=e.wet();if(wet!=null)wet=new SeededV4WetAssembler.Result(combined,wet.additionalSources(),wet.lakeBatchDiagnostic(),wet.lakeWaterBudget(),wet.fluvialFlow(),wet.fluvialBatchDiagnostic(),wet.withheldReasons());
                    var next=inspect(parent,drainage,combined,new RegionalTerrainValidator.Evidence(e.mountain(),e.solid(),wet,e.sources()),state.controls(),state.closure(),n);
                    if(next.audit().audit().accepted())state=next;else reasons.add(g.slotId()+"/combined: "+next.audit().audit().reasons());
                }catch(IllegalArgumentException|IllegalStateException failure){reasons.add(g.slotId()+"/combined: "+failure.getMessage());}
            }
            requireAccepted(state);selected.add(state.geometry());sources.addAll(state.evidence().sources());audits.put(g.slotId(),state.audit().audit());directory.put(key(state.geometry()),state);
            reasons.add(g.slotId()+"/checks="+state.audit().executed());
            if(state.closure()!=null)reasons.add(g.slotId()+"/lake-receiver="+state.closure().receiver()+"; owned-rain-columns="+state.closure().rain().size()+"; q-surface="+state.closure().surfaceDischarge()+"; q-ground="+state.closure().groundwaterDischarge());
        }
        var classifier=new SpatialMetrePlanCompiler.FinalGeometryClassifier(){public String version(){return recipeVersion+"/"+RegionalChecks.VERSION;}public SpatialMetrePlanCompiler.FinalClassification observe(SpatialMetrePlanCompiler.Geometry g,int budget){var s=directory.get(key(g));return new SpatialMetrePlanCompiler.FinalClassification(s!=null&&s.audit().audit().accepted()&&g.dry().witness().columns()<=budget?SpatialMetrePlanCompiler.FinalRole.ORDINARY:SpatialMetrePlanCompiler.FinalRole.UNKNOWN,"regional:unclassified",key(g),"Exact local physical receipts; no world rarity classification");}};
        String parentId=drainage==null?fieldFingerprint:drainage.fingerprint();
        var spatial=new SpatialMetrePlanCompiler.Parent(recipeVersion+"/"+region,bounds,drainage==null?"dry-inherited-substrate":drainage.graph().fingerprint(),parentId,slots,ExhibitSelection.Mode.PRODUCTION_NATURAL);
        var frozen=SpatialMetrePlanCompiler.freezeNaturalSoftTarget(common,100_000,NaturalDigests.digest(recipeVersion,options.fingerprint(),parentId,receipts.stream().map(RegionalLakeClosure.Receipt::fingerprint).toList().toString()),new SpatialMetrePlanCompiler.Criteria(24,32),List.of(spatial),sources,classifier,recipeVersion);
        return new RegionalAlpinePlanSource.Diagnostics(new ScientificSpatialPublicationFactory.Prepared(frozen,selected,new ApprovedMetreCatalogue.Settings(16,Math.multiplyExact(bounds.width(),bounds.depth()),64)),audits,RegionalTerrainValidator.composition(audits.values()),reasons.stream().distinct().toList(),receipts);
    }
    private static State lake(MetreRegionalEnvironment common,RegionalTerrainValidator.Parent parent,RegionalParentDrainage drainage,
            State state,long seed,String id,int n,List<String> reasons) {
        var modules=new ScientificGenerationOptions(4,EnumSet.of(ScientificGenerationOptions.Module.LAKES));
        var wet=SeededV4WetAssembler.assembleClosedRegional(common,state.geometry().dry(),modules,seed,id,"physical-lake",state.geometry().materials(),state.evidence().sources(),materialTrace(state));
        reasons.addAll(wet.withheldReasons());if(wet.selectedFinalGeometry().water()==null)return state;
        var g=wet.selectedFinalGeometry();var water=g.water();RegionalLakeControls.Receipt controls=null;RegionalLakeClosure.Receiver receiver=null;double floor=0;boolean stable=false;
        for(int attempt=0;attempt<8;attempt++) {
            controls=RegionalLakeControls.observe(water,state.evidence().solid(),state.evidence().sources());if(!controls.complete())throw new IllegalArgumentException(controls.unresolved().toString());
            receiver=RegionalLakeClosure.receiver(water);floor=RegionalLakeClosure.floorConductance(water,receiver);
            var budget=RegionalLakeControls.budget(controls,water.witness().netRecharge(),floor,receiver.receivingHead());
            if(budget.equals(water.parent().budget())){stable=true;break;}
            var p=water.parent();var updated=new StagedMetreHydrology.Parent(p.id(),p.conditionsFingerprint(),p.dryFingerprint(),p.seedX(),p.seedZ(),p.outlets(),budget);
            water=StagedMetreHydrology.compile(g.dry(),g.materials(),updated,n).withMaterialTrace(materialTrace(state));
        }
        if(!stable)throw new IllegalArgumentException("UNKNOWN: final dam/floor conductance did not reach a fixed point");
        if(water.witness().quantizedWaterBlocks()==0)throw new IllegalArgumentException("Final lake below vanilla block resolution");
        g=new SpatialMetrePlanCompiler.Geometry(id,"physical-lake",g.dry(),water,g.materials(),MetreGenerationEvents.candidate(g.dry(),g.materials(),water,id+"/physical-lake",materialTrace(state)));
        var receipt=RegionalLakeClosure.inspect(g,state.evidence().solid(),controls,floor,receiver);if(drainage!=null)receipt.requireParent(drainage);
        wet=new SeededV4WetAssembler.Result(g,wet.additionalSources(),wet.lakeBatchDiagnostic(),wet.lakeWaterBudget(),Optional.empty(),Optional.empty(),wet.withheldReasons());
        var next=inspect(parent,drainage,g,new RegionalTerrainValidator.Evidence(state.evidence().mountain(),state.evidence().solid(),wet,state.evidence().sources()),controls,receipt,n);
        requireAccepted(next);return next;
    }
    private static SpatialMetrePlanCompiler.Geometry solidGeometry(String id,SeededV4SolidAssembler.Result solid){var trace=solid.eventLineage().orElseThrow();if(trace.current().stage()!=MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT)trace=MetreGenerationEvents.append(trace,MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT,solid.materials().fingerprint());return new SpatialMetrePlanCompiler.Geometry(id,"physical-solid",solid.dry(),null,solid.materials(),MetreGenerationEvents.candidate(solid.dry(),solid.materials(),null,id+"/physical-solid",trace));}
    private static MetreGenerationEvents.Lineage materialTrace(State state){var trace=state.evidence().solid()==null?state.geometry().dry().lineage().orElseThrow():state.evidence().solid().eventLineage().orElseThrow();return trace.current().stage()==MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT?trace:MetreGenerationEvents.append(trace,MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT,state.geometry().materials().fingerprint());}
    private static State inspect(RegionalTerrainValidator.Parent p,RegionalParentDrainage d,SpatialMetrePlanCompiler.Geometry g,RegionalTerrainValidator.Evidence e,RegionalLakeControls.Receipt c,RegionalLakeClosure.Receipt l,int n){return new State(g,e,c,l,RegionalChecks.inspect(new RegionalChecks.Context(p,g,e,d,c,n,l)));}
    private static void requireAccepted(State s){if(!s.audit().audit().accepted())throw new IllegalArgumentException(s.audit().audit().reasons().toString());}
    private static String key(SpatialMetrePlanCompiler.Geometry g){return NaturalDigests.digest(g.slotId(),g.lineage().fingerprint(),NaturalLandformWitness.geometryFingerprint(g.dry(),g.water(),g.materials()));}
    private static boolean overlaps(StagedMetrePatch.Bounds a,StagedMetrePatch.Bounds b){return a.minX()<(long)b.minX()+b.width()&&b.minX()<(long)a.minX()+a.width()&&a.minZ()<(long)b.minZ()+b.depth()&&b.minZ()<(long)a.minZ()+a.depth();}
}
