package com.geolab.worldgen.v3;
import java.util.HashMap;
/** Fixed-domain candidate census BEFORE integration. No terrain writes or tags. */
public final class TruncatedSpurProbe {
    public static void main(String[] args){
        int routes=0,spurs=0,precursors=0;var rejection=new HashMap<String,Integer>();
        for(long seed:new long[]{19870423L,6260681785106862296L,831L}){
            var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new FiveScaleAtlas.Grid(-2,-2,5,5,FiveScaleAtlas.WORLD_CELL)));
            for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
                var site=model.site(rx,rz);
                if(args.length>0&&args[0].equals("dissection")){
                    var plan=SpurDissection.propose(seed,site,model::foundation);precursors+=plan.candidates().size();
                    for(var candidate:plan.candidates()){
                        routes++;
                        var result=TruncatedSpur.observe(candidate,(x,z)->model.foundation(x,z)-SpurDissection.removal(plan,x,z),(x,z)->{
                            double rock=Math.min(model.glacialBedBeforePeaks(x,z),model.foundation(x,z)-SpurDissection.removal(plan,x,z));
                            return new TruncatedSpur.Surface(rock,rock,false,false);
                        });
                        result.rejections().forEach((k,v)->rejection.merge(k,v,Integer::sum));
                        for(var o:result.observations()){spurs++;System.out.println("TRUNCATED_SPUR_DISSECTED seed="+seed+" owner="+rx+","+rz+" "+o);}
                    }
                    continue;
                }
                for(var route:site.outlets()){
                    routes++;var result=TruncatedSpur.survey(route,site.conditions().ancientIce(),model::foundation,(x,z)->{
                        double rock=model.glacialBedBeforePeaks(x,z);return new TruncatedSpur.Surface(rock,rock,false,false);
                    });
                    if(result.exhausted())throw new AssertionError("survey exhausted");
                    result.rejections().forEach((k,v)->rejection.merge(k,v,Integer::sum));
                    for(var o:result.observations()){spurs++;System.out.println("TRUNCATED_SPUR_HOST seed="+seed+" owner="+rx+","+rz+" "+o);}
                }
            }
        }
        System.out.println("TRUNCATED_SPUR_HOST_CENSUS routes="+routes+" precursors="+precursors+" spurs="+spurs+" rejected="+rejection);
    }
}
