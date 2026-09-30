package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Comparator;
import java.util.Map;
import static com.geolab.worldgen.v3.StaticFractureNetwork.*;

/** Converts qualified buried route segments to thin vertical joint openings,
 * rather than globally inflating them into round tunnels. Correlated aperture
 * variation is only a display proxy; no measured joint aperture is inferred. */
public final class FractureAperturePlan {
    public record Plan(List<Voxel> additions,int surveyed,int rejected,boolean budgetLimited,CausalGraph.Result causal) {
        public Plan{additions=List.copyOf(additions);}
    }
    private record Evidence(List<Voxel> additions,int surveyed,int rejected,boolean limited) {
        private Evidence{additions=List.copyOf(additions);}
    }
    private static final CausalGraph.Key<Evidence> SURVEY=new CausalGraph.Key<>("geolab:fracture_aperture_survey",Evidence.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Evidence> APERTURE=new CausalGraph.Key<>("geolab:fracture_aperture",Evidence.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(new CausalGraph.Spec("geolab:observe_fracture_aperture",CausalGraph.Scale.LOCAL,CausalGraph.Kind.OBSERVATION,6,
            Map.of("survey",SURVEY),Map.of("aperture",APERTURE),Map.of(),Set.of(),MAX_VOXELS,c->{
                var evidence=c.read("survey",Evidence.class);c.charge(evidence.surveyed());
                return new CausalGraph.Accepted(Map.of("aperture",evidence),List.of(),evidence.surveyed());
            })));
    private FractureAperturePlan() {}
    public static Plan observe(Set<Voxel> route,Voxel source,Voxel spring,Sampler host,long seed,int capacity) {
        return observe("geolab:fracture_aperture",route,source,spring,host,seed,capacity);
    }
    public static Plan observe(String id,Set<Voxel> route,Voxel source,Voxel spring,Sampler host,long seed,int capacity) {
        if(route.size()>MAX_VOXELS||capacity<0||capacity>MAX_VOXELS)throw new IllegalArgumentException("Invalid aperture budget");
        var order=Comparator.comparingInt(Voxel::x).thenComparingInt(Voxel::y).thenComparingInt(Voxel::z);
        List<Voxel> sorted=route.stream().sorted(order).toList();Set<Voxel> added=new HashSet<>();int surveyed=0,rejected=0;
        boolean limited=false;
        for(var v:sorted) {
            // Keep inlet and outlet throats separate from buried joint seams.
            if(v.y()>spring.y()-3||distance(v,source)<8||distance(v,spring)<8)continue;
            var h=host.at(v.x(),v.z());surveyed++;
            double field=field(v.x(),v.z(),seed);
            if(h.jointDensity()<.06||h.obstruction()||v.y()>=h.sedimentBottom()-1||field<1-h.jointDensity()){rejected++;continue;}
            int height=h.jointDensity()*field>.55?2:1;
            // A seam is elongated vertically, not a two/three-block diameter
            // tube. The unchanged route already follows the joint cost field.
            for(int dy=1;dy<=height;dy++) {
                var below=new Voxel(v.x(),v.y()-dy,v.z());
                if(below.y()< -58||below.y()+2>h.surface()||h.conductivity(below.y())<=0){rejected++;break;}
                if(route.contains(below)||added.contains(below))continue;
                if(added.size()>=capacity){limited=true;break;}
                added.add(below);
            }
        }
        var evidence=new Evidence(added.stream().sorted(order).toList(),surveyed,rejected,limited);
        double minX=Math.min(source.x(),spring.x()),maxX=Math.max(source.x(),spring.x()),minZ=Math.min(source.z(),spring.z()),maxZ=Math.max(source.z(),spring.z());
        for(var v:route){minX=Math.min(minX,v.x());maxX=Math.max(maxX,v.x());minZ=Math.min(minZ,v.z());maxZ=Math.max(maxZ,v.z());}
        var bounds=new CausalGraph.Bounds(minX-1,-64,minZ-1,maxX+1,320,maxZ+1);
        var ref=new CausalGraph.Ref(id+"/aperture_survey","survey");
        var event=new CausalGraph.Event(id+"/aperture_observation","geolab:observe_fracture_aperture",id,Map.of("survey",ref),Map.of(),bounds,1);
        var causal=COMPILER.evaluate(seed,1,List.of(event),Map.of(ref,new CausalGraph.External(SURVEY,evidence)));
        var accepted=(CausalGraph.Accepted)causal.events().getFirst().outcome();
        var output=(Evidence)accepted.facts().get("aperture");
        return new Plan(output.additions(),output.surveyed(),output.rejected(),output.limited(),causal);
    }
    private static int distance(Voxel a,Voxel b){return Math.abs(a.x()-b.x())+Math.abs(a.y()-b.y())+Math.abs(a.z()-b.z());}
    /** Smooth world-coordinate field: no per-voxel coin flips or chunk seams. */
    static double field(int x,int z,long seed) {
        int gx=Math.floorDiv(x,16),gz=Math.floorDiv(z,16);
        double fx=Math.floorMod(x,16)/16.0,fz=Math.floorMod(z,16)/16.0;
        fx=fx*fx*(3-2*fx);fz=fz*fz*(3-2*fz);
        double a=noise(gx,gz,seed),b=noise(gx+1,gz,seed),c=noise(gx,gz+1,seed),d=noise(gx+1,gz+1,seed);
        return (a+(b-a)*fx)*(1-fz)+(c+(d-c)*fx)*fz;
    }
    private static double noise(int x,int z,long seed) {
        long h=seed^((long)x<<32)^z;h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;h=(h^(h>>>27))*0x94d049bb133111ebL;h^=h>>>31;
        return (h>>>11)*0x1.0p-53;
    }
}
