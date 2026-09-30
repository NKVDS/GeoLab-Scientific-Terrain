package com.geolab.worldgen.v3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Classifies the final composed ice component, not its intended variant name.
 * Bounded read-only observation used by the nearest-landform catalog. */
public final class IcePatchObservation {
    public static final int MAX_SAMPLES=8192,MAX_RADIUS=256;
    public enum Status { VISIBLE, NOT_VISIBLE, BUDGET_EXHAUSTED, MIXED_LEVEL }
    public enum Kind { SHORE_ICE, SURFACE_PATCH }
    public record Surface(boolean wet,boolean ice,double level) {}
    public record Cell(int x,int z) {}
    public record Observation(Status status,Kind kind,int x,int z,double level,int iceCells,int sampled) {
        public boolean visible(){return status==Status.VISIBLE;}
    }
    @FunctionalInterface public interface Sampler {Surface at(int x,int z);}
    private IcePatchObservation() {}
    public static Observation observe(int x,int z,Sampler sampler){return observe(x,z,sampler,MAX_SAMPLES);}
    static Observation observe(int x,int z,Sampler sampler,int budget) {
        if(budget<1||budget>MAX_SAMPLES||sampler==null)throw new IllegalArgumentException("Invalid ice observation budget");
        var root=new Cell(x,z);var start=sampler.at(x,z);
        if(!start.wet()||!start.ice()||!Double.isFinite(start.level()))return new Observation(Status.NOT_VISIBLE,null,x,z,Double.NaN,0,1);
        Map<Cell,Surface> sampled=new HashMap<>();sampled.put(root,start);
        Set<Cell> connected=new HashSet<>();connected.add(root);
        var queue=new ArrayDeque<Cell>();queue.add(root);boolean shore=false;
        while(!queue.isEmpty()) {
            var at=queue.remove();
            for(var p:new Cell[]{new Cell(at.x()-1,at.z()),new Cell(at.x()+1,at.z()),new Cell(at.x(),at.z()-1),new Cell(at.x(),at.z()+1)}) {
                if(Math.abs((long)p.x()-x)>MAX_RADIUS||Math.abs((long)p.z()-z)>MAX_RADIUS
                        ||!sampled.containsKey(p)&&sampled.size()>=budget)
                    return new Observation(Status.BUDGET_EXHAUSTED,null,x,z,start.level(),connected.size(),sampled.size());
                var s=sampled.computeIfAbsent(p,c->sampler.at(c.x(),c.z()));
                if(!s.wet()){shore=true;continue;}
                if(!Double.isFinite(s.level())||s.level()!=start.level())return new Observation(Status.MIXED_LEVEL,null,x,z,start.level(),connected.size(),sampled.size());
                if(s.ice()&&connected.add(p))queue.add(p);
            }
        }
        return new Observation(Status.VISIBLE,shore?Kind.SHORE_ICE:Kind.SURFACE_PATCH,x,z,start.level(),connected.size(),sampled.size());
    }
}
