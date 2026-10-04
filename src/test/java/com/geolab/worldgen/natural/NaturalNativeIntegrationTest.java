package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificGenerationOptions.Module;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.extension.*;
import com.geolab.worldgen.extension.ExtensionTypes.*;
import com.geolab.worldgen.metre.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;

/** Native bounded diagnostics, not continuous closure, Minecraft or gameplay acceptance. */
public final class NaturalNativeIntegrationTest {
    private static final long SEED=440088799599254137L;
    private static int checks;

    public static void main(String[] args){
        defaultNativeAdmission();
        customRefusalBeforeMutation();
        unconsumedSelectionsAndProcesses();
        disabledEvidence();
        slotUnknownIsolation();
        nativeSlotWitnesses();
        exactFiniteSupport();
        if(List.of(args).contains("--full-region"))fullRegionDiagnosis();
        System.out.println("NATURAL_NATIVE_INTEGRATION_OK checks="+checks+" continuous_closure=false game_tested=false");
    }

    private static void defaultNativeAdmission(){
        var all=new NaturalMetrePlanSource(NaturalExtensionRegistry.defaults());
        check(all.options().enabled().size()==8,"all eight native modules selected");
        check(all.admissionFailures().isEmpty(),"native non-height capabilities are not rejected before real compilers");
        for(var module:Module.values()){
            var options=NaturalExtensionRegistry.options(Map.of(BuiltInModules.id(module).value(),
                    ScientificGenerationOptions.ModuleSelection.defaults()));
            check(new NaturalMetrePlanSource(options).admissionFailures().isEmpty(),"single unchanged native recipe admitted: "+module);
        }
    }

    private static void customRefusalBeforeMutation(){
        for(var capability:List.of(Capability.GEOMETRY,Capability.MATERIAL)){
            var registry=NaturalExtensionRegistry.registry();var calls=new AtomicInteger();
            String name="test:custom-"+capability.name().toLowerCase(java.util.Locale.ROOT);
            addCustom(registry,name,Set.of(capability),calls);
            var source=new NaturalMetrePlanSource(options(registry,Map.of(name,
                    ScientificGenerationOptions.ModuleSelection.defaults())),registry);
            var diagnostic=source.diagnose(SEED,new NaturalMetrePlanSource.RegionKey(0,0));
            check(diagnostic.status()==ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,"custom native realization is explicitly unknown");
            check(diagnostic.frozen()==null&&diagnostic.candidates().isEmpty(),"no unsupported production recipe or candidate");
            check(diagnostic.reasons().stream().anyMatch(reason->reason.contains("selected custom recipe")&&reason.contains(capability.name())),
                    "refusal names selected custom capability rather than silently skipping it");
            check(calls.get()==0&&diagnostic.moduleCounts().isEmpty(),"custom operator refused before native or custom mutation");
            rejects(()->source.prepare(SEED),"unsupported custom selection cannot become a prepared publication");
        }
    }

    private static void unconsumedSelectionsAndProcesses(){
        var registry=NaturalExtensionRegistry.registry();
        var privateOptions=options(registry,Map.of("geolab:regional",
                new ScientificGenerationOptions.ModuleSelection(null,Map.of("uplift",2.0))));
        check(new NaturalMetrePlanSource(privateOptions,registry).admissionFailures().stream()
                .anyMatch(reason->reason.contains("private parameters")&&reason.contains("uplift")),"native parameters cannot be ignored");
        var variantId=new Id("test:regional-variant");
        registry.registerVariant(new VariantSpec<BuiltInModules.NoParameters>(variantId,BuiltInModules.id(Module.REGIONAL),1,
                List.of(),(reader,support)->true,Map.of(),(parameters,reader)->true,List.of(),Set.of(),Set.of(StateKey.GEOMETRY),
                0,Set.of(Capability.GEOMETRY),1,AbsencePolicy.REQUIRED,"variant-final/1",
                observation->new ModuleSpec.Detection(false,Set.of(),Map.of(),"Unexecuted test variant"),List.of("fixture")));
        var variantOptions=options(registry,Map.of("geolab:regional",
                new ScientificGenerationOptions.ModuleSelection(variantId.value(),Map.of())));
        check(new NaturalMetrePlanSource(variantOptions,registry).admissionFailures().stream()
                .anyMatch(reason->reason.contains("selected variant")&&reason.contains(variantId.value())),"native variant cannot be ignored");

        var changed=new ExtensionRegistry();var original=NaturalExtensionRegistry.registry();
        original.modules().values().forEach(changed::registerModule);
        var target=BuiltInModules.operatorId(Module.REGIONAL);var calls=new AtomicInteger();
        original.operators().values().forEach(operator->{
            if(!operator.id().equals(target))changed.registerOperator(operator);
            else changed.registerOperator(new ProcessOperator(target,"changed-native/2",operator.evaluationStage(),operator.requires(),
                    operator.reads(),operator.writes(),operator.after(),operator.halo(),operator.budget(),operator.capabilities(),context->{
                calls.incrementAndGet();throw new AssertionError("Modified native executor must not run");
            }));
        });
        var changedOptions=options(changed,Map.of("geolab:regional",ScientificGenerationOptions.ModuleSelection.defaults()));
        var rejected=new NaturalMetrePlanSource(changedOptions,changed).diagnose(SEED,new NaturalMetrePlanSource.RegionKey(0,0));
        check(rejected.reasons().stream().anyMatch(reason->reason.contains("modified/custom process")),"changed operator version cannot be treated as default");
        check(calls.get()==0,"modified registered native executor is not silently replaced by hardcoded compiler");
    }

