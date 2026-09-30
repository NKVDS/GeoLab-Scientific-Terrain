package com.geolab.worldgen.v3;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;
public final class DepositFootprintTest{
    public static void main(String[] args){
        int checks=0;
        var narrow=new Deposit("geolab:strip",0,0,0,60,4,3,Cover.TILL,DepositShape.MORAINIC_RIDGE);
        var separate=new Deposit("geolab:source",0,30,0,15,10,4,Cover.ROCK);
        if(DepositFootprint.intersects(narrow,separate))throw new AssertionError("Empty part of broad bounding circle is not occupied sediment");checks++;
        for(int z=-60;z<=60;z+=3)for(int x=-90;x<=90;x+=3){
            var source=new Deposit("geolab:source",x,z,.4,15,10,4,Cover.ROCK);boolean expected=false;
            for(int pz=z-20;pz<=z+20;pz++)for(int px=x-20;px<=x+20;px++)if(source.addition(px,pz)>0&&narrow.addition(px,pz)>0)expected=true;
            if(DepositFootprint.intersects(source,narrow)!=expected||DepositFootprint.intersects(narrow,source)!=expected)throw new AssertionError("Exact symmetric column reservation");checks++;
        }
        System.out.println("DEPOSIT_FOOTPRINT_TEST_OK checks="+checks);
    }
}
