package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificGenerationOptions.Module;
import com.geolab.worldgen.ScientificSpatialPublicationFactory;
import com.geolab.worldgen.SeededV4SolidAssembler;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.extension.*;
import com.geolab.worldgen.extension.ExtensionTypes.*;
import com.geolab.worldgen.metre.*;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletionException;

/** Opt-in metre model. Publication regions are storage/accounting partitions;
 * the host and native process identities are global, never strip templates.
 * Missing physical evidence still blocks publication; coverage is a soft target. */
public final class NaturalMetrePlanSource implements ScientificSpatialPublicationFactory.PlanSource {
    public static final String MODEL_ID="v4-natural-1m-v1";
    /** The selected history executor is part of the saved publication identity. */
    public static final String GLOBAL_HISTORY_ROUTE_VERSION=GlobalNaturalHistory.VERSION;
    /** Reserved, explicit candidate identity; it is never silently substituted for v1. */
    public static final String GLOBAL_HISTORY_ROUTE_V2="global-natural-square-cv-fluvial-v2";
    public static final StagedMetrePatch.Bounds SUPPORT=new StagedMetrePatch.Bounds(-1024,-512,2048,1024);
    private static final long PROCESS_SUPPORT_WORK_LIMIT=1_000_000;
    private static final int GLOBAL_SPACING_METRES=512;
    private final ScientificGenerationOptions options;
    private final ExtensionRegistry registry;
    private final ConcurrentHashMap<Long,CompletableFuture<ScientificSpatialPublicationFactory.Prepared>> preparations=new ConcurrentHashMap<>();

    public NaturalMetrePlanSource(){this(NaturalExtensionRegistry.defaults());}
    public NaturalMetrePlanSource(ScientificGenerationOptions options){this(options,NaturalExtensionRegistry.registry());}
    public NaturalMetrePlanSource(ScientificGenerationOptions options,ExtensionRegistry registry){
        this.options=java.util.Objects.requireNonNull(options);this.registry=java.util.Objects.requireNonNull(registry).snapshot();
        if(!MODEL_ID.equals(options.modelId()))throw new IllegalArgumentException("Global natural source requires its saved opt-in model ID");
        NaturalExtensionRegistry.requireDefinitions(options,this.registry);
    }
    public ScientificGenerationOptions options(){return options;}
    @Override public boolean routesSavedProfiles() { return true; }
    @Override public java.util.Optional<com.geolab.worldgen.ScientificGenerationBridge.RegionalPlanSource> regionalSource() {
        return java.util.Optional.of((seed, region) -> prepare(seed, new RegionKey(region.x(), region.z())));
    }
    public record HostDiagnostics(NaturalTerrainField field,StagedMetrePatch.Bounds support,
            ExhibitSelection.Status status,String limitation) {}
    public HostDiagnostics hostDiagnostics(long seed,RegionKey region) {
        return new HostDiagnostics(new NaturalTerrainField(seed,options.enabled(Module.REGIONAL)),support(region),
                ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,
                "GEOMETRY_ONLY: irregular host is inspectable; complete basin/process morphology and sole owner are not certified; coverage is a soft target");
    }
    public record RegionKey(int x,int z){}
    public static RegionKey regionAt(int x,int z){return new RegionKey(
            Math.toIntExact(Math.floorDiv((long)x-SUPPORT.minX(),SUPPORT.width())),
            Math.toIntExact(Math.floorDiv((long)z-SUPPORT.minZ(),SUPPORT.depth())));}
    public static StagedMetrePatch.Bounds support(RegionKey key){return new StagedMetrePatch.Bounds(
            Math.toIntExact((long)SUPPORT.minX()+(long)key.x()*SUPPORT.width()),
            Math.toIntExact((long)SUPPORT.minZ()+(long)key.z()*SUPPORT.depth()),SUPPORT.width(),SUPPORT.depth());}
    static String accountingSlotId(RegionKey region,int row,int column) {
        if(row<0||row>=2||column<0||column>=5)throw new IllegalArgumentException("Unknown natural accounting slot");
        // Recipe identity isolates caches; it must not salt independent module draws.
        return "natural/region/"+region.x()+"/"+region.z()+"/accounting/"+row+"/"+column;
    }

