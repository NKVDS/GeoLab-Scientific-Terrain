package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

/** Preserve the failing production traversal before fixing basin coupling. */
public final class FractureHeadCrashProbe {
    public static void main(String[] args){
        if(args.length>0&&args[0].equals("--single")){
            long seed=6260681785106862296L;
            var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new Grid(-2,-2,5,5,WORLD_CELL)));
            System.out.println("HEAD_PROBE_SINGLE seed="+seed+" lake_owner=3,0 finite_atlas=true");
            for(var lake:model.lakes(3,0))System.out.printf("HEAD_PROBE_LAKE id=%s decision=%s level=%.15f spill=%.15f groundwater=%.15f surface=%.15f recharge=%.15f%n",
                    lake.id(),lake.fractureDecision(),lake.modelWaterLevel(),lake.spill(),lake.groundOutflow(),lake.surfaceOutflow(),lake.recharge());
            System.out.println("HEAD_PROBE_SINGLE_NO_CRASH");return;
        }
        for(long seed:new long[]{19870423L,6260681785106862296L,831L}){
            var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new Grid(-2,-2,5,5,WORLD_CELL)));
            for(int rz=-2;rz<=2;rz++)for(int rx=-2;rx<=2;rx++){
                if(model.site(rx,rz).deposits().stream().noneMatch(d->d.shape()==ScientificTerrainV3.DepositShape.MORAINE_REMNANT))continue;
                System.out.printf("HEAD_PROBE_OWNER seed=%d owner=%d,%d%n",seed,rx,rz);
                model.materials(rx,rz);model.targets(rx,rz);
            }
        }
        System.out.println("FRACTURE_HEAD_PROBE_NO_CRASH");
    }
}
