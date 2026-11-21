package com.geolab.qa.s2snowworld;

import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Count exposed materials on untouched FULL chunks; never place a witness block. */
final class RetreatTransect {
    static Properties inspect(ServerLevel level, LevelChunk eastern, LevelChunk western) throws Exception {
        String model=S2MacroPatchEngine.RETREAT_VERSION;
        var engine = new S2MacroPatchEngine(73,com.geolab.worldgen.v5.S2WorldNbt.prepare(73,model,
                com.geolab.worldgen.v5.S2WorldNbt.generationIdentity(model)));
        var evidence = new Properties();
        var digest = MessageDigest.getInstance("SHA-256");
        int rock = 0, till = 0, contacts = 0;
        for (var chunk : new LevelChunk[]{western,eastern}) {
            var pos = chunk.getPos();
            var columns = engine.projectChunkColumns(pos.x(),pos.z());
            for(int z=0;z<16;z++) for(int x=0;x<16;x++) {
                int wx=pos.getMinBlockX()+x, wz=pos.getMinBlockZ()+z;
                var column=columns[z*16+x];
                int y=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE).getFirstAvailable(x,z)-1;
                if (y!=column.top()) throw new AssertionError("Surface projection differs at "+wx+","+wz);
                for(int dy=0;dy<=y-column.bedrockTop()+1;dy++) {
                    var actual=chunk.getBlockState(new BlockPos(wx,y-dy,wz));
                    if(!actual.equals(column.stateAt(y-dy))) throw new AssertionError("Geological contact mismatch at "+wx+","+(y-dy)+","+wz);
                    digest.update((wx+","+(y-dy)+","+wz+"="+actual+"\n").getBytes(StandardCharsets.UTF_8));
                }
                var surface=chunk.getBlockState(new BlockPos(wx,y,wz));
                var below=chunk.getBlockState(new BlockPos(wx,y-1,wz));
                String xyz=wx+","+y+","+wz;
                var patch=engine.macroPatch(Math.floorDiv(wx,128),Math.floorDiv(wz,128));
                int node=patch.nodeIndex(Math.floorDiv(wx,4),Math.floorDiv(wz,4));
                if (surface.is(GeoLabRockBlocks.block(column.bedrockRock())) && patch.cutGlacial(node)>.01) {
                    rock++;
                    if(chunk==western) evidence.setProperty("rock_start",xyz);
                }
                if(surface.is(GeoLabRockBlocks.depositBlock(ScientificDepositType.GLACIAL_TILL))) {
                    till++;
                    if(chunk==eastern) evidence.setProperty("till_stop",xyz);
                    if(below.is(GeoLabRockBlocks.depositBlock(ScientificDepositType.WEATHERED_REGOLITH))) {
                        contacts++;
                        evidence.setProperty("contact_stop",xyz);
                    }
                }
            }
        }
        if(!evidence.containsKey("rock_start") || !evidence.containsKey("till_stop") || contacts==0)
            throw new AssertionError("Missing cross-chunk retreat transect "+evidence);
        evidence.setProperty("exposed_bedrock",Integer.toString(rock));
        evidence.setProperty("exposed_till",Integer.toString(till));
        evidence.setProperty("exposed_contacts",Integer.toString(contacts));
        evidence.setProperty("transect_sha256",HexFormat.of().formatHex(digest.digest()));
        return evidence;
    }
}
