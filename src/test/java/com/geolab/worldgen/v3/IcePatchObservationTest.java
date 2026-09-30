package com.geolab.worldgen.v3;

import java.util.Set;
import java.util.HashMap;
import static com.geolab.worldgen.v3.IcePatchObservation.*;
public final class IcePatchObservationTest {
    private static int checks;
    public static void main(String[] args) {
        Set<Cell> ice=Set.of(new Cell(0,0),new Cell(1,0),new Cell(1,1),new Cell(4,4));
        var calls=new HashMap<Cell,Integer>();
        Sampler scene=(x,z)->{calls.merge(new Cell(x,z),1,Integer::sum);return new Surface(Math.abs(x)<=5&&Math.abs(z)<=5,ice.contains(new Cell(x,z)),100);};
        var patch=observe(0,0,scene);
        check(patch.visible()&&patch.kind()==Kind.SURFACE_PATCH&&patch.iceCells()==3,"complete isolated patch excludes disconnected ice");
        check(calls.size()==patch.sampled()&&calls.values().stream().allMatch(n->n==1),"each actual column sampled once");
        Sampler shore=(x,z)->new Surface(x>=0,ice.contains(new Cell(x,z)),100);
        var attached=observe(0,0,shore);check(attached.visible()&&attached.kind()==Kind.SHORE_ICE,"final dry-shore contact determines classification");
        check(observe(-2,-2,scene).status()==Status.NOT_VISIBLE,"planned names cannot create an ice target");
        check(observe(0,0,scene,2).status()==Status.BUDGET_EXHAUSTED,"bounded observation is not a false successful label");
        Sampler levels=(x,z)->new Surface(true,ice.contains(new Cell(x,z)),x==1?101:100);
        check(observe(0,0,levels).status()==Status.MIXED_LEVEL,"unequal water planes not silently merged");
        var again=observe(0,0,shore);check(again.equals(attached),"deterministic classification and anchor");
        System.out.println("ICE_PATCH_OBSERVATION_TEST_OK checks="+checks);
    }
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
