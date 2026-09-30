package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Static differential-erosion grades on existing tributary routes. These are
 * bounded teaching proxies, not inferred ice thickness or resolved lithology. */
public final class ValleyLongProfile {
    public enum Kind { HANGING_TRIBUTARY, ROCK_BAR_STEPS }
    public record Knot(double along,double descent) {
        public Knot {if(!Double.isFinite(along)||!Double.isFinite(descent)||along<0||along>1||descent<0||descent>1)throw new IllegalArgumentException("Invalid grade knot");}
    }
    public record Grade(String id,Kind kind,List<Knot> knots) {
        public Grade {
            knots=List.copyOf(knots);
            if(id==null||kind==null||knots.size()<4||!knots.getFirst().equals(new Knot(0,0))||!knots.getLast().equals(new Knot(1,1)))throw new IllegalArgumentException("Invalid inherited grade endpoints");
            for(int i=1;i<knots.size();i++)if(knots.get(i).along<=knots.get(i-1).along||knots.get(i).descent<knots.get(i-1).descent)throw new IllegalArgumentException("Grade must connect monotonically downstream");
        }
        public double fraction(double t){
            t=Math.max(0,Math.min(1,t));
            for(int i=1;i<knots.size();i++)if(t<=knots.get(i).along){
                Knot a=knots.get(i-1),b=knots.get(i);double u=(t-a.along)/(b.along-a.along);
                return a.descent+(b.descent-a.descent)*u*u*(3-2*u);
            }
            return 1;
        }
        public String label(){return "geolab:"+kind.name().toLowerCase(java.util.Locale.ROOT);}
    }
    public record Plan(List<ScientificTerrainV3.Outlet> outlets,CausalGraph.Result causal){public Plan{outlets=List.copyOf(outlets);}}
    public record Measurement(boolean visible,double x,double z,double height,double relief,int visibleSteps){}
    @FunctionalInterface public interface Heights {double at(double x,double z);}
    public static final CausalGraph.Key<ScientificTerrainV3.Outlet> ROUTE=new CausalGraph.Key<>("geolab:tributary_route",ScientificTerrainV3.Outlet.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Grade> GRADE=new CausalGraph.Key<>("geolab:valley_long_grade",Grade.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(spec()));
    private ValleyLongProfile(){}

    public static Plan compile(long seed,String owner,List<ScientificTerrainV3.Outlet> routes,FiveScaleAtlas.Conditions conditions,double weight){
        var facts=new java.util.LinkedHashMap<CausalGraph.Ref,CausalGraph.External>();
        facts.put(new CausalGraph.Ref(owner,"ice"),new CausalGraph.External(CirqueFloorIncision.ICE,conditions.ancientIce()));
        facts.put(new CausalGraph.Ref(owner,"joints"),new CausalGraph.External(CirqueFloorIncision.JOINTS,conditions.jointDensity()));
        List<CausalGraph.Event> events=new ArrayList<>();
        for(var route:routes){
            var ref=new CausalGraph.Ref(route.id(),"route");facts.put(ref,new CausalGraph.External(ROUTE,route));
            double margin=route.width()*2;
            events.add(new CausalGraph.Event(route.id()+"/long_profile","geolab:differential_valley_erosion",owner,
                    Map.of("route",ref,"ice",new CausalGraph.Ref(owner,"ice"),"joints",new CausalGraph.Ref(owner,"joints")),
                    Map.of("selection_weight",weight,"contrast",1.0),
                    new CausalGraph.Bounds(Math.min(route.x0(),route.x1())-margin,-64,Math.min(route.z0(),route.z1())-margin,Math.max(route.x0(),route.x1())+margin,320,Math.max(route.z0(),route.z1())+margin),1));
        }
        var causal=COMPILER.evaluate(seed,1,events,facts);Map<String,Grade> grades=new java.util.HashMap<>();
        for(var e:causal.events())if(e.outcome() instanceof CausalGraph.Accepted a)grades.put(e.event().id(),(Grade)a.facts().get("grade"));
        List<ScientificTerrainV3.Outlet> shaped=new ArrayList<>();
        for(var r:routes)shaped.add(new ScientificTerrainV3.Outlet(r.id(),r.x0(),r.z0(),r.x1(),r.z1(),r.h0(),r.h1(),r.width(),grades.get(r.id()+"/long_profile")));
        return new Plan(shaped,causal);
    }
    public static CausalGraph.Spec spec(){
        return new CausalGraph.Spec("geolab:differential_valley_erosion",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.PROCESS,3,
                Map.of("route",ROUTE,"ice",CirqueFloorIncision.ICE,"joints",CirqueFloorIncision.JOINTS),Map.of("grade",GRADE),
                Map.of("selection_weight",new CausalGraph.Parameter(CausalGraph.Unit.RATIO,0,1),"contrast",new CausalGraph.Parameter(CausalGraph.Unit.RATIO,.5,1)),
                Set.of(CausalGraph.Channel.BEDROCK),8,c->{
            var r=c.read("route",ScientificTerrainV3.Outlet.class);double ice=c.read("ice",Double.class),joints=c.read("joints",Double.class);
            double weight=c.parameter("selection_weight"),contrast=c.parameter("contrast");
            if(r.grade()!=null)throw new IllegalArgumentException("Long profile must consume an unshaped route");
            double relief=r.h0()-r.h1(),length=Math.hypot(r.x1()-r.x0(),r.z1()-r.z0());
            if(ice<.35||relief<24||length<120||relief/length>.65)return new CausalGraph.Absent("insufficient_ice_tributary_relief_or_length",1);
            if(c.random("occupancy",0)>=weight)return new CausalGraph.Absent("near_continuous_tributary_grade",1);
            Kind kind=c.random("style",0)<.2+.5*joints?Kind.ROCK_BAR_STEPS:Kind.HANGING_TRIBUTARY;
            List<Knot> knots=new ArrayList<>();knots.add(new Knot(0,0));
            if(kind==Kind.HANGING_TRIBUTARY){
                double lip=.5+.12*c.random("lip",0),toe=lip+.13+.05*c.random("toe",0);
                knots.add(new Knot(lip,blend(lip,.08+.06*(1-ice),contrast)));
                knots.add(new Knot(toe,blend(toe,.87,contrast)));
            }else{
                double a=.14+.05*c.random("band",0),b=a+.075+.035*c.random("band",1);
                double d=.53+.07*c.random("band",2),e=d+.075+.035*c.random("band",3);
                knots.add(new Knot(a,blend(a,.045,contrast)));knots.add(new Knot(b,blend(b,.39,contrast)));
                knots.add(new Knot(d,blend(d,.44,contrast)));knots.add(new Knot(e,blend(e,.87,contrast)));
            }
            knots.add(new Knot(1,1));Grade grade=new Grade(c.eventId(),kind,knots);
            // Zero is deliberate: the existing incision operator consumes this
            // grade and the material stage measures actual combined excavation.
            return new CausalGraph.Accepted(Map.of("grade",grade),List.of(new CausalGraph.Effect(CausalGraph.Channel.BEDROCK,c.support(),0)),2);
        });
    }
    public static Measurement measure(ScientificTerrainV3.Outlet route,Heights heights){
        if(route.grade()==null)return new Measurement(false,route.x0(),route.z0(),heights.at(route.x0(),route.z0()),0,0);
        var knots=route.grade().knots();int visible=0;double bestDrop=0,bx=route.x0(),bz=route.z0(),bh=heights.at(bx,bz);
        double length=Math.hypot(route.x1()-route.x0(),route.z1()-route.z0());
        for(int i=1;i<knots.size();i++){
            Knot a=knots.get(i-1),b=knots.get(i);
            if(b.descent-a.descent<.25)continue;
            double[] p=route.point(a.along),q=route.point(b.along);double h=heights.at(p[0],p[1]),low=heights.at(q[0],q[1]);
            double drop=h-low,grade=drop/(length*(b.along-a.along));
            // Compare the local lip tread, not a long chord back through the
            // upstream cirque basin (which can legitimately rise to its sill).
            double interval=Math.min(.04,a.along*.25);
            var before=route.point(a.along-interval);double upstream=Math.abs(heights.at(before[0],before[1])-h)/(interval*length);
            // Report only surviving, exposed shelf/riser geometry. Another
            // valley or later sediment may have erased the accepted intent.
            if(drop>=8&&grade>=.25&&grade>=2*upstream&&Math.abs(h-route.longitudinalHeight(a.along))<=7){
                visible++;if(drop>bestDrop){bestDrop=drop;bx=p[0];bz=p[1];bh=h;}
            }
        }
        boolean present=route.grade().kind()==Kind.ROCK_BAR_STEPS?visible>=2:visible>=1;
        return new Measurement(present,bx,bz,bh,bestDrop,visible);
    }
    private static double blend(double linear,double shaped,double contrast){return linear+(shaped-linear)*contrast;}
}
