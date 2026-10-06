package com.geolab.worldgen.geology;

import com.geolab.worldgen.*;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.metre.*;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import java.util.*;

/** Complete physical-domain route with final scientific materials and water receipts.
 * Model/approved-column evidence only; no fluid/gameplay claim. */
public final class RegionalGeologicalCouplingTest {
    private static int checks;
    private static void check(boolean condition,String why){checks++;if(!condition)throw new AssertionError(why);}
    public static void main(String[] args){
        System.setProperty("geolab.materialsPlanningDiagnostics","true");
        var modules=new TreeMap<String,ScientificGenerationOptions.ModuleSelection>();
        for(var m:List.of(ScientificGenerationOptions.Module.ANCIENT_ICE,ScientificGenerationOptions.Module.DEBRIS,ScientificGenerationOptions.Module.LAKES,ScientificGenerationOptions.Module.FLUVIAL))
            modules.put(ScientificGenerationOptions.moduleId(m),ScientificGenerationOptions.ModuleSelection.defaults());
        var registry=NaturalExtensionRegistry.regionalAlpineOptions(modules);
        var options=ScientificGenerationOptions.regionalAlpineMaterials(modules,registry.definitionsFingerprint());
        var diagnostic=new RegionalLakePlanSource(options).diagnose(73,new NaturalMetrePlanSource.RegionKey(0,0));
        for(var reason:diagnostic.withheld())System.out.println("COUPLING_DIAGNOSTIC "+reason);
        var prepared=diagnostic.prepared();var compiled=prepared.frozen().compile(prepared.candidates());
        check(compiled.result().status()==ExhibitSelection.Status.FEASIBLE_FOR_POOL,"Full material route rejected");
        var source=NativeMetreColumnSource.bind(compiled.world(),compiled.contract(),compiled.provider(),compiled.bindings());
        int deposits=0,wet=0;
        for(var g:prepared.candidates()){
            check(g.materials().geology().isPresent(),"Geology dropped by optional process");
            for(var d:g.materials().deposits()){deposits++;check(!d.sedimentEvidence().isEmpty(),"Deposit has no physical provenance");}
            if(g.water()!=null){
                g.water().requireMaterials(g.materials());
                if(!g.water().parents().isEmpty()){
                    wet++;var receiver=RegionalLakeClosure.receiver(g.water());var receipt=GeologicalHydraulics.floor(g.water(),receiver);
                    check(receipt.paths()>0&&receipt.conductance()>=0&&receipt.materialFingerprint().equals(g.materials().fingerprint()),"Final 3D floor path not bound");
                }
            }
            var b=g.dry().bounds();var column=source.column(b.minX()+b.width()/2,b.minZ()+b.depth()/2);
            check(!column.rocks().isEmpty(),"Approved geology lost");
        }
        check(deposits>0,"No scientific source/deposit case executes");
        check(wet>0,"No final geological lake executes");
        System.out.println("REGIONAL_GEOLOGICAL_COUPLING_OK checks="+checks+" plans="+prepared.candidates().size()+" deposits="+deposits+" lakes="+wet+" actual_game=false");
        for(var reason:diagnostic.withheld())if(reason.contains("/lake:")||reason.contains("/solid:"))System.out.println("COUPLING_WITHHELD "+reason);
    }
}