    /** Evaluations count executed model paths, not successful publication or compiler inner attempts. */
    public record ModuleCount(int evaluations,int accepted){
        public ModuleCount{if(evaluations<0||accepted<0||accepted>evaluations)throw new IllegalArgumentException("Invalid native module count");}
        ModuleCount plus(ModuleCount other){return new ModuleCount(Math.addExact(evaluations,other.evaluations),Math.addExact(accepted,other.accepted));}
    }
    /** Results of the global parent path. A COMPLETE parent is still only a
     * prerequisite: water and native realization each have their own status,
     * and no field here grants publication authority. */
    public record GlobalExecution(GlobalNaturalHistory.Result global,
            GlobalFinalHydrology.Result finalHydrology, SparseNativeRealization.Result nativeRealization,
            String routeVersion, List<String> reasons) {
        public GlobalExecution {
            java.util.Objects.requireNonNull(global); java.util.Objects.requireNonNull(routeVersion);
            reasons=List.copyOf(reasons);
        }
        public boolean complete() {
            return global.status()==GlobalNaturalHistory.Status.COMPLETE
                    && finalHydrology!=null && finalHydrology.status()==GlobalFinalHydrology.Status.COMPLETE
                    && nativeRealization!=null && nativeRealization.status()==SparseNativeRealization.Status.COMPLETE_DRY_ONLY;
        }
    }
    public record Diagnostics(SpatialMetrePlanCompiler.Frozen frozen,List<SpatialMetrePlanCompiler.Geometry> candidates,
            ExhibitSelection.Status status,List<String> reasons,List<ProcessSupport> processSupports,
            List<String> extensionRecipes,Map<Module,ModuleCount> moduleCounts,GlobalExecution globalExecution){
        public Diagnostics(SpatialMetrePlanCompiler.Frozen frozen,List<SpatialMetrePlanCompiler.Geometry> candidates,
                ExhibitSelection.Status status,List<String> reasons,List<ProcessSupport> processSupports,List<String> extensionRecipes){
            this(frozen,candidates,status,reasons,processSupports,extensionRecipes,Map.of(),null);
        }
        public Diagnostics(SpatialMetrePlanCompiler.Frozen frozen,List<SpatialMetrePlanCompiler.Geometry> candidates,
                ExhibitSelection.Status status,List<String> reasons,List<ProcessSupport> processSupports,List<String> extensionRecipes,
                Map<Module,ModuleCount> moduleCounts){
            this(frozen,candidates,status,reasons,processSupports,extensionRecipes,moduleCounts,null);
        }
        public Diagnostics{candidates=List.copyOf(candidates);reasons=List.copyOf(reasons);
            processSupports=List.copyOf(processSupports);extensionRecipes=List.copyOf(extensionRecipes);moduleCounts=Map.copyOf(moduleCounts);}
    }
    public static final class PublicationFailure extends IllegalStateException {
        private final ExhibitSelection.Status status;
        public PublicationFailure(ExhibitSelection.Status status,List<String> reasons){
            super(status+": "+String.join("; ",reasons));this.status=status;}
        public ExhibitSelection.Status status(){return status;}
    }
    @Override public ScientificSpatialPublicationFactory.Prepared prepare(long seed){
        var pending=new CompletableFuture<ScientificSpatialPublicationFactory.Prepared>();
        var previous=preparations.putIfAbsent(seed,pending);
        if(previous!=null) {
            try{return previous.join();}
            catch(CompletionException failure){if(failure.getCause() instanceof RuntimeException runtime)throw runtime;throw failure;}
        }
        try {
            var prepared=prepare(seed,new RegionKey(0,0));pending.complete(prepared);
            if(preparations.size()>4)preparations.entrySet().removeIf(entry->entry.getKey()!=seed&&entry.getValue().isDone());
            return prepared;
        } catch(RuntimeException failure) {
            pending.completeExceptionally(failure);preparations.remove(seed,pending);throw failure;
        }
    }
    public ScientificSpatialPublicationFactory.Prepared prepare(long seed,RegionKey region){
        var diagnostic=diagnose(seed,region);
        if(diagnostic.status()!=ExhibitSelection.Status.FEASIBLE_FOR_POOL)
            throw new PublicationFailure(diagnostic.status(),diagnostic.reasons());
        var bounds=support(region);
        return new ScientificSpatialPublicationFactory.Prepared(diagnostic.frozen(),diagnostic.candidates(),
                new ApprovedMetreCatalogue.Settings(16,Math.multiplyExact(bounds.width(),bounds.depth()),64));
    }

