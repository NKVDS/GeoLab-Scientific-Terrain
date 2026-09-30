package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static com.geolab.worldgen.v3.ScientificTerrainV3.Outlet;

/** Identifies an inherited cross-valley rock spur truncated by an accepted
 * valley cut. Never adds a triangular prop to the valley wall. Geometric
 * visibility thresholds are uncalibrated block-scale teaching proxies.
 * 'Before' is the inherited scaffold, not a dated preglacial reconstruction. */
public final class TruncatedSpur {
    public static final int MAX_COLUMNS=4096,MAX_PER_ROUTE=2;
    @FunctionalInterface public interface Heights {double at(int x,int z);}
    public record Surface(double rock,double top,boolean wet,boolean open){
        public Surface {if(!Double.isFinite(rock)||!Double.isFinite(top))throw new IllegalArgumentException("Nonfinite spur surface");}
        boolean exposed(){return !wet&&!open&&Math.floor(rock)==Math.floor(top);}
    }
    @FunctionalInterface public interface FinalSurface {Surface at(int x,int z);}
    public enum Kind { STRONGLY_TRUNCATED, PARTLY_TRUNCATED }
    public record Point(int x,int z){}
    public record Observation(String id,String routeId,int side,Kind kind,Point head,Point toe,double height,
                              double inheritedProminence,double removedNose,double faceRelief,double steepening,
                              double halfWidth,List<Point> retainedSpine,int exposedFaceColumns){
        public Observation {retainedSpine=List.copyOf(retainedSpine);}
    }
    public record Survey(List<Observation> observations,int columns,Map<String,Integer> rejections,boolean exhausted){
        public Survey {observations=List.copyOf(observations);rejections=Map.copyOf(rejections);}
    }
    private record Request(SpurDissection.Candidate candidate,Heights before,FinalSurface after){}
    public record Compiled(Survey survey,CausalGraph.Result causal){}
    private static final CausalGraph.Key<Request> REQUEST=new CausalGraph.Key<>("geolab:spur_observation_request",Request.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Survey> OBSERVED=new CausalGraph.Key<>("geolab:observed_truncated_spur",Survey.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(new CausalGraph.Spec("geolab:observe_truncated_spur",CausalGraph.Scale.LOCAL,CausalGraph.Kind.OBSERVATION,9,
            Map.of("request",REQUEST),Map.of("survey",OBSERVED),Map.of(),java.util.Set.of(),20000,c->{
        c.charge(20000);var r=c.read("request",Request.class);
        return new CausalGraph.Accepted(Map.of("survey",observe(r.candidate,r.before,r.after)),List.of(),20000);
    })));
    public static Compiled compile(long seed,SpurDissection.Candidate candidate,Heights before,FinalSurface after){
        String id=candidate.id()+"/final_observation";var ref=new CausalGraph.Ref(id+"/input","request");
        var b=candidate.bounds();var surveyBounds=new CausalGraph.Bounds(Math.min(b.minX(),candidate.x()-2),-64,Math.min(b.minZ(),candidate.z()-2),Math.max(b.maxX(),candidate.x()+2),320,Math.max(b.maxZ(),candidate.z()+2));
        var event=new CausalGraph.Event(id,"geolab:observe_truncated_spur",candidate.id(),Map.of("request",ref),Map.of(),surveyBounds,1);
        var result=COMPILER.evaluate(seed,1,List.of(event),Map.of(ref,new CausalGraph.External(REQUEST,new Request(candidate,before,after))));
        return new Compiled((Survey)result.facts().get(new CausalGraph.Ref(id,"survey")).value(),result);
    }
    private static final class Budget extends RuntimeException {}
    private static final class Samples {
        final Heights before;final FinalSurface after;final Map<Point,Double> old=new HashMap<>();final Map<Point,Surface> current=new HashMap<>();
        final java.util.Set<Point> columns=new java.util.HashSet<>();
        Samples(Heights before,FinalSurface after){this.before=before;this.after=after;}
        void reserve(Point p){if(!columns.contains(p)&&columns.size()>=MAX_COLUMNS)throw new Budget();columns.add(p);}
        int columns(){return columns.size();}
        double before(Point p){reserve(p);return old.computeIfAbsent(p,k->{double h=before.at(k.x,k.z);if(!Double.isFinite(h))throw new IllegalArgumentException("Nonfinite inherited spur");return h;});}
        Surface after(Point p){reserve(p);return current.computeIfAbsent(p,k->java.util.Objects.requireNonNull(after.at(k.x,k.z)));}
    }
    private record Frame(double x,double z,double tx,double tz,int side){
        Point at(double outward,double along){return new Point((int)Math.round(x-tz*side*outward+tx*along),(int)Math.round(z+tx*side*outward+tz*along));}
    }
    private TruncatedSpur(){}
    /** Exact inherited mother coordinates; no resampling grid may miss a
     * legitimate narrow spur merely because its crest falls between stations. */
    public static Survey observe(SpurDissection.Candidate c,Heights before,FinalSurface after){
        var samples=new Samples(before,after);var rejected=new HashMap<String,Integer>();
        try{
            var result=measure(c.parent(),new Frame(c.x(),c.z(),c.tx(),c.tz(),c.side()),c.outward(),c.halfWidth(),samples,rejected,c.station(),0);
            return new Survey(result==null?List.of():List.of(result),samples.columns(),rejected,false);
        }catch(Budget e){return new Survey(List.of(),samples.columns(),rejected,true);}
    }
    public static Survey survey(Outlet route,double ancientIce,Heights before,FinalSurface after){
        if(route==null||before==null||after==null||!Double.isFinite(ancientIce)||ancientIce<0||ancientIce>1)throw new IllegalArgumentException("Missing spur parent");
        var samples=new Samples(before,after);var found=new ArrayList<Observation>();var rejected=new HashMap<String,Integer>();
        if(ancientIce<.35)return new Survey(found,0,Map.of("insufficient_ice_history",1),false);
        if(Math.hypot(route.x1()-route.x0(),route.z1()-route.z0())<96)return new Survey(found,0,Map.of("short_parent_valley",1),false);
        try{
            for(int station=1;station<=9;station++)for(int side:new int[]{-1,1}){
                double t=.12+station*.075;var p=route.point(t);var a=route.point(t-.01);var b=route.point(t+.01);
                double norm=Math.hypot(b[0]-a[0],b[1]-a[1]);var frame=new Frame(p[0],p[1],(b[0]-a[0])/norm,(b[1]-a[1])/norm,side);
                double scale=route.width()*(.8+.4*t),halfWidth=Math.clamp(scale*.45,16,32);
                for(int offset=0;offset<4;offset++){
                    double outward=scale*(1.2+offset*.4);
                    var o=measure(route,frame,outward,halfWidth,samples,rejected,station,offset);
                    if(o==null)continue;
                    if(found.stream().anyMatch(v->Math.hypot(v.head.x-o.head.x,v.head.z-o.head.z)<2*Math.max(v.halfWidth,o.halfWidth))){reject(rejected,"overlapping_same_spur");continue;}
                    found.add(o);if(found.size()==MAX_PER_ROUTE)return new Survey(found,samples.columns(),rejected,false);
                }
            }
        }catch(Budget e){return new Survey(List.of(),samples.columns(),rejected,true);}
        return new Survey(found,samples.columns(),rejected,false);
    }
    private static Observation measure(Outlet route,Frame f,double outward,double halfWidth,Samples s,Map<String,Integer> rejected,int station,int offset){
        var spine=new ArrayList<Point>();double prominence=Double.POSITIVE_INFINITY;
        // Three successive inherited high cross-sections must form one rock
        // tongue pointing at the parent valley, not an isolated noise bump.
        for(int j=0;j<3;j++){
            var center=f.at(outward+j*12,0);double middle=s.before(center);
            double left=s.before(f.at(outward+j*12,-halfWidth)),right=s.before(f.at(outward+j*12,halfWidth));
            double convex=middle-Math.max(left,right);
            if(convex<3){reject(rejected,"no_inherited_spur");return null;}
            prominence=Math.min(prominence,convex);spine.add(center);
        }
        var head=spine.getFirst();var nose=f.at(outward-16,0);var toe=f.at(outward-32,0);var floor=f.at(0,0);
        var h=s.after(head);var n=s.after(nose);var foot=s.after(toe);var channel=s.after(floor);
        if(!h.exposed()||!n.exposed()||!foot.exposed()){reject(rejected,"buried_wet_or_open_face");return null;}
        double removed=s.before(nose)-n.rock,retained=s.before(head)-h.rock;
        if(removed<8||retained>3||retained<-.01){reject(rejected,"no_cut_nose_retained_head");return null;}
        // Attribute the face to the actual accepted valley envelope; later
        // unrelated cuts may destroy it, never impersonate its history.
        if(Math.abs(route.value(nose.x,nose.z)-n.rock)>2){reject(rejected,"different_process_controls_face");return null;}
        double relief=h.rock-foot.rock,oldRelief=s.before(head)-s.before(toe),steepening=(relief-oldRelief)/32;
        if(relief<18||steepening<.25||foot.rock-channel.rock<8){reject(rejected,"no_steepened_valley_side");return null;}
        for(int j=1;j<spine.size();j++){
            var center=spine.get(j);var current=s.after(center);
            if(!current.exposed()||s.before(center)-current.rock>3){reject(rejected,"mother_spine_removed");return null;}
        }
        // The surviving front must also narrow toward its head in actual
        // height, rather than a rectangular rock stripe painted on a slope.
        double left=s.after(f.at(outward,-halfWidth)).rock,right=s.after(f.at(outward,halfWidth)).rock;
        if(h.rock-Math.max(left,right)<3){reject(rejected,"final_spur_erased");return null;}
        int face=0,attributed=0;
        for(int row=1;row<=3;row++)for(int lane=-2;lane<=2;lane++){
            var p=f.at(outward-row*8,lane*halfWidth*.15);var surface=s.after(p);
            if(surface.exposed())face++;
            if(Math.abs(surface.rock-route.value(p.x,p.z))<=2)attributed++;
        }
        if(face<12||attributed<12){reject(rejected,"face_area_buried_or_replaced");return null;}
        Kind kind=removed/relief>=.55?Kind.STRONGLY_TRUNCATED:Kind.PARTLY_TRUNCATED;
        return new Observation(route.id()+"/spur/"+station+"/"+f.side+"/"+offset,route.id(),f.side,kind,head,toe,h.top,prominence,removed,relief,steepening,halfWidth,spine,face);
    }
    private static void reject(Map<String,Integer> rejected,String reason){rejected.merge(reason,1,Integer::sum);}
}
