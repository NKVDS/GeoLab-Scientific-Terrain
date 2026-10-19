package com.geolab.qa.materials;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;

/** Actual palette/count/heightmap comparison, not a running world or client. */
public final class NativeFillHeightmapProbe {
    public static void verify(PalettedContainerFactory factory) throws Exception {
        int checks=0;
        var writerClass=Class.forName("com.geolab.worldgen.ScientificNativeChunkFill$ChunkSectionWriter");
        var constructor=writerClass.getDeclaredConstructor(net.minecraft.world.level.chunk.ChunkAccess.class);constructor.setAccessible(true);
        var begin=writerClass.getDeclaredMethod("beginSection",int.class);begin.setAccessible(true);
        var materialClass=Class.forName("com.geolab.worldgen.ScientificNativeChunkFill$NoiseMaterial");
        var write=writerClass.getDeclaredMethod("write",int.class,int.class,int.class,materialClass);write.setAccessible(true);
        var materials=new java.util.HashMap<String,Object>();
        for(var material:materialClass.getEnumConstants())materials.put(((Enum<?>)material).name(),material);
        for(int sea:new int[]{-1024,63})for(boolean preexisting:new boolean[]{false,true}) {
            var height=LevelHeightAccessor.create(-2048,8192);
            var actual=new ProtoChunk(new ChunkPos(-1,-1),UpgradeData.EMPTY,height,factory,null);
            var reference=new ProtoChunk(new ChunkPos(-1,-1),UpgradeData.EMPTY,height,factory,null);
            if(preexisting) {
                for(var chunk:new ProtoChunk[]{actual,reference}) {
                    for(var pos:new BlockPos[]{new BlockPos(-16,-1200,-16),new BlockPos(-15,100,-16)}) {
                        chunk.setBlockState(pos,Blocks.STONE.defaultBlockState(),2);
                        for(var type:new Heightmap.Types[]{Heightmap.Types.OCEAN_FLOOR_WG,Heightmap.Types.WORLD_SURFACE_WG})
                            chunk.getOrCreateHeightmapUnprimed(type).update(pos.getX()&15,pos.getY(),pos.getZ()&15,Blocks.STONE.defaultBlockState());
                    }
                }
            }
            var writer=constructor.newInstance(actual);
            var ocean=reference.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
            var surface=reference.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
            for(int first=96;first>=-2048;first-=16) {
                var a=actual.getSection(actual.getSectionIndex(first));a.acquire();
                var r=reference.getSection(reference.getSectionIndex(first));r.acquire();
                try {
                    begin.invoke(writer,first);
                    for(int y=first+15;y>=first;y--)for(int x=0;x<16;x++)for(int z=0;z<16;z++) {
                        int top=(x==0&&z==0)?-1500:50+x-z;
                        String material=y<=top?"STONE":y<Math.min(-54,sea)?"LAVA":y<sea?"WATER":"AIR";
                        if(material.equals("AIR"))continue;
                        write.invoke(writer,x,y,z,materials.get(material));
                        var state=material.equals("STONE")?Blocks.STONE.defaultBlockState():
                                material.equals("LAVA")?Blocks.LAVA.defaultBlockState():Blocks.WATER.defaultBlockState();
                        r.setBlockState(x,y&15,z,state,false);ocean.update(x,y,z,state);surface.update(x,y,z,state);
                    }
                } finally {r.release();a.release();}
            }
            for(int x=0;x<16;x++)for(int z=0;z<16;z++) {
                for(var type:new Heightmap.Types[]{Heightmap.Types.OCEAN_FLOOR_WG,Heightmap.Types.WORLD_SURFACE_WG}) {
                    if(actual.getOrCreateHeightmapUnprimed(type).getFirstAvailable(x,z)!=reference.getOrCreateHeightmapUnprimed(type).getFirstAvailable(x,z))
                        throw new AssertionError("Native top optimization changed "+type+" at "+x+","+z+" preexisting="+preexisting);
                    checks++;
                }
                for(int y=-2048;y<112;y++) {
                    var pos=new BlockPos(-16+x,y,-16+z);
                    if(!actual.getBlockState(pos).equals(reference.getBlockState(pos)))throw new AssertionError("Native palette differs at "+pos);
                    checks++;
                }
            }
            for(int section=0;section<512;section++) {
                var a=actual.getSection(section);var r=reference.getSection(section);
                if(a.hasOnlyAir()!=r.hasOnlyAir()||a.hasFluid()!=r.hasFluid()||a.isRandomlyTicking()!=r.isRandomlyTicking())
                    throw new AssertionError("Native counts differ at section "+section);
                checks++;
            }
        }
        com.geolab.GeoLab.LOGGER.info("NATIVE_FILL_HEIGHTMAP_PROBE_OK checks={} real_protochunk=true preexisting_states=true actual_game=false",checks);
    }
}
