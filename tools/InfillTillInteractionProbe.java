package com.geolab.worldgen.v3;

import java.util.TreeMap;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

/** Reproduces the lost shallow-fill witness without changing generation. */
public final class InfillTillInteractionProbe {
    public static void main(String[] args){
        var model=new ScientificTerrainV3(19870423,"cirque_lake",new FiveScaleAtlas(19870423,new Grid(-2,-2,5,5,WORLD_CELL)));
        var material=model.materials(0,0);var fill=material.fills().stream().filter(f->f.body().id().equals("geolab:site/0/0/infill/basin")).findFirst().orElseThrow();
        var b=fill.body();var lake=model.lakes(0,0).stream().filter(l->l.id().equals(b.parent())).findFirst().orElseThrow();
        var bounds=b.bounds();var topOwners=new TreeMap<String,Integer>();int substantial=0,shallowOverFill=0,visible=0;
        for(int z=(int)bounds.minZ();z<=bounds.maxZ();z++)for(int x=(int)bounds.minX();x<=bounds.maxX();x++){
            if(b.addition(x,z)<2)continue;substantial++;
            var layers=model.materialLayers(x,z);String top=layers.isEmpty()?"none":layers.getLast().sourceId();topOwners.merge(top,1,Integer::sum);
            if(top.equals(b.id()))visible++;
            double depth=lake.level()-model.dryHeight(x,z);if(lake.contains(x,z)&&depth>=1&&depth<=8)shallowOverFill++;
        }
        System.out.printf("INFILL_TILL_INTERACTION id=%s bulk=%.6f substantial=%d exposed=%d shallow_over_fill=%d top_owners=%s observed=%s%n",
                b.id(),b.volume(),substantial,visible,shallowOverFill,topOwners,model.observeInfill(fill));
    }
}
