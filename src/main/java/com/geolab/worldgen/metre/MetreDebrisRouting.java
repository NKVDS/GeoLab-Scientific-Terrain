package com.geolab.worldgen.metre;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.*;

/** Finite exact-column D8 search on the frozen post-detachment surface.
 * Shortest lattice route is a static geometric proxy, not rockfall dynamics.
 * No uphill tolerance, height reread, skipped ground cells or outside fallback. */
public final class MetreDebrisRouting {
    private MetreDebrisRouting() {}
    public enum Status { FOUND, NO_ROUTE_IN_SUPPORT, SEARCH_EXHAUSTED_UNKNOWN }
    public record Result(Status status, List<Point> points, double descentMetres, long examinedEdges, String dryFingerprint) {
        public Result { points=List.copyOf(points); }
    }
    public static Result route(StagedMetrePatch dry, Point start, Point end, int maximumSteps, long maximumEdges) {
        java.util.Objects.requireNonNull(dry);java.util.Objects.requireNonNull(start);java.util.Objects.requireNonNull(end);
        if(!contains(dry.bounds(),start)||!contains(dry.bounds(),end)||maximumSteps<1||maximumEdges<1)
            throw new IllegalArgumentException("Missing route support or fixed work budget");
        ArrayDeque<Point> queue=new ArrayDeque<>();Map<Point,Point> prior=new HashMap<>();Map<Point,Integer> steps=new HashMap<>();
        queue.add(start);steps.put(start,0);long work=0;boolean stepLimited=false;
        while(!queue.isEmpty()) {
            Point p=queue.remove();
            if(p.equals(end)) {
                List<Point> route=new ArrayList<>();Point cursor=p;
                while(cursor!=null){route.add(cursor);cursor=prior.get(cursor);}Collections.reverse(route);
                return new Result(Status.FOUND,route,dry.stagedHeight(start.x(),start.z())-dry.stagedHeight(end.x(),end.z()),work,dry.witness().patchFingerprint());
            }
            if(steps.get(p)>=maximumSteps) { stepLimited=true;continue; }
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
                if(dx==0&&dz==0)continue;
                if(work==maximumEdges)return new Result(Status.SEARCH_EXHAUSTED_UNKNOWN,List.of(),0,work,dry.witness().patchFingerprint());
                work++;
                long nx=(long)p.x()+dx,nz=(long)p.z()+dz;
                if(nx<Integer.MIN_VALUE||nx>Integer.MAX_VALUE||nz<Integer.MIN_VALUE||nz>Integer.MAX_VALUE)continue;
                Point next=new Point((int)nx,(int)nz);
                if(!contains(dry.bounds(),next)||steps.containsKey(next)
                        ||dry.stagedHeight(next.x(),next.z())>dry.stagedHeight(p.x(),p.z()))continue;
                if(dx!=0&&dz!=0) {
                    // A diagonal may not tunnel between two raised orthogonal columns.
                    double high=dry.stagedHeight(p.x(),p.z());
                    if(dry.stagedHeight(p.x()+dx,p.z())>high||dry.stagedHeight(p.x(),p.z()+dz)>high)continue;
                }
                prior.put(next,p);steps.put(next,steps.get(p)+1);queue.add(next);
            }
        }
        return new Result(stepLimited?Status.SEARCH_EXHAUSTED_UNKNOWN:Status.NO_ROUTE_IN_SUPPORT,
                List.of(),0,work,dry.witness().patchFingerprint());
    }
}