    private static void disabledEvidence(){
        var options=NaturalExtensionRegistry.options(Map.of("geolab:peak_ridge",ScientificGenerationOptions.ModuleSelection.defaults()));
        var source=new NaturalMetrePlanSource(options);
        var filtered=source.enabledEvidence(List.of("MOUNTAIN: disabled by the saved generation options",
                "ANCIENT_ICE disabled by generation options","RELICT_TONGUE disabled by generation options",
                "PEAK_RIDGE: requires a successful complete native mountain dry context","unclassified physical input missing"));
        check(filtered.equals(List.of("PEAK_RIDGE: requires a successful complete native mountain dry context","unclassified physical input missing")),
                "disabled evidence filtered without hiding selected downstream dependency");
    }

    private static void slotUnknownIsolation(){
        var field=new NaturalTerrainField(SEED);var common=common(field,new StagedMetrePatch.Bounds(0,0,8,8));
        var dry=common.hostPatch(new StagedMetrePatch.Bounds(0,0,1,1),1);
        var material=SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone","host",1,1)));
        var good=new SpatialMetrePlanCompiler.Geometry("good","native",dry,null,material);
        var bad=new SpatialMetrePlanCompiler.Geometry("bad","native",dry,null,material);
        var mutable=new TreeMap<String,List<String>>();var reasons=new ArrayList<>(List.of("Unclosed local process"));mutable.put("bad",reasons);
        var classifier=new NaturalFinalGeometryClassifier(List.of(),mutable);reasons.clear();mutable.clear();
        check(classifier.observe(good,1).role()==SpatialMetrePlanCompiler.FinalRole.ORDINARY,"unrelated slot is not polluted by missing morphology");
        check(classifier.observe(bad,1).role()==SpatialMetrePlanCompiler.FinalRole.UNKNOWN,"same slot remains unknown after input-map mutation");
        check(new NaturalFinalGeometryClassifier(List.of("Global missing physical environment"),Map.of()).observe(good,1).role()
                ==SpatialMetrePlanCompiler.FinalRole.UNKNOWN,"truly global missing evidence still blocks every slot");
    }

