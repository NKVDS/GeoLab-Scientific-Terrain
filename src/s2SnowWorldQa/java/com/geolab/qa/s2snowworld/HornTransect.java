package com.geolab.qa.s2snowworld;

import com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator;
import com.geolab.worldgen.v5.dag.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/** Read undisturbed Minecraft columns, walking from the summit to three separate occupied hollows. */
final class HornTransect {
    static Properties inspect(ServerLevel level,long seed) throws Exception {
        var engine=((S2SeededAlpineChunkGenerator)level.getChunkSource().getGenerator()).macroPatchEngine().orElseThrow();
        int x=seed==73 ? -2 : -240,z=720;
        var bounds=new S2ObservationSearch.Bounds(x-256,z-256,x+256,z+256);
        var match=S2ObservationSearch.searchLandform(engine,"asymmetric_horn",x+8,z+8,64,bounds,()->false).match().orElseThrow();
        if(match.targetX()!=x || match.targetZ()!=z) throw new AssertionError("wrong summit "+match);
        var p=engine.horns().orElseThrow().within(x,z,x,z,()->false).getFirst();
        if(!S2CommandDiagnostics.buildExplainReport(engine,x,z).lines().stream().anyMatch(l->l.contains(p.describe())))
            throw new AssertionError("summit explanation missing");
        var digest=MessageDigest.getInstance("SHA-256");
        var receipt=new Properties();
        int peak=inspectColumn(level,engine,x,z,digest),count=1,side=0;
        for(var s:p.sides()) {
            int dx=s.source().wallX()-x,dz=s.source().wallZ()-z;
            double len=Math.hypot(dx,dz);
            int first=-1;
            for(int r=1;r<=Math.ceil(len);r++) {
                int wx=x+(int)Math.round(r*dx/len),wz=z+(int)Math.round(r*dz/len);
                int rock=inspectColumn(level,engine,wx,wz,digest);
                count++;
                if(first<0 && peak-rock>=16) first=r;
            }
            if(first!=s.radius()) throw new AssertionError("native crown differs: "+first+" != "+s.radius());
            inspectColumn(level,engine,s.source().toeX(),s.source().toeZ(),digest); count++;
            receipt.setProperty("wall_"+(++side),s.source().wallX()+","+s.source().wallZ()+":"+s.oldRadius()+"->"+first);
        }
        receipt.setProperty("horn_columns",String.valueOf(count));
        receipt.setProperty("horn_summit",x+","+peak+","+z);
        receipt.setProperty("horn_verified_sides",String.valueOf(side));
        receipt.setProperty("transect_sha256",HexFormat.of().formatHex(digest.digest()));
        return receipt;
    }
    private static int inspectColumn(ServerLevel level,S2MacroPatchEngine e,int x,int z,MessageDigest digest) {
        var c=e.projectColumn(x,z);
        var chunk=level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));
        int y=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE).getFirstAvailable(x&15,z&15)-1;
        if(y!=c.top()) throw new AssertionError("native surface differs at "+x+","+z);
        for(int h=y;h>=c.bedrockTop()-1;h--) {
            var actual=chunk.getBlockState(new BlockPos(x,h,z));
            if(!actual.equals(c.stateAt(h))) throw new AssertionError("native contact differs at "+x+","+h+","+z);
            digest.update((x+","+h+","+z+":"+actual+"\n").getBytes(StandardCharsets.UTF_8));
        }
        return c.bedrockTop();
    }
}
