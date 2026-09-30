package com.geolab.worldgen.v3;

import java.util.*;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Former frozen-debris creep -> explicitly thawed static tongue snapshot.
 * RGIK: https://www.rgik.org/what-are-rock-glaciers/ (read 2026-09-12).
 * Activity is NOT an ice-content inference. This operator deliberately requires
 * a separate thermal-history input. Thermal indices and shape coefficients are
 * uncalibrated teaching proxies, not a permafrost/creep dynamics simulation.
 */
public final class RelictTongue {
    private RelictTongue() {}
    public static final double POROSITY=.38, HISTORICAL_AIR=.10;
    public record ThermalHistory(String id,double formerlyFrozen,double snapshotFrozen,double historicalIceFraction,int frozenYears) {
        public ThermalHistory{identity(id);ratio(formerlyFrozen);ratio(snapshotFrozen);ratio(historicalIceFraction);
            if(historicalIceFraction>.65||frozenYears<0||frozenYears>100_000)throw new IllegalArgumentException("Unbounded frozen history");}
    }
    /** Parameters owned by this landform; unrelated deposits carry no Morphology. */
    public record Morphology(double frontRounding,double ridges,double phase) implements DepositGeometry {
        @Override public DepositShape shape(){return DepositShape.RELICT_TONGUE;}
        public Morphology{finite(frontRounding,ridges,phase);if(frontRounding<.35||frontRounding>.8||ridges<0||ridges>.12||Math.abs(phase)>Math.PI)
            throw new IllegalArgumentException("Invalid relict morphology");}
        public double weight(double u,double v){
            if(Math.abs(v)>=1||Math.abs(u)>=1)return 0;
            double front=1-.22*v*v,back=-1+.08*v*v;
            if(u<=back||u>=front)return 0;
            double envelope=smooth((u-back)/1.05)*smooth((front-u)/frontRounding)*Math.pow(1-v*v,2);
            double undulations=1+ridges*Math.cos(3*Math.PI*u+phase)*(1-u*u);
            return envelope*undulations/(smooth(1/1.05)*(1+ridges*Math.cos(phase)));
        }
    }
    public record Candidate(String id,String parent,TalusAccumulation.Feeder feeder,Deposit root,Deposit body,ThermalHistory thermal) {
        public Candidate{
            identity(id);identity(parent);Objects.requireNonNull(feeder);Objects.requireNonNull(thermal);validate(root);validate(body);
            if(root.shape()!=DepositShape.ELLIPTIC||root.cover()!=Cover.BLOCKS||body.shape()!=DepositShape.RELICT_TONGUE||body.cover()!=Cover.RELICT||body.morphology()==null)
                throw new IllegalArgumentException("Relict process/shape mismatch");
            if(body.length()<body.width()*1.8||root.id().equals(body.id())||feeder.source().id().equals(body.id()))throw new IllegalArgumentException("Not a separate tongue");
            var end=feeder.route().getLast();if(Math.hypot(end.x()-body.x(),end.z()-body.z())>1)throw new IllegalArgumentException("Disconnected tongue route");
            if(Math.hypot(root.x()-body.x(),root.z()-body.z())<16||Math.hypot(root.x()-body.x(),root.z()-body.z())>40)
                throw new IllegalArgumentException("No bounded historical displacement");
            if(feeder.route().stream().noneMatch(p->Math.hypot(root.x()-p.x(),root.z()-p.z())<=1))throw new IllegalArgumentException("Root outside inherited transport");
            var source=feeder.source();double r=Math.hypot(source.length(),source.width());
            for(var d:List.of(root,body))if(Math.hypot(d.x()-source.x(),d.z()-source.z())<=r+Math.hypot(d.length(),d.width()))
                throw new IllegalArgumentException("Rock source overlaps historical/current body");
        }
        public CausalGraph.Bounds bounds(){
            double x0=Double.POSITIVE_INFINITY,z0=x0,x1=Double.NEGATIVE_INFINITY,z1=x1;
            for(var d:List.of(feeder.source(),root,body)){double r=Math.hypot(d.length(),d.width());x0=Math.min(x0,d.x()-r);x1=Math.max(x1,d.x()+r);z0=Math.min(z0,d.z()-r);z1=Math.max(z1,d.z()+r);}
            for(var p:feeder.route()){x0=Math.min(x0,p.x());x1=Math.max(x1,p.x());z0=Math.min(z0,p.z());z1=Math.max(z1,p.z());}
            return new CausalGraph.Bounds(x0,-64,z0,x1,320,z1);
        }
    }
    public record Frozen(Candidate candidate,double solid,double ice,Deposit mixture) {
        public Frozen{
            Objects.requireNonNull(candidate);finite(solid,ice);validate(mixture);
            double f=candidate.thermal.historicalIceFraction,bulk=sampledVolume(mixture);
            if(candidate.thermal.formerlyFrozen<.5||candidate.thermal.frozenYears<2||f<.2||solid<=0||solid>sampledVolume(candidate.feeder.source())+1e-6
                    ||!near(solid,bulk*(1-HISTORICAL_AIR-f))||!near(ice,bulk*f)||!sameFootprint(candidate.root,mixture))
                throw new IllegalArgumentException("Forged historical frozen mixture");
        }
    }
    public record Deformed(Frozen frozen,double displacement,double descent) {
        public Deformed{Objects.requireNonNull(frozen);finite(displacement,descent);var p=frozen.candidate;validateRoute(p);
            double actual=Math.hypot(p.body.x()-p.root.x(),p.body.z()-p.root.z());
            double rootHeight=rootHeight(p),end=p.feeder.route().getLast().height();
            if(!near(displacement,actual)||!near(descent,rootHeight-end)||descent<3)throw new IllegalArgumentException("Forged or uphill creep history");}
    }
    public record Accepted(String id,String parent,TalusAccumulation.Feeder feeder,Deposit body,Deformed history,
                           double solid,double bulk,double historicalIceLost,double currentIce) {
        public Accepted{
            Objects.requireNonNull(history);validate(body);finite(solid,bulk,historicalIceLost,currentIce);
            var p=history.frozen.candidate;
            if(!id.equals(p.id)||!parent.equals(p.parent)||!sameFootprint(body,p.body)||!sameFootprint(feeder.source(),p.feeder.source())||!feeder.route().equals(p.feeder.route()))
                throw new IllegalArgumentException("Relict result disconnected from accepted history");
            if(p.thermal.snapshotFrozen>=.45||p.thermal.formerlyFrozen-p.thermal.snapshotFrozen<.12||currentIce!=0)
                throw new IllegalArgumentException("Thawed snapshot lacks independent thermal evidence");
            if(body.thickness()<3||body.thickness()>p.body.thickness()+1e-6||feeder.source().thickness()<2
                    ||!near(solid,sampledVolume(feeder.source()))||!near(bulk,sampledVolume(body))||!near(solid,bulk*(1-POROSITY))
                    ||!near(solid,history.frozen.solid)||!near(historicalIceLost,history.frozen.ice))throw new IllegalArgumentException("Relict material/ice budget mismatch");
        }
    }
    public record Compiled(Accepted accepted,CausalGraph.Result causal){}
    public record Observation(boolean visible,int columns,int exposed,int landmarks,double x,double z){}
    @FunctionalInterface public interface Heights {double at(double x,double z);}
    public static final CausalGraph.Key<Candidate> CANDIDATE=new CausalGraph.Key<>("geolab:relict_candidate",Candidate.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Frozen> FROZEN=new CausalGraph.Key<>("geolab:historical_frozen_debris",Frozen.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Deformed> DEFORMED=new CausalGraph.Key<>("geolab:historical_creep",Deformed.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Accepted> DEPOSIT=new CausalGraph.Key<>("geolab:relict_snapshot",Accepted.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(freezeSpec(),creepSpec(),snapshotSpec()));

    public static Compiled compile(long seed,Candidate p){
        var input=new CausalGraph.Ref(p.id,"candidate");var events=List.of(
                new CausalGraph.Event(p.id+"/freeze","geolab:historical_freezing",p.id,Map.of("candidate",input),Map.of(),p.bounds(),1),
                new CausalGraph.Event(p.id+"/creep","geolab:historical_creep",p.id,Map.of("frozen",new CausalGraph.Ref(p.id+"/freeze","frozen")),Map.of(),p.bounds(),1),
                new CausalGraph.Event(p.id+"/snapshot","geolab:thawed_tongue_snapshot",p.id,Map.of("deformed",new CausalGraph.Ref(p.id+"/creep","deformed")),Map.of(),p.bounds(),1));
        var result=COMPILER.evaluate(seed,1,events,Map.of(input,new CausalGraph.External(CANDIDATE,p)));Accepted accepted=null;
        for(var e:result.events())if(e.outcome() instanceof CausalGraph.Accepted a&&a.facts().get("deposit") instanceof Accepted d)accepted=d;
        return new Compiled(accepted,result);
    }
    public static CausalGraph.Spec freezeSpec(){return new CausalGraph.Spec("geolab:historical_freezing",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.FACT,9,
            Map.of("candidate",CANDIDATE),Map.of("frozen",FROZEN),Map.of(),Set.of(),4,c->{
        var p=c.read("candidate",Candidate.class);var t=p.thermal;
        if(t.formerlyFrozen<.5||t.historicalIceFraction<.2||t.frozenYears<2)return new CausalGraph.Absent("no_sustained_former_frozen_ground",1);
        double fraction=1-HISTORICAL_AIR-t.historicalIceFraction;
        double solid=Math.min(sampledVolume(p.feeder.source()),Math.min(sampledVolume(p.body)*(1-POROSITY),sampledVolume(p.root)*fraction));
        double frozenBulk=solid/fraction;var mixture=scaled(p.root,frozenBulk/sampledVolume(p.root));
        return new CausalGraph.Accepted(Map.of("frozen",new Frozen(p,solid,frozenBulk*t.historicalIceFraction,mixture)),List.of(),2);
    });}
    public static CausalGraph.Spec creepSpec(){return new CausalGraph.Spec("geolab:historical_creep",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.PROCESS,10,
            Map.of("frozen",FROZEN),Map.of("deformed",DEFORMED),Map.of(),Set.of(CausalGraph.Channel.TRANSPORT),300,c->{
        var f=c.read("frozen",Frozen.class);var p=f.candidate;var route=p.feeder.route();int work=0;
        for(int i=1;i<route.size();i++){c.charge(1);work++;if(route.get(i).height()>route.get(i-1).height()+.15)return new CausalGraph.Absent("creep_route_uphill",work);}
        double displacement=Math.hypot(p.body.x()-p.root.x(),p.body.z()-p.root.z()),descent=rootHeight(p)-route.getLast().height();
        if(route.getFirst().height()-route.getLast().height()<20||descent<3)return new CausalGraph.Absent("insufficient_creep_descent",work);
        // Deferred physical intent, committed only together with the final snapshot.
        return new CausalGraph.Accepted(Map.of("deformed",new Deformed(f,displacement,descent)),List.of(new CausalGraph.Effect(CausalGraph.Channel.TRANSPORT,c.support(),0)),work);
    });}
    public static CausalGraph.Spec snapshotSpec(){return new CausalGraph.Spec("geolab:thawed_tongue_snapshot",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.PROCESS,11,
            Map.of("deformed",DEFORMED),Map.of("deposit",DEPOSIT),Map.of(),Set.of(CausalGraph.Channel.BEDROCK,CausalGraph.Channel.SEDIMENT,CausalGraph.Channel.TRANSPORT),4,c->{
        var history=c.read("deformed",Deformed.class);var f=history.frozen;var p=f.candidate;
        if(p.thermal.snapshotFrozen>=.45||p.thermal.formerlyFrozen-p.thermal.snapshotFrozen<.12)return new CausalGraph.Absent("not_an_explicitly_thawed_snapshot",1);
        var body=scaled(p.body,f.solid/((1-POROSITY)*sampledVolume(p.body)));
        var source=scaled(p.feeder.source(),f.solid/sampledVolume(p.feeder.source()));
        if(body.thickness()<3||source.thickness()<2)return new CausalGraph.Absent("relict_below_visible_resolution",1);
        var accepted=new Accepted(p.id,p.parent,new TalusAccumulation.Feeder(source,p.feeder.route()),body,history,f.solid,sampledVolume(body),f.ice,0);
        // No present WATER credit: historical melting has already left this snapshot.
        return new CausalGraph.Accepted(Map.of("deposit",accepted),List.of(new CausalGraph.Effect(CausalGraph.Channel.BEDROCK,c.support(),-f.solid),
                new CausalGraph.Effect(CausalGraph.Channel.SEDIMENT,c.support(),accepted.bulk),new CausalGraph.Effect(CausalGraph.Channel.TRANSPORT,c.support(),f.solid)),2);
    });}
    public static Observation observe(Accepted p,Heights before,Heights bed,Heights surface){
        var b=p.body;var s=p.feeder.source();int sx=(int)Math.round(s.x()),sz=(int)Math.round(s.z());
        boolean source=Math.floor(surface.at(sx,sz))==Math.floor(before.at(sx,sz)-s.addition(sx,sz))&&Math.floor(before.at(sx,sz))-Math.floor(surface.at(sx,sz))>=2;
        int columns=0,exposed=0,landmarks=0;double best=0,bx=b.x(),bz=b.z(),r=Math.hypot(b.length(),b.width());
        for(int z=(int)Math.floor(b.z()-r);z<=Math.ceil(b.z()+r);z+=3)for(int x=(int)Math.floor(b.x()-r);x<=Math.ceil(b.x()+r);x+=3){
            double own=b.addition(x,z);if(own<1)continue;columns++;double base=bed.at(x,z),actual=Math.floor(surface.at(x,z));
            if(actual==Math.floor(base+own)&&actual-Math.floor(base)>=1){exposed++;if(actual-Math.floor(base)>best){best=actual-Math.floor(base);bx=x;bz=z;}}
        }
        // Root, interior, front, and both lateral margins must all survive.
        for(var point:List.of(new double[]{-.4,0},new double[]{0,0},new double[]{.75,0},new double[]{.2,-.45},new double[]{.2,.45})){
            int x=(int)Math.round(b.x()+Math.cos(b.axis())*b.length()*point[0]-Math.sin(b.axis())*b.width()*point[1]);
            int z=(int)Math.round(b.z()+Math.sin(b.axis())*b.length()*point[0]+Math.cos(b.axis())*b.width()*point[1]);
            double base=bed.at(x,z),actual=Math.floor(surface.at(x,z));if(actual==Math.floor(base+b.addition(x,z))&&actual-Math.floor(base)>=2)landmarks++;
        }
        return new Observation(source&&columns>=24&&exposed>=columns*.8&&landmarks==5,columns,exposed,landmarks,bx,bz);
    }
    /** Shared, smooth regional history, independent of current wind-snow supply. */
    public static ThermalHistory thermal(long seed,double x,double z,double height){
        finite(x,z,height);double u=x/3072,v=z/3072;int ix=(int)Math.floor(u),iz=(int)Math.floor(v);double tx=smooth(u-ix),tz=smooth(v-iz);
        double a=field(seed,ix,iz),b=field(seed,ix+1,iz),c=field(seed,ix,iz+1),d=field(seed,ix+1,iz+1);
        double regional=(a+(b-a)*tx)*(1-tz)+(c+(d-c)*tx)*tz;
        double former=clamp(.30+.55*clamp((height-100)/160)+.20*regional),present=clamp(former-(.18+.16*regional));
        // A fixed illustrative historical epoch, not a dated reconstruction of a park.
        return new ThermalHistory("geolab:paleothermal/"+ix+"/"+iz,former,present,.30+.15*former,2000);
    }
    private static double field(long seed,int x,int z){return CausalGraph.eventRandom(seed,1,"geolab:paleothermal/"+x+"/"+z,"geolab:historical_freezing","geolab:thermal_field",1,"support",0);}
    public static Deposit scaled(Deposit d,double factor){return new Deposit(d.id(),d.x(),d.z(),d.axis(),d.length(),d.width(),d.thickness()*factor,d.cover(),d.shape(),d.morphology());}
    private static boolean sameFootprint(Deposit a,Deposit b){return a.id().equals(b.id())&&a.x()==b.x()&&a.z()==b.z()&&a.axis()==b.axis()&&a.length()==b.length()&&a.width()==b.width()&&a.cover()==b.cover()&&a.shape()==b.shape()&&Objects.equals(a.morphology(),b.morphology());}
    private static double rootHeight(Candidate p){return p.feeder.route().stream().min(Comparator.comparingDouble(q->Math.hypot(p.root.x()-q.x(),p.root.z()-q.z()))).orElseThrow().height();}
    private static void validateRoute(Candidate p){var r=p.feeder.route();for(int i=1;i<r.size();i++)if(r.get(i).height()>r.get(i-1).height()+.15)throw new IllegalArgumentException("Uphill historical transport");
        if(r.getFirst().height()-r.getLast().height()<20)throw new IllegalArgumentException("Insufficient route relief");}
    private static void validate(Deposit d){Objects.requireNonNull(d);identity(d.id());finite(d.x(),d.z(),d.axis(),d.length(),d.width(),d.thickness());
        if(d.length()<1||d.length()>60||d.width()<1||d.width()>60||d.thickness()<=0||d.thickness()>32||d.shape()==null||d.cover()==null)throw new IllegalArgumentException("Invalid bounded relict geometry");}
    private static double smooth(double t){t=clamp(t);return t*t*(3-2*t);}
    private static double clamp(double x){return Math.max(0,Math.min(1,x));}
    private static boolean near(double a,double b){return Math.abs(a-b)<1e-8*Math.max(1,Math.max(Math.abs(a),Math.abs(b)));}
    private static void ratio(double v){finite(v);if(v<0||v>1)throw new IllegalArgumentException("Ratio out of bounds");}
    private static void finite(double... values){for(double v:values)if(!Double.isFinite(v))throw new IllegalArgumentException("Nonfinite relict input");}
    private static void identity(String s){if(s==null||!s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))throw new IllegalArgumentException("Invalid relict id");}
}