    /** Candidate evidence remains inspectable on failure, but this is not a
     * Prepared publication and has no quota-off or approved-reader fallback. */
    public Diagnostics diagnose(long seed,RegionKey region){
        var unavailable=admissionFailures();
        if(!unavailable.isEmpty())return new Diagnostics(null,List.of(),ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,
                unavailable,List.of(),List.of());
        try{return diagnoseAdmitted(seed,region);}
        catch(SpatialMetrePlanCompiler.NaturalValidationFailure|IllegalArgumentException failure){
            return new Diagnostics(null,List.of(),ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,
                    List.of("Natural physical realization refused: "+failure.getMessage()),List.of(),List.of());
        }
    }

    /** Executes the global history and final water analysis for one region.
     * The native publication bridge remains unavailable even if both complete. */
    GlobalExecution executeGlobal(long seed, RegionKey region, GlobalNaturalHistory.Source source,
            GlobalNaturalHistory.Recipe recipe, GlobalNaturalHistory.Limits historyLimits,
            GlobalHistoryObservation.Limits observationLimits, GlobalFinalHydrology.Limits hydrologyLimits) {
        Objects.requireNonNull(source); Objects.requireNonNull(recipe); Objects.requireNonNull(historyLimits);
        Objects.requireNonNull(observationLimits); Objects.requireNonNull(hydrologyLimits);
        var identity=new NaturalSparseParentPlan.Identity(seed,MODEL_ID,
                NaturalDigests.digest(MODEL_ID,options.definitionsFingerprint(),options.fingerprint(),recipe.fingerprint()),
                source.hostFingerprint(),1);
        var account=new TreeSet<GlobalNaturalHistory.NodeKey>();
        for(var window:observationWindows(region))
            account.addAll(GlobalHistoryObservation.requiredNodes(window.bounds(),recipe.spacingMetres(),observationLimits));
        var global=new GlobalNaturalHistory(identity,source,recipe).evaluate(account,historyLimits);
        var reasons=new ArrayList<String>();
        GlobalFinalHydrology.Result hydrology=null; SparseNativeRealization.Result nativeResult=null;
        if(global.status()!=GlobalNaturalHistory.Status.COMPLETE){
            reasons.add("GLOBAL_HISTORY_"+global.reason()+": "+global.detail());
            reasons.add("GLOBAL_ROUTE_V2_AVAILABLE_BUT_NOT_SELECTED: "+GLOBAL_HISTORY_ROUTE_V2+
                    " requires an independent closure/accuracy gate; no silent fallback was applied");
        } else {
            hydrology=GlobalFinalHydrology.solve(global,recipe,hydrologyLimits);
            if(hydrology.status()!=GlobalFinalHydrology.Status.COMPLETE)
                reasons.add("GLOBAL_FINAL_HYDROLOGY_"+hydrology.reason()+": "+hydrology.detail());
            reasons.add("GLOBAL_NATIVE_REALIZATION_UNAVAILABLE: global history has no exact native fractional-solid/material column adapter or approved binding");
            if(hydrology.status()==GlobalFinalHydrology.Status.COMPLETE)
                reasons.add("GLOBAL_PIPELINE_COMPLETE_BUT_PUBLICATION_UNAUTHORIZED: continuous final water is not native block-water evidence");
        }
        return new GlobalExecution(global,hydrology,nativeResult,GLOBAL_HISTORY_ROUTE_VERSION,reasons);
    }

    /** The natural source is globally addressed, not a legacy sparse-parent wrapper. */
    private GlobalNaturalHistory.Source globalNaturalSource(NaturalTerrainField field){
        return GlobalNaturalHistory.naturalSource(field,GLOBAL_SPACING_METRES,
                new SparseLandscapeEvolution.Parameters(.03,2e-7,.001,.001),.5);
    }

