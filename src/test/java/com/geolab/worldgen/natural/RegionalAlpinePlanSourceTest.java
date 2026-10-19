package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import java.util.Map;

/** Real regional host -> independent admission -> approved native columns.
 * Pure Java evidence only, not a Minecraft chunk/JAR acceptance claim. */
public final class RegionalAlpinePlanSourceTest {
    public static void main(String[] args) {
        long seed = 440088799599254137L;
        var defaults = NaturalExtensionRegistry.regionalAlpineDefaults();
        require(ScientificGenerationOptions.fromProfile(defaults.profile()).equals(defaults), "regional profile roundtrip");
        var global = NaturalExtensionRegistry.defaults();
        require(!global.isRegionalAlpine() && !global.fingerprint().equals(defaults.fingerprint()), "global saved identity isolated");
        try { new NaturalMetrePlanSource(defaults); throw new AssertionError("regional identity entered global source"); }
        catch (IllegalArgumentException expected) { }
        // The fast gate exercises the full publication domain without optional
        // process searches. Additional modes exercise V2 with all modules,
        // rivers alone (lakes disabled), or every optional module disabled.
        String mode=args.length==0?"":args[0];
        var options=switch(mode) {
            case "--native" -> ScientificGenerationOptions.regionalAlpineWater(defaults.naturalSelections(),defaults.definitionsFingerprint());
            case "--river-only", "--v2-dry" -> {
                var selected=NaturalExtensionRegistry.options(mode.equals("--river-only")?Map.of("geolab:fluvial",ScientificGenerationOptions.ModuleSelection.defaults()):Map.of());
                yield ScientificGenerationOptions.regionalAlpineWater(selected.naturalSelections(),selected.definitionsFingerprint());
            }
            default -> NaturalExtensionRegistry.regionalAlpineOptions(Map.of());
        };
        var source = new RegionalAlpinePlanSource(options);
        var diagnostics = source.diagnose(seed,new NaturalMetrePlanSource.RegionKey(0,0));
        var report = java.util.Objects.requireNonNull(diagnostics.planningReport());
        require(report.recipe().activation().state(com.geolab.worldgen.contract.PlanningLayer.L7)
                == com.geolab.worldgen.contract.LayerAvailability.UNAVAILABLE, "regional graph makes no full-world claim");
        require(report.route().equals("regional-legacy-staged"), "legacy regional route uses the migrated staged executor");
        require(report.trace().stream().noneMatch(t -> t.kind() == com.geolab.worldgen.contract.PlanningWorkGraph.TraceKind.COMPONENT
                && t.id().equals("regional-plan")), "legacy route has no opaque regional-plan component");
        require(report.counts().activatedNodes() == 8 + options.enabled().size(), "only selected control facts plus required staged parents executed");
        require(report.counts().executedNodes() == report.counts().activatedNodes(), "admitted required regional work executes once");
        require(report.counts().checkedGates() == 4, "all required preflight and exact gates still execute");
        require(source.prepare(seed) == diagnostics.prepared(), "repeat preparation reuses the exact immutable regional snapshot");
        require(diagnostics.selectedAudits().size() == 10, "complete regional plan denominator");
        require(diagnostics.selectedAudits().values().stream().allMatch(RegionalTerrainValidator.Audit::accepted), "every selected plan admitted");
        var prepared = diagnostics.prepared(); var compiled = prepared.frozen().compile(prepared.candidates());
        require(prepared.contractRecipe().equals(report.recipe()), "resolved declaration travels with actual preparation");
        require(compiled.result().status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL, "regional route can publish without global history");
        require(compiled.result().targetStatus() != ExhibitSelection.TargetStatus.TARGET_REACHED, "no invented rare feature to meet quota");
        var contract = com.geolab.worldgen.ApprovedTerrainContract.fromRegionalCompilation(report.recipe(), prepared.frozen(),
                compiled, compiled.provider().plan().approvalFingerprint());
        require(contract.materializable(), "generic frozen shard is built from the actual approved compilation");
        require(contract.candidate().orElseThrow().facts().facts().values().stream().allMatch(fact -> fact.layer().number() <= 5),
                "scoped receipt references do not fabricate global layer evidence");
        var nativeColumns = com.geolab.worldgen.metre.NativeMetreColumnSource.bind(compiled.world(),
                compiled.contract(), compiled.provider(), compiled.bindings());
        for (var candidate : prepared.candidates()) {
            var b = candidate.dry().bounds(); int x = b.minX()+b.width()/2,z=b.minZ()+b.depth()/2;
            require(nativeColumns.column(x,z).solidTopY() == (int)Math.floor(candidate.materials().finalSurfaceY(candidate.dry(),x,z)), "approved native column matches exact final geometry");
        }
        System.out.println("RegionalAlpinePlanSourceTest plans="+diagnostics.composition().plans()+" composition="+diagnostics.composition()
                +" selection="+compiled.result().status()+" target="+compiled.result().targetStatus()+" activation="+report.counts()+" global_history_required=false gameplay=false");
        if (args.length > 0) {
            int changed = 0;long wet=0;
            for (var candidate : prepared.candidates()) {
                var measured = NaturalLandformWitness.capture("diagnostic-only",candidate.dry(),candidate.water(),candidate.materials(),candidate.lineage());
                if (measured.changedColumns() > 0 || measured.wetColumns() > 0) changed++;
                wet+=measured.wetColumns();
                System.out.println("SELECTED "+candidate.slotId()+" alternative="+candidate.alternativeId()+" changed="+measured.changedColumns()
                        +" deposited="+measured.depositedColumns()+" wet="+measured.wetColumns()+" dam="+diagnostics.selectedAudits().get(candidate.slotId()).damType());
            }
            if(mode.equals("--v2-dry"))require(changed==0&&wet==0&&prepared.candidates().stream().allMatch(c->c.water()==null),"disabled optional modules preserve the dry inherited topic without loading water");
            else {
                require(changed > 0,"fixed-seed native gate must admit a measured feature, not pass by retaining only background");
                if(options.isRegionalAlpineWater())require(wet>0,"V2 native gate must publish actual visible water, not only a numeric flow or host");
            }
            if(mode.equals("--river-only"))require(prepared.candidates().stream().allMatch(c->c.water()!=null&&c.water().parents().isEmpty()),"lakes disabled: all rivers publish without an invented lake");
            diagnostics.withheld().forEach(System.out::println);
        }
    }
    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
}
