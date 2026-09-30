package com.geolab.worldgen.v3;

import java.nio.file.*;
import java.util.*;

/** Actual accepted local bodies and final surfaces, without a Minecraft renderer. */
public final class RockAssemblagePreview {
    public static void main(String[] args)throws Exception{
        var m=new ScientificTerrainV3(6260681785106862296L,"typical_landscape");
        var chosen=new ArrayList<ScientificTerrainV3.SmallRock>();
        int remnants=0,erratics=0;
        for(int rz=-1;rz<=1&&chosen.size()<6;rz++)for(int rx=-1;rx<=1&&chosen.size()<6;rx++){
            var site=m.site(rx,rz);var material=m.materials(rx,rz);
            for(var rock:site.rocks())if(!rock.erratic()&&remnants<3){chosen.add(rock);remnants++;}
            for(var rock:material.erratics())if(erratics<3){chosen.add(rock);erratics++;}
        }
        if(remnants!=3||erratics!=3)throw new IllegalStateException("Need three accepted examples of each type");
        try(var out=Files.newBufferedWriter(Path.of(args[0]))){
            out.write("sample,x,z,addition,final_surface,bedrock,kind\n");
            for(int i=0;i<chosen.size();i++){
                var r=chosen.get(i);int cx=(int)Math.round(r.x()),cz=(int)Math.round(r.z());
                System.out.println("ROCK_PREVIEW sample="+i+" body="+r);
                if(!r.erratic())System.out.println("ROCK_PREVIEW_RETAINED_WITNESS sample="+i+" observation="+m.observeRemnant(r));
                for(int z=cz-28;z<=cz+28;z++)for(int x=cx-28;x<=cx+28;x++){
                    out.write(String.format(Locale.ROOT,"%d,%d,%d,%.6f,%.6f,%.6f,%s%n",i,x,z,r.addition(x,z),m.dryHeight(x,z),m.bedrock(x,z),r.erratic()?"ERRATIC":"REMNANT"));
                }
            }
        }
        System.out.println("ROCK_PREVIEW_EXPORTED actual_accepted_erratics=3 proposed_retained_remnants=3 NOT_CLIENT_SCREENSHOT");
    }
}
