package com.geolab.worldgen.v3;

import java.util.List;
import static com.geolab.worldgen.v3.BroadTroughObservation.*;

public final class BroadTroughObservationTest {
    private static int assertions;
    private static Route route(double length,double ice){return new Route("test:glacial_route",List.of(new Point(0,0),new Point(length,0)),96,ice);}
    private static double trough(double x,double z){return 100-.03*x+80*(Math.sqrt(1+z*z/(96*96))-1);}
    public static void main(String[] args){
        var r=route(96,.8);var positive=observe(r,BroadTroughObservationTest::trough);
        check(positive.visible()&&positive.sections()==5&&positive.continuousLength()==96,"complete continuous trough");
        check(positive.floorWidth()>60&&positive.wallRelief()>=16,"measured width and relief");
        check(!observe(r,(x,z)->100+.3*Math.abs(z)).visible(),"V valley not U trough");
        check(!observe(r,(x,z)->100).visible(),"flat plateau not valley");
        check(!observe(r,(x,z)->100+.3*z).visible(),"one-sided slope not two walls");
        check(!observe(r,(x,z)->z<0?100:trough(x,z)).visible(),"missing side wall");
        check(!observe(r,(x,z)->Math.abs(z)<10?100:160).visible(),"narrow slot lacks broad floor");
        check(!observe(r,(x,z)->trough(x,z)+(x>30&&x<70?35:0)).visible(),"interrupted reach");
        check(!observe(r,(x,z)->trough(x,z)+(x>=48?35:0)).visible(),"longitudinal step not continuous broad reach");
        check(!observe(r,(x,z)->trough(x,z)+.8*x).visible(),"steep longitudinal route");
        check(!observe(r,(x,z)->Double.NaN).visible(),"nonfinite field fails closed");
        check(!observe(r,(x,z)->Double.POSITIVE_INFINITY).visible(),"infinite field fails closed");
        check(!observe(route(95,.8),BroadTroughObservationTest::trough).visible(),"short isolated bowl");
        check(!observe(route(96,.1),BroadTroughObservationTest::trough).visible(),"no glacial provenance");
        for(int turn=0;turn<12;turn++){
            double angle=turn*Math.PI/6,tx=Math.cos(angle),tz=Math.sin(angle),ox=-1500,oz=-1700;
            var rotated=new Route("test:rotated",List.of(new Point(ox,oz),new Point(ox+96*tx,oz+96*tz)),96,.8);
            check(observe(rotated,(x,z)->trough((x-ox)*tx+(z-oz)*tz,-(x-ox)*tz+(z-oz)*tx)).visible(),"rotation/negative coordinates");
        }
        var later=observe(route(256,.8),(x,z)->x<96?100:trough(x,z));
        check(later.visible()&&later.x()>=96,"bounded search finds later valid reach");
        check(positive.equals(observe(r,BroadTroughObservationTest::trough)),"deterministic repeated observation");
        invalid(()->route(5000,.8));invalid(()->route(96,Double.NaN));
        invalid(()->new Point(Double.NaN,1));
        invalid(()->new Route("test:bad",List.of(new Point(0,0),new Point(0,0)),96,.8));
        invalid(()->new Route("test:bad",List.of(new Point(0,0),new Point(100,0)),Double.NaN,.8));
        System.out.println("BROAD_TROUGH_OBSERVATION_TEST_OK assertions="+assertions);
    }
    private static void invalid(Runnable r){try{r.run();throw new AssertionError("invalid input accepted");}catch(IllegalArgumentException expected){assertions++;}}
    private static void check(boolean ok,String why){assertions++;if(!ok)throw new AssertionError(why);}
}
