package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Generation-only differential summit erosion with an explicit multi-sided
 * cirque hypothesis and uncalibrated block-scale thresholds. External source
 * verification is pending. A proposal is never evidence for a visible variant. */
public final class PeakCrown {
    @FunctionalInterface public interface Heights { double at(double x,double z); }
    public record Point(double x,double z,double height) {
        public Point { finite(x,z,height); }
    }
    public record Support(String id,Point summit,List<ScientificTerrainV3.Cut> parents,
                          double axis,double attackAxis,double floor,boolean enclosed) {
        public Support {
            if(id==null||id.isBlank()||summit==null)throw new IllegalArgumentException("Invalid summit support");
            parents=List.copyOf(parents);finite(axis,attackAxis,floor);
            if(parents.size()>8)throw new IllegalArgumentException("Unbounded cirque support");
            for(var parent:parents){
                finite(parent.x(),parent.z(),parent.floor(),parent.radius(),parent.axis(),parent.ellipticity(),parent.slope());
                if(parent.id()==null||parent.id().isBlank()||parent.radius()<=0||parent.ellipticity()<=0||parent.slope()<=0)
                    throw new IllegalArgumentException("Invalid cirque support");
            }
            if(parents.stream().map(ScientificTerrainV3.Cut::id).distinct().count()!=parents.size())
                throw new IllegalArgumentException("Duplicate cirque parent");
            if(enclosed!=encloses(parents,summit))throw new IllegalArgumentException("Contradictory parent enclosure");
        }
        public CausalGraph.Bounds bounds(){return new CausalGraph.Bounds(summit.x-112,-64,summit.z-112,summit.x+112,320,summit.z+112);}
    }
    public record Cut(String id,double x,double z,double axis,double along,double across,double depth) {
        public Cut {
            if(id==null||id.isBlank())throw new IllegalArgumentException("Missing summit cut identity");
            finite(x,z,axis,along,across,depth);
            if(along<=0||across<=0||along>64||across>64||depth<0||depth>48)throw new IllegalArgumentException("Unbounded summit cut");
        }
        public double removal(double px,double pz){
            double dx=px-x,dz=pz-z,u=(dx*Math.cos(axis)+dz*Math.sin(axis))/along,
                    v=(-dx*Math.sin(axis)+dz*Math.cos(axis))/across,r=u*u+v*v;
            return r>=1?0:depth*(1-r)*(1-r);
        }
    }
    public record Recipe(Support support,List<Cut> cuts) {
        public Recipe {
            if(support==null)throw new IllegalArgumentException("Missing crown parent");
            cuts=List.copyOf(cuts);
            if(cuts.size()>3||cuts.stream().map(Cut::id).distinct().count()!=cuts.size())throw new IllegalArgumentException("Invalid crown cuts");
            for(var cut:cuts)if(Math.hypot(cut.x-support.summit.x,cut.z-support.summit.z)+Math.max(cut.along,cut.across)>112)
                throw new IllegalArgumentException("Cut leaves crown support");
        }
        public double removal(double x,double z,double host){
            double removal=0;for(var c:cuts)removal=Math.max(removal,c.removal(x,z));
            // Protect lower cirque floors and existing valley outlets.
            return Math.min(removal,Math.max(0,host-support.floor-24));
        }
    }
    public record Plan(Support support,Recipe recipe,CausalGraph.Result causal) {}
    public record Observation(Point summit,boolean closed,boolean horn,boolean asymmetric,
                              boolean toothed,int effectiveFaces,double minRadius,double maxRadius,List<Point> teeth) {
        public Observation { teeth=List.copyOf(teeth); }
    }
    public static final CausalGraph.Key<Support> SUPPORT=new CausalGraph.Key<>("geolab:peak_crown_support",Support.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Recipe> RECIPE=new CausalGraph.Key<>("geolab:peak_crown_recipe",Recipe.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(flankSpec(),teethSpec()));
    private PeakCrown(){}

    public static Plan compile(long seed,ScientificTerrainV3.Site site,Heights host,double weight){
        Point p=highest(host,site.x(),site.z(),48,8);
        p=highest(host,p.x,p.z,6,2);
        List<ScientificTerrainV3.Cut> parents=effectiveParents(site.cuts(),p,host);
        double axis=0,best=-Double.MAX_VALUE;
        for(int i=0;i<12;i++){
            double a=i*Math.PI/12,score=Math.min(host.at(p.x+24*Math.cos(a),p.z+24*Math.sin(a)),host.at(p.x-24*Math.cos(a),p.z-24*Math.sin(a)));
            if(score>best){best=score;axis=a;}
        }
        var strongest=parents.stream().min(Comparator.comparingDouble(ScientificTerrainV3.Cut::floor));
        double attack=strongest.isEmpty()?axis:Math.atan2(strongest.get().z()-p.z,strongest.get().x()-p.x);
        double floor=parents.stream().mapToDouble(ScientificTerrainV3.Cut::floor).max().orElse(p.height);
        String id="geolab:site/"+site.key().x()+"/"+site.key().z()+"/crown";
        Support support=new Support(id,p,parents,axis,attack,floor,encloses(parents,p));
        var sr=new CausalGraph.Ref(id,"support");var ir=new CausalGraph.Ref(id,"ice");var jr=new CausalGraph.Ref(id,"joints");
        Map<CausalGraph.Ref,CausalGraph.External> facts=Map.of(sr,new CausalGraph.External(SUPPORT,support),
                ir,new CausalGraph.External(CirqueFloorIncision.ICE,site.conditions().ancientIce()),jr,new CausalGraph.External(CirqueFloorIncision.JOINTS,site.conditions().jointDensity()));
        List<CausalGraph.Event> events=List.of(
                new CausalGraph.Event(id+"/flank","geolab:peak_flank_erosion",id,Map.of("support",sr,"ice",ir),Map.of("selection_weight",weight),support.bounds(),1),
                new CausalGraph.Event(id+"/teeth","geolab:peak_crown_notching",id,Map.of("parent",new CausalGraph.Ref(id+"/flank","recipe"),"joints",jr),Map.of("selection_weight",weight),support.bounds(),1));
        var causal=COMPILER.evaluate(seed,1,events,facts);Recipe recipe=new Recipe(support,List.of());
        for(var event:causal.events())if(event.outcome() instanceof CausalGraph.Accepted accepted&&accepted.facts().get("recipe") instanceof Recipe value)recipe=value;
        return new Plan(support,recipe,causal);
    }

    public static CausalGraph.Spec flankSpec(){return new CausalGraph.Spec("geolab:peak_flank_erosion",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.PROCESS,3,
            Map.of("support",SUPPORT,"ice",CirqueFloorIncision.ICE),Map.of("recipe",RECIPE),
            Map.of("selection_weight",new CausalGraph.Parameter(CausalGraph.Unit.RATIO,0,1)),Set.of(CausalGraph.Channel.BEDROCK),4,c->{
        Support s=c.read("support",Support.class);double ice=c.read("ice",Double.class);
        if(!s.enclosed||s.parents.size()<3||ice<.35||s.summit.height<s.floor+45)return new CausalGraph.Absent("no_surviving_multisided_crown",1);
        List<Cut> cuts=new ArrayList<>();
        if(c.random("flank",0)<c.parameter("selection_weight")){
            double a=s.attackAxis;
            cuts.add(new Cut(c.eventId(),s.summit.x+26*Math.cos(a),s.summit.z+26*Math.sin(a),a,40,48,20+16*ice));
        }
        return accepted(s,new Recipe(s,cuts));
    });}
    // Summit fragmentation is an L3 whole-crown state: it affects the mountain
    // junction inherited by L3 residual arms, not an L4 cosmetic chipped block.
    public static CausalGraph.Spec teethSpec(){return new CausalGraph.Spec("geolab:peak_crown_notching",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.PROCESS,3,
            Map.of("parent",RECIPE,"joints",CirqueFloorIncision.JOINTS),Map.of("recipe",RECIPE),
            Map.of("selection_weight",new CausalGraph.Parameter(CausalGraph.Unit.RATIO,0,1)),Set.of(CausalGraph.Channel.BEDROCK),4,c->{
        Recipe parent=c.read("parent",Recipe.class);double joints=c.read("joints",Double.class);Support s=parent.support;
        if(joints<.25||c.random("notches",0)>=c.parameter("selection_weight"))return new CausalGraph.Absent("no_selected_crown_fragmentation",1);
        List<Cut> cuts=new ArrayList<>(parent.cuts);
        for(int i=0;i<2;i++){
            double along=(i==0?-1:1)*(9+4*c.random("offset",i));
            cuts.add(new Cut(c.eventId()+"/"+i,s.summit.x+along*Math.cos(s.axis),s.summit.z+along*Math.sin(s.axis),s.axis,6+2*c.random("width",i),28,18+18*joints));
        }
        return accepted(s,new Recipe(s,cuts));
    });}
    private static CausalGraph.Accepted accepted(Support s,Recipe r){
        // Deferred erosion permission, not a grant of loose sediment volume.
        return new CausalGraph.Accepted(Map.of("recipe",r),List.of(new CausalGraph.Effect(CausalGraph.Channel.BEDROCK,s.bounds(),0)),1);
    }

    /** Independent final-host observation on integer solid columns; no label
     * is read from the recipe. Same quantization for prediction and actual blocks. */
    public static Observation measure(Plan plan,Heights input){
        Map<Long,Double> columns=new java.util.HashMap<>();
        Heights finalHost=(px,pz)->{
            int x=(int)Math.round(px),z=(int)Math.round(pz);long key=((long)x<<32)^(z&0xffffffffL);
            return columns.computeIfAbsent(key,k->Math.floor(input.at(x,z)));
        };
        Support support=plan.support;Point p=highest(finalHost,support.summit.x,support.summit.z,56,4);
        p=highest(finalHost,p.x,p.z,3,1);
        boolean closed=localPeak(finalHost,p,8,.5);double min=Double.POSITIVE_INFINITY,max=0;
        for(int i=0;i<16;i++){
            double a=i*Math.PI/8,reach=68;
            if(finalHost.at(p.x+64*Math.cos(a),p.z+64*Math.sin(a))>p.height-8)closed=false;
            for(int r=4;r<=64;r+=4)if(finalHost.at(p.x+r*Math.cos(a),p.z+r*Math.sin(a))<=p.height-16){reach=r;break;}
            min=Math.min(min,reach);max=Math.max(max,reach);
        }
        var parents=effectiveParents(support.parents,p,finalHost);
        boolean horn=closed&&parents.size()>=3&&encloses(parents,p)&&max<=64;
        boolean asymmetric=horn&&max>=min*1.7&&max-min>=12;
        List<Point> candidates=new ArrayList<>();
        for(int z=-40;z<=40;z+=4)for(int x=-40;x<=40;x+=4){
            double px=p.x+x,pz=p.z+z,h=finalHost.at(px,pz);
            if(h>=p.height-28&&localPeak(finalHost,new Point(px,pz,h),4,.3))candidates.add(new Point(px,pz,h));
        }
        candidates.sort(Comparator.comparingDouble(Point::height).reversed().thenComparingDouble(Point::x).thenComparingDouble(Point::z));
        List<Point> teeth=new ArrayList<>();teeth.add(p);
        for(var q:candidates){
            if(teeth.stream().anyMatch(t->Math.hypot(q.x-t.x,q.z-t.z)<12))continue;
            double distance=Math.hypot(q.x-p.x,q.z-p.z);if(distance>48)continue;
            double low=Double.POSITIVE_INFINITY;
            for(int j=1;j<12;j++)low=Math.min(low,finalHost.at(p.x+(q.x-p.x)*j/12,p.z+(q.z-p.z)*j/12));
            if(Math.min(q.height,p.height)-low>=4&&low>support.floor+24)teeth.add(q);
        }
        return new Observation(p,closed,horn,asymmetric,horn&&teeth.size()>=2,parents.size(),min,max,teeth);
    }
    private static boolean localPeak(Heights h,Point p,double radius,double drop){
        for(int i=0;i<8;i++){double a=i*Math.PI/4;if(h.at(p.x+radius*Math.cos(a),p.z+radius*Math.sin(a))>p.height-drop)return false;}return true;
    }
    private static Point highest(Heights host,double x,double z,int radius,int step){
        Point p=new Point(x,z,host.at(x,z));
        for(int dz=-radius;dz<=radius;dz+=step)for(int dx=-radius;dx<=radius;dx+=step){
            double h=host.at(x+dx,z+dz);if(h>p.height)p=new Point(x+dx,z+dz,h);
        }return p;
    }
    private static List<ScientificTerrainV3.Cut> effectiveParents(List<ScientificTerrainV3.Cut> cuts,Point p,Heights host){
        List<ScientificTerrainV3.Cut> result=new ArrayList<>();
        for(var cut:cuts){
            double d=Math.hypot(cut.x()-p.x,cut.z()-p.z);
            if(d>=40&&d<=240&&p.height-host.at(cut.x(),cut.z())>=32){
                double x=p.x+(cut.x()-p.x)*.6,z=p.z+(cut.z()-p.z)*.6;
                // A real descending face towards the accepted cirque, not merely its count.
                if(p.height-host.at(x,z)>=16)result.add(cut);
            }
        }return List.copyOf(result);
    }
    private static boolean encloses(List<ScientificTerrainV3.Cut> cuts,Point p){
        if(cuts.size()<3)return false;List<Double> angles=cuts.stream().map(c->Math.atan2(c.z()-p.z,c.x()-p.x)).sorted().toList();
        for(int i=0;i<angles.size();i++){double gap=(i+1==angles.size()?angles.getFirst()+2*Math.PI:angles.get(i+1))-angles.get(i);if(gap>=Math.PI-.05)return false;}return true;
    }
    private static void finite(double... values){for(double v:values)if(!Double.isFinite(v))throw new IllegalArgumentException("Non-finite crown geometry");}
}