    private static void nativeSlotWitnesses(){
        var options=NaturalExtensionRegistry.defaults();var source=new NaturalMetrePlanSource(options);
        var field=new NaturalTerrainField(SEED);var bounds=new StagedMetrePatch.Bounds(-32,-32,64,64);var common=common(field,bounds);
        String slot=NaturalMetrePlanSource.accountingSlotId(new NaturalMetrePlanSource.RegionKey(0,0),0,0);
        long started=System.nanoTime();var diagnostic=source.diagnoseSlot(SEED,slot,common,field,bounds);
        check(diagnostic.mountain()!=null&&diagnostic.solid()!=null&&diagnostic.wet()!=null,"real bounded native assemblers all return diagnostic output");
        check(diagnostic.moduleCounts().get(Module.REGIONAL).equals(new NaturalMetrePlanSource.ModuleCount(1,1)),"real regional host evaluation counted");
        check(diagnostic.moduleCounts().get(Module.MOUNTAIN).evaluations()==1,"mountain native proposal path executed");
        check(diagnostic.moduleCounts().get(Module.LAKES).evaluations()==1&&diagnostic.moduleCounts().get(Module.FLUVIAL).evaluations()==1,
                "wet native module proposal paths executed");
        var solid=diagnostic.solid();var finalGeometry=diagnostic.wet().selectedFinalGeometry();
        check(finalGeometry.materials().binds(finalGeometry.dry()),"wet final material witness binds actual dry geometry");
        check(finalGeometry.lineage().nodes().containsAll(solid.eventLineage().orElseThrow().nodes()),"wet candidate retains full solid event history");
        if(diagnostic.wet().fluvialFlow().isEmpty()){
            check(finalGeometry.dry()==solid.dry()&&finalGeometry.materials()==solid.materials(),"no-flow wet path retains exact solid geometry/material objects");
            check(diagnostic.wet().additionalSources().isEmpty(),"wet fallback does not fabricate material sources");
        }
        check(diagnostic.unresolved().stream().noneMatch(reason->reason.contains("disabled by")),"disabled native evidence is not a physical blocker");
        check(!diagnostic.unresolved().isEmpty(),"bounded default output is not misrepresented as complete closure");
        var classifier=new NaturalFinalGeometryClassifier(List.of(),Map.of(slot,diagnostic.unresolved()));
        check(classifier.observe(finalGeometry,4096).role()==SpatialMetrePlanCompiler.FinalRole.UNKNOWN,"real default candidate still refuses unsupported physical completeness");
        var repeat=source.diagnoseSlot(SEED,slot,common,field,bounds);
        check(repeat.moduleCounts().equals(diagnostic.moduleCounts())&&repeat.unresolved().equals(diagnostic.unresolved()),"native result counts/reasons repeat independently of call order");
        check(repeat.wet().selectedFinalGeometry().dry().witness().patchFingerprint().equals(finalGeometry.dry().witness().patchFingerprint()),
                "bounded native final columns repeat deterministically");
        System.out.println("NATURAL_NATIVE_SLOT seed="+SEED+" columns=4096 elapsed_ms="+(System.nanoTime()-started)/1_000_000
                +" counts="+new TreeMap<>(diagnostic.moduleCounts())+" first_rejection="+diagnostic.reasons().stream().findFirst().orElse("none")
                +" unresolved="+diagnostic.unresolved());
    }

    private static void exactFiniteSupport(){
        var field=new NaturalTerrainField(7);var discovered=nativeCatchment(field);
        var parent=new MetreCatchmentCompiler.MaskedParent("integration-native-basin",field.fingerprint(),discovered,"integration-native-outlet",
                new MetreValleyNetwork.Settings(-1500,4000,.02,.5,10000,1000000));
        var compiled=MetreCatchmentCompiler.compile(parent,(x,z)->new MetreCatchmentCompiler.Conditions(.5,.6,0),
                new MetreCatchmentCompiler.Settings(2,1e-9,1e-7,10000,10000));
        var support=NaturalMetrePlanSource.finiteProcessSupport(compiled,field,"integration-native-owner");
        check(support.closureStatus()==ProcessSupport.ClosureStatus.DISCRETE_EXACT,"plan wrapper binds actual finite native discovery");
        check(support.network()==compiled.network()&&support.checkedBoundaryColumns()==compiled.boundary().size(),"plan wrapper preserves actual network/boundary evidence");
        check(!support.authorizesWaterBudget()&&support.hydrologicMask().isEmpty(),"finite wrapper never invents water authority");
        check(support.ownerId().equals("integration-native-owner")&&support.basinId().equals(parent.id()),"finite accounting owner is not confused with basin ID");
        var outside=support.ports().getFirst().outside();
        check(support.height(field,outside.x(),outside.z())==field.height(outside.x(),outside.z()),"finite diagnostic does not cut outside port");
        System.out.println("NATURAL_PLAN_FINITE_SUPPORT cells="+support.physicalInfluenceMask().size()+" closure="+support.closureStatus()+" water_authority=false");
    }

    private static void fullRegionDiagnosis(){
        long started=System.nanoTime();var diagnostic=new NaturalMetrePlanSource().diagnose(SEED,new NaturalMetrePlanSource.RegionKey(0,0));
        check(diagnostic.status()==ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,"default actual full region cannot bypass physical unknown");
        check(diagnostic.moduleCounts().get(Module.REGIONAL).evaluations()==1,"one shared regional source replaces ten independent local host paths");
        check(diagnostic.frozen()==null&&diagnostic.candidates().isEmpty(),"unknown shared physical boundary produces no ordinary native fallback");
        check(diagnostic.processSupports().isEmpty(),"no old finite per-slot search is used as shared physical closure");
        check(diagnostic.reasons().stream().anyMatch(reason->reason.startsWith("SHARED_PARENT_UNKNOWN:")),
                "actual shared parent reports absent whole-history boundary evidence");
        check(diagnostic.extensionRecipes().size()==1&&diagnostic.extensionRecipes().getFirst().startsWith("shared-parent/"),
                "one frozen shared planning identity covers the complete accounting partition");
        check(diagnostic.reasons().stream().noneMatch(reason->reason.contains("selected custom recipe")||reason.contains("modified/custom process")),
                "full-region failure comes from actual shared boundary planning, not default admission guard");
        System.out.println("NATURAL_ALL_ENABLED_DIAG seed="+SEED+" region=0,0 status="+diagnostic.status()+" elapsed_ms="+(System.nanoTime()-started)/1_000_000
                +" candidates="+diagnostic.candidates().size()+" finite_supports="+diagnostic.processSupports().size()+" counts="+new TreeMap<>(diagnostic.moduleCounts()));
        diagnostic.reasons().forEach(reason->System.out.println("NATURAL_ALL_ENABLED_REASON "+reason));
    }

