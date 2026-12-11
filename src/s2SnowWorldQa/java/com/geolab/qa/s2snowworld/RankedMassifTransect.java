package com.geolab.qa.s2snowworld;

import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v5.dag.S2CommandDiagnostics;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import com.geolab.worldgen.v5.dag.S2ObservationSearch;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Properties;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;

final class RankedMassifTransect {
    private static final int LX=-1535,LZ=1203,HX=-1409,HZ=1145;
    private static final int W=384,X0=(LX>>7)*128-128,Z0=(LZ>>7)*128-128;
    private final ServerLevel level;
    private final HashSet<Block> rocks=new HashSet<>();
    private final int[] heights=new int[W*W];
    private RankedMassifTransect(ServerLevel level) {
        this.level=level;
        Arrays.fill(heights,Integer.MIN_VALUE);
        for(var type:ScientificRockType.values()) rocks.add(GeoLabRockBlocks.block(type));
    }
    private int height(int i) {
        if(heights[i]!=Integer.MIN_VALUE) return heights[i];
        int x=X0+i%W,z=Z0+i/W;
        var chunk=level.getChunk(x>>4,z>>4);
        int y=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE).getFirstAvailable(x&15,z&15)-1;
        var pos=new BlockPos.MutableBlockPos();
        for(;y>=level.getMinY();y--)
            if(rocks.contains(chunk.getBlockState(pos.set(x,y,z)).getBlock())) return heights[i]=y;
        throw new AssertionError("missing bedrock");
    }
    private record Contour(int top,boolean other,boolean open) {}
    private Contour contour(int start,int other,int threshold) {
        int[] queue=new int[W*W];
        boolean[] seen=new boolean[queue.length];
        queue[0]=start; seen[start]=true;
        int top=height(start);
        boolean reached=false,open=false;
        for(int n=1,k=0;k<n;k++) {
            int i=queue[k],x=i%W,z=i/W;
            top=Math.max(top,height(i));
            reached|=i==other;
            if(x==0 || x==W-1 || z==0 || z==W-1) { open=true; continue; }
            for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
                int j=i+dz*W+dx;
                if(!seen[j] && height(j)>=threshold) { queue[n++]=j; seen[j]=true; }
            }
        }
        return new Contour(top,reached,open);
    }
    static void verify(ServerLevel level,S2MacroPatchEngine e,Properties receipt,MessageDigest digest) {
        var reader=new RankedMassifTransect(level);
        int low=(LZ-Z0)*W+LX-X0, high=(HZ-Z0)*W+HX-X0;
        var a=reader.contour(low,high,3629);
        var b=reader.contour(high,low,3629);
        var joined=reader.contour(low,high,3628);
        if(reader.height(low)!=3632 || reader.height(high)!=3633 || a.top!=3632 || b.top!=3633
                || a.open || b.open || a.other || b.other || !joined.other)
            throw new AssertionError("native massif thresholds "+a+" "+b+" "+joined);
        var target=S2ObservationSearch.searchLandform(e,"main_secondary_peak",-1536,1216,72,
                new S2ObservationSearch.Bounds(LX-128,LZ-128,LX+128,LZ+128),()->false).match().orElseThrow();
        if(target.targetX()!=LX || target.targetZ()!=LZ || !S2CommandDiagnostics.buildExplainReport(e,LX,LZ)
                .lines().contains(target.detailSummary())) throw new AssertionError("massif query/explain");
        int count=0;
        var pair=ByteBuffer.allocate(8);
        for(int i=0;i<reader.heights.length;i++) if(reader.heights[i]!=Integer.MIN_VALUE) {
            pair.clear(); pair.putInt(i).putInt(reader.heights[i]); digest.update(pair.array()); count++;
        }
        receipt.setProperty("ranked_massif_secondary",LX+",3632,"+LZ);
        receipt.setProperty("ranked_massif_higher",HX+",3633,"+HZ);
        receipt.setProperty("ranked_massif_merge_y","3628");
        receipt.setProperty("ranked_massif_columns",Integer.toString(count));
    }
}
