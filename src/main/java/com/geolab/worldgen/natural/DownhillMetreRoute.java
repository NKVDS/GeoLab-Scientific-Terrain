package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.MetreDebrisGeometry.Point;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import java.util.function.ToDoubleFunction;

/** Bounded D4 descent survey, never a carve or a certified fine drainage divide. */
public final class DownhillMetreRoute {
    public static final int MAXIMUM_COLUMNS=16_384;
    private static final int[][] DIRECTIONS={{-1,0},{0,-1},{0,1},{1,0}};
    private DownhillMetreRoute() {}

    public static List<Point> survey(StagedMetrePatch.Bounds b,Point start,Point target,
            ToDoubleFunction<Point> bed) {
        int n=Math.multiplyExact(b.width(),b.depth());
        if(n>MAXIMUM_COLUMNS)throw new IllegalStateException("UNKNOWN: fine route survey exceeds fixed work budget");
        int first=index(b,start),last=index(b,target);
        double[] heights=new double[n];Arrays.fill(heights,Double.NaN);
        int[] parent=new int[n];Arrays.fill(parent,-2);parent[first]=-1;
        record Step(int index,double height) {}
        // Search lower branches first, with stable absolute-coordinate ties.
        var frontier=new PriorityQueue<Step>(Comparator.comparingDouble(Step::height)
                .thenComparingInt(Step::index));
        frontier.add(new Step(first,height(first,b,heights,bed)));
        while(!frontier.isEmpty()) {
            PlanningCancellation.checkpoint();
            var step=frontier.remove();int i=step.index();
            if(i==last) {
                var path=new ArrayList<Point>();
                for(int k=last;k!=-1;k=parent[k])path.add(point(b,k));
                Collections.reverse(path);return List.copyOf(path);
            }
            Point p=point(b,i);
            for(int[] d:DIRECTIONS) {
                long x=(long)p.x()+d[0],z=(long)p.z()+d[1];
                if(x<b.minX()||z<b.minZ()||x>=(long)b.minX()+b.width()||z>=(long)b.minZ()+b.depth())continue;
                int j=(int)((z-b.minZ())*b.width()+x-b.minX());
                if(parent[j]!=-2)continue;
                double h=height(j,b,heights,bed);
                if(h<step.height()){parent[j]=i;frontier.add(new Step(j,h));}
            }
        }
        throw new IllegalStateException("UNKNOWN: coarse parent receiver has no surveyed strictly downhill metre route");
    }
    private static double height(int i,StagedMetrePatch.Bounds b,double[] heights,ToDoubleFunction<Point> bed) {
        if(Double.isNaN(heights[i])) {
            double value=bed.applyAsDouble(point(b,i));
            if(!Double.isFinite(value))throw new IllegalArgumentException("Nonfinite route bed");
            heights[i]=value;
        }
        return heights[i];
    }
    private static Point point(StagedMetrePatch.Bounds b,int i){return new Point(Math.addExact(b.minX(),i%b.width()),Math.addExact(b.minZ(),i/b.width()));}
    private static int index(StagedMetrePatch.Bounds b,Point p){
        long x=(long)p.x()-b.minX(),z=(long)p.z()-b.minZ();
        if(x<0||z<0||x>=b.width()||z>=b.depth())throw new IllegalArgumentException("Route endpoint outside survey");
        return (int)(z*b.width()+x);
    }
}
