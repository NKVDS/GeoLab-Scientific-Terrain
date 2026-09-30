package com.geolab.worldgen;

import java.nio.file.Path;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;

/** Locates inspectable, roofed air above water in saved QA chunks; no game control. */
public final class QaCavityLocator {
    private record Section(String[] palette, long[] data, int bits) {
        String block(int index) {
            if (palette.length == 1) return palette[0];
            int n = 64 / bits;
            int value = (int)((data[index / n] >>> ((index % n) * bits)) & ((1L << bits) - 1));
            return palette[value];
        }
    }
    private record Spot(int x, int y, int z, int openness) {}
    public static void main(String[] args) throws Exception {
        boolean pointMode = args.length == 4;
        String world = pointMode ? args[0] : "geolab-v2-validation-seepage-r1";
        if (!world.matches("geolab-v2-validation-[a-zA-Z0-9-]+")) throw new IllegalArgumentException("Not a QA world");
        int px=pointMode?Integer.parseInt(args[1]):0, py=pointMode?Integer.parseInt(args[2]):0, pz=pointMode?Integer.parseInt(args[3]):0;
        Path root = Path.of("run-packaged-verification", world, "dimensions", "minecraft", "overworld", "region");
        Map<Long, Map<Integer, Section>> chunks = new HashMap<>();
        try (var storage = new RegionFileStorage(new RegionStorageInfo("geolab-qa",
            ResourceKey.create(Registries.DIMENSION, Identifier.withDefaultNamespace("overworld")), "chunk"), root, false)) {
            for (int cx = Math.floorDiv(pointMode?px:-7500,16); cx <= Math.floorDiv(pointMode?px:-7320,16); cx++) {
                for (int cz = Math.floorDiv(pointMode?pz:-7420,16); cz <= Math.floorDiv(pointMode?pz:-7200,16); cz++) {
                    CompoundTag chunk = storage.read(new ChunkPos(cx,cz));
                    if (chunk == null) continue;
                    Map<Integer, Section> sections = new HashMap<>();
                    var list = chunk.getListOrEmpty("sections");
                    for (int i=0;i<list.size();i++) {
                        var section = list.getCompoundOrEmpty(i);
                        var states = section.getCompoundOrEmpty("block_states");
                        var palette = states.getListOrEmpty("palette");
                        if (palette.isEmpty()) continue;
                        String[] names = new String[palette.size()];
                        for (int k=0;k<names.length;k++) names[k]=palette.getCompoundOrEmpty(k).getStringOr("Name","minecraft:air");
                        int bits = Math.max(4, 32-Integer.numberOfLeadingZeros(names.length-1));
                        sections.put(section.getIntOr("Y",0), new Section(names, states.getLongArray("data").orElse(new long[0]),bits));
                    }
                    chunks.put(key(cx,cz),sections);
                }
            }
        }
        if(pointMode){ System.out.println("QA_BLOCK "+px+","+py+","+pz+"="+block(chunks,px,py,pz));return; }
        List<Spot> spots = new ArrayList<>();
        for (int x=-7485;x<=-7335;x++) for(int z=-7405;z<=-7215;z++) for(int y=12;y<80;y++) {
            if (!block(chunks,x,y,z).equals("minecraft:air") || !block(chunks,x,y-1,z).equals("minecraft:water")) continue;
            boolean roof=false;
            for(int dy=2;dy<=8;dy++) if(block(chunks,x,y+dy,z).equals("minecraft:stone")) roof=true;
            if(!roof) continue;
            int open=0;
            for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) if(block(chunks,x+dx,y,z+dz).equals("minecraft:air")) open++;
            spots.add(new Spot(x,y,z,open));
        }
        spots.sort(Comparator.comparingInt(Spot::openness).reversed());
        List<Spot> chosen=new ArrayList<>();
        for(Spot s:spots) {
            if(chosen.stream().anyMatch(p->Math.hypot(s.x-p.x,s.z-p.z)<10))continue;
            chosen.add(s); System.out.println("QA_CAVITY_VIEW "+s);
            if(chosen.size()==6)break;
        }
        if(chosen.isEmpty())throw new IllegalStateException("No roofed wet cavity found in saved chunks");
    }
    private static long key(int x,int z){return ((long)x<<32) ^ (z&0xffffffffL);}
    private static String block(Map<Long,Map<Integer,Section>> chunks,int x,int y,int z){
        var c=chunks.get(key(Math.floorDiv(x,16),Math.floorDiv(z,16)));
        if(c==null)return "unloaded";
        Section s=c.get(Math.floorDiv(y,16));
        if(s==null)return "minecraft:air";
        return s.block(Math.floorMod(y,16)*256+Math.floorMod(z,16)*16+Math.floorMod(x,16));
    }
}
