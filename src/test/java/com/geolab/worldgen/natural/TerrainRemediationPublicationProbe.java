package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.metre.NativeMetreColumnSource;
import com.geolab.worldgen.metre.PlanningIntegerFieldMemo;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.google.gson.GsonBuilder;
import java.nio.file.*;
import java.util.*;
import jdk.jfr.Recording;

/** Complete pure publication receipt and sampled final relief, not a client test. */
public final class TerrainRemediationPublicationProbe {
    public static void main(String[] args) throws Exception {
        String run=args.length>0?args[0]:"candidate";
        if(!run.matches("[a-zA-Z0-9_-]{1,64}"))throw new IllegalArgumentException("Unsafe run name");
        var defaults=NaturalExtensionRegistry.defaults();
        var options=ScientificGenerationOptions.regionalAlpineRemediation(defaults.naturalSelections(),defaults.definitionsFingerprint());
        var result=new TreeMap<String,Object>();
        try(var recording=new Recording(jdk.jfr.Configuration.getConfiguration("profile"))) {
            recording.setMaxSize(128L*1024*1024);recording.start();long started=System.nanoTime();
            var d=new RegionalAlpinePlanSource(options).diagnose(73,new NaturalMetrePlanSource.RegionKey(0,0));
            long prepared=System.nanoTime();var p=d.prepared();var compiled=p.frozen().compile(p.candidates());
            if(compiled.result().status()!=ExhibitSelection.Status.FEASIBLE_FOR_POOL||d.selectedAudits().values().stream().anyMatch(a->!a.accepted()))
                throw new AssertionError("New final terrain failed scientific publication");
            var columns=NativeMetreColumnSource.bind(compiled.world(),compiled.contract(),compiled.provider(),compiled.bindings());
            var geometries=new TreeMap<String,Object>();
            for(var g:p.candidates()) {
                var b=g.dry().bounds();int min=Integer.MAX_VALUE,max=Integer.MIN_VALUE,wet=0,samples=0;
                for(int z=b.minZ();z<(long)b.minZ()+b.depth();z+=16)for(int x=b.minX();x<(long)b.minX()+b.width();x+=16) {
                    var c=columns.column(x,z);min=Math.min(min,c.solidTopY());max=Math.max(max,c.solidTopY());
                    if(c.waterFirstAirY().isPresent())wet++;samples++;
                }
                geometries.put(g.slotId(),Map.of("bounds",b,"dry_witness",g.dry().witness(),"material_fingerprint",g.materials().fingerprint(),
                        "water_witness",g.water()==null?"none":g.water().witness(),"sampled_final_relief_m",max-min,"samples",samples,"sampled_water_columns",wet));
            }
            result.put("profile",options.profile());result.put("world_fingerprint",compiled.world().fingerprint());
            result.put("selected_audits",new TreeMap<>(d.selectedAudits()));result.put("composition",d.composition());
            result.put("withheld",d.withheld());result.put("lake_closures",d.lakeClosures());result.put("geometries",geometries);
            result.put("memo_enabled",Boolean.getBoolean("geolab.experimentalPlanningIntegerMemo"));
            result.put("memo_peak_weight_bytes",PlanningIntegerFieldMemo.globalPeakRetainedBytes());
            if(PlanningIntegerFieldMemo.globalRetainedBytes()!=0||PlanningIntegerFieldMemo.globalActiveScopes()!=0)throw new AssertionError("Memo scope leaked");
            result.put("prepare_ms",(prepared-started)/1e6);result.put("total_ms",(System.nanoTime()-started)/1e6);
            result.put("client",false);result.put("gameplay_acceptance",false);
            Path path=Path.of("build","terrain-remediation-"+run+".json");
            Files.writeString(path,new GsonBuilder().setPrettyPrinting().create().toJson(result)+"\n",StandardOpenOption.CREATE_NEW);
            recording.stop();recording.dump(Path.of("build","terrain-remediation-"+run+".jfr"));
            System.out.println("TERRAIN_REMEDIATION_PUBLICATION_OK run="+run+" prepare_ms="+result.get("prepare_ms")+" total_ms="+result.get("total_ms")
                    +" candidates="+p.candidates().size()+" lakes="+d.lakeClosures().size()+" memo="+result.get("memo_enabled")+" client=false acceptance=false receipt="+path);
        }
    }
}
