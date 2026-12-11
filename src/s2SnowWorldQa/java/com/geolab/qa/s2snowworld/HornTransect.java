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

/** Read undisturbed Minecraft columns from the summit to each effective glacial wall. */
final class HornTransect {
    static Properties inspectRealism(ServerLevel level,net.minecraft.world.level.ChunkPos target,String model) throws Exception {
        var engine = ((S2SeededAlpineChunkGenerator)level.getChunkSource().getGenerator()).macroPatchEngine().orElseThrow();
        if (!engine.worldIdentity().model().equals(model))
            throw new AssertionError("corrected history was not selected through the world preset");
        var digest = MessageDigest.getInstance("SHA-256");
        int columns = 0, minRock = Integer.MAX_VALUE, maxRock = Integer.MIN_VALUE;
        double maxGlacialCut = 0;
        for (int chunkX = target.x()-1; chunkX <= target.x(); chunkX++) {
            for (int z = target.z()*16; z < target.z()*16+16; z++) for (int x = chunkX*16; x < chunkX*16+16; x++) {
                int rock = inspectColumn(level,engine,x,z,digest);
                minRock = Math.min(minRock,rock);
                maxRock = Math.max(maxRock,rock);
                var patch = engine.macroPatch(Math.floorDiv(x,128),Math.floorDiv(z,128));
                int i = patch.nodeIndex(Math.floorDiv(x,4),Math.floorDiv(z,4));
                if (patch.hGlacialTill(i)<0 || patch.hAlluvialGravel(i)<0)
                    throw new AssertionError("negative native sediment inventory");
                maxGlacialCut = Math.max(maxGlacialCut,patch.cutGlacial(i));
                columns++;
            }
        }
        if (maxGlacialCut <= 0) throw new AssertionError("transect has no resolved glacial history");
        var receipt = new Properties();
        receipt.setProperty("peak_columns",Integer.toString(columns));
        receipt.setProperty("peak_model",engine.worldIdentity().model());
        receipt.setProperty("peak_rock_min_y",Integer.toString(minRock));
        receipt.setProperty("peak_rock_max_y",Integer.toString(maxRock));
        receipt.setProperty("peak_glacial_cut_max_m",Double.toString(maxGlacialCut));
        receipt.setProperty("transect_sha256",HexFormat.of().formatHex(digest.digest()));
        return receipt;
    }

    static Properties inspect(ServerLevel level,long seed) throws Exception {
        var engine=((S2SeededAlpineChunkGenerator)level.getChunkSource().getGenerator()).macroPatchEngine().orElseThrow();
        int x=seed==73 ? -2 : -240,z=720;
        var bounds=new S2ObservationSearch.Bounds(x-256,z-256,x+256,z+256);
        String key = seed==73 ? "residual_polyhedral_peak" : "horn_asymmetric";
        var match=S2ObservationSearch.searchLandform(engine,key,x+8,z+8,64,bounds,()->false).match().orElseThrow();
        if(match.targetX()!=x || match.targetZ()!=z) throw new AssertionError("wrong summit "+match);
        var p=engine.horns().orElseThrow().within(x,z,x,z,()->false).getFirst();
        var explanation=S2CommandDiagnostics.buildExplainReport(engine,x,z).lines();
        if(explanation.stream().noneMatch(l->l.contains(p.describe())))
            throw new AssertionError("summit explanation missing");
        var digest=MessageDigest.getInstance("SHA-256");
        var receipt=new Properties();
        if(seed==73) {
            var rocks=new java.util.HashSet<net.minecraft.world.level.block.Block>();
            for(var type:com.geolab.worldgen.geology.ScientificRockType.values())
                rocks.add(com.geolab.GeoLabRockBlocks.block(type));
            var crown=com.geolab.worldgen.v5.dag.ops.LocalPeakCrown.at(x,z,(wx,wz)->{
                var chunk=level.getChunk(Math.floorDiv(wx,16),Math.floorDiv(wz,16));
                int surface=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE)
                        .getFirstAvailable(wx&15,wz&15)-1;
                for(int y=surface;y>=level.getMinY();y--)
                    if(rocks.contains(chunk.getBlockState(new BlockPos(wx,y,wz)).getBlock())) return y;
                throw new AssertionError("native rock missing at "+wx+","+wz);
            },()->{}).orElseThrow();
            if(crown.summits().size()!=2 || !explanation.contains(crown.describe()))
                throw new AssertionError("native double summit differs from S02 explanation");
            var located=S2ObservationSearch.searchLandform(engine,"double_peak",8.5,712.5,32,bounds,()->false)
                    .match().orElseThrow();
            var anchor=crown.summits().getFirst().summit();
            if(located.targetX()!=anchor.x() || located.targetZ()!=anchor.z()
                    || !located.detailSummary().equals(crown.describe()))
                throw new AssertionError("S02 locator differs from native connected crown");
            receipt.setProperty("crown_locate",located.key()+":"+located.targetX()+","+located.targetZ());
            var other=crown.summits().get(1);
            var saddle=other.mergeSaddle().orElseThrow();
            if(other.summit().solidTopY()!=2578 || saddle.solidTopY()!=2575 ||
                    crown.summits().getFirst().summit().solidTopY()!=2578)
                throw new AssertionError("native double summit or col changed: "+crown);
            receipt.setProperty("crown_topology",crown.summits().toString());
            digest.update(crown.summits().toString().getBytes(StandardCharsets.UTF_8));
        }
        if(seed==74) RankedMassifTransect.verify(level,engine,receipt,digest);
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
        receipt.setProperty("horn_key",match.key());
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
