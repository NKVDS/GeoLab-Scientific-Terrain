package com.geolab.worldgen.natural;

import com.geolab.worldgen.*;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.metre.*;
import java.util.*;
import com.geolab.worldgen.performance.RegionalPlanningTrace;

/** V3: canonical complete physical domains are published whole. The former
 * 410m accounting strips do not cut source/transport/deposit/catchment proofs.
 * Missing support still withholds a process; neighbouring domains are never
 * treated as impermeable walls. Older saved V1/V2 recipes retain their routes. */
public final class RegionalLakePlanSource {
    public static final String VERSION=ScientificGenerationOptions.REGIONAL_ALPINE_LAKE_MODEL;
    private final ScientificGenerationOptions options;
    private final String recipeVersion;
    public static boolean parallelRiversEnabled(){return Boolean.parseBoolean(System.getProperty("geolab.parallelParentRivers","false"));}
    private record ParentFlow(MetreSurfaceFlowCompiler.Result flow,String reason) {}
    private static ParentFlow compileParentFlow(RegionalParentDrainage drainage,RegionalParentDrainage.Transfer transfer) {
        try {
            var flow=drainage.compile(transfer);
            if(!drainage.verifies(flow))throw new IllegalArgumentException("Parent transfer conservation");
            return new ParentFlow(flow,null);
        }catch(IllegalArgumentException|IllegalStateException failure){return new ParentFlow(null,transfer.id()+"/river: "+failure.getMessage());}
    }
    private record State(SpatialMetrePlanCompiler.Geometry geometry,RegionalTerrainValidator.Evidence evidence,
            RegionalLakeControls.Receipt controls,RegionalLakeClosure.Receipt closure,RegionalChecks.Result audit) {}
    record ParentInputs(long seed,NaturalMetrePlanSource.RegionKey region,StagedMetrePatch.Bounds bounds,
            RegionalParentDrainage original,MetreRegionalEnvironment common,String fieldFingerprint,
            RegionalTerrainValidator.Parent parent) {}
    record SettledDomains(ParentInputs inputs,List<SpatialMetrePlanCompiler.Slot> slots,List<State> states,
            List<RegionalLakeClosure.Receipt> receipts,List<String> reasons) {
        SettledDomains {slots=List.copyOf(slots);states=List.copyOf(states);receipts=List.copyOf(receipts);reasons=List.copyOf(reasons);}
    }
    record ParentWater(SettledDomains settled,RegionalParentDrainage drainage,
            List<MetreSurfaceFlowCompiler.Result> physical,List<String> reasons) {
        ParentWater {physical=List.copyOf(physical);reasons=List.copyOf(reasons);}
    }
    record FinalDomains(ParentWater water,List<SpatialMetrePlanCompiler.Geometry> selected,
            List<MetreErosionInventory.Source> sources,Map<String,RegionalTerrainValidator.Audit> audits,
            Map<String,State> directory,List<String> reasons) {
        FinalDomains {selected=List.copyOf(selected);sources=List.copyOf(sources);audits=Collections.unmodifiableMap(new TreeMap<>(audits));directory=Map.copyOf(directory);reasons=List.copyOf(reasons);}
    }
    /**
     * A single owner for the exact regional products. The work graph consumes
     * these products one time each; it must never instantiate a second source
     * or call the legacy all-in-one diagnose path for the same preparation.
     */
    static final class Pipeline {
        private final RegionalLakePlanSource source;
        private final long seed;
        private final NaturalMetrePlanSource.RegionKey region;

        private Pipeline(RegionalLakePlanSource source, long seed, NaturalMetrePlanSource.RegionKey region) {
            this.source = Objects.requireNonNull(source);
            this.seed = seed;
            this.region = Objects.requireNonNull(region);
        }

