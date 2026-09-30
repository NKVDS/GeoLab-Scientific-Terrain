package com.geolab.worldgen.v3;

import java.util.List;
import java.util.Map;
import java.util.Set;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Static detachment -> runout -> deposition, with a paired geometry commit.
 * Fragment shapes and route limits are teaching proxies, not impact dynamics. */
public final class ShoulderCollapse {
    public static final double MATRIX_POROSITY=.35;
    public record Point(double x,double z,double height){public Point{finite(x,z,height);}}
    @FunctionalInterface public interface Heights { double at(double x,double z); }
    public record Candidate(String id,String parent,PeakCrown.Point summit,Deposit source,List<Deposit> bodies,List<Point> route){
        public Candidate{
            identity(id);identity(parent);java.util.Objects.requireNonNull(summit);validateSource(source);
            bodies=List.copyOf(bodies);route=List.copyOf(route);validateBodies(bodies);validateRoute(source,bodies.getFirst(),route);
            double distance=Math.hypot(source.x()-summit.x(),source.z()-summit.z());
            if(distance<40||distance>112||route.getFirst().height()>summit.height()-8||route.getFirst().height()<summit.height()-85)
                throw new IllegalArgumentException("Detachment is not on the inherited mountain shoulder");
            for(var body:bodies)if(body.id().equals(source.id())||Math.hypot(body.x()-source.x(),body.z()-source.z())<=Math.hypot(body.length(),body.width())+Math.hypot(source.length(),source.width()))
                throw new IllegalArgumentException("Source and recipient must be distinct disjoint bodies");
        }
        public CausalGraph.Bounds bounds(){
            double extent=Math.hypot(source.length(),source.width()),x0=source.x()-extent,z0=source.z()-extent,x1=source.x()+extent,z1=source.z()+extent;
            for(var p:route){x0=Math.min(x0,p.x-1);z0=Math.min(z0,p.z-1);x1=Math.max(x1,p.x+1);z1=Math.max(z1,p.z+1);}
            for(var d:bodies){double r=Math.hypot(d.length(),d.width());x0=Math.min(x0,d.x()-r);x1=Math.max(x1,d.x()+r);z0=Math.min(z0,d.z()-r);z1=Math.max(z1,d.z()+r);}
            return new CausalGraph.Bounds(x0,-64,z0,x1,320,z1);
        }
    }
    public record Detachment(Candidate candidate,double available){
        public Detachment{java.util.Objects.requireNonNull(candidate);finite(available);
            if(!near(available,sampledVolume(candidate.source))||available<=0)throw new IllegalArgumentException("Forged detachment budget");}
    }
    public record Accepted(String id,String parent,PeakCrown.Point summit,Deposit source,List<Deposit> bodies,List<Point> route,double solidVolume,double bulkVolume){
        public Accepted{
            identity(id);identity(parent);java.util.Objects.requireNonNull(summit);validateSource(source);
            bodies=List.copyOf(bodies);route=List.copyOf(route);validateBodies(bodies);validateRoute(source,bodies.getFirst(),route);
            new Candidate(id,parent,summit,source,bodies,route);
            finite(solidVolume,bulkVolume);
            double bulk=bodies.stream().mapToDouble(ScientificTerrainV3::sampledVolume).sum(),solid=bodies.stream().mapToDouble(d->sampledVolume(d)*(1-porosity(d))).sum();
            if(solidVolume<=0||!near(solidVolume,sampledVolume(source))||!near(solidVolume,solid)||!near(bulkVolume,bulk))
                throw new IllegalArgumentException("Collapse source and realized bodies do not balance");
        }
        public List<Deposit> blocks(){return bodies.stream().filter(d->d.shape()==DepositShape.ANGULAR_BLOCK).toList();}
    }
    public record Compiled(Accepted accepted,CausalGraph.Result causal){}
    public record Observation(boolean shoulder,boolean blockfall,double removal,int exposedBlocks,double x,double z){}
    public static final CausalGraph.Key<Candidate> CANDIDATE=new CausalGraph.Key<>("geolab:shoulder_candidate",Candidate.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Detachment> DETACHMENT=new CausalGraph.Key<>("geolab:shoulder_detachment",Detachment.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Accepted> COLLAPSE=new CausalGraph.Key<>("geolab:shoulder_runout",Accepted.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(detachmentSpec(),settlementSpec()));
    private ShoulderCollapse(){}
    /** Bounded deterministic packing in the recipient corridor, not a runout simulation.
     * Independent named streams avoid an evenly spaced display of identical blocks. */
    public static List<Deposit> scatterBodies(long seed,String id,double x,double z,double axis,double joints){
        identity(id);finite(x,z,axis);ratio(joints);
        var bodies=new java.util.ArrayList<Deposit>();
        bodies.add(new Deposit(id+"/matrix",x,z,axis,24,14,2.5,Cover.BLOCKS));
        int requested=3+(int)(scatterRandom(seed,id,"count",0)*3);
        double ux=Math.cos(axis),uz=Math.sin(axis);
        for(int attempt=0;attempt<160&&bodies.size()<=requested;attempt++){
            double along=(scatterRandom(seed,id,"along",attempt)*2-1)*18,
                    across=(scatterRandom(seed,id,"across",attempt)*2-1)*10;
            if(along*along/(18*18)+across*across/100>1)continue;
            double length=3.5+2.8*scatterRandom(seed,id,"length",attempt),
                    width=2.7+1.8*scatterRandom(seed,id,"width",attempt);
            double bx=x+ux*along-uz*across,bz=z+uz*along+ux*across;
            boolean separated=true;
            for(var other:bodies.subList(1,bodies.size()))
                if(Math.hypot(bx-other.x(),bz-other.z())<1+Math.max(length,width)+Math.max(other.length(),other.width())){separated=false;break;}
            if(!separated)continue;
            bodies.add(new Deposit(id+"/block/"+(bodies.size()-1),bx,bz,
                    axis+(scatterRandom(seed,id,"rotation",attempt)*2-1)*Math.PI,
                    length,width,4.5+2*joints+3*scatterRandom(seed,id,"height",attempt),Cover.BLOCKS,DepositShape.ANGULAR_BLOCK));
        }
        // Never restore a regular template just to meet a requested count.
        return bodies.size()<4?List.of():List.copyOf(bodies);
    }
    private static double scatterRandom(long seed,String id,String purpose,int attempt){
        return CausalGraph.eventRandom(seed,1,id,"geolab:shoulder_settlement",id+"/scatter",1,purpose,attempt);
    }
    public static boolean selected(long seed,String id,double joints,double weight){
        ratio(joints);ratio(weight);return joints>=.3&&CausalGraph.eventRandom(seed,1,id,"geolab:shoulder_detachment",id+"/detach",1,"occupancy",0)<weight;
    }
    public static Compiled compile(long seed,Candidate proposal,double joints,double weight){
        String id=proposal.id;var cr=new CausalGraph.Ref(id,"candidate");var jr=new CausalGraph.Ref(id,"joints");
        var events=List.of(new CausalGraph.Event(id+"/detach","geolab:shoulder_detachment",id,Map.of("candidate",cr,"joints",jr),Map.of("selection_weight",weight),proposal.bounds(),1),
                new CausalGraph.Event(id+"/settle","geolab:shoulder_settlement",id,Map.of("parent",new CausalGraph.Ref(id+"/detach","detachment")),Map.of(),proposal.bounds(),1));
        var causal=COMPILER.evaluate(seed,1,events,Map.of(cr,new CausalGraph.External(CANDIDATE,proposal),jr,new CausalGraph.External(CirqueFloorIncision.JOINTS,joints)));
        Accepted accepted=null;for(var event:causal.events())if(event.outcome() instanceof CausalGraph.Accepted a&&a.facts().get("collapse") instanceof Accepted collapse)accepted=collapse;
        return new Compiled(accepted,causal);
    }
    public static CausalGraph.Spec detachmentSpec(){return new CausalGraph.Spec("geolab:shoulder_detachment",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.PROCESS,5,
            Map.of("candidate",CANDIDATE,"joints",CirqueFloorIncision.JOINTS),Map.of("detachment",DETACHMENT),
            Map.of("selection_weight",new CausalGraph.Parameter(CausalGraph.Unit.RATIO,0,1)),Set.of(CausalGraph.Channel.BEDROCK),4,c->{
        var p=c.read("candidate",Candidate.class);double joints=c.read("joints",Double.class),weight=c.parameter("selection_weight");
        if(joints<.3||c.random("occupancy",0)>=weight)return new CausalGraph.Absent("no_selected_jointed_shoulder",1);
        // Deferred permission only: failed settlement must leave no isolated scar.
        return new CausalGraph.Accepted(Map.of("detachment",new Detachment(p,sampledVolume(p.source))),List.of(new CausalGraph.Effect(CausalGraph.Channel.BEDROCK,c.support(),0)),1);
    });}
    public static CausalGraph.Spec settlementSpec(){return new CausalGraph.Spec("geolab:shoulder_settlement",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.PROCESS,6,
            Map.of("parent",DETACHMENT),Map.of("collapse",COLLAPSE),Map.of(),Set.of(CausalGraph.Channel.BEDROCK,CausalGraph.Channel.SEDIMENT,CausalGraph.Channel.TRANSPORT),258,c->{
        var detached=c.read("parent",Detachment.class);var p=detached.candidate;var route=p.route;
        for(int i=1;i<route.size();i++){c.charge(1);if(route.get(i).height>route.get(i-1).height+.15)return new CausalGraph.Absent("no_monotone_runout",i);}
        double distance=Math.hypot(route.getLast().x-route.getFirst().x,route.getLast().z-route.getFirst().z);
        if(route.getFirst().height-route.getLast().height<20||distance<40)return new CausalGraph.Absent("insufficient_shoulder_relief",route.size());
        double requested=p.bodies.stream().mapToDouble(d->sampledVolume(d)*(1-porosity(d))).sum();
        double scale=Math.min(1,detached.available/requested);
        if(scale<.4)return new CausalGraph.Absent("insufficient_rock_for_visible_fragments",route.size());
        List<Deposit> bodies=p.bodies.stream().map(d->scaled(d,scale)).toList();
        if(bodies.stream().filter(d->d.shape()==DepositShape.ANGULAR_BLOCK&&d.thickness()>=3).count()<3)
            return new CausalGraph.Absent("fragments_below_block_resolution",route.size());
        double solid=bodies.stream().mapToDouble(d->sampledVolume(d)*(1-porosity(d))).sum(),bulk=bodies.stream().mapToDouble(ScientificTerrainV3::sampledVolume).sum();
        Deposit source=scaled(p.source,Math.min(1,solid/detached.available));
        if(source.thickness()<6)return new CausalGraph.Absent("shoulder_loss_below_resolution",route.size());
        Accepted result=new Accepted(p.id,p.parent,p.summit,source,bodies,route,solid,bulk);
        return new CausalGraph.Accepted(Map.of("collapse",result),List.of(new CausalGraph.Effect(CausalGraph.Channel.BEDROCK,c.support(),-solid),new CausalGraph.Effect(CausalGraph.Channel.SEDIMENT,c.support(),bulk),new CausalGraph.Effect(CausalGraph.Channel.TRANSPORT,c.support(),solid)),route.size());
    });}
    public static Observation observe(Accepted collapse,Heights before,Heights finalBed,Heights finalHeight){
        var source=collapse.source;int sx=(int)Math.round(source.x()),sz=(int)Math.round(source.z());
        double removal=Math.floor(before.at(sx,sz))-Math.floor(finalHeight.at(sx,sz));
        boolean sourceMatches=Math.floor(finalHeight.at(sx,sz))==Math.floor(before.at(sx,sz)-source.addition(sx,sz));
        int count=0;double bx=0,bz=0;
        for(var block:collapse.blocks()){
            int x=(int)Math.round(block.x()),z=(int)Math.round(block.z());
            double without=finalBed.at(x,z);for(var other:collapse.bodies)if(!other.id().equals(block.id()))without+=other.addition(x,z);
            double top=Math.floor(finalHeight.at(x,z)),expected=Math.floor(without+block.addition(x,z));
            if(top==expected&&top-Math.floor(without)>=2){count++;bx=x;bz=z;}
        }
        double summit=finalHeight.at(collapse.summit.x(),collapse.summit.z());
        return new Observation(sourceMatches&&removal>=6&&summit>finalHeight.at(sx,sz)+8,count>=3,removal,count,bx,bz);
    }
    public static double porosity(Deposit d){return d.shape()==DepositShape.ANGULAR_BLOCK?0:MATRIX_POROSITY;}
    private static Deposit scaled(Deposit d,double factor){return new Deposit(d.id(),d.x(),d.z(),d.axis(),d.length(),d.width(),d.thickness()*factor,d.cover(),d.shape(),d.morphology());}
    private static void validateBodies(List<Deposit> bodies){
        if(bodies.size()<4||bodies.size()>9||bodies.stream().map(Deposit::id).distinct().count()!=bodies.size())throw new IllegalArgumentException("Invalid fragment set");
        for(var d:bodies){validate(d);if(d.cover()!=Cover.BLOCKS)throw new IllegalArgumentException("Wrong blockfall material");}
        if(bodies.getFirst().shape()!=DepositShape.ELLIPTIC||bodies.stream().skip(1).anyMatch(d->d.shape()!=DepositShape.ANGULAR_BLOCK))throw new IllegalArgumentException("Matrix and fragments must remain distinct");
        var center=bodies.getFirst();for(var d:bodies)if(Math.hypot(d.x()-center.x(),d.z()-center.z())+Math.hypot(d.length(),d.width())>48)throw new IllegalArgumentException("Unbounded fragment support");
    }
    private static void validateSource(Deposit d){validate(d);if(d.cover()!=Cover.ROCK||d.shape()!=DepositShape.ELLIPTIC||d.length()>20||d.width()>16)throw new IllegalArgumentException("Invalid shoulder source");}
    private static void validate(Deposit d){java.util.Objects.requireNonNull(d);identity(d.id());finite(d.x(),d.z(),d.axis(),d.length(),d.width(),d.thickness());
        if(d.length()<1||d.width()<1||d.length()>40||d.width()>32||d.thickness()<=0||d.thickness()>32||d.shape()==null)throw new IllegalArgumentException("Invalid bounded body");}
    private static void validateRoute(Deposit source,Deposit body,List<Point> route){
        if(route.size()<2||route.size()>257)throw new IllegalArgumentException("Unbounded route");
        var first=route.getFirst();var last=route.getLast();
        if(Math.hypot(first.x-source.x(),first.z-source.z())>1||Math.hypot(last.x-body.x(),last.z-body.z())>1)throw new IllegalArgumentException("Route does not join source and recipient");
        double length=0;for(int i=1;i<route.size();i++){double d=Math.hypot(route.get(i).x-route.get(i-1).x,route.get(i).z-route.get(i-1).z);if(d<=0||d>1.01)throw new IllegalArgumentException("Runout skips ground samples");length+=d;}
        if(length>256)throw new IllegalArgumentException("Runout escaped finite support");
    }
    private static void identity(String s){if(s==null||!s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))throw new IllegalArgumentException("Invalid collapse identity");}
    private static void finite(double... values){for(double v:values)if(!Double.isFinite(v))throw new IllegalArgumentException("Non-finite collapse input");}
    private static void ratio(double value){finite(value);if(value<0||value>1)throw new IllegalArgumentException("Invalid ratio");}
    private static boolean near(double a,double b){return Math.abs(a-b)<=1e-8*Math.max(1,Math.max(Math.abs(a),Math.abs(b)));}
}
