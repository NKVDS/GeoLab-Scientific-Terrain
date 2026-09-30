package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One bounded historical wind episode, not a runtime simulation. Each source
 * assigns its mobile snow once; receivers gather those same immutable transfers.
 * Amounts use snow-layer equivalents over an 8x8 node's basis footprint. */
public final class WindSnowTransport {
    public record Key(int x,int z) {}
    public record Settings(double supplyScale,int fetchSteps,int maxLayers) {
        public Settings {
            if(!Double.isFinite(supplyScale)||supplyScale<0||supplyScale>1.5||fetchSteps<1||fetchSteps>8||maxLayers<1||maxLayers>8)
                throw new IllegalArgumentException("Invalid wind-snow settings");
        }
        public static Settings sparseAlpine(){return new Settings(1,6,6);}
    }
    public record Node(Key key,StaticSnowPlan.Surface surface,StaticSnowPlan.Climate climate,boolean wet) {
        public Node { java.util.Objects.requireNonNull(key);java.util.Objects.requireNonNull(surface);java.util.Objects.requireNonNull(climate); }
    }
    public record Corridor(List<Node> nodes) { public Corridor { nodes=List.copyOf(nodes); } }
    public record Transfer(String id,Key source,Key sink,List<Key> path,double precipitation,double local,double mobile,double exported) {
        public Transfer {
            java.util.Objects.requireNonNull(id);java.util.Objects.requireNonNull(source);path=List.copyOf(path);
            nonnegative(precipitation,local,mobile,exported);
            balanced(precipitation,local+mobile);balanced(mobile,(sink==null?0:mobile)+exported);
            if(path.size()>8||path.contains(source)||path.stream().distinct().count()!=path.size()
                    ||sink!=null&&(mobile==0||path.isEmpty()||!sink.equals(path.getLast())))
                throw new IllegalArgumentException("Invalid snow transfer identity/path");
        }
        public double received(){return sink==null?0:mobile;}
    }
    public record Settlement(Key key,double precipitation,double local,double outgoing,double incoming,double retained,double overflow,List<String> sources) {
        public Settlement {
            java.util.Objects.requireNonNull(key);sources=List.copyOf(sources);
            nonnegative(precipitation,local,outgoing,incoming,retained,overflow);
            balanced(precipitation,local+outgoing);balanced(local+incoming,retained+overflow);
            if(sources.stream().distinct().count()!=sources.size()||incoming>0&&sources.isEmpty())
                throw new IllegalArgumentException("Invalid snow settlement receipts");
        }
    }
    public record Compiled(Transfer transfer,CausalGraph.Result causal) {}
    @FunctionalInterface public interface Sampler { Node at(Key key); }
    public static final CausalGraph.Key<Node> SOURCE=new CausalGraph.Key<>("geolab:snow_source",Node.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Corridor> CORRIDOR=new CausalGraph.Key<>("geolab:snow_wind_corridor",Corridor.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Transfer> TRANSFER=new CausalGraph.Key<>("geolab:snow_transfer",Transfer.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(spec()));
    private final long seed;
    private final Sampler sampler;
    private final Settings settings;
    private final Object lock;
    private final LinkedHashMap<Key,Compiled> transfers=new LinkedHashMap<>(256,.75f,true);
    private final LinkedHashMap<Key,Settlement> settlements=new LinkedHashMap<>(256,.75f,true);

    public WindSnowTransport(long seed,Sampler sampler,Settings settings){this(seed,sampler,settings,new Object());}
    WindSnowTransport(long seed,Sampler sampler,Settings settings,Object lock){
        this.seed=seed;this.sampler=java.util.Objects.requireNonNull(sampler);this.settings=java.util.Objects.requireNonNull(settings);this.lock=java.util.Objects.requireNonNull(lock);
    }
    public Settings settings(){return settings;}
    public Compiled transfer(Key key){synchronized(lock){return transferLocked(key);}}
    private Compiled transferLocked(Key key){
        Compiled cached=transfers.get(key);if(cached!=null)return cached;
        Node source=sample(key);List<Node> corridor=new ArrayList<>();Key previous=key;
        if(!source.wet&&source.climate.supply()>0&&settings.supplyScale>0){
            for(int i=1;i<=settings.fetchSteps;i++){
                Key next=new Key(key.x+(int)Math.round(Math.cos(source.climate.windAxis())*i),key.z+(int)Math.round(Math.sin(source.climate.windAxis())*i));
                if(next.equals(previous))continue;
                corridor.add(sample(next));previous=next;
            }
        }
        String owner="geolab:snow_source/"+key.x+"/"+key.z;
        double x=(double)key.x*StaticSnowPlan.STEP,z=(double)key.z*StaticSnowPlan.STEP,reach=(settings.fetchSteps+1)*StaticSnowPlan.STEP;
        var event=new CausalGraph.Event(owner+"/wind","geolab:wind_snow_transfer",owner,
                Map.of("source",new CausalGraph.Ref(owner,"source"),"corridor",new CausalGraph.Ref(owner,"corridor")),
                Map.of("supply_scale",settings.supplyScale,"fetch_steps",(double)settings.fetchSteps),
                new CausalGraph.Bounds(x-reach,-64,z-reach,x+reach,320,z+reach),1);
        var facts=Map.of(new CausalGraph.Ref(owner,"source"),new CausalGraph.External(SOURCE,source),new CausalGraph.Ref(owner,"corridor"),new CausalGraph.External(CORRIDOR,new Corridor(corridor)));
        var result=COMPILER.evaluate(seed,1,List.of(event),facts);
        Compiled value=new Compiled((Transfer)((CausalGraph.Accepted)result.events().getFirst().outcome()).facts().get("transfer"),result);
        transfers.put(key,value);if(transfers.size()>8192)transfers.remove(transfers.keySet().iterator().next());return value;
    }
    public Settlement settle(Key key){synchronized(lock){
        Settlement cached=settlements.get(key);if(cached!=null)return cached;
        Node node=sample(key);Transfer own=transferLocked(key).transfer;double incoming=0;List<String> sources=new ArrayList<>();
        if(sinkStrength(node)>=.12)for(int dz=-settings.fetchSteps;dz<=settings.fetchSteps;dz++)for(int dx=-settings.fetchSteps;dx<=settings.fetchSteps;dx++){
            if(dx==0&&dz==0)continue;
            Key donor=new Key(key.x+dx,key.z+dz);Node origin=sample(donor);
            // Exact directed source paths are bounded; this half-plane filter
            // cannot discard a path that points from donor toward this sink.
            if(-dx*Math.cos(origin.climate.windAxis())-dz*Math.sin(origin.climate.windAxis())<=0)continue;
            Transfer t=transferLocked(donor).transfer;
            if(key.equals(t.sink)){incoming+=t.received();sources.add(t.id);}
        }
        double total=own.local+incoming,retained=Math.min(settings.maxLayers,total);
        Settlement value=new Settlement(key,own.precipitation,own.local,own.mobile,incoming,retained,total-retained,sources);
        settlements.put(key,value);if(settlements.size()>4096)settlements.remove(settlements.keySet().iterator().next());return value;
    }}
    private Node sample(Key key){
        Node node=java.util.Objects.requireNonNull(sampler.at(key));
        if(!key.equals(node.key))throw new IllegalArgumentException("Snow sampler returned the wrong lattice node");
        return node;
    }
    public static double windwardSlope(Node n){return n.surface.gradientX()*Math.cos(n.climate.windAxis())+n.surface.gradientZ()*Math.sin(n.climate.windAxis());}
    public static double sinkStrength(Node n){
        if(n.wet||windwardSlope(n)>.05)return 0;
        double stable=clamp((1-Math.hypot(n.surface.gradientX(),n.surface.gradientZ()))/.5);
        double shelter=clamp((n.surface.upwindRise()-2)/12);
        return stable*shelter*(.75+.25*clamp(-n.surface.convexity()/10));
    }
    public static CausalGraph.Spec spec(){
        return new CausalGraph.Spec("geolab:wind_snow_transfer",CausalGraph.Scale.LOCAL,CausalGraph.Kind.PROCESS,7,
                Map.of("source",SOURCE,"corridor",CORRIDOR),Map.of("transfer",TRANSFER),
                Map.of("supply_scale",new CausalGraph.Parameter(CausalGraph.Unit.NONE,0,1.5),"fetch_steps",new CausalGraph.Parameter(CausalGraph.Unit.NONE,1,8)),
                Set.of(CausalGraph.Channel.TRANSPORT),16,c->{
            Node source=c.read("source",Node.class);Corridor corridor=c.read("corridor",Corridor.class);
            double scale=c.parameter("supply_scale"),steps=c.parameter("fetch_steps");
            if(steps!=Math.rint(steps)||corridor.nodes.size()>steps)throw new IllegalArgumentException("Invalid bounded snow corridor");
            List<Key> expected=new ArrayList<>();Key previous=source.key;
            if(!source.wet&&source.climate.supply()>0&&scale>0)for(int i=1;i<=steps;i++){
                Key next=new Key(source.key.x+(int)Math.round(Math.cos(source.climate.windAxis())*i),source.key.z+(int)Math.round(Math.sin(source.climate.windAxis())*i));
                if(!next.equals(previous)){expected.add(next);previous=next;}
            }
            if(!expected.equals(corridor.nodes.stream().map(Node::key).toList()))throw new IllegalArgumentException("Snow corridor must follow the complete ordered wind stencil");
            double altitude=clamp((source.surface.height()-source.climate.referenceElevation()+55)/110);
            // Layer-equivalent historical supply, before mobilization and loss.
            // At default scale a flat unsheltered node still stays below one
            // realized layer; visible drifts need directional donor convergence.
            double precipitation=source.wet?0:2.4*scale*source.climate.supply()*altitude;
            double exposed=clamp(Math.max(0,source.surface.convexity())/14+Math.max(0,windwardSlope(source)));
            double fraction=clamp(.5+.45*exposed-.4*sinkStrength(source));
            double mobile=precipitation*fraction,local=precipitation-mobile;
            Key sink=null;List<Key> path=new ArrayList<>();
            for(Node candidate:corridor.nodes){
                c.charge(1);
                int dx=candidate.key.x-source.key.x,dz=candidate.key.z-source.key.z;
                if(Math.abs(dx)>steps||Math.abs(dz)>steps||dx*Math.cos(source.climate.windAxis())+dz*Math.sin(source.climate.windAxis())<=0)
                    throw new IllegalArgumentException("Snow transport left its downwind support");
                path.add(candidate.key);
                if(candidate.wet)break;
                if(sinkStrength(candidate)>=.12){sink=candidate.key;break;}
            }
            if(mobile==0)sink=null;
            Transfer transfer=new Transfer(c.eventId(),source.key,sink,path,precipitation,local,mobile,sink==null?mobile:0);
            return new CausalGraph.Accepted(Map.of("transfer",transfer),List.of(new CausalGraph.Effect(CausalGraph.Channel.TRANSPORT,c.support(),mobile*StaticSnowPlan.STEP*StaticSnowPlan.STEP/8)),corridor.nodes.size()+1);
        });
    }
    private static void nonnegative(double... values){
        for(double v:values)if(!Double.isFinite(v)||v<0)throw new IllegalArgumentException("Invalid snow budget amount");
    }
    private static void balanced(double a,double b){
        if(!Double.isFinite(b)||Math.abs(a-b)>1e-9*Math.max(1,Math.max(a,b)))throw new IllegalArgumentException("Unbalanced snow budget");
    }
    private static double clamp(double v){return Math.max(0,Math.min(1,v));}
}
