package com.geolab.worldgen.v3;
import java.util.HashMap;
/** Cheap integer-height preflight ONLY. Does not read Minecraft blocks. */
public final class MoraineBlockScaleProbe {
    public static void main(String[] args){
        long seed=19870423L;
        var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new FiveScaleAtlas.Grid(-2,-2,5,5,FiveScaleAtlas.WORLD_CELL)));
        int bodies=0,mismatches=0;
        for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
            var accepted=new HashMap<String,ScientificTerrainV3.Deposit>();for(var d:model.materials(rx,rz).deposits())accepted.put(d.id(),d);
            var expected=new HashMap<String,MoraineObservation.Observation>();for(var c:model.observeMoraines(rx,rz))expected.put(c.observation().id(),c.observation());
            for(var h:model.site(rx,rz).moraineHistories())for(var p:h.proposals()){
                var d=accepted.get(p.id());if(d==null)continue;bodies++;
                var actual=MoraineObservation.observe(p,d,(x,z)->{var s=model.moraineSurface(x,z);return new MoraineObservation.Surface(s.sourceId(),s.thickness(),Math.floor(s.height()),s.submerged());});
                var wanted=expected.get(p.id());
                if(actual.visible()!=wanted.visible()||!actual.labels().equals(wanted.labels())){
                    mismatches++;System.out.println("MORAINE_INTEGER_MISMATCH model="+wanted+" quantized="+actual);
                }
            }
        }
        System.out.println("MORAINE_INTEGER_PREFLIGHT bodies="+bodies+" mismatches="+mismatches+" actual_blocks=false");
        if(mismatches>0)throw new AssertionError("Integer preflight differs; retain evidence before runtime");
    }
}
