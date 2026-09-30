package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.List;

/** Read-only recognition of surviving trough geometry on an inherited glacial route.
 * Qualitative source: NPS /articles/ushapedvalleysfjordshangingvalleys.htm.
 * Block thresholds are conservative teaching proxies, not calibrated field criteria.
 * No terrain is changed to make a classification succeed.
 */
public final class BroadTroughObservation {
    private BroadTroughObservation() {}
    @FunctionalInterface public interface Heights { double at(double x, double z); }
    public record Point(double x, double z) {
        public Point { if (!Double.isFinite(x) || !Double.isFinite(z)) throw new IllegalArgumentException("Nonfinite route point"); }
    }
    public record Route(String id, List<Point> points, double scale, double ancientIce) {
        public Route {
            points = List.copyOf(points);
            if (id == null || id.isBlank() || points.size() < 2 || points.size() > 257
                    || !Double.isFinite(scale) || scale < 64 || scale > 160
                    || !Double.isFinite(ancientIce) || ancientIce < 0 || ancientIce > 1)
                throw new IllegalArgumentException("Invalid inherited trough route");
            double total=0;
            for (int i=1;i<points.size();i++) {
                double d=distance(points.get(i-1),points.get(i));
                if (!Double.isFinite(d) || d<1e-6) throw new IllegalArgumentException("Degenerate route segment");
                total+=d;
            }
            if (!Double.isFinite(total) || total>4096) throw new IllegalArgumentException("Unbounded route");
        }
        public static Route from(DrainageGeometry.Path path, double ancientIce) {
            List<Point> points=new ArrayList<>();
            for(int i=0;i<path.samples();i++)points.add(new Point(path.x(i),path.z(i)));
            return new Route("geolab:drainage/"+path.id(),points,path.width()*1.65,ancientIce);
        }
    }
    public record Observation(boolean visible, double x, double z, double height,
                              int sections, double floorWidth, double wallRelief,
                              double continuousLength, String reason) {}
    private record Frame(double x,double z,double tx,double tz) {}
    private record Section(boolean accepted,double height,double wallRelief) {}
    public static final int SECTION_COUNT=5;
    public static final double SECTION_SPACING=24, WINDOW_LENGTH=96;

    public static Observation observe(Route route, Heights heights) {
        if(route.ancientIce()<.35)return absent("insufficient_inherited_ice");
        double[] cumulative=new double[route.points().size()];
        for(int i=1;i<cumulative.length;i++)cumulative[i]=cumulative[i-1]+distance(route.points().get(i-1),route.points().get(i));
        double length=cumulative[cumulative.length-1];
        if(length<WINDOW_LENGTH)return absent("short_route");
        // At most 63 windows for the bounded route, early-out on failed sections.
        for(double start=0;start+WINDOW_LENGTH<=length+1e-8;start+=64) {
            Frame previous=null, middle=null; double previousHeight=0, middleHeight=0, relief=Double.POSITIVE_INFINITY;
            int accepted=0;
            for(int i=0;i<SECTION_COUNT;i++) {
                Frame frame=frame(route,cumulative,start+i*SECTION_SPACING);
                if(previous!=null && previous.tx*frame.tx+previous.tz*frame.tz<.85)break;
                Section section=section(frame,route.scale(),heights);
                if(!section.accepted || previous!=null && Math.abs(section.height-previousHeight)>SECTION_SPACING*.35)break;
                accepted++;relief=Math.min(relief,section.wallRelief);
                if(i==SECTION_COUNT/2){middle=frame;middleHeight=section.height;}
                previous=frame;previousHeight=section.height;
            }
            if(accepted==SECTION_COUNT)return new Observation(true,Math.round(middle.x),Math.round(middle.z),middleHeight,
                    accepted,.7*route.scale(),relief,WINDOW_LENGTH,"observed_wide_floor_two_walls_continuous_reach");
        }
        return absent("no_surviving_continuous_trough");
    }
    private static Section section(Frame frame,double scale,Heights heights) {
        double[] floor=new double[5]; double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
        for(int i=0;i<5;i++){
            floor[i]=sample(frame,(i-2)*.175*scale,heights);
            if(!Double.isFinite(floor[i]))return new Section(false,0,0);
            min=Math.min(min,floor[i]);max=Math.max(max,floor[i]);
        }
        if(max-min>10)return new Section(false,0,0);
        double relief=Double.POSITIVE_INFINITY;
        for(int sign:new int[]{-1,1}) {
            double edge=floor[sign<0?0:4], previous=edge, outer=edge;
            double innerGrade=Math.abs(edge-floor[2])/(.35*scale);
            for(int j=1;j<=4;j++){
                outer=sample(frame,sign*(.35+j*.2625)*scale,heights);
                if(!Double.isFinite(outer)||outer<previous-3)return new Section(false,0,0);
                previous=outer;
            }
            double wallRise=outer-max, wallGrade=(outer-edge)/(1.05*scale);
            if(wallRise<16 || wallGrade<.18 || wallGrade<2*innerGrade)return new Section(false,0,0);
            relief=Math.min(relief,wallRise);
        }
        return new Section(true,floor[2],relief);
    }
    private static double sample(Frame f,double across,Heights h){
        return Math.floor(h.at(Math.round(f.x-f.tz*across),Math.round(f.z+f.tx*across)));
    }
    private static Frame frame(Route route,double[] cumulative,double along){
        int i=1;while(i<cumulative.length-1 && cumulative[i]<along)i++;
        Point a=route.points().get(i-1),b=route.points().get(i);double length=cumulative[i]-cumulative[i-1];
        double t=Math.max(0,Math.min(1,(along-cumulative[i-1])/length));
        return new Frame(a.x+(b.x-a.x)*t,a.z+(b.z-a.z)*t,(b.x-a.x)/length,(b.z-a.z)/length);
    }
    private static Observation absent(String reason){return new Observation(false,0,0,0,0,0,0,0,reason);}
    private static double distance(Point a,Point b){return Math.hypot(b.x-a.x,b.z-a.z);}
}
