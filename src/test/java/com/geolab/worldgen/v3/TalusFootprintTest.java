package com.geolab.worldgen.v3;

import java.util.*;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

public final class TalusFootprintTest {
    public static void main(String[] args){
        var shapes=new HashSet<TalusFootprint.Dimensions>();int checks=0;
        for(int i=0;i<64;i++){
            double axis=i*.13,spacing=24+i*.18,distance=88+i,gradient=.1+i*.009;
            var sources=new ArrayList<Deposit>();
            for(int j=-1;j<=1;j++)sources.add(new Deposit("test:source/"+(j+1),100-Math.sin(axis)*j*spacing,
                    -40+Math.cos(axis)*j*spacing,axis,10,8,20,Cover.ROCK));
            var d=TalusFootprint.apron(sources,axis,distance,.9,gradient);shapes.add(d);
            if(d.width()<d.length()*1.6-1e-9||d.width()>60||d.length()<=0)throw new AssertionError("bounded broad recipient");checks++;
            double expected=spacing+8+distance*.04;
            if(Math.abs(d.width()-expected)>1e-9)throw new AssertionError("real feeding breadth determines width");checks++;
            var steeper=TalusFootprint.apron(sources,axis,distance,.9,.9);
            if(steeper.length()<d.length())throw new AssertionError("retained gradient does not shorten the runout footprint");checks++;
            if(!d.equals(TalusFootprint.apron(sources,axis,distance,.9,gradient)))throw new AssertionError("deterministic from physical inputs");checks++;
        }
        if(shapes.size()!=64)throw new AssertionError("not another fixed 22x52 apron");
        var cones=new HashSet<TalusFootprint.Dimensions>();
        for(int i=0;i<64;i++){
            var source=new Deposit("test:source",0,0,0,20,14,24,Cover.ROCK);
            double distance=88+i,gradient=.1+i*.009;
            var d=TalusFootprint.cone(source,distance,.9,gradient);cones.add(d);
            if(d.length()<=0||d.length()>60||d.width()<=0||d.width()>60)throw new AssertionError("bounded cone");checks++;
            var steeper=TalusFootprint.cone(source,distance,.9,.9);
            if(steeper.length()<d.length()||steeper.width()>d.width())throw new AssertionError("slope retention changes longitudinal/lateral spread");checks++;
            var broader=TalusFootprint.cone(new Deposit("test:source",0,0,0,22,16,24,Cover.ROCK),distance,.9,gradient);
            if(broader.length()<=d.length()||broader.width()<=d.width())throw new AssertionError("source support affects receiver");checks++;
            if(!d.equals(TalusFootprint.cone(source,distance,.9,gradient)))throw new AssertionError("cone reproducible from actual facts");checks++;
        }
        if(cones.size()!=64)throw new AssertionError("not another fixed 32x24 cone");
        for(double distance:new double[]{Double.NaN,Double.POSITIVE_INFINITY,59,181}){
            boolean invalid=false;
            try{TalusFootprint.cone(new Deposit("test:source",0,0,0,20,14,24,Cover.ROCK),distance,.9,.5);}
            catch(IllegalArgumentException e){invalid=true;}
            if(!invalid)throw new AssertionError("invalid cone facts accepted");checks++;
        }
        System.out.printf("TALUS_FOOTPRINT_TEST_OK checks=%d distinct_aprons=%d distinct_cones=%d%n",checks,shapes.size(),cones.size());
    }
}
