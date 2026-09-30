package com.geolab.worldgen.v3;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.BitSet;
import static com.geolab.worldgen.v3.StaticBasinSolver.*;

public final class BlockWaterRealizationTest {
    private static int assertions;
    public static void main(String[] args){
        double[] bed=new double[81];Arrays.fill(bed,110);
        for(int z=2;z<=6;z++)for(int x=2;x<=6;x++)bed[z*9+x]=92.3;
        bed[4*9+7]=98.8;bed[4*9+8]=95;
        Grid g=new Grid(9,9,-769,762,1,bed);
        Result result=solve(g,g.index(3,3),g.boundaryCells(),new WaterBudget(12,0,80));
        BlockWater blocks=realizeBlocks(g,result);
        check(blocks.firstAirY()==98,"floor water level rather than raise banks");
        check(blocks.waterBlocks()==25*5,"five actual source block layers per interior column");
        check(Arrays.equals(g.copyBed(),bed),"voxel realization never edits terrain");
        verify(g,result,blocks);

        double[] shallow=bed.clone();for(int z=2;z<=6;z++)for(int x=2;x<=6;x++)shallow[z*9+x]=98.1;
        Grid thin=new Grid(9,9,0,0,1,shallow);
        Result theoretical=solve(thin,thin.index(3,3),thin.boundaryCells(),new WaterBudget(12,0,80));
        check(theoretical.hasLake(),"fractional basin is wet in continuous model");
        BlockWater noBlocks=realizeBlocks(thin,theoretical);
        check(!noBlocks.hasWater()&&noBlocks.waterBlocks()==0&&noBlocks.anchor()==-1,"sub-block puddle not falsely advertised as observable lake");

        double[] split=new double[121];Arrays.fill(split,120);
        for(int z=2;z<=8;z++)for(int x=2;x<=8;x++)split[z*11+x]=90;
        for(int z=2;z<=8;z++)split[z*11+5]=99.2;
        split[5*11+9]=110;split[5*11+10]=100;
        Grid joined=new Grid(11,11,-10,-10,1,split);
        Result continuous=solve(joined,joined.index(3,5),joined.boundaryCells(),new WaterBudget(9.8,1,90));
        check(continuous.wet(joined.index(7,5)),"continuous head 99.8 crosses saddle 99.2");
        BlockWater discrete=realizeBlocks(joined,continuous);
        check(discrete.wet(joined.index(3,5))&&!discrete.wet(joined.index(5,5))&&!discrete.wet(joined.index(7,5)),"solid block saddle splits discrete lakes");
        verify(joined,continuous,discrete);
        BitSet copy=discrete.columns();copy.clear();check(discrete.hasWater(),"published footprint is immutable");
        System.out.println("BLOCK_WATER_REALIZATION_TEST_OK assertions="+assertions);
    }
    private static void verify(Grid g,Result model,BlockWater blocks){
        BitSet expected=new BitSet(g.size());ArrayDeque<Integer> queue=new ArrayDeque<>();
        if(blocks.hasWater()){queue.add(blocks.anchor());expected.set(blocks.anchor());}
        long count=0;
        while(!queue.isEmpty()){
            int i=queue.removeFirst();int x=i%g.width(),z=i/g.width();
            int floor=(int)Math.floor(g.bed(i));
            for(int y=floor+1;y<blocks.firstAirY();y++)count++;
            check(floor+1<blocks.firstAirY(),"every accepted column has a real water block");
            check(blocks.firstAirY()<=model.waterLevel(),"no upward water quantization");
            for(int n:new int[]{i-1,i+1,i-g.width(),i+g.width()}){
                if(n<0||n>=g.size()||Math.abs(n%g.width()-x)+Math.abs(n/g.width()-z)!=1)continue;
                if(!expected.get(n)&&model.wet(n)&&Math.floor(g.bed(n))+1<blocks.firstAirY()){expected.set(n);queue.add(n);}
            }
        }
        check(expected.equals(blocks.columns()),"independent connected wet-column oracle");
        check(count==blocks.waterBlocks(),"water voxel count agrees with actual fill loop");
    }
    private static void check(boolean v,String text){assertions++;if(!v)throw new AssertionError(text);}
}