        ParentInputs prepareParent() { return source.prepareParent(seed, region); }
        SettledDomains settleDomains(ParentInputs inputs) { return source.settleDomains(inputs); }
        ParentWater compileParentWater(SettledDomains settled) { return source.compileParentWater(settled); }
        FinalDomains composeFinalDomains(ParentWater water) { return source.composeFinalDomains(water); }
        RegionalAlpinePlanSource.Diagnostics freezeRegional(FinalDomains domains) { return source.freezeRegional(domains); }
    }

    Pipeline pipeline(long seed, NaturalMetrePlanSource.RegionKey region) {
        return new Pipeline(this, seed, region);
    }

    public RegionalLakePlanSource(ScientificGenerationOptions options){this.options=Objects.requireNonNull(options);if(!options.isRegionalAlpineLake()&&!options.isRegionalAlpineMaterials())throw new IllegalArgumentException("Regional lake/material recipe required");recipeVersion=options.modelId();}
    public RegionalAlpinePlanSource.Diagnostics diagnose(long seed,NaturalMetrePlanSource.RegionKey region) {
        var pipeline = pipeline(seed, region);
        var inputs = pipeline.prepareParent();
        var settled = pipeline.settleDomains(inputs);
        var water = pipeline.compileParentWater(settled);
        var domains = pipeline.composeFinalDomains(water);
        return pipeline.freezeRegional(domains);
    }
    ParentInputs prepareParent(long seed,NaturalMetrePlanSource.RegionKey region) {
        var bounds=NaturalMetrePlanSource.support(region);
        var original=options.enabled(ScientificGenerationOptions.Module.FLUVIAL)?RegionalPlanningTrace.call("parent-drainage",()->RegionalParentDrainage.discover(seed,bounds,true,options.isTerrainRemediation())):null;
        MetreRegionalEnvironment common;String fieldFingerprint;
        try(var trace=RegionalPlanningTrace.begin("common-geology")) {
        if(options.isRegionalAlpineMaterials()){
            var fields=new com.geolab.worldgen.geology.GeologicalEnvironment(seed,original,options.isTerrainRemediation());fieldFingerprint=fields.fingerprint();common=fields.freeze(seed,bounds,recipeVersion+"/"+options.fingerprint()+"/"+region);
        }else{var fields=new RegionalAlpineEnvironment(seed,original);fieldFingerprint=fields.fingerprint();common=fields.freeze(seed,bounds,recipeVersion+"/"+options.fingerprint()+"/"+region);}
        }
        var parent=new RegionalTerrainValidator.Parent(RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK,common,512,List.of());
        return new ParentInputs(seed,region,bounds,original,common,fieldFingerprint,parent);
    }
    SettledDomains settleDomains(ParentInputs inputs) {
        long seed=inputs.seed();var bounds=inputs.bounds();var original=inputs.original();var common=inputs.common();
        var fieldFingerprint=inputs.fieldFingerprint();var parent=inputs.parent();var reasons=new ArrayList<String>();
        var slots=new ArrayList<SpatialMetrePlanCompiler.Slot>();var states=new ArrayList<State>();var receipts=new ArrayList<RegionalLakeClosure.Receipt>();
        var requests=new ArrayList<java.util.concurrent.CompletableFuture<Domain>>();
        var abandoned=new java.util.concurrent.atomic.AtomicBoolean();
        var cancellation=com.geolab.worldgen.performance.PlanningCancellation.capture();
        for(int z=bounds.minZ();z<(long)bounds.minZ()+bounds.depth();z+=512)for(int x=bounds.minX();x<(long)bounds.minX()+bounds.width();x+=512) {
            final int dx=x,dz=z;
            requests.add(com.geolab.worldgen.performance.RegionalPlanningWork.submit(RegionalPlanningTrace.task("domain-candidate",dx+","+dz,() ->
                    com.geolab.worldgen.performance.PlanningCancellation.run(
                            () -> abandoned.get()||cancellation.getAsBoolean(),
                            () -> prepareDomain(seed,dx,dz,bounds,common,fieldFingerprint,parent,original,List.of())))));
        }
        try {
            for(var request:requests) {
                var domain=RegionalPlanningTrace.call("ordered-domain-wait",()->com.geolab.worldgen.performance.RegionalPlanningWork.await(request));
                try(var trace=RegionalPlanningTrace.begin("ordered-lake-settlement",domain.slot().id())) {
                var receipt=domain.state().closure();
                if(receipt!=null&&original!=null) {
                    var proposed=new ArrayList<>(receipts);proposed.add(receipt);
                    try {RegionalPlanningTrace.call("prefix-rebudget",()->original.rebudget(proposed));}
                    catch(IllegalArgumentException|IllegalStateException conflictingDomains) {
                        // Re-evaluate alternatives in original order against prior accepted credits.
                        var b=domain.slot().support();
                        domain=RegionalPlanningTrace.call("conflict-domain-rerun",()->prepareDomain(seed,b.minX(),b.minZ(),bounds,common,fieldFingerprint,parent,original,receipts));
                    }
                }
                slots.add(domain.slot());states.add(domain.state());reasons.addAll(domain.reasons());
                if(domain.state().closure()!=null)receipts.add(domain.state().closure());
                }
            }
        } finally {abandoned.set(true);}
        return new SettledDomains(inputs,slots,states,receipts,reasons);
    }
    ParentWater compileParentWater(SettledDomains settled) {
        var original=settled.inputs().original();var bounds=settled.inputs().bounds();var receipts=settled.receipts();
        var reasons=new ArrayList<>(settled.reasons());
        var drainage=original==null?null:RegionalPlanningTrace.call("final-rebudget",()->original.rebudget(receipts));var physical=new ArrayList<MetreSurfaceFlowCompiler.Result>();
        try(var trace=RegionalPlanningTrace.begin("parent-river-compile")) {
        if(drainage!=null) {
            var transfers=drainage.intersecting(bounds).stream().filter(t->t.upstreamDischarge()>0).toList();
            var flows=parallelRiversEnabled()?com.geolab.worldgen.performance.RegionalPlanningWork.mapOrdered(transfers,
                    t->RegionalPlanningTrace.call("parent-river-transfer",()->compileParentFlow(drainage,t)))
                    :transfers.stream().map(t->compileParentFlow(drainage,t)).toList();
            for(var flow:flows)if(flow.flow()!=null)physical.add(flow.flow());else reasons.add(flow.reason());
        }
        }
        reasons.add("physical-parent-rivers="+physical.size()+"; accepted-physical-lakes="+receipts.size()+"; groundwater-received-m3="+receipts.stream().mapToDouble(RegionalLakeClosure.Receipt::receivedGroundwaterCubicMetres).sum());
        return new ParentWater(settled,drainage,physical,reasons);
    }
    FinalDomains composeFinalDomains(ParentWater parentWater) {
        var parent=parentWater.settled().inputs().parent();var states=parentWater.settled().states();var drainage=parentWater.drainage();
        var physical=parentWater.physical();var reasons=new ArrayList<>(parentWater.reasons());
        var selected=new ArrayList<SpatialMetrePlanCompiler.Geometry>();var sources=new ArrayList<MetreErosionInventory.Source>();var audits=new TreeMap<String,RegionalTerrainValidator.Audit>();var directory=new HashMap<String,State>();
        for(var initial:states) {
            try(var trace=RegionalPlanningTrace.begin("final-domain",initial.geometry().slotId())) {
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
        }
        return new FinalDomains(parentWater,selected,sources,audits,directory,reasons);
    }
    RegionalAlpinePlanSource.Diagnostics freezeRegional(FinalDomains domains) {
        var settled=domains.water().settled();var inputs=settled.inputs();var region=inputs.region();var bounds=inputs.bounds();
        var common=inputs.common();var drainage=domains.water().drainage();var receipts=settled.receipts();
        var directory=domains.directory();var slots=settled.slots();var selected=domains.selected();var sources=domains.sources();
        var audits=domains.audits();var reasons=domains.reasons();var fieldFingerprint=inputs.fieldFingerprint();
        var classifier=new SpatialMetrePlanCompiler.FinalGeometryClassifier(){public String version(){return recipeVersion+"/"+RegionalChecks.VERSION;}public SpatialMetrePlanCompiler.FinalClassification observe(SpatialMetrePlanCompiler.Geometry g,int budget){var s=directory.get(key(g));return new SpatialMetrePlanCompiler.FinalClassification(s!=null&&s.audit().audit().accepted()&&g.dry().witness().columns()<=budget?SpatialMetrePlanCompiler.FinalRole.ORDINARY:SpatialMetrePlanCompiler.FinalRole.UNKNOWN,"regional:unclassified",key(g),"Exact local physical receipts; no world rarity classification");}};
        String parentId=drainage==null?fieldFingerprint:drainage.fingerprint();
        var spatial=new SpatialMetrePlanCompiler.Parent(recipeVersion+"/"+region,bounds,drainage==null?"dry-inherited-substrate":drainage.graph().fingerprint(),parentId,slots,ExhibitSelection.Mode.PRODUCTION_NATURAL);
        var frozen=RegionalPlanningTrace.call("regional-freeze",()->SpatialMetrePlanCompiler.freezeNaturalSoftTarget(common,100_000,NaturalDigests.digest(recipeVersion,options.fingerprint(),parentId,receipts.stream().map(RegionalLakeClosure.Receipt::fingerprint).toList().toString()),new SpatialMetrePlanCompiler.Criteria(24,32),List.of(spatial),sources,classifier,recipeVersion));
        return new RegionalAlpinePlanSource.Diagnostics(new ScientificSpatialPublicationFactory.Prepared(frozen,selected,new ApprovedMetreCatalogue.Settings(16,Math.multiplyExact(bounds.width(),bounds.depth()),64)),audits,RegionalTerrainValidator.composition(audits.values()),reasons.stream().distinct().toList(),receipts);
    }
    private record Domain(SpatialMetrePlanCompiler.Slot slot,State state,List<String> reasons) {}
    private Domain prepareDomain(long seed,int x,int z,StagedMetrePatch.Bounds bounds,MetreRegionalEnvironment common,
            String fieldFingerprint,RegionalTerrainValidator.Parent parent,RegionalParentDrainage original,
            List<RegionalLakeClosure.Receipt> previousReceipts) {
        if(!PlanningIntegerFieldMemo.enabled()||!options.isRegionalAlpineMaterials())
            return prepareDomainUncached(seed,x,z,bounds,common,fieldFingerprint,parent,original,previousReceipts);
        try(var memo=PlanningIntegerFieldMemo.open(common,new StagedMetrePatch.Bounds(x,z,512,512))) {
            var domain=prepareDomainUncached(seed,x,z,bounds,common,fieldFingerprint,parent,original,previousReceipts);
            System.out.println("PLANNING_INTEGER_FIELD_MEMO_DOMAIN x="+x+" z="+z+" statistics="+memo.statistics()
                    +" global_weight_bytes="+PlanningIntegerFieldMemo.globalRetainedBytes()+" global_peak_weight_bytes="+PlanningIntegerFieldMemo.globalPeakRetainedBytes()
                    +" active_scopes="+PlanningIntegerFieldMemo.globalActiveScopes()+" peak_parallel_scopes="+PlanningIntegerFieldMemo.globalPeakParallelScopes());
            return domain;
        }
    }
    private Domain prepareDomainUncached(long seed,int x,int z,StagedMetrePatch.Bounds bounds,MetreRegionalEnvironment common,
            String fieldFingerprint,RegionalTerrainValidator.Parent parent,RegionalParentDrainage original,
            List<RegionalLakeClosure.Receipt> previousReceipts) {
            var reasons=new ArrayList<String>();
            var receipts=new ArrayList<>(previousReceipts);
            String id="regional/physical/512/"+Math.floorDiv(x,512)+"/"+Math.floorDiv(z,512);
            var support=new StagedMetrePatch.Bounds(x,z,512,512);int n=512*512;var slot=new SpatialMetrePlanCompiler.Slot(id,support);
            var host=RegionalPlanningTrace.call("host-patch",()->common.hostPatch(support,n));var materials=SpatialMetreMaterialLedger.forPatch(host,List.of(new SpatialMetreMaterialLedger.Entry(options.isRegionalAlpineMaterials()?"geolab:geological-substrate":"minecraft:stone",fieldFingerprint,n,n)));
            var g=new SpatialMetrePlanCompiler.Geometry(id,"inherited-alpine",host,null,materials);
            State state=inspect(parent,original,g,RegionalTerrainValidator.Evidence.inherited(),null,null,n);
            requireAccepted(state);
            if(options.enabled(ScientificGenerationOptions.Module.MOUNTAIN)||options.enabled(ScientificGenerationOptions.Module.PEAK_RIDGE))try {
                var mountain=RegionalPlanningTrace.call("mountain-assemble",()->SeededV4MountainAssembler.assemble(common,host,options,seed));
                reasons.addAll(mountain.rejectedProposals());reasons.addAll(mountain.unavailableEvidence());
                var next=inspect(parent,original,new SpatialMetrePlanCompiler.Geometry(id,"local-mountain",mountain.dry(),null,mountain.materials()),new RegionalTerrainValidator.Evidence(mountain,null,null,List.of()),null,null,n);
                if(next.audit().audit().accepted())state=next;else reasons.add(id+"/mountain: "+next.audit().audit().reasons());
            }catch(IllegalArgumentException|IllegalStateException failure){reasons.add(id+"/mountain: "+failure.getMessage());}
            State mountainBase=state;
            var choices=new ArrayList<SeededV4SolidAssembler.SolidModule>();
            if(options.enabled(ScientificGenerationOptions.Module.DEBRIS))choices.add(SeededV4SolidAssembler.SolidModule.DEBRIS);
            if(options.enabled(ScientificGenerationOptions.Module.ANCIENT_ICE))choices.add(SeededV4SolidAssembler.SolidModule.ANCIENT_ICE);
            if(options.enabled(ScientificGenerationOptions.Module.RELICT_TONGUE))reasons.add(id+"/relict: complete lake-compatible receiver account unavailable; withheld");
            if(!choices.isEmpty())try {
                var choice=choices.get((int)Long.remainderUnsigned(Long.parseUnsignedLong(NaturalDigests.digest(recipeVersion,Long.toString(seed),id).substring(0,16),16),choices.size()));
                var solidHost=state.geometry().dry();
                var solid=RegionalPlanningTrace.call("solid-assemble",()->choice==SeededV4SolidAssembler.SolidModule.ANCIENT_ICE?SeededV4SolidAssembler.assembleRegionalIce(common,solidHost,options,seed)
                        :SeededV4SolidAssembler.assembleEligible(common,solidHost,options,seed,choice));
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
                    var iceHost=options.isTerrainRemediation()?mountainBase.geometry().dry():host;
                    var solid=RegionalPlanningTrace.call("alternative-ice-assemble",()->SeededV4SolidAssembler.assembleRegionalIce(common,iceHost,options,seed));RegionalMaterialClosure.inspect(solid);
                    var mountainEvidence=options.isTerrainRemediation()?mountainBase.evidence().mountain():null;
                    var next=inspect(parent,original,solidGeometry(id,solid),new RegionalTerrainValidator.Evidence(mountainEvidence,solid,null,solid.sources()),null,null,n);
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
                for(var reason:reasons)System.out.println("MATERIAL_DOMAIN_REASON "+reason);
            }
            return new Domain(slot,state,List.copyOf(reasons));
    }
    private static State lake(MetreRegionalEnvironment common,RegionalTerrainValidator.Parent parent,RegionalParentDrainage drainage,
            State state,long seed,String id,int n,List<String> reasons) {
        var modules=new ScientificGenerationOptions(4,EnumSet.of(ScientificGenerationOptions.Module.LAKES));
        var wet=RegionalPlanningTrace.call("lake-assemble",()->SeededV4WetAssembler.assembleClosedRegional(common,state.geometry().dry(),modules,seed,id,"physical-lake",state.geometry().materials(),state.evidence().sources(),materialTrace(state)));
        reasons.addAll(wet.withheldReasons());if(wet.selectedFinalGeometry().water()==null)return state;
        var g=wet.selectedFinalGeometry();var water=g.water();RegionalLakeControls.Receipt controls=null;RegionalLakeClosure.Receiver receiver=null;double floor=0;boolean stable=false;
        StagedMetreHydrology.BudgetSeries budgetSeries=null;
        int budgetChanges=0;
        try(var trace=RegionalPlanningTrace.begin("lake-fixed-point")) {
        for(int attempt=0;attempt<8;attempt++) {
            controls=RegionalLakeControls.observe(water,state.evidence().solid(),state.evidence().sources());if(!controls.complete())throw new IllegalArgumentException(controls.unresolved().toString());
            receiver=RegionalLakeClosure.receiver(water);floor=RegionalLakeClosure.floorConductance(water,receiver);
            var budget=RegionalLakeControls.budget(controls,water.witness().netRecharge(),floor,receiver.receivingHead());
            if(budget.equals(water.parent().budget())){stable=true;break;}
            var p=water.parent();var updated=new StagedMetreHydrology.Parent(p.id(),p.conditionsFingerprint(),p.dryFingerprint(),p.seedX(),p.seedZ(),p.outlets(),budget);
            if(budgetSeries==null)budgetSeries=StagedMetreHydrology.budgetSeries(g.dry(),g.materials(),n);
            budgetChanges++;
            water=budgetSeries.compile(updated).withMaterialTrace(materialTrace(state));
        }
        }
        if(Boolean.getBoolean("geolab.hydrologyGeometryDiagnostics"))System.out.println("LAKE_GEOMETRY_REUSE domain="+id
                +" budget_changes="+budgetChanges+" geometry_preparations="+(budgetSeries==null?0:budgetSeries.geometryPreparations())
                +" retained_array_bytes="+(budgetSeries==null?0:budgetSeries.retainedArrayBytes())+" stable="+stable+" approval=false");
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
    private static State inspect(RegionalTerrainValidator.Parent p,RegionalParentDrainage d,SpatialMetrePlanCompiler.Geometry g,RegionalTerrainValidator.Evidence e,RegionalLakeControls.Receipt c,RegionalLakeClosure.Receipt l,int n){return new State(g,e,c,l,RegionalPlanningTrace.call("scientific-checks",()->RegionalChecks.inspect(new RegionalChecks.Context(p,g,e,d,c,n,l))));}
    private static void requireAccepted(State s){if(!s.audit().audit().accepted())throw new IllegalArgumentException(s.audit().audit().reasons().toString());}
    private static String key(SpatialMetrePlanCompiler.Geometry g){return NaturalDigests.digest(g.slotId(),g.lineage().fingerprint(),NaturalLandformWitness.geometryFingerprint(g.dry(),g.water(),g.materials()));}
    private static boolean overlaps(StagedMetrePatch.Bounds a,StagedMetrePatch.Bounds b){return a.minX()<(long)b.minX()+b.width()&&b.minX()<(long)a.minX()+a.width()&&a.minZ()<(long)b.minZ()+b.depth()&&b.minZ()<(long)a.minZ()+a.depth();}
}
