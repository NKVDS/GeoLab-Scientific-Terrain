package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificGenerationOptions.Module;
import com.geolab.worldgen.SeededV4SolidAssembler;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.extension.*;
import com.geolab.worldgen.extension.ExtensionTypes.*;
import com.geolab.worldgen.metre.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Pure-model evidence only; this does not exercise Minecraft publication. */
public final class NaturalTerrainModelTest {
    private static int checks;
    public static void main(String[] args) {
        fieldAndAddressing();
        globalHostContinuity();
        strictFinalClassification();
        actualCustomCutAndAdmission();
        actualAdapterRandomIsolation();
        allEnabledUnknown();
        System.out.println("NATURAL_TERRAIN_MODEL_TEST_OK checks="+checks);
    }

    private static void fieldAndAddressing() {
        for(long seed:new long[]{0,7,-932_019}) {
            var field=new NaturalTerrainField(seed);
            var again=new NaturalTerrainField(seed);
            double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
            for(int z=-12_000;z<=12_000;z+=389)for(int x=-10_000;x<=10_000;x+=397) {
                double height=field.height(x,z);min=Math.min(min,height);max=Math.max(max,height);
                check(Math.abs(field.residual(x,z))<=1.500000000001,"bounded residual");
                check(Double.compare(height,again.height(x,z))==0,"seed/global coordinates deterministic");
                check(Math.abs(height-field.height(x+1,z))<4,"continuous one-metre field");
            }
            check(max-min>800,"macro relief is not created by residual noise");
            var key=new NaturalTerrainField.SiteKey(-3,2);
            check(field.site(key).equals(again.site(key)),"absolute seed/site fields deterministic");
            check(!field.site(key).equals(field.site(new NaturalTerrainField.SiteKey(-2,2))),"neighbour sites have independent heights/conditions");
            check(!field.site(key).equals(new NaturalTerrainField(seed+1).site(key)),"seed changes actual local site values");
            check(Math.abs(field.site(key).x()-key.x()*NaturalTerrainField.SITE_SPACING_METRES)<=NaturalTerrainField.SITE_SPACING_METRES*.1,
                    "jitter remains inside noncrossing cell bound");
            check(min>=-1024+NaturalTerrainField.MINIMUM_ALTITUDE_METRES-1.5&&max<=-1024+NaturalTerrainField.MAXIMUM_ALTITUDE_METRES+1.5,
                    "convex host and residual stay inside declared envelope without clipping");
            var flat=new NaturalTerrainField(seed,false);
            check(flat.height(-1_000_000,991_881)==-324,"REGIONAL disabled is flat");
            check(!field.fingerprint().equals(flat.fingerprint()),"REGIONAL selection binds field identity");
        }
        check(NaturalMetrePlanSource.regionAt(-1024,-512).equals(new NaturalMetrePlanSource.RegionKey(0,0)),"legacy zero origin");
        check(NaturalMetrePlanSource.regionAt(-1025,-513).equals(new NaturalMetrePlanSource.RegionKey(-1,-1)),"negative floor division");
        check(NaturalMetrePlanSource.regionAt(1024,512).equals(new NaturalMetrePlanSource.RegionKey(1,1)),"exclusive upper edge");
        check(NaturalMetrePlanSource.support(new NaturalMetrePlanSource.RegionKey(-1,-1))
                .equals(new StagedMetrePatch.Bounds(-3072,-1536,2048,1024)),"region address ABI remains stable");
        check(!NaturalDigests.digest("ab","c").equals(NaturalDigests.digest("a","bc")),"length-prefixed identity");
    }

