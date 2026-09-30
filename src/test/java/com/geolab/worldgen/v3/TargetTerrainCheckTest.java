package com.geolab.worldgen.v3;

import java.util.*;
import static com.geolab.worldgen.v3.TargetTerrainCheck.*;

public final class TargetTerrainCheckTest {
    private static int count;
    private static void check(boolean ok){count++;if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        var bed=new Witness(-2251,111,-2225,State.SOLID,false);
        var wet=new Witness(-2251,117,-2225,State.WATER,false);
        var dry=new Witness(-2251,144,-2225,State.AIR,false);
        var plan=List.of(bed,wet,dry);
        check(verify(plan,Witness::expected).matches());
        for(var w:plan)for(var actual:State.values())if(actual!=w.expected()){
            var result=verify(plan,p->p.equals(w)?actual:p.expected());
            check(!result.matches()&&result.mismatch().equals(w)&&result.actual()==actual);
        }
        var snow=new Witness(-1,201,0,State.AIR,true);
        check(verify(List.of(snow),w->State.SNOW).matches());
        check(verify(List.of(snow),w->State.AIR).matches());
        check(!verify(List.of(snow),w->State.SOLID).matches());
        check(!verify(List.of(new Witness(0,120,0,State.ICE,false)),w->State.WATER).matches());
        check(verify(plan,w->w.equals(bed)?State.AIR:w.expected()).checked()==1);
        try{verify(List.of(),Witness::expected);throw new AssertionError();}catch(IllegalArgumentException expected){count++;}
        try{verify(Collections.nCopies(MAX_WITNESSES+1,bed),Witness::expected);throw new AssertionError();}catch(IllegalArgumentException expected){count++;}
        System.out.println("TARGET_TERRAIN_CHECK_TEST_OK assertions="+count);
    }
}