    List<String> admissionFailures() {
        var failures=new ArrayList<String>();
        var nativeRegistry=NaturalExtensionRegistry.registry();
        // Native assemblers consume only their unchanged default recipe.
        // Generic fixture executors are not a production stock/history bridge.
        for(var selected:options.naturalSelections().entrySet()) {
            var id=new Id(selected.getKey());var module=registry.modules().get(id);
            var nativeModule=java.util.Arrays.stream(Module.values()).filter(value->BuiltInModules.id(value).equals(id)).findFirst();
            if(nativeModule.isEmpty()) {
                failures.add(id+": selected custom recipe has no certified native geometry/material/history realization bridge; capabilities="+module.capabilities());
                continue;
            }
            var canonical=nativeRegistry.modules().get(id);
            if(selected.getValue().variantId()!=null) {
                failures.add(id+": selected variant "+selected.getValue().variantId()+" is not consumed by the native assembler");
            }
            if(!selected.getValue().parameters().isEmpty())
                failures.add(id+": private parameters are not consumed by the native assembler: "+selected.getValue().parameters().keySet());
            var operatorId=BuiltInModules.operatorId(nativeModule.orElseThrow());
            if(!module.recipe().equals(List.of(operatorId))||!module.signature().equals(canonical.signature()))
                failures.add(id+": modified native module recipe/definition is not consumed by the native assembler");
            for(var declared:module.recipe()) {
                var operator=registry.operators().get(declared);
                var nativeOperator=nativeRegistry.operators().get(declared);
                if(!declared.equals(operatorId)||operator==null||nativeOperator==null
                        ||!operator.signature().equals(nativeOperator.signature()))
                    failures.add(declared+": modified/custom process is not consumed by the native assembler");
            }
        }
        return failures.stream().distinct().sorted().toList();
    }

    private Diagnostics diagnoseAdmitted(long seed,RegionKey region){
        var field=new NaturalTerrainField(seed,options.enabled(Module.REGIONAL));
        var recipe=globalHistoryProposal();
        if(recipe.isEmpty())return new Diagnostics(null,List.of(),ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,
                List.of("GLOBAL_HISTORY_UNKNOWN: selected modules have no executed historical process; a host alone cannot become a natural publication"),
                List.of(),List.of());
        var execution=executeGlobal(seed,region,globalNaturalSource(field),recipe.orElseThrow(),
                GlobalNaturalHistory.Limits.production(),GlobalHistoryObservation.Limits.conservative(),
                GlobalFinalHydrology.Limits.conservative());
        var reasons=new ArrayList<>(execution.reasons());
        var moduleCounts=new EnumMap<Module,ModuleCount>(Module.class);
        if(options.enabled(Module.REGIONAL))moduleCounts.put(Module.REGIONAL,new ModuleCount(1,1));
        if(options.enabled(Module.MOUNTAIN)){
            moduleCounts.put(Module.MOUNTAIN,new ModuleCount(1,0));
            reasons.add("MOUNTAIN: global fluvial history has no certified final native watershed/valley morphology witness");
        }
        if(options.enabled(Module.PEAK_RIDGE))reasons.add("PEAK_RIDGE: global final geometry has no certified crown/ridge cause and geometry detector");
        if(options.enabled(Module.DEBRIS))reasons.add("DEBRIS: global history has no exact native debris supply/deposition realization");
        if(options.enabled(Module.LAKES))reasons.add("LAKES: continuous final basin analysis does not certify native material and block-water occupancy");
        if(options.enabled(Module.FLUVIAL)){
            moduleCounts.put(Module.FLUVIAL,new ModuleCount(1,0));
            reasons.add("FLUVIAL: executed global discharge is not an approved final native flow network");
        }
        if(options.enabled(Module.ANCIENT_ICE))reasons.add("ANCIENT_ICE: no executed global glacial history producer");
        if(options.enabled(Module.RELICT_TONGUE))reasons.add("RELICT_TONGUE: no executed global relict history producer");
        reasons.add("GLOBAL_PARENT_ONLY: accounting windows request one physical history; no legacy sparse compiler, old per-slot search, host fallback, water or material stock is substituted");
        return new Diagnostics(null,List.of(),ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,reasons,
                List.of(),List.of("global-history/"+execution.global().fingerprint()),moduleCounts,execution);
    }