    private static void globalHostContinuity() {
        var field=new NaturalTerrainField(7);
        double left=field.height(-342,-252),right=field.height(-341,-252);
        check(Math.abs(left-right)<4,"reported adjacent boundary has no rectangular jump");
        var options=NaturalExtensionRegistry.options(Map.of("geolab:regional",ScientificGenerationOptions.ModuleSelection.defaults()));
        var source=new NaturalMetrePlanSource(options);
        var a=source.hostDiagnostics(7,new NaturalMetrePlanSource.RegionKey(0,0));
        var b=source.hostDiagnostics(7,new NaturalMetrePlanSource.RegionKey(1,0));
        check(a.field().fingerprint().equals(b.field().fingerprint()),"region must not enter host identity");
        for(double x:new double[]{-4096,0,1024,4096})for(double z:new double[]{-512,-252,0,512}) {
            check(a.field().height(x,z)==b.field().height(x,z),"adjacent diagnostic regions share exact global samples");
            check(a.field().gradient(x,z).equals(b.field().gradient(x,z)),"adjacent diagnostic regions share exact gradients");
            var gradient=field.gradient(x,z);double epsilon=.001;
            double gx=(field.height(x+epsilon,z)-field.height(x-epsilon,z))/(2*epsilon);
            double gz=(field.height(x,z+epsilon)-field.height(x,z-epsilon))/(2*epsilon);
            check(Math.abs(gradient.x()-gx)<1e-7&&Math.abs(gradient.z()-gz)<1e-7,"analytic C2 gradient matches final reconstructed host");
            check(Math.abs(field.gradient(x-epsilon,z).x()-field.gradient(x+epsilon,z).x())<.0001,"gradient continuous across site/region edge");
        }
        check(a.status()==ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,"host diagnostics do not claim process publication");
        check(a.limitation().startsWith("GEOMETRY_ONLY:"),"diagnostic capability named explicitly");
        rejects(()->ProcessSupport.freeze(field),"uncertified sparse-site graph cannot freeze a basin process");
    }

