package com.geolab.worldgen.natural;

import com.geolab.worldgen.*;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.metre.*;
import com.geolab.worldgen.v3.StaticBasinSolver;
import java.util.*;

/** V2 local alpine publication. Physical parent transfers are solved once
 * before the ten accounting windows observe/crop their immutable results. */
public final class RegionalWaterPlanSource {
    public static final String VERSION=ScientificGenerationOptions.REGIONAL_ALPINE_WATER_MODEL;
    private final ScientificGenerationOptions options;
    public RegionalWaterPlanSource(ScientificGenerationOptions options){this.options=Objects.requireNonNull(options);if(!options.isRegionalAlpineWater())throw new IllegalArgumentException("V2 regional recipe required");}
    private record State(SpatialMetrePlanCompiler.Geometry geometry,RegionalTerrainValidator.Evidence evidence,RegionalLakeControls.Receipt lakeControls,RegionalChecks.Result audit) {}
    public RegionalAlpinePlanSource.Diagnostics diagnose(long seed,NaturalMetrePlanSource.RegionKey region) {
        var bounds=NaturalMetrePlanSource.support(region);var withheld=new ArrayList<String>();
        final RegionalParentDrainage drainage;
        try{drainage=options.enabled(ScientificGenerationOptions.Module.FLUVIAL)?RegionalParentDrainage.discover(seed,bounds):null;}catch(IllegalArgumentException|IllegalStateException failure){throw new NaturalMetrePlanSource.PublicationFailure(ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,List.of(failure.getMessage()));}
        var field=new RegionalAlpineEnvironment(seed,drainage);var common=field.freeze(seed,bounds,VERSION+"/"+options.fingerprint()+"/"+region);
        String parentFingerprint=drainage==null?field.fingerprint():drainage.fingerprint();
        var parent=new RegionalTerrainValidator.Parent(RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK,common,512,List.of());
        var physical=new ArrayList<MetreSurfaceFlowCompiler.Result>();
        int attempted=0;
        if(options.enabled(ScientificGenerationOptions.Module.FLUVIAL))for(var transfer:drainage.intersecting(bounds)) {
            if(transfer.upstreamDischarge()<=0)continue;attempted++;
            try {
                var flow=drainage.compile(transfer);
                if(!drainage.verifies(flow))throw new IllegalStateException("Parent runoff/receiver binding");
                var keys=wetKeys(flow);
                if(keys.isEmpty()||flow.reaches().stream().anyMatch(r->r.samples().subList(0,r.samples().size()-1).stream().anyMatch(s->flow.visibleColumn(s.point().x(),s.point().z()).isEmpty())))throw new IllegalStateException("INCOMPLETE_VISIBLE_ROUTE: no positive occupancy at a surveyed station");
                physical.add(flow);
            }catch(IllegalArgumentException|IllegalStateException failure){withheld.add(transfer.id()+"/UNKNOWN: "+failure.getMessage());}
        }
        withheld.add("native-parent-rivers: evaluated="+attempted+" accepted="+physical.size()+"; unique physical transfers, not accounting crops");
        var slots=new ArrayList<SpatialMetrePlanCompiler.Slot>();var selected=new ArrayList<SpatialMetrePlanCompiler.Geometry>();var sources=new ArrayList<MetreErosionInventory.Source>();
        var audits=new TreeMap<String,RegionalTerrainValidator.Audit>();var states=new TreeMap<String,State>();
        for(var window:NaturalMetrePlanSource.observationWindows(region)) {
            String id=window.id();var support=window.bounds();int columns=Math.multiplyExact(support.width(),support.depth());slots.add(new SpatialMetrePlanCompiler.Slot(id,support));
            var dry=common.hostPatch(support,columns);var materials=SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone",parentFingerprint,columns,columns)));
            var evidence=RegionalTerrainValidator.Evidence.inherited();var inherited=new SpatialMetrePlanCompiler.Geometry(id,"parent-alpine-host",dry,null,materials);
            State state=inspect(parent,drainage,inherited,evidence,null,columns);if(!state.audit().audit().accepted())throw new NaturalMetrePlanSource.PublicationFailure(ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,state.audit().audit().reasons());
            if(options.enabled(ScientificGenerationOptions.Module.MOUNTAIN)||options.enabled(ScientificGenerationOptions.Module.PEAK_RIDGE))try {
                var mountain=SeededV4MountainAssembler.assemble(common,state.geometry().dry(),options,seed);
                withheld.addAll(mountain.rejectedProposals());withheld.addAll(mountain.unavailableEvidence());
                var g=new SpatialMetrePlanCompiler.Geometry(id,"local-mountain",mountain.dry(),null,mountain.materials());
                var s=inspect(parent,drainage,g,new RegionalTerrainValidator.Evidence(mountain,null,null,List.of()),null,columns);
                if(s.audit().audit().accepted())state=s;else withheld.add(id+"/mountain: "+s.audit().audit().reasons());
            }catch(IllegalArgumentException|IllegalStateException failure){withheld.add(id+"/mountain: "+failure.getMessage());}
            // Existing native local solid processes retain their own measured
            // source and event receipts. Only an admitted checkpoint is used.
            if(options.enabled(ScientificGenerationOptions.Module.DEBRIS)||options.enabled(ScientificGenerationOptions.Module.ANCIENT_ICE)||options.enabled(ScientificGenerationOptions.Module.RELICT_TONGUE))try {
                var choices=new ArrayList<SeededV4SolidAssembler.SolidModule>();
                if(options.enabled(ScientificGenerationOptions.Module.DEBRIS))choices.add(SeededV4SolidAssembler.SolidModule.DEBRIS);
                if(options.enabled(ScientificGenerationOptions.Module.ANCIENT_ICE))choices.add(SeededV4SolidAssembler.SolidModule.ANCIENT_ICE);
                if(options.enabled(ScientificGenerationOptions.Module.RELICT_TONGUE))choices.add(SeededV4SolidAssembler.SolidModule.RELICT_TONGUE);
                var choice=choices.get((int)Long.remainderUnsigned(Long.parseUnsignedLong(NaturalDigests.digest(VERSION,Long.toString(seed),id).substring(0,16),16),choices.size()));
                var solid=SeededV4SolidAssembler.assembleEligible(common,state.geometry().dry(),options,seed,choice);
                withheld.addAll(solid.unavailableEvidence());withheld.addAll(solid.rejectedProposals());
                var trace=solid.eventLineage().orElseThrow();var g=new SpatialMetrePlanCompiler.Geometry(id,"local-solid",solid.dry(),null,solid.materials(),MetreGenerationEvents.candidate(solid.dry(),solid.materials(),null,id+"/local-solid",trace));
                var s=inspect(parent,drainage,g,new RegionalTerrainValidator.Evidence(state.evidence().mountain(),solid,null,solid.sources()),null,columns);
                if(s.audit().audit().accepted())state=s;else withheld.add(id+"/solid: "+s.audit().audit().reasons());
            }catch(IllegalArgumentException|IllegalStateException failure){withheld.add(id+"/solid: "+failure.getMessage());}
            if(options.enabled(ScientificGenerationOptions.Module.LAKES)) {
                try {
                    var modules=EnumSet.noneOf(ScientificGenerationOptions.Module.class);modules.add(ScientificGenerationOptions.Module.LAKES);
                    var lake=SeededV4WetAssembler.assemble(common,state.geometry().dry(),new ScientificGenerationOptions(4,modules),seed,id,"regional-lake",state.geometry().materials(),state.evidence().sources(),trace(state));
                    withheld.addAll(lake.withheldReasons());
                    var candidate=lake.selectedFinalGeometry();
                    if(candidate.water()!=null) {
                        var controls=RegionalLakeControls.observe(candidate.water(),state.evidence().solid(),state.evidence().sources());
                        if(controls.complete()) {
                            var p=candidate.water().parent();var budget=RegionalLakeControls.budget(controls,p.budget().netRecharge(),p.budget().leakConductance(),p.budget().receivingHead());
                            var updated=new StagedMetreHydrology.Parent(p.id()+"/"+controls.fingerprint(),p.conditionsFingerprint(),p.dryFingerprint(),p.seedX(),p.seedZ(),p.outlets(),budget);
                            var water=StagedMetreHydrology.compile(candidate.dry(),candidate.materials(),updated,columns).withMaterialTrace(materialTrace(state));
                            candidate=new SpatialMetrePlanCompiler.Geometry(id,"regional-lake-controls",candidate.dry(),water,candidate.materials(),MetreGenerationEvents.candidate(candidate.dry(),candidate.materials(),water,id+"/regional-lake-controls",materialTrace(state)));
                            lake=new SeededV4WetAssembler.Result(candidate,lake.additionalSources(),lake.lakeBatchDiagnostic(),lake.lakeWaterBudget(),Optional.empty(),Optional.empty(),lake.withheldReasons());
                        }
                        var s=inspect(parent,drainage,candidate,new RegionalTerrainValidator.Evidence(state.evidence().mountain(),state.evidence().solid(),lake,state.evidence().sources()),controls,columns);
                        if(s.audit().audit().accepted())state=s;else withheld.add(id+"/lake: "+s.audit().audit().reasons());
                    }
                }catch(IllegalArgumentException|IllegalStateException failure){withheld.add(id+"/lake: "+failure.getMessage());}
            }
            if(options.enabled(ScientificGenerationOptions.Module.FLUVIAL)&&state.geometry().water()==null) {
                var observed=new ArrayList<MetreSurfaceFlowCompiler.Result>();
                // Rebinding tests the actual final deposited bed. A deposit or
                // cut intersecting a stream needs a new solve, never stale q.
                for(var process:physical)try {
                    var crop=MetreSurfaceFlowCompiler.project(state.geometry().dry(),state.geometry().materials(),List.of(process));
                    if(!crop.reaches().isEmpty())observed.add(process);
                }catch(IllegalArgumentException|IllegalStateException failure){withheld.add(id+"/river-final-bed: "+failure.getMessage());}
                if(!observed.isEmpty())try {
                    var flow=MetreSurfaceFlowCompiler.project(state.geometry().dry(),state.geometry().materials(),observed);var water=StagedMetreHydrology.flowOnly(flow,true);
                    var g=new SpatialMetrePlanCompiler.Geometry(id,"parent-runoff-river",state.geometry().dry(),water,state.geometry().materials(),MetreGenerationEvents.candidate(state.geometry().dry(),state.geometry().materials(),water,id+"/parent-runoff-river",materialTrace(state)));
                    var s=inspect(parent,drainage,g,state.evidence(),null,columns);if(s.audit().audit().accepted())state=s;else withheld.add(id+"/river: "+s.audit().audit().reasons());
                }catch(IllegalArgumentException|IllegalStateException failure){withheld.add(id+"/river: "+failure.getMessage());}
            }
            selected.add(state.geometry());sources.addAll(state.evidence().sources());audits.put(id,state.audit().audit());states.put(key(state.geometry()),state);
            withheld.add(id+"/checks="+state.audit().executed());
        }
        var directory=Map.copyOf(states);
        var classifier=new SpatialMetrePlanCompiler.FinalGeometryClassifier(){
            public String version(){return RegionalChecks.VERSION;}
            public SpatialMetrePlanCompiler.FinalClassification observe(SpatialMetrePlanCompiler.Geometry g,int budget) {
                // Reuse only the receipt keyed by the exact immutable final
                // geometry and lineage. No second survey/check execution for
                // another accounting observation of that same candidate.
                var s=directory.get(key(g));var audit=s==null||(long)g.dry().bounds().width()*g.dry().bounds().depth()>budget?null:s.audit().audit();
                return new SpatialMetrePlanCompiler.FinalClassification(audit==null||!audit.accepted()?SpatialMetrePlanCompiler.FinalRole.UNKNOWN:SpatialMetrePlanCompiler.FinalRole.ORDINARY,"regional:unclassified",key(g),audit==null?"Exact receipts absent":"Selected topic checks; no world or rarity certification");
            }
        };
        var spatial=new SpatialMetrePlanCompiler.Parent("regional/alpine-water/"+region,bounds,drainage==null?"inherited-substrate/no-river-parent/"+field.fingerprint():drainage.graph().fingerprint(),parentFingerprint,slots,ExhibitSelection.Mode.PRODUCTION_NATURAL);
        var frozen=SpatialMetrePlanCompiler.freezeNaturalSoftTarget(common,100_000,NaturalDigests.digest(VERSION,options.fingerprint(),field.fingerprint(),RegionalChecks.VERSION),new SpatialMetrePlanCompiler.Criteria(24,32),List.of(spatial),sources,classifier,VERSION);
        var prepared=new ScientificSpatialPublicationFactory.Prepared(frozen,selected,new ApprovedMetreCatalogue.Settings(16,Math.multiplyExact(bounds.width(),bounds.depth()),64));
        return new RegionalAlpinePlanSource.Diagnostics(prepared,audits,RegionalTerrainValidator.composition(audits.values()),withheld.stream().distinct().toList());
    }
    private static State inspect(RegionalTerrainValidator.Parent p,RegionalParentDrainage d,SpatialMetrePlanCompiler.Geometry g,RegionalTerrainValidator.Evidence e,RegionalLakeControls.Receipt controls,int n){return new State(g,e,controls,RegionalChecks.inspect(new RegionalChecks.Context(p,g,e,d,controls,n)));}
    private static MetreGenerationEvents.Lineage trace(State s){return s.evidence().solid()==null?s.geometry().dry().lineage().orElseThrow():s.evidence().solid().eventLineage().orElseThrow();}
    private static MetreGenerationEvents.Lineage materialTrace(State s){var t=trace(s);return t.current().stage()==MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT?t:MetreGenerationEvents.append(t,MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT,s.geometry().materials().fingerprint());}
    private static Set<Long> wetKeys(MetreSurfaceFlowCompiler.Result flow) {
        var keys=new HashSet<Long>();var b=flow.dry().bounds();
        for(int z=b.minZ();z<(long)b.minZ()+b.depth();z++)for(int x=b.minX();x<(long)b.minX()+b.width();x++)if(flow.visibleColumn(x,z).isPresent())keys.add(((long)x<<32)^(z&0xffffffffL));return keys;
    }
    private static String key(SpatialMetrePlanCompiler.Geometry g){return NaturalDigests.digest(g.slotId(),g.alternativeId(),g.lineage().fingerprint(),NaturalLandformWitness.geometryFingerprint(g.dry(),g.water(),g.materials()));}
}