    static List<NaturalSparseParentPlan.Window> observationWindows(RegionKey region){
        var support=support(region);var windows=new ArrayList<NaturalSparseParentPlan.Window>();
        for(int row=0;row<2;row++)for(int col=0;col<5;col++){
            int start=col*support.width()/5,end=(col+1)*support.width()/5;
            windows.add(new NaturalSparseParentPlan.Window(accountingSlotId(region,row,col),
                    new StagedMetrePatch.Bounds(support.minX()+start,support.minZ()+row*support.depth()/2,
                            end-start,support.depth()/2)));
        }
        return List.copyOf(windows);
    }

    /** Module choices select physical stages without changing the fixed clock. */
    private java.util.Optional<GlobalNaturalHistory.Recipe> globalHistoryProposal(){
        boolean diffusion=options.enabled(Module.MOUNTAIN)||options.enabled(Module.PEAK_RIDGE)||options.enabled(Module.DEBRIS);
        boolean stream=options.enabled(Module.MOUNTAIN)||options.enabled(Module.FLUVIAL);
        if(!diffusion&&!stream)return java.util.Optional.empty();
        var fixed=GlobalNaturalHistory.Recipe.production(GLOBAL_SPACING_METRES);
        if(diffusion&&stream)return java.util.Optional.of(fixed);
        var epoch=fixed.epochs().getFirst();
        return java.util.Optional.of(new GlobalNaturalHistory.Recipe(fixed.id(),fixed.spacingMetres(),
                List.of(new GlobalNaturalHistory.Epoch(epoch.id(),epoch.durationYears(),epoch.rainfallMultiplier(),diffusion,stream)),
                fixed.maximumStepYears(),fixed.maximumDiffusivity(),fixed.maximumStreamErodibility(),
                fixed.minimumPorosity(),fixed.maximumPorosity(),fixed.dischargeCeilingCubicMetresPerSecond(),
                fixed.cflFraction(),fixed.relativeBalanceTolerance()));
    }

    record NativeSlotDiagnostics(SeededV4MountainAssembler.Result mountain,SeededV4SolidAssembler.Result solid,
            SeededV4WetAssembler.Result wet,List<ProcessSupport> processSupports,List<String> reasons,
            List<String> unresolved,Map<Module,ModuleCount> moduleCounts){
        NativeSlotDiagnostics{processSupports=List.copyOf(processSupports);reasons=List.copyOf(reasons);
            unresolved=List.copyOf(unresolved);moduleCounts=Map.copyOf(moduleCounts);}
    }

