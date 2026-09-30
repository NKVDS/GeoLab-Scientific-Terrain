package com.geolab.worldgen.v3;

import java.util.*;
import java.util.function.BiPredicate;

/** Bounded static transport corridor, not a dynamic rockfall simulation.
 * Forward stations prohibit uphill detours around the mountain. Lateral lanes
 * permit locally deflected routes, with every segment at most one block and
 * the same relief/obstruction checks as the former straight route. Coefficients
 * and the least-deflection objective are uncalibrated geometric proxies. */
public final class TalusRouting {
    private TalusRouting(){}
    public static List<TalusAccumulation.Point> route(double sx,double sz,double axis,
            double distance,double halfWidth,TalusAccumulation.Heights heights,
            BiPredicate<Double,Double> blocked){
        if(!Double.isFinite(sx)||!Double.isFinite(sz)||!Double.isFinite(axis)
                ||!Double.isFinite(distance)||distance<=0||distance>200
                ||!Double.isFinite(halfWidth)||halfWidth<0||halfWidth>32)
            throw new IllegalArgumentException("Invalid bounded talus corridor");
        int stations=(int)Math.ceil(distance/.8),lanes=(int)Math.floor(halfWidth/.6),count=lanes*2+1;
        double forward=distance/stations,ux=Math.cos(axis),uz=Math.sin(axis);
        double[] costs=new double[count],previousHeights=new double[count];
        Arrays.fill(costs,Double.POSITIVE_INFINITY);
        if(blocked.test(sx,sz))return List.of();
        costs[lanes]=0;previousHeights[lanes]=heights.at(sx,sz);
        if(!Double.isFinite(previousHeights[lanes]))return List.of();
        int[][] parents=new int[stations+1][count];
        for(int station=1;station<=stations;station++){
            double[] next=new double[count],surface=new double[count];Arrays.fill(next,Double.POSITIVE_INFINITY);
            boolean reachable=false;
            for(int lane=0;lane<count;lane++){
                if(Math.abs(lane-lanes)>station||Math.abs(lane-lanes)>stations-station)continue;
                double along=station*forward,lateral=(lane-lanes)*.6;
                double x=sx+ux*along-uz*lateral,z=sz+uz*along+ux*lateral;
                if(blocked.test(x,z))continue;
                double h=heights.at(x,z);surface[lane]=h;if(!Double.isFinite(h))continue;
                for(int prior=Math.max(0,lane-1);prior<=Math.min(count-1,lane+1);prior++){
                    if(!Double.isFinite(costs[prior])||h>previousHeights[prior]+.15)continue;
                    double midAlong=(station-.5)*forward,midLateral=((lane+prior)*.5-lanes)*.6;
                    double mx=sx+ux*midAlong-uz*midLateral,mz=sz+uz*midAlong+ux*midLateral;
                    if(blocked.test(mx,mz))continue;
                    double cost=costs[prior]+(lane==prior?0:1)+lateral*lateral*.001;
                    if(cost<next[lane]){next[lane]=cost;parents[station][lane]=prior;reachable=true;}
                }
            }
            if(!reachable)return List.of();costs=next;previousHeights=surface;
        }
        if(!Double.isFinite(costs[lanes]))return List.of();
        var points=new ArrayList<TalusAccumulation.Point>();int lane=lanes;
        for(int station=stations;station>=0;station--){
            double along=station*forward,lateral=(lane-lanes)*.6;
            double x=sx+ux*along-uz*lateral,z=sz+uz*along+ux*lateral;
            points.add(new TalusAccumulation.Point(x,z,heights.at(x,z)));
            if(station>0)lane=parents[station][lane];
        }
        Collections.reverse(points);return List.copyOf(points);
    }
}
