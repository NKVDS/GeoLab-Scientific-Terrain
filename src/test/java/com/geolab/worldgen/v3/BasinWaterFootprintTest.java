package com.geolab.worldgen.v3;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
public final class BasinWaterFootprintTest {
    private static int checks;
    public static void main(String[] args){
        for(int size:new int[]{0,1,2,7,8,28,32,33,1150,16641}){
            var cells=new ArrayList<StaticBasinSolver.Cell>();
            for(int i=0;i<size;i++)cells.add(new StaticBasinSolver.Cell(-100+i%129,20+i/129));
            var selected=BasinWaterFootprint.sample(cells,32);
            check(selected.size()==Math.min(size,32),"bounded census/rank sample");
            check(new HashSet<>(selected).size()==selected.size()&&cells.containsAll(selected),"distinct real water only");
            if(size<=32)check(new HashSet<>(selected).equals(new HashSet<>(cells)),"small pond entire footprint, no six-block aliasing");
            Collections.reverse(cells);check(selected.equals(BasinWaterFootprint.sample(cells,32)),"input/iteration order independent");
            try{selected.add(new StaticBasinSolver.Cell(0,0));throw new AssertionError("mutable");}catch(UnsupportedOperationException expected){checks++;}
        }
        reject(()->BasinWaterFootprint.sample(List.of(new StaticBasinSolver.Cell(0,0),new StaticBasinSolver.Cell(0,0)),32));
        reject(()->BasinWaterFootprint.sample(List.of(),1));reject(()->BasinWaterFootprint.sample(List.of(),65));
        System.out.println("BASIN_WATER_FOOTPRINT_TEST_OK checks="+checks);
    }
    private static void reject(Runnable r){try{r.run();throw new AssertionError("invalid request accepted");}catch(IllegalArgumentException expected){checks++;}}
    private static void check(boolean v,String m){checks++;if(!v)throw new AssertionError(m);}
}
