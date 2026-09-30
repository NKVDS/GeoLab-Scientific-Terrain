package com.geolab.worldgen.v3;
import java.util.HashMap;
public final class SpurConnectionProbe {
    public static void main(String[] args){
        int proposed=0,connected=0;var reasons=new HashMap<String,Integer>();
        for(long seed:new long[]{19870423L,6260681785106862296L,831L}){
            var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new FiveScaleAtlas.Grid(-2,-2,5,5,FiveScaleAtlas.WORLD_CELL)));
            for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++)for(var c:SpurDissection.propose(seed,model.site(rx,rz),model::foundation).candidates()){
                proposed++;var r=SpurConnection.measure(c,(x,z)->Math.min(model.glacialBedBeforePeaks(x,z),model.foundation(x,z)-c.removal(x,z)));
                reasons.merge(r.reason(),1,Integer::sum);if(r.connected())connected++;
                System.out.println("SPUR_CONNECTION id="+c.id()+" seed="+seed+" connected="+r.connected()+" reason="+r.reason()+" left="+r.left().size()+" right="+r.right().size());
            }
        }
        System.out.println("SPUR_CONNECTION_CENSUS proposed="+proposed+" connected="+connected+" reasons="+reasons);
    }
}
