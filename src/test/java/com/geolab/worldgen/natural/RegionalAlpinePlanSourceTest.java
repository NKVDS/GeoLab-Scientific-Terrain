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
        // process searches. --native additionally executes all current modules.
        var options = args.length > 0 && args[0].equals("--native") ? defaults : NaturalExtensionRegistry.regionalAlpineOptions(Map.of());
        var source = new RegionalAlpinePlanSource(options);
        var diagnostics = source.diagnose(seed,new NaturalMetrePlanSource.RegionKey(0,0));
        require(source.prepare(seed) == diagnostics.prepared(), "repeat preparation reuses the exact immutable regional snapshot");
        require(diagnostics.selectedAudits().size() == 10, "complete regional plan denominator");
        require(diagnostics.selectedAudits().values().stream().allMatch(RegionalTerrainValidator.Audit::accepted), "every selected plan admitted");
        var prepared = diagnostics.prepared(); var compiled = prepared.frozen().compile(prepared.candidates());
        require(compiled.result().status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL, "regional route can publish without global history");
        require(compiled.result().targetStatus() != ExhibitSelection.TargetStatus.TARGET_REACHED, "no invented rare feature to meet quota");
        var nativeColumns = com.geolab.worldgen.metre.NativeMetreColumnSource.bind(compiled.world(),
                compiled.contract(), compiled.provider(), compiled.bindings());
        for (var candidate : prepared.candidates()) {
            var b = candidate.dry().bounds(); int x = b.minX()+b.width()/2,z=b.minZ()+b.depth()/2;
            require(nativeColumns.column(x,z).solidTopY() == (int)Math.floor(candidate.materials().finalSurfaceY(candidate.dry(),x,z)), "approved native column matches exact final geometry");
        }
        System.out.println("RegionalAlpinePlanSourceTest plans="+diagnostics.composition().plans()+" composition="+diagnostics.composition()
                +" selection="+compiled.result().status()+" target="+compiled.result().targetStatus()+" global_history_required=false gameplay=false");
        if (args.length > 0) {
            int changed = 0;
            for (var candidate : prepared.candidates()) {
                var measured = NaturalLandformWitness.capture("diagnostic-only",candidate.dry(),candidate.water(),candidate.materials(),candidate.lineage());
                if (measured.changedColumns() > 0 || measured.wetColumns() > 0) changed++;
                System.out.println("SELECTED "+candidate.slotId()+" alternative="+candidate.alternativeId()+" changed="+measured.changedColumns()
                        +" deposited="+measured.depositedColumns()+" wet="+measured.wetColumns()+" dam="+diagnostics.selectedAudits().get(candidate.slotId()).damType());
            }
            require(changed > 0,"fixed-seed native gate must admit a measured feature, not pass by retaining only background");
            diagnostics.withheld().forEach(System.out::println);
        }
    }
    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
}