    /** Bounded native compilation for diagnostics; a successful slot is not proof of continuous process closure. */
    NativeSlotDiagnostics diagnoseSlot(long seed,String slotId,MetreRegionalEnvironment common,
            NaturalTerrainField field,StagedMetrePatch.Bounds bounds){
        var admission=admissionFailures();
        if(!admission.isEmpty())return new NativeSlotDiagnostics(null,null,null,List.of(),admission,admission,Map.of());
        var reasons=new ArrayList<String>();var unresolved=new ArrayList<String>();var processes=new ArrayList<ProcessSupport>();
        var counts=new EnumMap<Module,ModuleCount>(Module.class);
        int columns=Math.multiplyExact(bounds.width(),bounds.depth());
        var host=common.hostPatch(bounds,columns);
        if(options.enabled(Module.REGIONAL))counts.put(Module.REGIONAL,new ModuleCount(1,1));
        if(options.enabled(Module.MOUNTAIN))counts.put(Module.MOUNTAIN,new ModuleCount(1,0));
        SeededV4MountainAssembler.Result mountain;
        try{mountain=SeededV4MountainAssembler.assemble(common,host,options,seed);}
        catch(RuntimeException failure){
            com.geolab.worldgen.performance.PlanningCancellation.rethrowIfCancelled(failure);
            String reason="MOUNTAIN: native discovery/compiler rejected slot "+slotId+": "+failureReason(failure);
            return new NativeSlotDiagnostics(null,null,null,processes,List.of(reason),List.of(reason),counts);
        }
        reasons.addAll(mountain.rejectedProposals());unresolved.addAll(enabledEvidence(mountain.unavailableEvidence()));
        if(mountain.mountain().isPresent())counts.put(Module.MOUNTAIN,new ModuleCount(1,1));
        if(options.enabled(Module.PEAK_RIDGE))counts.put(Module.PEAK_RIDGE,
                new ModuleCount(mountain.mountain().isPresent()?1:0,mountain.peakRidge().isPresent()?1:0));
        if(mountain.catchment().isPresent()){
            try{processes.add(finiteProcessSupport(mountain.catchment().orElseThrow(),field,slotId+"/native-valley"));}
            catch(RuntimeException failure){
                com.geolab.worldgen.performance.PlanningCancellation.rethrowIfCancelled(failure);
                unresolved.add("MOUNTAIN: finite D8 support witness rejected: "+failureReason(failure));
            }
        }
        if(mountain.mountain().isPresent())unresolved.add(
                "MOUNTAIN: bounded native compilation does not certify continuous physical influence outside its finite D8 mask");
        var selected=selectSolidModule(seed,slotId);
        Module solidModule=switch(selected){case DEBRIS->Module.DEBRIS;case ANCIENT_ICE->Module.ANCIENT_ICE;
            case RELICT_TONGUE->Module.RELICT_TONGUE;case SUBSTRATE->null;};
        if(solidModule!=null)counts.put(solidModule,new ModuleCount(1,0));
        SeededV4SolidAssembler.Result solid;
        try{solid=SeededV4SolidAssembler.assembleEligible(common,mountain.dry(),options,seed,selected);}
        catch(RuntimeException failure){
            com.geolab.worldgen.performance.PlanningCancellation.rethrowIfCancelled(failure);
            unresolved.add(selected+": native solid compiler rejected slot "+slotId+": "+failureReason(failure));
            return new NativeSlotDiagnostics(mountain,null,null,processes,reasons,unresolved,counts);
        }
        reasons.addAll(solid.rejectedProposals());unresolved.addAll(enabledEvidence(solid.unavailableEvidence()));
        if(solidModule!=null&&solid.selectedModule()==selected)counts.put(solidModule,new ModuleCount(1,1));
        if(solidModule!=null&&solid.selectedModule()!=selected)unresolved.add(solidModule+
                ": selected native proposal produced no final physical/history body");
        if(options.enabled(Module.LAKES))counts.put(Module.LAKES,new ModuleCount(1,0));
        if(options.enabled(Module.FLUVIAL))counts.put(Module.FLUVIAL,new ModuleCount(1,0));
        SeededV4WetAssembler.Result wet;
        try{
            // Pass the actual solid witnesses without replaying a height-only adapter.
            wet=SeededV4WetAssembler.assemble(common,solid.dry(),options,seed,slotId,"natural",
                    solid.materials(),solid.sources(),solid.eventLineage().orElseThrow());
        }catch(RuntimeException failure){
            com.geolab.worldgen.performance.PlanningCancellation.rethrowIfCancelled(failure);
            unresolved.add("WET: native final geometry/material/water rejected slot "+slotId+": "+failureReason(failure));
            return new NativeSlotDiagnostics(mountain,solid,null,processes,reasons,unresolved,counts);
        }
        reasons.addAll(wet.withheldReasons());
        if(options.enabled(Module.LAKES)&&wet.lakeBatchDiagnostic().isPresent()&&wet.selectedFinalGeometry().water()!=null)
            counts.put(Module.LAKES,new ModuleCount(1,1));
        if(options.enabled(Module.FLUVIAL)){
            if(wet.fluvialFlow().isPresent())counts.put(Module.FLUVIAL,new ModuleCount(1,1));
            else unresolved.add("FLUVIAL: no fully witnessed complete canonical parent flow");
        }
        return new NativeSlotDiagnostics(mountain,solid,wet,processes,reasons,unresolved,counts);
    }

