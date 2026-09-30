package com.geolab.worldgen.v3;

import java.nio.file.*;
import java.util.*;

/** Fixed old feedback sites first, then unfiltered deterministic parent samples.
 * Includes dry counterexamples; never searches for a prettier replacement lake. */
public final class CirqueReworkPreview {
    public static void main(String[] args)throws Exception {
        var m=new ScientificTerrainV3(6260681785106862296L,"typical_landscape");
        var cuts=new ArrayList<ScientificTerrainV3.Cut>();
        cuts.add(m.site(-1,-1).cuts().get(1));cuts.add(m.site(0,-1).cuts().get(1));cuts.add(m.site(1,-1).cuts().get(0));
        for(int z=-1;z<=1&&cuts.size()<12;z++)for(int x=-1;x<=1&&cuts.size()<12;x++)
            for(var c:m.site(x,z).cuts())if(cuts.size()<12&&!cuts.contains(c))cuts.add(c);
        if(cuts.size()!=12)throw new IllegalStateException("Insufficient unfiltered parents");
        try(var out=Files.newBufferedWriter(Path.of(args[0]+".csv"));var profiles=Files.newBufferedWriter(Path.of(args[0]+"-profiles.csv"))) {
            out.write("sample,x,z,foundation,bedrock,height,water,cover\n");
            profiles.write("sample,section,distance,x,z,foundation,bedrock,height,water\n");
            for(int i=0;i<cuts.size();i++){
                var c=cuts.get(i);int cx=(int)Math.round(c.x()),cz=(int)Math.round(c.z()),wet=0;double min=999,max=-999;
                for(int z=cz-96;z<=cz+96;z+=3)for(int x=cx-96;x<=cx+96;x+=3){
                    var s=m.sample(x,z);if(s.wet())wet++;min=Math.min(min,s.surface());max=Math.max(max,s.surface());
                    out.write(String.format(Locale.ROOT,"%d,%d,%d,%.6f,%.6f,%.6f,%.6f,%s%n",i,x,z,m.foundation(x,z),m.bedrock(x,z),s.surface(),s.waterLevel(),s.cover()));
                }
                for(int section=0;section<2;section++)for(int d=-100;d<=100;d++){
                    double axis=c.axis()+section*Math.PI/2;int x=(int)Math.round(c.x()+Math.cos(axis)*d),z=(int)Math.round(c.z()+Math.sin(axis)*d);
                    var s=m.sample(x,z);
                    profiles.write(String.format(Locale.ROOT,"%d,%d,%d,%d,%d,%.6f,%.6f,%.6f,%.6f%n",i,section,d,x,z,m.foundation(x,z),m.bedrock(x,z),s.surface(),s.waterLevel()));
                }
                System.out.printf(Locale.ROOT,"CIRQUE_REWORK_SAMPLE sample=%d id=%s center=%d,%d axis=%.4f wet_grid_cells=%d range=%.2f..%.2f morphology=%s%n",i,c.id(),cx,cz,c.axis(),wet,min,max,c.morphology());
                out.flush();profiles.flush();
            }
        }
        System.out.println("CIRQUE_REWORK_PREVIEW_EXPORTED samples=12 first_three=PINNED_OLD_SITES NOT_CLIENT_SCREENSHOT NOT_VISUAL_APPROVAL");
    }
}
