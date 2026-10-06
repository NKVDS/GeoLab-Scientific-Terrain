package com.geolab.worldgen.geology;

import com.geolab.worldgen.*;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.metre.*;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import java.util.*;

/** Full regional route and approved columns. No Minecraft chunk or playtest claim. */
public final class RegionalGeologicalPublicationTest {
    public static void main(String[] args){
        var old=NaturalExtensionRegistry.regionalAlpineOptions(Map.of());
        var options=ScientificGenerationOptions.regionalAlpineMaterials(old.naturalSelections(),old.definitionsFingerprint());
        require(ScientificGenerationOptions.fromProfile(options.profile()).equals(options),"new saved identity roundtrip");
        require(!old.fingerprint().equals(options.fingerprint())&&!old.isRegionalAlpineMaterials(),"old identity unchanged");
        long seed=73;var source=new RegionalAlpinePlanSource(options);var p=source.prepare(seed);
        var compiled=p.frozen().compile(p.candidates());require(compiled.result().status()==ExhibitSelection.Status.FEASIBLE_FOR_POOL,"scoped geological route admitted");
        var nativeColumns=NativeMetreColumnSource.bind(compiled.world(),compiled.contract(),compiled.provider(),compiled.bindings());
        // Reconstruct the independent executed field including its pre-local exposure-year climate.
        var field=new GeologicalEnvironment(seed,null).geology().orElseThrow();long sampled=0;var kinds=new HashSet<GeologicalMaterial.Lithology>();
        for(var g:p.candidates()){
            var b=g.dry().bounds();
            for(int z=b.minZ();z<b.minZ()+b.depth();z+=31)for(int x=b.minX();x<b.minX()+b.width();x+=31){
                var c=nativeColumns.column(x,z);require(!c.rocks().isEmpty(),"actual approved geology exists");
                require(c.rocks().get(0).minY()==-2048&&c.rocks().get(c.rocks().size()-1).maxY()==c.substrateTopY(),"no shortened height");
                for(var r:c.rocks()){
                    require(r.material().equals(field.sample(x+.5,r.minY()+.5,z+.5)),"approved lower face geology");
                    require(r.material().equals(field.sample(x+.5,r.maxY()+.5,z+.5)),"approved upper face geology");kinds.add(r.material().lithology());
                }sampled++;
            }
        }
        require(kinds.size()>=2,"multiple sourced rock units");
        var exposure=field.exposure(100,100,2000);
        require(!exposure.inheritedExportKg().isEmpty()&&exposure.receiver().contains("not-spendable"),"actual pre/post removed units are inherited exports, not duplicate transport supply");
        require(field.sample(-.5,0,-.5).equals(new GeologicalEnvironment(seed,null).geology().orElseThrow().sample(-.5,0,-.5)),"negative province identities deterministic");
        System.out.println("REGIONAL_GEOLOGICAL_PUBLICATION_OK plans="+p.candidates().size()+" columns="+sampled+" lithologies="+kinds+" runtime=false");
    }
    private static void require(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}