    List<String> enabledEvidence(List<String> evidence){
        return evidence.stream().filter(reason->java.util.Arrays.stream(Module.values()).noneMatch(module->
                !options.enabled(module)&&(reason.startsWith(module.name()+":")||reason.startsWith(module.name()+" ")))).toList();
    }

    static ProcessSupport finiteProcessSupport(MetreCatchmentCompiler.MaskedCompiled compiled,NaturalTerrainField field,String owner){
        var discovered=compiled.parent().catchment();var search=discovered.search();
        var query=new Support(Math.subtractExact(search.minX(),1),Math.subtractExact(search.minZ(),1),
                Math.addExact(search.minX(),search.width()),Math.addExact(search.minZ(),search.depth()),Scale.CATCHMENT);
        var observation=new Support(search.minX(),search.minZ(),Math.addExact(search.minX(),search.width()-1),
                Math.addExact(search.minZ(),search.depth()-1),Scale.FEATURE);
        var cells=new HashSet<Cell>();for(var point:discovered.cells())cells.add(new Cell(point.x(),point.z()));
        return ProcessSupport.fromMasked(compiled,field,owner,"natural-native-finite-d8-v1",Module.MOUNTAIN.ordinal(),query,
                observation,List.of(new ProcessSupport.WorkShard(owner+"/diagnostic",cells,cells.size())),PROCESS_SUPPORT_WORK_LIMIT);
    }

    private static String failureReason(RuntimeException failure){
        return failure.getMessage()==null||failure.getMessage().isBlank()?failure.getClass().getSimpleName():failure.getMessage();
    }

    private SeededV4SolidAssembler.SolidModule selectSolidModule(long seed,String slotId) {
        var enabled=new ArrayList<SeededV4SolidAssembler.SolidModule>();
        if(options.enabled(Module.DEBRIS)) enabled.add(SeededV4SolidAssembler.SolidModule.DEBRIS);
        if(options.enabled(Module.ANCIENT_ICE)) enabled.add(SeededV4SolidAssembler.SolidModule.ANCIENT_ICE);
        if(options.enabled(Module.RELICT_TONGUE)) enabled.add(SeededV4SolidAssembler.SolidModule.RELICT_TONGUE);
        if(enabled.isEmpty()) return SeededV4SolidAssembler.SolidModule.SUBSTRATE;
        long h=Long.parseUnsignedLong(NaturalDigests.digest(Long.toString(seed),slotId).substring(0,16),16);
        return enabled.get((int)Long.remainderUnsigned(h,enabled.size()));
    }

