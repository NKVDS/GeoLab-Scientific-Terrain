package com.geolab.worldgen.v3;

import java.util.*;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Static rock supply -> routed sediment -> cone or distributed apron.
 * Geometry, route thresholds and void fraction are uncalibrated teaching proxies. */
public final class TalusAccumulation {
    public enum Kind { CONE, APRON }
    public static final double POROSITY=.35;
    public record Point(double x,double z,double height){public Point{finite(x,z,height);}}
    public record Feeder(Deposit source,List<Point> route){
        public Feeder{
            validate(source);route=List.copyOf(route);
            if(source.cover()!=Cover.ROCK||source.shape()!=DepositShape.ELLIPTIC||route.size()<2||route.size()>257)
                throw new IllegalArgumentException("Invalid bounded talus source/route");
            var first=route.getFirst();
            if(Math.hypot(first.x-source.x(),first.z-source.z())>1)throw new IllegalArgumentException("Route disconnected from source");
            for(int i=1;i<route.size();i++){
                var a=route.get(i-1);var b=route.get(i);double distance=Math.hypot(a.x-b.x,a.z-b.z);
                if(distance<=0||distance>1.01)throw new IllegalArgumentException("Route skips ground samples");
            }
        }
    }
    public record Candidate(String id,String parent,Kind kind,List<Feeder> feeders,Deposit body){
        public Candidate{
            identity(id);identity(parent);Objects.requireNonNull(kind);validate(body);feeders=List.copyOf(feeders);
            int required=kind==Kind.CONE?1:3;
            if(feeders.size()!=required||feeders.stream().map(f->f.source.id()).distinct().count()!=required)
                throw new IllegalArgumentException("Concentrated and distributed supply must differ");
            if(body.cover()!=Cover.SCREE||body.shape()!=(kind==Kind.CONE?DepositShape.TALUS_FAN:DepositShape.SCREE_APRON))
                throw new IllegalArgumentException("Talus process and body disagree");
            if(kind==Kind.APRON&&body.width()<body.length()*1.6)throw new IllegalArgumentException("Apron is not a broad footslope body");
            if(body.morphology() instanceof TalusMorphology.Shape lobes&&!TalusMorphology.matches(lobes,feeders,body))
                throw new IllegalArgumentException("Depositional lobes disconnected from actual source ratios or route ends");
            for(var feeder:feeders){
                var source=feeder.source;var end=feeder.route.getLast();
                if(source.id().equals(body.id())||body.addition(end.x,end.z)<=0)
                    throw new IllegalArgumentException("Route has no recipient");
                if(Math.hypot(source.x()-body.x(),source.z()-body.z())<=Math.hypot(source.length(),source.width())+Math.hypot(body.length(),body.width()))
                    throw new IllegalArgumentException("Talus source overlaps recipient");
            }
            for(int i=0;i<feeders.size();i++)for(int j=0;j<i;j++){
                var a=feeders.get(i).source;var b=feeders.get(j).source;
                if(Math.hypot(a.x()-b.x(),a.z()-b.z())<=Math.hypot(a.length(),a.width())+Math.hypot(b.length(),b.width()))
                    throw new IllegalArgumentException("Distributed sources overlap");
            }
        }
        public CausalGraph.Bounds bounds(){
            double r=Math.hypot(body.length(),body.width()),x0=body.x()-r,x1=body.x()+r,z0=body.z()-r,z1=body.z()+r;
            for(var f:feeders){
                var s=f.source;double q=Math.hypot(s.length(),s.width());
                x0=Math.min(x0,s.x()-q);x1=Math.max(x1,s.x()+q);z0=Math.min(z0,s.z()-q);z1=Math.max(z1,s.z()+q);
                for(var p:f.route){x0=Math.min(x0,p.x);x1=Math.max(x1,p.x);z0=Math.min(z0,p.z);z1=Math.max(z1,p.z);}
            }
            return new CausalGraph.Bounds(x0,-64,z0,x1,320,z1);
        }
    }
    public record Supply(Candidate candidate,double solid){
        public Supply{Objects.requireNonNull(candidate);finite(solid);if(solid<=0||!near(solid,sourceVolume(candidate.feeders)))throw new IllegalArgumentException("Forged talus supply");}
    }
    public record Accepted(String id,String parent,Kind kind,List<Feeder> feeders,Deposit body,double solid,double bulk){
        public Accepted{
            new Candidate(id,parent,kind,feeders,body);feeders=List.copyOf(feeders);finite(solid,bulk);
            for(var f:feeders){
                var first=f.route.getFirst();var last=f.route.getLast();
                if(first.height-last.height<20||Math.hypot(first.x-last.x,first.z-last.z)<60||f.source.thickness()<2)
                    throw new IllegalArgumentException("Accepted talus lacks viable source route");
                for(int i=1;i<f.route.size();i++)if(f.route.get(i).height>f.route.get(i-1).height+.15)
                    throw new IllegalArgumentException("Accepted talus contains uphill transport");
            }
            if(body.thickness()<3)throw new IllegalArgumentException("Accepted talus has no resolved body");
            if(solid<=0||!near(solid,sourceVolume(feeders))||!near(bulk,sampledVolume(body))||!near(solid,bulk*(1-POROSITY)))
                throw new IllegalArgumentException("Talus sources and body do not balance");
        }
    }
    public record Compiled(Accepted accepted,CausalGraph.Result causal){}
    @FunctionalInterface public interface Heights{double at(double x,double z);}
    public record Observation(boolean visible,int sourceScars,int bodyColumns,int visibleColumns,int transverseLanes,double x,double z){}
    public static final CausalGraph.Key<Candidate> CANDIDATE=new CausalGraph.Key<>("geolab:talus_candidate",Candidate.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Supply> SUPPLY=new CausalGraph.Key<>("geolab:talus_supply",Supply.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Accepted> DEPOSIT=new CausalGraph.Key<>("geolab:talus_deposit",Accepted.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(supplySpec(),settlementSpec()));
    private TalusAccumulation(){}
    public static Compiled compile(long seed,Candidate p){
        var input=new CausalGraph.Ref(p.id,"candidate");
        var events=List.of(new CausalGraph.Event(p.id+"/supply","geolab:talus_supply",p.id,Map.of("candidate",input),Map.of(),p.bounds(),1),
                new CausalGraph.Event(p.id+"/settle","geolab:talus_settlement",p.id,Map.of("supply",new CausalGraph.Ref(p.id+"/supply","supply")),Map.of(),p.bounds(),1));
        var result=COMPILER.evaluate(seed,1,events,Map.of(input,new CausalGraph.External(CANDIDATE,p)));
        Accepted accepted=null;for(var e:result.events())if(e.outcome() instanceof CausalGraph.Accepted a&&a.facts().get("deposit") instanceof Accepted d)accepted=d;
        return new Compiled(accepted,result);
    }
    public static CausalGraph.Spec supplySpec(){return new CausalGraph.Spec("geolab:talus_supply",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.PROCESS,7,
            Map.of("candidate",CANDIDATE),Map.of("supply",SUPPLY),Map.of(),Set.of(CausalGraph.Channel.BEDROCK),4,c->{
        var p=c.read("candidate",Candidate.class);
        return new CausalGraph.Accepted(Map.of("supply",new Supply(p,sourceVolume(p.feeders))),List.of(new CausalGraph.Effect(CausalGraph.Channel.BEDROCK,c.support(),0)),1);
    });}
    public static CausalGraph.Spec settlementSpec(){return new CausalGraph.Spec("geolab:talus_settlement",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.PROCESS,8,
            Map.of("supply",SUPPLY),Map.of("deposit",DEPOSIT),Map.of(),Set.of(CausalGraph.Channel.BEDROCK,CausalGraph.Channel.SEDIMENT,CausalGraph.Channel.TRANSPORT),800,c->{
        var supply=c.read("supply",Supply.class);var p=supply.candidate;int work=0;
        for(var f:p.feeders){
            for(int i=1;i<f.route.size();i++){c.charge(1);work++;if(f.route.get(i).height>f.route.get(i-1).height+.15)return new CausalGraph.Absent("talus_route_uphill",work);}
            var start=f.route.getFirst();var end=f.route.getLast();
            if(start.height-end.height<20||Math.hypot(start.x-end.x,start.z-end.z)<60)return new CausalGraph.Absent("insufficient_talus_relief",work);
        }
        double requested=sampledVolume(p.body),scale=Math.min(1,supply.solid/(requested*(1-POROSITY)));
        var body=scaled(p.body,scale);if(body.thickness()<3)return new CausalGraph.Absent("talus_below_visible_resolution",work);
        double bulk=sampledVolume(body),solid=bulk*(1-POROSITY),fraction=solid/supply.solid;
        var feeders=p.feeders.stream().map(f->new Feeder(scaled(f.source,fraction),f.route)).toList();
        if(feeders.stream().anyMatch(f->f.source.thickness()<2))return new CausalGraph.Absent("talus_source_below_resolution",work);
        var accepted=new Accepted(p.id,p.parent,p.kind,feeders,body,solid,bulk);
        return new CausalGraph.Accepted(Map.of("deposit",accepted),List.of(new CausalGraph.Effect(CausalGraph.Channel.BEDROCK,c.support(),-solid),
                new CausalGraph.Effect(CausalGraph.Channel.SEDIMENT,c.support(),bulk),new CausalGraph.Effect(CausalGraph.Channel.TRANSPORT,c.support(),solid)),work);
    });}
    public static Observation observe(Accepted p,Heights before,Heights bed,Heights finalHeight){
        int scars=0,columns=0,visible=0,lanes=0;double best=0,bx=p.body.x(),bz=p.body.z();
        for(var f:p.feeders){int x=(int)Math.round(f.source.x()),z=(int)Math.round(f.source.z());
            double actual=Math.floor(finalHeight.at(x,z)),expected=Math.floor(before.at(x,z)-f.source.addition(x,z));
            if(actual==expected&&Math.floor(before.at(x,z))-actual>=2)scars++;
        }
        var b=p.body;double r=Math.hypot(b.length(),b.width());
        for(int z=(int)Math.floor(b.z()-r);z<=Math.ceil(b.z()+r);z+=3)for(int x=(int)Math.floor(b.x()-r);x<=Math.ceil(b.x()+r);x+=3){
            double own=b.addition(x,z);if(own<1)continue;columns++;
            double base=Math.floor(bed.at(x,z)),actual=Math.floor(finalHeight.at(x,z));
            if(actual==Math.floor(bed.at(x,z)+own)&&actual-base>=1){visible++;if(actual-base>best){best=actual-base;bx=x;bz=z;}}
        }
        for(int side=-1;side<=1;side++){
            double v=side*b.width()*.45;int x=(int)Math.round(b.x()-Math.sin(b.axis())*v),z=(int)Math.round(b.z()+Math.cos(b.axis())*v);
            double base=bed.at(x,z),top=Math.floor(finalHeight.at(x,z));
            if(top==Math.floor(base+b.addition(x,z))&&top-Math.floor(base)>=2)lanes++;
        }
        return new Observation(scars==p.feeders.size()&&columns>=12&&visible>=columns*.8&&best>=3&&(p.kind!=Kind.APRON||lanes==3),scars,columns,visible,lanes,bx,bz);
    }
    private static double sourceVolume(List<Feeder> feeders){return feeders.stream().mapToDouble(f->sampledVolume(f.source)).sum();}
    private static Deposit scaled(Deposit d,double scale){return new Deposit(d.id(),d.x(),d.z(),d.axis(),d.length(),d.width(),d.thickness()*scale,d.cover(),d.shape(),d.morphology());}
    private static void validate(Deposit d){Objects.requireNonNull(d);identity(d.id());finite(d.x(),d.z(),d.axis(),d.length(),d.width(),d.thickness());
        if(d.length()<1||d.length()>60||d.width()<1||d.width()>60||d.thickness()<=0||d.thickness()>32||d.cover()==null||d.shape()==null)throw new IllegalArgumentException("Invalid talus body");}
    private static boolean near(double a,double b){return Math.abs(a-b)<1e-8*Math.max(1,Math.max(Math.abs(a),Math.abs(b)));}
    private static void identity(String s){if(s==null||!s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))throw new IllegalArgumentException("Invalid talus id");}
    private static void finite(double... values){for(double v:values)if(!Double.isFinite(v))throw new IllegalArgumentException("Non-finite talus input");}
}
