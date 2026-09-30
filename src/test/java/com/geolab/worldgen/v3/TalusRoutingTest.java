package com.geolab.worldgen.v3;

import java.util.List;
import java.util.function.BiPredicate;

public final class TalusRoutingTest {
    public static void main(String[] args){
        TalusAccumulation.Heights slope=(x,z)->250-x*.6;
        BiPredicate<Double,Double> block=(x,z)->x>35&&x<48&&Math.abs(z)<5;
        var route=TalusRouting.route(0,0,0,100,16,slope,block);
        check(!route.isEmpty(),"bounded downhill detour exists");
        check(route.stream().anyMatch(p->Math.abs(p.z())>=5),"not a straight template");
        verify(route,block,slope);
        check(route.equals(TalusRouting.route(0,0,0,100,16,slope,block)),"deterministic tie breaking");
        check(TalusRouting.route(0,0,0,100,0,slope,block).isEmpty(),"cannot ignore a real obstacle");
        check(TalusRouting.route(0,0,0,100,16,slope,(x,z)->x>35&&x<48).isEmpty(),"closed corridor remains absent");
        check(TalusRouting.route(0,0,0,100,16,(x,z)->x,(x,z)->false).isEmpty(),"no uphill route");
        var straight=TalusRouting.route(0,0,0,100,16,slope,(x,z)->false);
        check(straight.stream().allMatch(p->p.z()==0),"unobstructed route is not artificially bent");
        var rotated=TalusRouting.route(0,0,Math.PI/2,100,16,(x,z)->250-z*.6,
                (x,z)->z>35&&z<48&&Math.abs(x)<5);
        check(!rotated.isEmpty(),"orientation independent");
        verify(rotated,(x,z)->z>35&&z<48&&Math.abs(x)<5,(x,z)->250-z*.6);
        System.out.println("TALUS_ROUTING_TEST_OK");
    }
    private static void verify(List<TalusAccumulation.Point> route,BiPredicate<Double,Double> block,TalusAccumulation.Heights heights){
        check(route.size()<=257,"compiler work bound");
        for(int i=0;i<route.size();i++){
            var p=route.get(i);check(!block.test(p.x(),p.z()),"point outside reservation");
            check(p.height()==heights.at(p.x(),p.z()),"actual host height");
            if(i==0)continue;var prev=route.get(i-1);
            check(Math.hypot(p.x()-prev.x(),p.z()-prev.z())<=1.000001,"no skipped blocks");
            check(p.height()<=prev.height()+.15,"existing downhill constraint");
            check(!block.test((p.x()+prev.x())*.5,(p.z()+prev.z())*.5),"segment midpoint outside reservation");
        }
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
}
