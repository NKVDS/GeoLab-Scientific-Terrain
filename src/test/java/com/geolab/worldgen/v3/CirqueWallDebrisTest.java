package com.geolab.worldgen.v3;

import java.util.*;

public final class CirqueWallDebrisTest {
    public static void main(String[] args){
        var conditions=new FiveScaleAtlas.Conditions(.6,.7,.5,.3,.7,.8,.3,.1);
        var sectors=new HashSet<String>();var sizes=new HashSet<Double>();int absent=0,proposed=0;
        for(int i=0;i<256;i++){
            var c=new ScientificTerrainV3.Cut("test:wall/"+i,0,0,120,50,i*.07,.9,2);
            var proposals=CirqueWallDebris.propose(81,c,conditions);
            if(!proposals.equals(CirqueWallDebris.propose(81,c,conditions)))throw new AssertionError("unstable wall event stream");
            if(proposals.isEmpty())absent++;
            for(var d:proposals){
                proposed++;sectors.add(d.id().substring(d.id().lastIndexOf('/')));sizes.add(d.length());
                double gx=c.value(d.x()+1,d.z())-c.value(d.x()-1,d.z()),gz=c.value(d.x(),d.z()+1)-c.value(d.x(),d.z()-1);
                if(gx*Math.cos(d.axis())+gz*Math.sin(d.axis())>=0)throw new AssertionError("wall-foot fan not directed down inherited wall");
                if(d.shape()!=ScientificTerrainV3.DepositShape.TALUS_FAN||d.thickness()>5.5)throw new AssertionError("not a bounded small fan");
            }
        }
        if(absent==0||sectors.size()!=3||sizes.size()<20)throw new AssertionError("compulsory same-side/same-size debris");
        var barren=new FiveScaleAtlas.Conditions(.6,.1,.5,.3,.7,.1,.3,.1);
        if(!CirqueWallDebris.propose(81,new ScientificTerrainV3.Cut("test:bare",0,0,120,50,0,1,2),barren).isEmpty())throw new AssertionError("unjustified source");
        System.out.printf("CIRQUE_WALL_DEBRIS_TEST_OK parents=256 proposed=%d absent=%d sectors=%s sizes=%d%n",proposed,absent,sectors,sizes.size());
    }
}
