package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.*;
import com.geolab.worldgen.natural.RegionalParentDrainage;

/** Declared lumped event-runoff teaching proxy. Uses actual surface-material K;
 * it is not a Richards infiltration or snowmelt solve. Parent rainfall credit
 * and receiver checks remain mandatory after this local physical refinement. */
public final class MaterialRunoff {
    public static final String VERSION="final-material-warm-runoff-v1";
    private MaterialRunoff(){}
    public static double permeability(StagedMetrePatch dry,SpatialMetreMaterialLedger materials,int x,int z){
        var layers=materials.layersAt(x,z);
        if(!layers.isEmpty()){
            var sediment=layers.getLast().sediment();if(sediment==null)throw new IllegalArgumentException("Runoff surface lacks sediment evidence");
            return Math.min(1,sediment.conductivityMPerS()/1e-7);
        }
        return dry.lineage().orElseThrow().environment().sampleAtHeight(x,materials.mineralSurfaceY(dry,x,z),z).permeability();
    }
    public static double discharge(StagedMetrePatch dry,SpatialMetreMaterialLedger materials,int x,int z){
        var climate=dry.lineage().orElseThrow().environment().climateAtHeight(x,materials.finalSurfaceY(dry,x,z),z);
        if(climate.temperatureC()+RegionalParentDrainage.WARM_SEASON_OFFSET_C<=0)return 0;
        return climate.precipitationMetresPerSecond()*.7*(1-.5*permeability(dry,materials,x,z));
    }
}
