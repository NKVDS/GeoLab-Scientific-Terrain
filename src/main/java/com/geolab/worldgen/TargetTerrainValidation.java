package com.geolab.worldgen;

import com.geolab.GeoLabCommands;
import com.geolab.worldgen.v3.NearestLandformSearch;
import com.geolab.worldgen.v3.TargetTerrainCheck;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import static com.geolab.worldgen.v3.TargetTerrainCheck.*;

/** Server-thread, read-only local preflight. No restoration of player edits. */
public final class TargetTerrainValidation {
    private TargetTerrainValidation() {}
    public static String mismatch(ServerLevel level,NearestLandformSearch.Target target){
        var density=GeoLabCommands.density(level);
        if(density==null||(density.scientific()==null&&density.terrain()==null))return "当前维度没有GeoLab生成计划。";
        int x=(int)Math.floor(target.x()),z=(int)Math.floor(target.z());
        if(!level.getWorldBorder().isWithinBounds(new BlockPos(x,0,z)))return "地貌目标已在世界边界之外。";
        if(density.scientific()!=null){
            int rx=Math.floorDiv(x,768),rz=Math.floorDiv(z,768);boolean matched=false;
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                if(!density.scientific().containsSite(rx+dx,rz+dz))continue;
                if(density.scientific().targets(rx+dx,rz+dz).contains(target))matched=true;
            }
            if(!matched)return "目标身份或生成计划已不匹配，请重新查找。";
        }
        var witnesses=new ArrayList<Witness>();
        // Nine columns, at most four chunks. Zero-density boundary voxels are
        // not witnesses: density==0 has separate generator/material semantics.
        for(int dz=-4;dz<=4;dz+=4)for(int dx=-4;dx<=4;dx+=4){
            int px=x+dx,pz=z+dz;
            if(!level.getWorldBorder().isWithinBounds(new BlockPos(px,0,pz)))return "目标验证范围超出世界边界。";
            var col=density.column(px,pz);int top=(int)Math.floor(col.surface());
            var ys=new java.util.TreeSet<Integer>();
            for(int y=top-2;y<=top+2;y++)ys.add(y);
            if(col.hasWater()){ys.add((int)Math.ceil(col.waterLevel())-1);ys.add((int)Math.ceil(col.waterLevel()));}
            if(dx==0&&dz==0)ys.add((int)Math.floor(target.groundY()));
            for(int y:ys){
                if(y<level.getMinY()||y>level.getMaxY())return "地貌计划超出当前维度高度。";
                double solid=col.density(y);if(Math.abs(solid)<1e-8)continue;
                State expected;
                if(solid>0)expected=State.SOLID;
                else if(col.networkWaterAt(y))expected=State.WATER;
                else if(col.hasWater()&&y>Math.floor(col.waterBottom())&&y<Math.ceil(col.waterLevel()))
                    expected=col.shoreIce()&&y==(int)Math.ceil(col.waterLevel())-1?State.ICE:State.WATER;
                else expected=State.AIR;
                witnesses.add(new Witness(px,y,pz,expected,expected==State.AIR&&!col.hasWater()&&col.snow()>0&&y==top+1));
            }
        }
        var result=TargetTerrainCheck.verify(witnesses,w->{
            var block=level.getBlockState(new BlockPos(w.x(),w.y(),w.z()));
            if(block.isAir())return State.AIR;
            if(block.is(Blocks.WATER))return State.WATER;
            if(block.is(Blocks.ICE))return State.ICE;
            if(block.is(Blocks.SNOW))return State.SNOW;
            return block.isSolid()?State.SOLID:State.OTHER;
        });
        if(result.matches())return null;
        var w=result.mismatch();
        return "目标区域与生成计划不一致（旧区块或玩家修改），未传送且不改动方块。坐标 "+w.x()+" "+w.y()+" "+w.z()+"，预期 "+w.expected()+"，实际 "+result.actual();
    }
}
