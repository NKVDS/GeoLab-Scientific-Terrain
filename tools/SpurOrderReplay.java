package com.geolab.worldgen.v3;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HexFormat;
/** Separate-JVM replay signature with opposite owner warmup order. */
public final class SpurOrderReplay {
    public static void main(String[] args)throws Exception{
        boolean reverse=args.length>0&&args[0].equals("reverse");var digest=MessageDigest.getInstance("SHA-256");int columns=0,heads=0;
        for(long seed:new long[]{19870423L,6260681785106862296L,831L}){
            var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new FiveScaleAtlas.Grid(-2,-2,5,5,FiveScaleAtlas.WORLD_CELL)));
            var owners=new ArrayList<FiveScaleAtlas.Tile>();for(int z=-1;z<=1;z++)for(int x=-1;x<=1;x++)owners.add(new FiveScaleAtlas.Tile(x,z));
            if(reverse)Collections.reverse(owners);for(var owner:owners)model.inheritedSpurs(owner.x(),owner.z());
            for(int z=-720;z<=720;z+=120)for(int x=-720;x<=720;x+=120){
                digest.update(ByteBuffer.allocate(24).putDouble(model.foundation(x,z)).putDouble(model.inheritedBed(x,z)).putDouble(model.glacialBed(x,z)).array());columns++;
            }
            var candidates=new ArrayList<SpurDissection.Candidate>();for(var owner:owners)for(var a:model.inheritedSpurs(owner.x(),owner.z()).accepted())candidates.add(a.candidate());
            candidates.sort(Comparator.comparing(SpurDissection.Candidate::id));
            for(var c:candidates){digest.update(c.id().getBytes(java.nio.charset.StandardCharsets.UTF_8));digest.update(ByteBuffer.allocate(24).putDouble(c.headX()).putDouble(c.headZ()).putDouble(model.dryHeight(c.headX(),c.headZ())).array());heads++;}
        }
        System.out.printf("SPUR_ORDER_REPLAY reverse=%s columns=%d final_heads=%d sha256=%s%n",reverse,columns,heads,HexFormat.of().formatHex(digest.digest()));
    }
}