    record Extended(StagedMetrePatch dry,SpatialMetreMaterialLedger materials,String signature,List<String> unresolved){}
    Extended extend(long seed,NaturalTerrainField field,MetreRegionalEnvironment common,StagedMetrePatch host,
            StagedMetrePatch mountain,SeededV4SolidAssembler.Result solid,String slot,int columns){
        var b=host.bounds();var support=new Support(b.minX(),b.minZ(),b.minX()+b.width()-1,b.minZ()+b.depth()-1,Scale.FEATURE);
        var instances=new ArrayList<ExtensionCompiler.Instance>();var facts=new ArrayList<ExtensionCompiler.SourceFact<?>>();
        // Replay regional uplift and the canonical erosional cut from their
        // real baselines; custom additions then operate on actual post-cut state.
        if(options.enabled(Module.REGIONAL))facts.add(nativeGeometry(Module.REGIONAL,support,host,
                cell->new PhysicalState.Column(0,0,List.of()),host.witness().patchFingerprint()));
        if(options.enabled(Module.MOUNTAIN))facts.add(nativeGeometry(Module.MOUNTAIN,support,mountain,
                cell->new PhysicalState.Column(host.stagedHeight(cell.x(),cell.z()),0,List.of()),mountain.witness().patchFingerprint()));
        for(var selected:options.naturalSelections().entrySet()){
            String id=selected.getKey();
            if(id.equals(BuiltInModules.id(Module.LAKES).value())||id.equals(BuiltInModules.id(Module.FLUVIAL).value()))continue;
            var value=selected.getValue();int stage=registry.modules().get(new Id(id)).recipe().stream()
                    .map(registry.operators()::get).mapToInt(ProcessOperator::evaluationStage).max().orElse(0);
            instances.add(new ExtensionCompiler.Instance(new Id(id),"natural/global-field/"+field.fingerprint(),slot,support,
                    new Epoch("native-"+id.substring(id.indexOf(':')+1),stage),
                    value.variantId()==null?null:new Id(value.variantId()),value.parameters(),false));
        }
        var recipe=new ExtensionCompiler.Recipe(seed,1,instances,facts,Map.of(),
                EnumSet.of(Capability.GEOMETRY),
                new ExtensionCompiler.Limits(64_000_000,256,256));
        var compiled=ExtensionCompiler.compile(registry,recipe);
        var input=options.enabled(Module.REGIONAL)?(TerrainExtensionAdapter.ColumnSampler)(cell->new PhysicalState.Column(0,0,List.of()))
                :(TerrainExtensionAdapter.ColumnSampler)(cell->new PhysicalState.Column(host.stagedHeight(cell.x(),cell.z()),0,List.of()));
        var execution=TerrainExtensionAdapter.execute(compiled,input,Map.of(),Map.of(),columns);
        var unknown=new ArrayList<String>();
        if(!solid.materials().deposits().isEmpty()||!solid.dry().witness().patchFingerprint().equals(mountain.witness().patchFingerprint()))
            unknown.add("Native solid transaction has no exact bulk/solid extension ledger bridge; publication withheld");
        // Height-only realization cannot silently erase typed material, void,
        // basin or transport effects. Their unsupported consumers fail explicitly.
        if(!execution.finalSnapshot().materials().isEmpty()||execution.effects().stream().anyMatch(effect->!effect.transportLedger().isEmpty()))
            throw new SpatialMetrePlanCompiler.NaturalValidationFailure("Extension material/transport effect requires an exact native solid-stock witness bridge");
        var raw=StagedMetrePatch.sampleFinalDry((x,z)->{
            var cell=new Cell(x,z);double y=TerrainExtensionAdapter.finalSurface(execution,input,cell);
            if(!execution.finalSnapshot().column(cell).voids().isEmpty())
                throw new SpatialMetrePlanCompiler.NaturalValidationFailure("No native multi-span consumer");
            return new StagedMetrePatch.DryColumn(host.stagedHostHeight(x,z),y);
        },"natural-extension-final/"+compiled.signature(),b,columns);
        var dry=MetreGenerationEvents.derive(mountain,raw,MetreGenerationEvents.Stage.FINAL_DRY,compiled.signature());
        var materials=SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry(
                "minecraft:stone",common.fingerprint()+"/extension-final-substrate",columns,columns)));
        return new Extended(dry,materials,compiled.signature(),unknown);
    }
    private static ExtensionCompiler.SourceFact<NaturalExtensionRegistry.NativeEffect> nativeGeometry(Module module,
            Support support,StagedMetrePatch after,TerrainExtensionAdapter.ColumnSampler before,String fingerprint){
        var deltas=new ArrayList<EffectBundle.ColumnDelta>();var observed=new TreeMap<Cell,PhysicalState.Column>();
        for(int z=after.bounds().minZ();z<=support.maxZ();z++)for(int x=after.bounds().minX();x<=support.maxX();x++){
            var cell=new Cell(x,z);var prior=before.sample(cell);double delta=after.stagedHeight(x,z)-prior.bedrockY();
            if(delta!=0){observed.put(cell,prior);deltas.add(new EffectBundle.ColumnDelta(cell,delta,0,List.of()));}
        }
        var effect=new NaturalExtensionRegistry.NativeEffect(deltas,List.of(),List.of(),Map.of(),Map.of(),Set.of(),
                deltas.isEmpty()?Set.of():Set.of(StateKey.BASIN,StateKey.HYDROLOGY),observed,fingerprint);
        return new ExtensionCompiler.SourceFact<>(NaturalExtensionRegistry.nativeFact(module),new FactValue.Present<>(effect),
                support,NaturalExtensionRegistry.ADAPTER_VERSION,fingerprint);
    }
}
