package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Residual rock between adjacent cirques, never an additive ridge wall.
 * External geomorphology attribution remains pending source verification.
 * Geometry/coefficients are bounded teaching proxies, not ice mechanics. */
public final class ResidualRidgeNetwork {
    @FunctionalInterface public interface Heights {double at(double x,double z);}
    public record Point(double x,double z,double height){public Point{finite(x,z,height);}}
    public record Hit(double x,double z,double height,double along,double distance,double tx,double tz){}
    public enum NotchKind { COL, BREACH }
    public record Notch(String id,NotchKind kind,double along,double radius,double width,double depth){
        public Notch{
            identity(id);java.util.Objects.requireNonNull(kind);finite(along,radius,width,depth);
            if(along<=0||radius<4||radius>24||width<8||width>64||depth<4||depth>60)throw new IllegalArgumentException("Invalid ridge notch");
        }
    }
    public static final class Crest {
        private final String id;private final ScientificTerrainV3.Cut left,right;private final List<Point> points;
        private final double[] distances;private final CausalGraph.Bounds bounds;
        public Crest(String id,ScientificTerrainV3.Cut left,ScientificTerrainV3.Cut right,List<Point> points){
            identity(id);this.id=id;this.left=java.util.Objects.requireNonNull(left);this.right=java.util.Objects.requireNonNull(right);this.points=List.copyOf(points);
            if(left.id().equals(right.id())||points.size()<4||points.size()>25)throw new IllegalArgumentException("Ridge needs two distinct cirques and a finite crest");
            finite(left.x(),left.z(),left.floor(),right.x(),right.z(),right.floor());
            distances=new double[points.size()];double minX=Double.POSITIVE_INFINITY,minZ=minX,maxX=-minX,maxZ=-minX;
            for(int i=0;i<points.size();i++){
                var p=points.get(i);minX=Math.min(minX,p.x);minZ=Math.min(minZ,p.z);maxX=Math.max(maxX,p.x);maxZ=Math.max(maxZ,p.z);
                if(i>0){var q=points.get(i-1);double d=Math.hypot(p.x-q.x,p.z-q.z);if(d<1||d>40)throw new IllegalArgumentException("Invalid ridge step");distances[i]=distances[i-1]+d;}
            }
            if(length()<60||length()>320)throw new IllegalArgumentException("Invalid ridge length");
            var first=points.getFirst();var last=points.getLast();double axisX=last.x-first.x,axisZ=last.z-first.z;
            for(int i=1;i<points.size();i++){var a=points.get(i-1);var b=points.get(i);if((b.x-a.x)*axisX+(b.z-a.z)*axisZ<=0)throw new IllegalArgumentException("Crest folds back on its support");}
            bounds=new CausalGraph.Bounds(minX-64,-64,minZ-64,maxX+64,320,maxZ+64);
        }
        public String id(){return id;}public ScientificTerrainV3.Cut left(){return left;}public ScientificTerrainV3.Cut right(){return right;}
        public List<Point> points(){return points;}public double length(){return distances[distances.length-1];}
        public CausalGraph.Bounds bounds(){return bounds;}
        public double floor(){return Math.max(left.floor(),right.floor())+12;}
        public Hit at(double along){
            finite(along);along=Math.max(0,Math.min(length(),along));int i=1;
            while(i<distances.length-1&&distances[i]<along)i++;
            var a=points.get(i-1);var b=points.get(i);double length=distances[i]-distances[i-1],t=(along-distances[i-1])/length;
            return new Hit(lerp(a.x,b.x,t),lerp(a.z,b.z,t),lerp(a.height,b.height,t),along,0,(b.x-a.x)/length,(b.z-a.z)/length);
        }
        public Hit nearest(double x,double z){
            finite(x,z);
            double best=Double.POSITIVE_INFINITY;Hit found=null;
            for(int i=1;i<points.size();i++){
                var a=points.get(i-1);var b=points.get(i);double dx=b.x-a.x,dz=b.z-a.z,length=distances[i]-distances[i-1];
                double t=clamp(((x-a.x)*dx+(z-a.z)*dz)/(length*length)),px=lerp(a.x,b.x,t),pz=lerp(a.z,b.z,t),d=Math.hypot(x-px,z-pz);
                if(d<best){best=d;found=new Hit(px,pz,lerp(a.height,b.height,t),distances[i-1]+t*length,d,dx/length,dz/length);}
            }
            return found;
        }
    }
    public record Sculpt(Crest crest,double slope,double depth,List<Notch> notches){
        public Sculpt{
            java.util.Objects.requireNonNull(crest);finite(slope,depth);notches=List.copyOf(notches);
            if(slope<.5||slope>3||depth<0||depth>40||notches.size()>3)throw new IllegalArgumentException("Invalid ridge sculpt");
            for(var n:notches)if(n.along-n.radius<12||n.along+n.radius>crest.length()-12)throw new IllegalArgumentException("Notch outside ridge interior");
        }
        public double removal(double x,double z,double host){
            finite(x,z,host);var b=crest.bounds();if(x<b.minX()||x>b.maxX()||z<b.minZ()||z>b.maxZ())return 0;
            var p=crest.nearest(x,z);if(p.distance>=60)return 0;
            double along=smooth(clamp(p.along/20))*smooth(clamp((crest.length()-p.along)/24));
            double side=smooth(clamp((60-p.distance)/20));
            double cap=p.height-Math.max(0,p.distance-2)*slope;
            double removal=p.distance<=2?0:Math.min(depth,Math.max(0,host-cap))*along*side;
            // Notches cut the inherited crest across a local joint-controlled
            // band. All cuts are capped above parent basin floors, not dams.
            for(var notch:notches){
                double u=(p.along-notch.along)/notch.radius,v=p.distance/notch.width,r=u*u+v*v;
                if(r<1)removal=Math.max(removal,notch.depth*(1-r)*(1-r));
            }
            return Math.min(Math.max(0,host-crest.floor()),removal);
        }
    }
    /** Flank process plus a joint-pattern proposal. Notch proposals have no
     * physical effect until their separate child events accept them. */
    public record Recipe(Crest crest,double slope,double depth,List<Notch> proposedNotches){
        public Recipe{proposedNotches=List.copyOf(proposedNotches);new Sculpt(crest,slope,depth,proposedNotches);}
    }
    public record Plan(String id,Point junction,List<Sculpt> arms,CausalGraph.Result causal){public Plan{
        identity(id);java.util.Objects.requireNonNull(junction);java.util.Objects.requireNonNull(causal);arms=List.copyOf(arms);
        var ids=new java.util.HashSet<String>();for(var arm:arms)if(!ids.add(arm.crest.id)||!arm.crest.points.getFirst().equals(junction))throw new IllegalArgumentException("Ridge graph must share one physical junction and unique arms");
    }}
    public record Section(double along,int x,int z,double height,double leftDrop,double rightDrop,double width){}
    public record Observation(String id,List<Section> narrow,List<Section> cols,List<Section> breaches,boolean connected){
        public Observation{narrow=List.copyOf(narrow);cols=List.copyOf(cols);breaches=List.copyOf(breaches);}
    }
    public static final CausalGraph.Key<Crest> CREST=new CausalGraph.Key<>("geolab:residual_crest_support",Crest.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Recipe> RECIPE=new CausalGraph.Key<>("geolab:residual_crest_recipe",Recipe.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Notch> NOTCH=new CausalGraph.Key<>("geolab:accepted_ridge_notch",Notch.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(spec(),notchSpec()));
    private ResidualRidgeNetwork(){}

    public static Plan compile(long seed,ScientificTerrainV3.Site site,Heights host,double weight){
        finite(weight);if(weight<0||weight>1)throw new IllegalArgumentException("Invalid ridge occupancy weight");
        String id="geolab:site/"+site.key().x()+"/"+site.key().z()+"/ridge_network";
        double bx=site.x(),bz=site.z(),best=host.at(bx,bz);
        for(int z=-32;z<=32;z+=8)for(int x=-32;x<=32;x+=8){double h=host.at(site.x()+x,site.z()+z);if(h>best){best=h;bx=site.x()+x;bz=site.z()+z;}}
        Point junction=new Point(bx,bz,best);
        var cuts=site.cuts().stream().sorted(Comparator.comparingDouble(c->Math.atan2(c.z()-site.z(),c.x()-site.x()))).toList();
        List<CausalGraph.Event> events=new ArrayList<>();Map<CausalGraph.Ref,CausalGraph.External> facts=new java.util.LinkedHashMap<>();
        for(int i=0;i<cuts.size();i++){
            if(cuts.size()<2)break;var left=cuts.get(i);var right=cuts.get((i+1)%cuts.size());
            if(site.conditions().ancientIce()<.35||CausalGraph.eventRandom(seed,1,id,"geolab:residual_ridge_erosion",id+"/arm/"+i+"/erosion",1,"occupancy",0)>=weight)continue;
            double a=Math.atan2(left.z()-site.z(),left.x()-site.x()),b=Math.atan2(right.z()-site.z(),right.x()-site.x());if(b<=a)b+=2*Math.PI;
            if(b-a>Math.PI*1.05)continue;double axis=(a+b)*.5,tx=Math.cos(axis),tz=Math.sin(axis);
            List<Point> points=new ArrayList<>();points.add(junction);double previous=0;
            for(int step=1;step<=12;step++){
                double along=step*18,bestScore=-Double.MAX_VALUE,chosen=previous,px=0,pz=0,ph=0;
                for(double offset=Math.max(-24,previous-8);offset<=Math.min(24,previous+8);offset+=4){
                    double x=bx+tx*along-tz*offset,z=bz+tz*along+tx*offset,h=host.at(x,z),score=h-.06*Math.abs(offset-previous);
                    if(score>bestScore){bestScore=score;chosen=offset;px=x;pz=z;ph=h;}
                }
                previous=chosen;points.add(new Point(px,pz,ph));
            }
            var crest=new Crest(id+"/arm/"+i,left,right,points);int residual=0;
            for(int j=2;j<points.size()-1;j++){
                var p=crest.at(crest.distances[j]);double l=host.at(p.x-p.tz*24,p.z+p.tx*24),r=host.at(p.x+p.tz*24,p.z-p.tx*24);
                double sideLeft=(left.x()-p.x)*p.tz-(left.z()-p.z)*p.tx,sideRight=(right.x()-p.x)*p.tz-(right.z()-p.z)*p.tx;
                if(sideLeft*sideRight<0&&p.height-Math.max(l,r)>=2&&p.height>crest.floor()+24)residual++;
            }
            if(residual<3)continue;
            var cr=new CausalGraph.Ref(crest.id(),"support");var ir=new CausalGraph.Ref(crest.id(),"ice");var jr=new CausalGraph.Ref(crest.id(),"joints");
            facts.put(cr,new CausalGraph.External(CREST,crest));facts.put(ir,new CausalGraph.External(CirqueFloorIncision.ICE,site.conditions().ancientIce()));facts.put(jr,new CausalGraph.External(CirqueFloorIncision.JOINTS,site.conditions().jointDensity()));
            events.add(new CausalGraph.Event(crest.id()+"/erosion","geolab:residual_ridge_erosion",id,Map.of("crest",cr,"ice",ir,"joints",jr),Map.of("selection_weight",weight,"relief_scale",1.0),crest.bounds(),1));
            for(int slot=0;slot<2;slot++)events.add(new CausalGraph.Event(crest.id()+"/notch/"+slot,"geolab:ridge_notch_erosion",id,
                    Map.of("parent",new CausalGraph.Ref(crest.id()+"/erosion","recipe")),Map.of("slot",(double)slot),crest.bounds(),1));
        }
        var causal=COMPILER.evaluate(seed,1,events,facts);List<Sculpt> arms=new ArrayList<>();Map<String,Recipe> recipes=new java.util.LinkedHashMap<>();Map<String,List<Notch>> notches=new java.util.HashMap<>();
        for(var e:causal.events())if(e.outcome() instanceof CausalGraph.Accepted accepted){
            if(accepted.facts().get("recipe") instanceof Recipe recipe)recipes.put(e.event().id(),recipe);
            if(accepted.facts().get("notch") instanceof Notch notch)notches.computeIfAbsent(e.event().inputs().get("parent").eventId(),ignored->new ArrayList<>()).add(notch);
        }
        recipes.forEach((key,recipe)->arms.add(new Sculpt(recipe.crest,recipe.slope,recipe.depth,notches.getOrDefault(key,List.of()))));
        return new Plan(id,junction,arms,causal);
    }
    public static CausalGraph.Spec spec(){return new CausalGraph.Spec("geolab:residual_ridge_erosion",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.PROCESS,3,
            Map.of("crest",CREST,"ice",CirqueFloorIncision.ICE,"joints",CirqueFloorIncision.JOINTS),Map.of("recipe",RECIPE),
            Map.of("selection_weight",new CausalGraph.Parameter(CausalGraph.Unit.RATIO,0,1),"relief_scale",new CausalGraph.Parameter(CausalGraph.Unit.NONE,.5,1.25)),Set.of(CausalGraph.Channel.BEDROCK),8,c->{
        var crest=c.read("crest",Crest.class);double ice=c.read("ice",Double.class),joints=c.read("joints",Double.class),weight=c.parameter("selection_weight"),scale=c.parameter("relief_scale");
        if(ice<.35||c.random("occupancy",0)>=weight)return new CausalGraph.Absent("no_selected_opposed_ice_erosion",1);
        List<Notch> notches=new ArrayList<>();double kind=c.random("notch_style",0);
        if(joints>.25&&kind<.65){
            int count=kind<.22?1:2;
            for(int i=0;i<count;i++){
                double fraction=count==1?.48+.12*c.random("position",i):.29+i*.34+.055*c.random("position",i);
                boolean breach=count==1;
                notches.add(new Notch(c.eventId()+"/notch/"+i,breach?NotchKind.BREACH:NotchKind.COL,crest.length()*fraction,
                        breach?14:10+2*c.random("width",i),breach?42:32,(breach?36+12*joints:18+10*joints)*scale));
            }
        }
        Recipe recipe=new Recipe(crest,1.25+.8*ice,Math.min(40,(16+16*ice)*scale),notches);
        // Actual excavation is composed and measured by the existing material
        // stage. This effect advertises authority, not fictitious sediment credit.
        return new CausalGraph.Accepted(Map.of("recipe",recipe),List.of(new CausalGraph.Effect(CausalGraph.Channel.BEDROCK,crest.bounds(),0)),2);
    });}

    public static CausalGraph.Spec notchSpec(){return new CausalGraph.Spec("geolab:ridge_notch_erosion",CausalGraph.Scale.LOCAL,CausalGraph.Kind.PROCESS,4,
            Map.of("parent",RECIPE),Map.of("notch",NOTCH),Map.of("slot",new CausalGraph.Parameter(CausalGraph.Unit.NONE,0,1)),Set.of(CausalGraph.Channel.BEDROCK),2,c->{
        var parent=c.read("parent",Recipe.class);double slot=c.parameter("slot");
        if(slot!=Math.rint(slot))throw new IllegalArgumentException("Notch slot must be integral");
        if(slot>=parent.proposedNotches.size())return new CausalGraph.Absent("no_joint_controlled_notch_at_slot",1);
        var n=parent.proposedNotches.get((int)slot);
        if(parent.crest.at(n.along).height-parent.crest.floor()<n.depth+8)return new CausalGraph.Absent("insufficient_surviving_crest_for_notch",1);
        var accepted=new Notch(c.eventId(),n.kind,n.along,n.radius,n.width,n.depth);
        return new CausalGraph.Accepted(Map.of("notch",accepted),List.of(new CausalGraph.Effect(CausalGraph.Channel.BEDROCK,parent.crest.bounds(),0)),1);
    });}

    public static Observation measure(Sculpt sculpt,Heights host){
        var crest=sculpt.crest;List<Section> narrow=new ArrayList<>(),run=new ArrayList<>(),cols=new ArrayList<>(),breaches=new ArrayList<>();
        boolean connected=true;
        for(double along=0;along<=48;along+=4){var p=crest.at(along);if(host.at(p.x,p.z)<p.height-6)connected=false;}
        for(double along=24;along<=crest.length()-24;along+=6){
            var section=section(crest,along,host);
            if(section.leftDrop>=12&&section.rightDrop>=12&&section.width<=18)run.add(section);
            else{if(run.size()>narrow.size())narrow=new ArrayList<>(run);run.clear();}
        }
        if(run.size()>narrow.size())narrow=run;
        for(var notch:sculpt.notches){
            Section best=null;double low=Double.POSITIVE_INFINITY;
            for(double offset=-notch.radius*.5;offset<=notch.radius*.5;offset+=2){var s=section(crest,notch.along+offset,host);if(s.height<low){best=s;low=s.height;}}
            var before=crest.at(notch.along-notch.radius-6);var after=crest.at(notch.along+notch.radius+6);
            if(best==null||host.at(before.x,before.z)-low<6||host.at(after.x,after.z)-low<6)continue;
            if(notch.kind==NotchKind.COL&&best.leftDrop>=3&&best.rightDrop>=3)cols.add(best);
            if(notch.kind==NotchKind.BREACH&&crest.at(best.along).height-best.height>=24
                    &&host.at(before.x,before.z)-low>=16&&host.at(after.x,after.z)-low>=16)breaches.add(best);
        }
        return new Observation(crest.id(),narrow,cols,breaches,connected);
    }
    private static Section section(Crest crest,double along,Heights host){
        var p=crest.at(along);int x=(int)Math.round(p.x),z=(int)Math.round(p.z);double h=host.at(x,z);
        double l=host.at(x-p.tz*24,z+p.tx*24),r=host.at(x+p.tz*24,z-p.tx*24),width=0;
        for(int sign:new int[]{-1,1}){int d=1;for(;d<=24;d++)if(host.at(x+sign*p.tz*d,z-sign*p.tx*d)<=h-8)break;width+=d;}
        return new Section(along,x,z,h,h-l,h-r,width);
    }
    public static boolean branching(Plan plan,List<Observation> observations,Heights host){
        var ids=new java.util.HashSet<String>();
        for(var arm:plan.arms)for(var observed:observations)if(observed.id.equals(arm.crest.id)&&observed.connected&&observed.narrow.size()>=6)ids.add(observed.id);
        if(ids.size()<3)return false;
        List<Hit> rays=plan.arms.stream().filter(a->ids.contains(a.crest.id)).map(a->a.crest.at(48)).toList();
        for(int i=0;i<rays.size();i++)for(int j=i+1;j<rays.size();j++){
            var a=rays.get(i);var b=rays.get(j);double ax=a.x-plan.junction.x,az=a.z-plan.junction.z,bx=b.x-plan.junction.x,bz=b.z-plan.junction.z;
            if((ax*bx+az*bz)/Math.max(1,Math.hypot(ax,az)*Math.hypot(bx,bz))>.71)return false;
        }
        var p=plan.junction;double h=host.at(p.x,p.z);if(h<p.height-4)return false;
        for(int i=0;i<8;i++){double a=i*Math.PI/4;if(host.at(p.x+8*Math.cos(a),p.z+8*Math.sin(a))>h+3)return false;}
        return true;
    }
    private static void identity(String id){if(id==null||!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))throw new IllegalArgumentException("Invalid ridge identity");}
    private static void finite(double... values){for(double v:values)if(!Double.isFinite(v))throw new IllegalArgumentException("Non-finite ridge input");}
    private static double clamp(double t){return Math.max(0,Math.min(1,t));}
    private static double smooth(double t){return t*t*(3-2*t);}
    private static double lerp(double a,double b,double t){return a+(b-a)*t;}
}
