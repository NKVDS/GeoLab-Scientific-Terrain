package com.geolab.worldgen.v3;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Source-limited static reworked sediment below an explicit accommodation cap.
 * No evolving river, grain sorting simulation, or implicit sediment imports. */
public final class AccommodationFill {
    public enum Kind { BASIN, TROUGH }
    public record Point(double x,double z,double height) {public Point{finite(x,z,height);}}
    @FunctionalInterface public interface Bed {double at(double x,double z);}
    @FunctionalInterface public interface Allowed {boolean at(double x,double z);}
    @FunctionalInterface public interface Weight {double at(double x,double z);}
    public static final class Body {
        private final String id,parent;private final Kind kind;
        private final int minX,minZ,nx,nz;private final double[] thickness;
        private final double x,z,ceiling;
        private Body(String id,String parent,Kind kind,int minX,int minZ,int nx,int nz,double[] thickness,double x,double z,double ceiling){
            this.id=id;this.parent=parent;this.kind=kind;this.minX=minX;this.minZ=minZ;this.nx=nx;this.nz=nz;this.thickness=thickness.clone();this.x=x;this.z=z;this.ceiling=ceiling;
        }
        public String id(){return id;}public String parent(){return parent;}public Kind kind(){return kind;}
        public double x(){return x;}public double z(){return z;}public double ceiling(){return ceiling;}
        public double addition(double x,double z){
            double u=x-minX,v=z-minZ;int ix=(int)Math.floor(u),iz=(int)Math.floor(v);
            if(ix<0||iz<0||ix>=nx-1||iz>=nz-1)return 0;
            double a=thickness[iz*nx+ix],b=thickness[iz*nx+ix+1],c=thickness[(iz+1)*nx+ix],d=thickness[(iz+1)*nx+ix+1];
            return (a+(b-a)*(u-ix))*(1-(v-iz))+(c+(d-c)*(u-ix))*(v-iz);
        }
        public double volume(){double sum=0;for(double value:thickness)sum+=value;return sum;}
        public Body scaled(double factor){
            if(!Double.isFinite(factor)||factor<0||factor>1)throw new IllegalArgumentException("Invalid fill fraction");
            double[] result=thickness.clone();for(int i=0;i<result.length;i++)result[i]*=factor;
            return new Body(id,parent,kind,minX,minZ,nx,nz,result,x,z,ceiling);
        }
        public CausalGraph.Bounds bounds(){return new CausalGraph.Bounds(minX,-64,minZ,minX+nx-1,320,minZ+nz-1);}
        public boolean inside(double x0,double z0,double x1,double z1){return minX>=x0&&minZ>=z0&&minX+nx-1<=x1&&minZ+nz-1<=z1;}
        public boolean overlaps(Body b){return minX<b.minX+b.nx-1&&minX+nx-1>b.minX&&minZ<b.minZ+b.nz-1&&minZ+nz-1>b.minZ;}
    }
    public record Candidate(Body body,ScientificTerrainV3.Deposit source,double sourceVolume,List<Point> route){public Candidate{
        java.util.Objects.requireNonNull(body);validateSource(source);route=validateRoute(route,source,body);
        finite(sourceVolume);if(sourceVolume<=0||!near(sourceVolume,ScientificTerrainV3.sampledVolume(source)))throw new IllegalArgumentException("Source budget differs from excavation geometry");
    }}
    public record Accepted(Body body,ScientificTerrainV3.Deposit source,List<Point> route,double solidVolume,double bulkVolume){public Accepted{
        java.util.Objects.requireNonNull(body);validateSource(source);route=validateRoute(route,source,body);finite(solidVolume,bulkVolume);
        if(solidVolume<=0||bulkVolume<=0||!near(solidVolume,bulkVolume*(1-POROSITY))||!near(bulkVolume,body.volume())||!near(solidVolume,ScientificTerrainV3.sampledVolume(source)))
            throw new IllegalArgumentException("Accepted fill fails geometry/volume reconciliation");
    }}
    public record Compiled(Accepted fill,CausalGraph.Result causal){}
    public static final CausalGraph.Key<Candidate> CANDIDATE=new CausalGraph.Key<>("geolab:accommodation_candidate",Candidate.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Accepted> FILL=new CausalGraph.Key<>("geolab:accepted_accommodation_fill",Accepted.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Double> SUPPLY=new CausalGraph.Key<>("geolab:sediment_supply",Double.class,CausalGraph.Unit.RATIO);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(spec()));
    public static final double POROSITY=.35;
    public static final int MAX_ROUTE_POINTS=257;
    private AccommodationFill(){}

    public static Body propose(String id,String parent,Kind kind,double x,double z,double axis,double length,double width,double ceiling,double slope,double maxDepth,Bed bed,Allowed allowed){
        java.util.Objects.requireNonNull(allowed);
        return proposeWeighted(id,parent,kind,x,z,axis,length,width,ceiling,slope,maxDepth,bed,(px,pz)->allowed.at(px,pz)?1:0);
    }
    public static Body proposeWeighted(String id,String parent,Kind kind,double x,double z,double axis,double length,double width,double ceiling,double slope,double maxDepth,Bed bed,Weight allowed){
        finite(x,z,axis,length,width,ceiling,slope,maxDepth);java.util.Objects.requireNonNull(kind);java.util.Objects.requireNonNull(bed);java.util.Objects.requireNonNull(allowed);
        identity(id);identity(parent);
        if(Math.abs(x)>30_000_000||Math.abs(z)>30_000_000||length<8||width<8||length>64||width>64||maxDepth<=0||maxDepth>48)throw new IllegalArgumentException("Invalid fill envelope");
        double ex=Math.hypot(length*Math.cos(axis),width*Math.sin(axis)),ez=Math.hypot(length*Math.sin(axis),width*Math.cos(axis));
        int minX=(int)Math.floor(x-ex-2),minZ=(int)Math.floor(z-ez-2);
        int nx=(int)Math.ceil(x+ex+2-minX)+1,nz=(int)Math.ceil(z+ez+2-minZ)+1;double[] values=new double[nx*nz];
        for(int iz=0;iz<nz;iz++)for(int ix=0;ix<nx;ix++){
            double px=minX+ix,pz=minZ+iz,dx=px-x,dz=pz-z;
            double u=Math.cos(axis)*dx+Math.sin(axis)*dz,v=-Math.sin(axis)*dx+Math.cos(axis)*dz;
            double r=Math.hypot(u/length,v/width);if(r>=1)continue;
            double weight=allowed.at(px,pz);finite(weight);if(weight<0||weight>1)throw new IllegalArgumentException("Invalid fill mask");if(weight==0)continue;
            // Interior levels toward its accommodation plane; only the edge
            // tapers. Unlike an ellipsoid heap, this preferentially fills lows.
            double t=Math.max(0,Math.min(1,(1-r)/.25));t=t*t*(3-2*t);
            double floor=bed.at(px,pz);finite(floor);
            values[iz*nx+ix]=Math.max(0,Math.min(maxDepth,ceiling+slope*u-floor))*t*weight;
        }
        return new Body(id,parent,kind,minX,minZ,nx,nz,values,x,z,ceiling);
    }
    public static Compiled compile(long seed,Candidate candidate,double supply,double selection){
        return compile(seed,candidate,supply,selection,1);
    }
    /** A static depositional episode may consume only part of the available
     * accommodation/source. Progress is a generation input, never game time. */
    public static Compiled compile(long seed,Candidate candidate,double supply,double selection,double progress){
        ratio(supply);ratio(selection);
        ratio(progress);
        String owner=candidate.body.id();var ref=new CausalGraph.Ref(owner,"candidate");var sr=new CausalGraph.Ref(owner,"supply");
        var b=candidate.body.bounds();var s=candidate.source;double extent=Math.hypot(s.length(),s.width());
        var support=new CausalGraph.Bounds(Math.min(b.minX(),s.x()-extent),-64,Math.min(b.minZ(),s.z()-extent),Math.max(b.maxX(),s.x()+extent),320,Math.max(b.maxZ(),s.z()+extent));
        var e=new CausalGraph.Event(owner+"/settle","geolab:source_limited_infill",owner,Map.of("candidate",ref,"supply",sr),Map.of("selection_weight",selection,"allocation_fraction",progress),support,1);
        var result=COMPILER.evaluate(seed,1,List.of(e),Map.of(ref,new CausalGraph.External(CANDIDATE,candidate),sr,new CausalGraph.External(SUPPLY,supply)));
        var outcome=result.events().getFirst().outcome();
        return new Compiled(outcome instanceof CausalGraph.Accepted a?(Accepted)a.facts().get("fill"):null,result);
    }
    public static CausalGraph.Spec spec(){return new CausalGraph.Spec("geolab:source_limited_infill",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.PROCESS,5,
            Map.of("candidate",CANDIDATE,"supply",SUPPLY),Map.of("fill",FILL),
            Map.of("selection_weight",new CausalGraph.Parameter(CausalGraph.Unit.RATIO,0,1),"allocation_fraction",new CausalGraph.Parameter(CausalGraph.Unit.RATIO,0,1)),
            Set.of(CausalGraph.Channel.BEDROCK,CausalGraph.Channel.SEDIMENT,CausalGraph.Channel.TRANSPORT),MAX_ROUTE_POINTS,c->{
        var proposal=c.read("candidate",Candidate.class);double supply=c.read("supply",Double.class),selection=c.parameter("selection_weight"),fraction=c.parameter("allocation_fraction");
        ratio(supply);
        if(supply<.15||c.random("occupancy",0)>=selection)return new CausalGraph.Absent("no_selected_reworked_supply",1);
        Point first=proposal.route.getFirst(),last=proposal.route.getLast();
        if(Math.hypot(first.x-proposal.source.x(),first.z-proposal.source.z())>1||Math.hypot(last.x-proposal.body.x(),last.z-proposal.body.z())>1)throw new IllegalArgumentException("Route does not join its source and destination");
        for(int i=1;i<proposal.route.size();i++){
            c.charge(1);Point a=proposal.route.get(i-1),b=proposal.route.get(i);
            if(b.height>a.height+.15)return new CausalGraph.Absent("no_downhill_transport_corridor",i);
        }
        if(first.height<last.height+12||proposal.sourceVolume<=0)return new CausalGraph.Absent("no_usable_high_source",proposal.route.size());
        double requested=proposal.body.volume();
        // Compute the bounded fraction first. Converting capacity -> solid ->
        // bulk can round a capacity-limited fraction to 1.0000000000000002.
        // Do not relax Body.scaled's envelope invariant to hide that error.
        double bodyScale=requested>0?Math.min(1,proposal.sourceVolume/(requested*(1-POROSITY)))*fraction:0;
        double bulk=requested*bodyScale,solid=bulk*(1-POROSITY);
        if(requested<=0||bulk<64)return new CausalGraph.Absent("insufficient_accommodation_or_budget",proposal.route.size());
        double scale=solid/proposal.sourceVolume;var s=proposal.source;
        var actualSource=new ScientificTerrainV3.Deposit(s.id(),s.x(),s.z(),s.axis(),s.length(),s.width(),s.thickness()*scale,s.cover());
        var accepted=new Accepted(proposal.body.scaled(bodyScale),actualSource,proposal.route,solid,bulk);
        return new CausalGraph.Accepted(Map.of("fill",accepted),List.of(new CausalGraph.Effect(CausalGraph.Channel.BEDROCK,c.support(),-solid),new CausalGraph.Effect(CausalGraph.Channel.SEDIMENT,proposal.body.bounds(),bulk),new CausalGraph.Effect(CausalGraph.Channel.TRANSPORT,c.support(),solid)),proposal.route.size());
    });}
    public static boolean selected(long seed,String owner,double supply,double selection){
        identity(owner);ratio(supply);ratio(selection);
        return supply>=.15&&CausalGraph.eventRandom(seed,1,owner,"geolab:source_limited_infill",owner+"/settle",1,"occupancy",0)<selection;
    }
    private static List<Point> validateRoute(List<Point> route,ScientificTerrainV3.Deposit source,Body body){
        route=List.copyOf(route);
        if(route.size()<3||route.size()>MAX_ROUTE_POINTS)throw new IllegalArgumentException("Invalid finite infill route");
        Point first=route.getFirst(),last=route.getLast();
        if(Math.hypot(first.x-source.x(),first.z-source.z())>1||Math.hypot(last.x-body.x,last.z-body.z)>1)throw new IllegalArgumentException("Detached infill route");
        for(int i=1;i<route.size();i++){
            Point a=route.get(i-1),b=route.get(i);double d=Math.hypot(b.x-a.x,b.z-a.z);
            if(d<=0||d>1.000001)throw new IllegalArgumentException("Infill corridor must be sampled at most every block");
        }
        return route;
    }
    private static void validateSource(ScientificTerrainV3.Deposit s){
        java.util.Objects.requireNonNull(s);identity(s.id());finite(s.x(),s.z(),s.axis(),s.length(),s.width(),s.thickness());
        if(Math.abs(s.x())>30_000_000||Math.abs(s.z())>30_000_000||s.length()<1||s.width()<1||s.length()>64||s.width()>64||s.thickness()<=0||s.thickness()>48||s.cover()!=ScientificTerrainV3.Cover.ROCK)
            throw new IllegalArgumentException("Invalid excavation source");
    }
    private static void identity(String id){if(id==null||!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))throw new IllegalArgumentException("Invalid fill identity");}
    private static void finite(double... values){for(double v:values)if(!Double.isFinite(v))throw new IllegalArgumentException("Non-finite infill input");}
    private static void ratio(double v){finite(v);if(v<0||v>1)throw new IllegalArgumentException("Invalid infill ratio");}
    private static boolean near(double a,double b){return Math.abs(a-b)<=1e-8*Math.max(1,Math.max(Math.abs(a),Math.abs(b)));}
}