    private static void strictFinalClassification() {
        var field=new NaturalTerrainField(23);
        var common=common(field);
        var slots=new ArrayList<SpatialMetrePlanCompiler.Slot>();
        var candidates=new ArrayList<SpatialMetrePlanCompiler.Geometry>();
        for(int i=0;i<5;i++) {
            var bounds=new StagedMetrePatch.Bounds(i*2,0,2,1);
            var dry=common.stageContinuousProcess((x,z)->new StagedMetrePatch.DryColumn(field.height(x,z),
                    field.height(x,z)-(x%2==0?10:610)),"synthetic-large-relief/"+i,bounds,2,MetreGenerationEvents.Stage.FINAL_DRY);
            var materials=SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("stone","observed-substrate",2,2)));
            var geometry=new SpatialMetrePlanCompiler.Geometry("slot-"+i,"ordinary",dry,null,materials);
            check(new NaturalFinalGeometryClassifier(List.of()).observe(geometry,2).role()==SpatialMetrePlanCompiler.FinalRole.ORDINARY,
                    "large generic relief cannot classify a special landform");
            check(new NaturalFinalGeometryClassifier(List.of("Unavailable morphology")).observe(geometry,2).role()==SpatialMetrePlanCompiler.FinalRole.UNKNOWN,
                    "missing morphology is UNKNOWN, not ordinary");
            check(new NaturalFinalGeometryClassifier(List.of()).observe(geometry,1).role()==SpatialMetrePlanCompiler.FinalRole.UNKNOWN,
                    "incomplete survey is UNKNOWN");
            slots.add(new SpatialMetrePlanCompiler.Slot(geometry.slotId(),bounds));candidates.add(geometry);
        }
        var parent=new SpatialMetrePlanCompiler.Parent("synthetic-native-domain",new StagedMetrePatch.Bounds(0,0,10,1),"context","no credited water",slots);
        var frozen=SpatialMetrePlanCompiler.freezeNaturalValidated(common,20_000,"independent-observation",
                new SpatialMetrePlanCompiler.Criteria(20,32),List.of(parent),List.of(),new NaturalFinalGeometryClassifier(List.of()),NaturalMetrePlanSource.MODEL_ID);
        check(frozen.world().algorithmVersion().equals(NaturalMetrePlanSource.MODEL_ID),"opt-in model identity binds recipe");
        check(frozen.compile(candidates).result().status()!=ExhibitSelection.Status.FEASIBLE_FOR_POOL,"all ordinary pool cannot evade exact 3:2 quota");
        var unknown=SpatialMetrePlanCompiler.freezeNaturalValidated(common,20_000,"independent-observation",
                new SpatialMetrePlanCompiler.Criteria(20,32),List.of(parent),List.of(),new NaturalFinalGeometryClassifier(List.of("missing canonical focus")));
        rejects(()->unknown.compile(candidates),"UNKNOWN final evidence blocks compilation");
    }

    private static void actualCustomCutAndAdmission() {
        var registry=NaturalExtensionRegistry.registry();
        var calls=new AtomicInteger();
        addCut(registry,"test:cut",Set.of(Capability.GEOMETRY),calls);
        var options=options(registry,Map.of("geolab:regional",ScientificGenerationOptions.ModuleSelection.defaults(),
                "test:cut",ScientificGenerationOptions.ModuleSelection.defaults()));
        var source=new NaturalMetrePlanSource(options,registry);
        var field=new NaturalTerrainField(31);var common=common(field);
        var bounds=new StagedMetrePatch.Bounds(0,0,8,8);var host=common.hostPatch(bounds,64);
        var solid=SeededV4SolidAssembler.assembleEligible(common,host,options,31,SeededV4SolidAssembler.SolidModule.SUBSTRATE);
        var extended=source.extend(31,field,common,host,host,solid,"test/small-accounting",64);
        check(calls.get()==1,"custom process executes once");
        check(extended.dry().stagedHeight(3,4)==host.stagedHeight(3,4)-7,"custom column delta reaches actual final native geometry");
        check(extended.dry().stagedHeight(2,4)==host.stagedHeight(2,4),"untouched column remains exact native host");
        check(extended.materials().binds(extended.dry()),"final native material witness binds custom dry");
        check(extended.unresolved().isEmpty(),"height-only effect needs no invented stock bridge");
        check(extended.dry().lineage().orElseThrow().contains(MetreGenerationEvents.Stage.FINAL_DRY),"actual effect precedes final dry lineage");
        var invalid=ScientificGenerationOptions.natural(options.naturalSelections(),"0".repeat(64));
        rejects(()->new NaturalMetrePlanSource(invalid,registry),"changed saved definitions refused");

        var unavailableRegistry=NaturalExtensionRegistry.registry();var unavailableCalls=new AtomicInteger();
        addCut(unavailableRegistry,"test:unrealized-material",Set.of(Capability.MATERIAL),unavailableCalls);
        var unavailableOptions=options(unavailableRegistry,Map.of("test:unrealized-material",ScientificGenerationOptions.ModuleSelection.defaults()));
        var refused=new NaturalMetrePlanSource(unavailableOptions,unavailableRegistry).diagnose(31,new NaturalMetrePlanSource.RegionKey(0,0));
        check(refused.status()==ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,"missing realization consumer refuses admission");
        check(refused.frozen()==null&&refused.candidates().isEmpty(),"rejected admission creates no candidate or recipe");
        check(unavailableCalls.get()==0,"unsupported capability rejected before process mutation");
    }

    private static void actualAdapterRandomIsolation() {
        var registry=NaturalExtensionRegistry.registry();
        var observedBits=new AtomicLong();
        addRandomCut(registry,"test:independent-cut",8,3,4,observedBits);
        var initial=options(registry,Map.of("geolab:regional",ScientificGenerationOptions.ModuleSelection.defaults(),
                "test:independent-cut",ScientificGenerationOptions.ModuleSelection.defaults()));
        var field=new NaturalTerrainField(440088799599254137L);var common=common(field);
        var bounds=new StagedMetrePatch.Bounds(0,0,8,8);var host=common.hostPatch(bounds,64);
        var region=new NaturalMetrePlanSource.RegionKey(-1,2);
        String slot=NaturalMetrePlanSource.accountingSlotId(region,1,3);
        var firstSolid=SeededV4SolidAssembler.assembleEligible(common,host,initial,field.seed(),SeededV4SolidAssembler.SolidModule.SUBSTRATE);
        var first=new NaturalMetrePlanSource(initial,registry).extend(field.seed(),field,common,host,host,firstSolid,slot,64);
        long firstBits=observedBits.get();

        addRandomCut(registry,"test:unrelated-cut",9,6,6,new AtomicLong());
        var selected=new TreeMap<>(initial.naturalSelections());
        selected.put("test:unrelated-cut",ScientificGenerationOptions.ModuleSelection.defaults());
        var expanded=options(registry,selected);
        check(!initial.fingerprint().equals(expanded.fingerprint()),"unrelated extension changes complete saved recipe identity");
        var secondSolid=SeededV4SolidAssembler.assembleEligible(common,host,expanded,field.seed(),SeededV4SolidAssembler.SolidModule.SUBSTRATE);
        var second=new NaturalMetrePlanSource(expanded,registry).extend(field.seed(),field,common,host,host,secondSolid,slot,64);
        check(firstBits==observedBits.get(),"actual natural adapter preserves independent keyed draw after unrelated registration/selection");
        check(first.dry().stagedHeight(3,4)==second.dry().stagedHeight(3,4),"independent final native column survives unrelated effect");
        check(first.dry().stagedHeight(6,6)!=second.dry().stagedHeight(6,6),"new module still changes its own physical column");
        check(!first.signature().equals(second.signature()),"full compiled signatures remain isolated");
        check(!slot.equals(NaturalMetrePlanSource.accountingSlotId(region,1,4)),"different stable slots have distinct identities");
        check(!slot.equals(NaturalMetrePlanSource.accountingSlotId(new NaturalMetrePlanSource.RegionKey(0,2),1,3)),"different parent regions have distinct identities");
        rejects(()->NaturalMetrePlanSource.accountingSlotId(region,2,0),"unplanned slots cannot change addressing");
    }

    private static void allEnabledUnknown() {
        var options=NaturalExtensionRegistry.defaults();
        check(options.enabled().size()==Module.values().length,"default truly selects all eight modules");
        var source=new NaturalMetrePlanSource(options);
        check(source.admissionFailures().isEmpty(),"default native modules reach their real compilers");
        var diagnostic=source.diagnose(11,new NaturalMetrePlanSource.RegionKey(0,0));
        check(diagnostic.status()==ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,"all-enabled cannot claim FEASIBLE without native producers");
        check(!diagnostic.moduleCounts().isEmpty(),"actual native execution counts survive final refusal");
        check(diagnostic.reasons().stream().anyMatch(reason->reason.contains("PEAK_RIDGE:")),"peak implementation gap explicit");
        check(diagnostic.reasons().stream().anyMatch(reason->reason.contains("FLUVIAL:")),"fluvial implementation gap explicit");
        if(diagnostic.frozen()!=null)rejects(()->diagnostic.frozen().compile(diagnostic.candidates()),"retained diagnostics cannot publish UNKNOWN");
    }

    private static MetreRegionalEnvironment common(NaturalTerrainField field) {
        var grid=new MetreRegionalEnvironment.Grid(-16,-16,4,4,16);
        var controls=new ArrayList<MetreRegionalEnvironment.Control>();
        for(int z=0;z<4;z++)for(int x=0;x<4;x++)controls.add(field.at(grid.minX()+x*16.0,grid.minZ()+z*16.0));
        return MetreRegionalEnvironment.freezeContinuous(field.seed(),"pure-test",field.fingerprint(),
                MetreRegionalEnvironment.Reference.scientific(),grid,controls,256,field);
    }

    private static ScientificGenerationOptions options(ExtensionRegistry registry,Map<String,ScientificGenerationOptions.ModuleSelection> selected) {
        var ids=new java.util.TreeSet<Id>();var variants=new TreeMap<Id,Id>();
        selected.forEach((id,value)->{var key=new Id(id);ids.add(key);if(value.variantId()!=null)variants.put(key,new Id(value.variantId()));});
        return ScientificGenerationOptions.natural(selected,registry.definitionSignature(ids,variants));
    }
    private static void addCut(ExtensionRegistry registry,String name,Set<Capability> capabilities,AtomicInteger calls) {
        var id=new Id(name);var operatorId=new Id(name+"/cut");
        registry.registerModule(new ModuleSpec<>(id,"1",1,"actual cut",Set.of(),Set.of(),
                new ParameterSchema<>(1,BuiltInModules.NoParameters.class,Map.of(),"none/1",input->new BuiltInModules.NoParameters(),parameters->true),
                List.of(),List.of(operatorId),capabilities,AbsencePolicy.REQUIRED,"cut-final/1",
                observation->new ModuleSpec.Detection(!observation.effects().isEmpty(),Set.of(),Map.of(),"Actual cut effect observed; no morphology labels claimed"),List.of("pure test")));
        registry.registerOperator(new ProcessOperator(operatorId,"1",8,List.of(),Set.of(StateKey.GEOMETRY),
                Set.of(StateKey.GEOMETRY,StateKey.BASIN,StateKey.HYDROLOGY),Set.of(),0,new WorkBudget(1_048_576,1_048_576),capabilities,context->{
            calls.incrementAndGet();context.consumeWork(1);
            var cell=new Cell(context.support().minX()+3,context.support().minZ()+4);
            return new EffectBundle(List.of(new EffectBundle.ColumnDelta(cell,-7,0,List.of())),List.of(),List.of(),Map.of(),Map.of(),Set.of(),
                    context.support(),context.epoch(),context.provenance(),Set.of(StateKey.BASIN,StateKey.HYDROLOGY));
        }));
    }
    private static void addRandomCut(ExtensionRegistry registry,String name,int stage,int x,int z,AtomicLong bits) {
        var id=new Id(name);var operatorId=new Id(name+"/cut");
        registry.registerModule(new ModuleSpec<>(id,"1",1,"keyed cut fixture",Set.of(),Set.of(),
                new ParameterSchema<>(1,BuiltInModules.NoParameters.class,Map.of(),"none/1",input->new BuiltInModules.NoParameters(),parameters->true),
                List.of(),List.of(operatorId),Set.of(Capability.GEOMETRY),AbsencePolicy.REQUIRED,"cut-final/1",
                observation->new ModuleSpec.Detection(!observation.effects().isEmpty(),Set.of(),Map.of(),"Actual cut only; not a landform classification"),List.of("random isolation fixture")));
        registry.registerOperator(new ProcessOperator(operatorId,"1",stage,List.of(),Set.of(StateKey.GEOMETRY),
                Set.of(StateKey.GEOMETRY,StateKey.BASIN,StateKey.HYDROLOGY),Set.of(),0,new WorkBudget(1_048_576,1_048_576),Set.of(Capability.GEOMETRY),context->{
            bits.set(context.random().bits("erosionDepth",0));
            var cell=new Cell(context.support().minX()+x,context.support().minZ()+z);
            double cut=-(1+context.random().unit("erosionDepth",0));
            return new EffectBundle(List.of(new EffectBundle.ColumnDelta(cell,cut,0,List.of())),List.of(),List.of(),Map.of(),Map.of(),Set.of(),
                    context.support(),context.epoch(),context.provenance(),Set.of(StateKey.BASIN,StateKey.HYDROLOGY));
        }));
    }
    private static void check(boolean value,String message) {checks++;if(!value)throw new AssertionError(message);}
    private static void rejects(Runnable action,String message) {checks++;try{action.run();throw new AssertionError(message);}catch(IllegalArgumentException|IllegalStateException expected){}}
}