    private static MetreCatchmentDiscovery.Discovered nativeCatchment(NaturalTerrainField field){
        int peakX=0,peakZ=0;double peak=field.height(0,0);
        for(int z=-16384;z<=16384;z+=2048)for(int x=-16384;x<=16384;x+=2048){
            double height=field.height(x,z);if(height>peak){peakX=x;peakZ=z;peak=height;}
        }
        for(int step=1024;step>=1;step/=2)for(int moves=0;moves<64;moves++){
            int nextX=peakX,nextZ=peakZ;
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                int x=peakX+dx*step,z=peakZ+dz*step;double height=field.height(x,z);
                if(height>peak){nextX=x;nextZ=z;peak=height;}
            }
            if(nextX==peakX&&nextZ==peakZ)break;peakX=nextX;peakZ=nextZ;
        }
        return MetreCatchmentDiscovery.discoverTopographic(new MetreCatchmentDiscovery.Search(peakX-16,peakZ-16,33,33),
                (x,z)->MetreCatchmentDiscovery.Sample.dry(field.height(x,z),0),new MetreCatchmentDiscovery.TopographicSettings(1225,1000000,2));
    }

    private static MetreRegionalEnvironment common(NaturalTerrainField field,StagedMetrePatch.Bounds bounds){
        int width=(bounds.width()+31)/16+1,depth=(bounds.depth()+31)/16+1;
        var grid=new MetreRegionalEnvironment.Grid(bounds.minX()-16,bounds.minZ()-16,width,depth,16);
        var controls=new ArrayList<MetreRegionalEnvironment.Control>();
        for(int z=0;z<depth;z++)for(int x=0;x<width;x++)controls.add(field.at(grid.minX()+x*16.0,grid.minZ()+z*16.0));
        return MetreRegionalEnvironment.freezeContinuous(field.seed(),"bounded-natural-native-test",field.fingerprint(),
                MetreRegionalEnvironment.Reference.scientific(),grid,controls,Math.multiplyExact(width,depth),field);
    }

    private static ScientificGenerationOptions options(ExtensionRegistry registry,Map<String,ScientificGenerationOptions.ModuleSelection> selected){
        var ids=new TreeSet<Id>();var variants=new TreeMap<Id,Id>();
        selected.forEach((id,value)->{var key=new Id(id);ids.add(key);if(value.variantId()!=null)variants.put(key,new Id(value.variantId()));});
        return ScientificGenerationOptions.natural(selected,registry.definitionSignature(ids,variants));
    }

    private static void addCustom(ExtensionRegistry registry,String name,Set<Capability> capabilities,AtomicInteger calls){
        var id=new Id(name);var operatorId=new Id(name+"/process");
        registry.registerModule(new ModuleSpec<>(id,"custom/1",1,"test native bridge gap",Set.of(),Set.of(),
                new ParameterSchema<>(1,BuiltInModules.NoParameters.class,Map.of(),"none/1",input->new BuiltInModules.NoParameters(),parameters->true),
                List.of(),List.of(operatorId),capabilities,AbsencePolicy.REQUIRED,"custom/1",
                observation->new ModuleSpec.Detection(false,Set.of(),Map.of(),"Refused unbridged test process"),List.of("fixture")));
        registry.registerOperator(new ProcessOperator(operatorId,"custom/1",9,List.of(),Set.of(StateKey.GEOMETRY),Set.of(StateKey.GEOMETRY),
                Set.of(),0,new WorkBudget(100,100),capabilities,context->{calls.incrementAndGet();throw new AssertionError("Unbridged custom executor must not run");}));
    }

    private static void check(boolean condition,String detail){checks++;if(!condition)throw new AssertionError(detail);}
    private static void rejects(Runnable action,String detail){
        checks++;try{action.run();throw new AssertionError(detail);}catch(IllegalArgumentException|IllegalStateException expected){}
    }
}
