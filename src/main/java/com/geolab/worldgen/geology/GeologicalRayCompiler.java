package com.geolab.worldgen.geology;

import static com.geolab.worldgen.geology.GeologicalHistory.*;
import java.util.*;

/** Backwards ray transport through the same wall displacement maps as the point reader.
 * These models only translate X or Y within each piece, so no 8192-voxel history replay is necessary. */
final class GeologicalRayCompiler {
    private record Ray(double low,double high,double x,double z,double offset,boolean sealed) {}
    static Set<Double> boundaries(GeologicalHistory h,double x,double z,int minY,int topY){
        return boundaries(h,x,z,minY,(double)topY+1,Integer.MAX_VALUE, ignored -> {});
    }
    static Set<Double> boundaries(GeologicalHistory h,double x,double z,double low,double high,int maximumCuts,
                                  java.util.function.LongConsumer work){
        return boundaries(h.layers(),h.intrusions(),h.frame(),h.unconformities(),x,z,low,high,maximumCuts,work);
    }
    static Set<Double> boundaries(GeologicalContinuousProfile.Source h,double x,double z,double low,double high,int maximumCuts,
                                  java.util.function.LongConsumer work){
        return boundaries(h.layers(),h.intrusions(),h.frame(),List.of(),x,z,low,high,maximumCuts,work);
    }
    private static Set<Double> boundaries(List<Layer> layers,List<Intrusion> intrusions,GeologicalFrame frame,
                                         List<Unconformity> unconformities,double x,double z,double low,double high,int maximumCuts,
                                         java.util.function.LongConsumer work){
        var result=new TreeSet<Double>();
        work.accept(1L+frame.changes().size());
        var start=frame.atEpoch(new Point(x,low,z),0);
        List<Ray> rays=List.of(new Ray(low,high,start.x(),start.z(),start.y()-low,false));
        for(int i=intrusions.size()-1;i>=0;i--){var d=intrusions.get(i);var next=new ArrayList<Ray>();
            for(var ray:rays){com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
                work.accept(1);
                if(ray.sealed){next.add(ray);if(next.size()>maximumCuts)throw new GeologicalContinuousProfile.IntervalLimitExceeded("Geological ray exceeds fixed cut allowance");continue;}var cuts=new TreeSet<Double>();cuts.add(ray.low);cuts.add(ray.high);
                for(double value:d.rayCuts(ray.x,ray.z)){double world=value-ray.offset;if(world>ray.low&&world<ray.high)cuts.add(world);}
                Double previous=null;for(double end:cuts){work.accept(1);result.add(end);if(previous!=null){double mid=(previous+end)/2;
                    var p=new Point(ray.x,mid+ray.offset,ray.z);boolean sealed=d.contains(p);var before=sealed?p:d.priorCountryPoint(p);
                    next.add(new Ray(previous,end,before.x(),before.z(),ray.offset+before.y()-p.y(),sealed));}previous=end;
                    if(result.size()>maximumCuts||next.size()>maximumCuts)throw new GeologicalContinuousProfile.IntervalLimitExceeded("Geological ray exceeds fixed cut allowance");}
            }rays=next;
        }
        for(var ray:rays)if(!ray.sealed){for(var layer:layers){
            work.accept(1);
            add(result,layer.baseY()-ray.offset,ray);add(result,layer.topY()-ray.offset,ray);}
            for(var u:unconformities)add(result,u.afterTopY()-ray.offset,ray);
            if(result.size()>maximumCuts)throw new GeologicalContinuousProfile.IntervalLimitExceeded("Geological ray exceeds fixed cut allowance");
        }
        return result;
    }
    private static void add(Set<Double> result,double y,Ray ray){if(y>ray.low&&y<ray.high)result.add(y);}
}
