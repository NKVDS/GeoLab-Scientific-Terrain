package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** A single smooth parent ridge constrained by inherited drainage clearance.
 * This predicts retained sediment accommodation; it neither reconstructs a
 * dated erosion history nor excavates the host. Unplaced volume stays unbooked. */
public final class MoraineRemnants {
    @FunctionalInterface public interface Heights {double at(double x,double z);}
    public record Segment(double ax,double az,double bx,double bz,double core,double shoulder) {
        public Segment {
            for(double v:new double[]{ax,az,bx,bz,core,shoulder})if(!Double.isFinite(v))throw new IllegalArgumentException("Nonfinite corridor");
            if(core<=0||shoulder<=core)throw new IllegalArgumentException("Invalid corridor width");
        }
        double retention(double x,double z) {
            double dx=bx-ax,dz=bz-az,l2=dx*dx+dz*dz;
            double t=l2==0?0:Math.clamp(((x-ax)*dx+(z-az)*dz)/l2,0,1);
            double d=Math.hypot(x-ax-t*dx,z-az-t*dz);
            double f=Math.clamp((d-core)/(shoulder-core),0,1);
            return f*f*(3-2*f);
        }
    }
    public record Profile(double bend,double asymmetry,double length,double width,double crestRatio,List<Segment> corridors) implements DepositGeometry {
        public Profile(double bend,double asymmetry,double length,double width,List<Segment> corridors){this(bend,asymmetry,length,width,1,corridors);}
        public Profile {
            if(!Double.isFinite(bend)||!Double.isFinite(asymmetry)||!Double.isFinite(length)||!Double.isFinite(width)
                    ||!Double.isFinite(crestRatio)||crestRatio<=0||crestRatio>1||Math.abs(bend)>.85||Math.abs(asymmetry)>.2||length<=0||width<=0)
                throw new IllegalArgumentException("Invalid moraine parent geometry");
            corridors=List.copyOf(corridors);
        }
        public DepositShape shape(){return DepositShape.MORAINE_REMNANT;}
        public double weight(double u,double v) {
            if(Math.abs(u)>=1||Math.abs(v)>=1)return 0;
            double spine=bend*u*u+asymmetry*u*(1-u*u);
            // Curvature envelope and crest thickness are independent. A broad
            // bowed margin need not turn into a thick elliptical mound.
            double across=(v-spine)/Math.min(crestRatio,1-Math.abs(spine));
            if(Math.abs(across)>=1)return 0;
            double parent=Math.pow(1-u*u,2)*Math.pow(1-across*across,2);
            double retain=1;
            for(var segment:corridors)retain=Math.min(retain,segment.retention(u*length,v*width));
            return parent*retain;
        }
    }
    private record Evidence(Deposit original,Deposit retained,double originalVolume,double retainedVolume,int affectedColumns,int samples) {}
    public record Plan(Optional<Deposit> body,double parentVolume,double retainedVolume,int affectedColumns,CausalGraph.Result causal) {}
    public record Witness(int x,int z,double thickness) {}
    private static final CausalGraph.Key<Evidence> EVIDENCE=new CausalGraph.Key<>("geolab:moraine_retention_evidence",Evidence.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Deposit> RETAINED=new CausalGraph.Key<>("geolab:retained_moraine_geometry",Deposit.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(spec()));
    private MoraineRemnants() {}

    public static Deposit propose(String id,Cut cut,double direction,double along,double side,double supply) {
        double length=cut.radius()*(.65+.25*supply),width=8+6*supply;
        double bend=.15+.15*Math.clamp(cut.morphology().foreLength()-1,-1,1);
        double asymmetry=.15*Math.clamp(cut.morphology().leftWidth()-cut.morphology().rightWidth(),-1,1);
        return new Deposit(id,cut.x()+Math.cos(direction)*along-Math.sin(direction)*side,
                cut.z()+Math.sin(direction)*along+Math.cos(direction)*side,direction+Math.PI*.5,length,width,2+5*supply,Cover.TILL,
                DepositShape.MORAINE_REMNANT,new Profile(bend,asymmetry,length,width,List.of()));
    }
    public static Plan retain(long seed,Deposit original,Outlet route,Heights host) {
        return retain(seed,original,route,host,true);
    }
    public static Plan retain(long seed,Deposit original,Outlet route,Heights host,boolean dissected) {
        if(original.cover()!=Cover.TILL||!(original.morphology() instanceof Profile parent)||!parent.corridors.isEmpty()||route==null||host==null)
            throw new IllegalArgumentException("Retention needs an untouched parent ridge, route and host");
        List<Segment> corridors=new ArrayList<>();
        double extent=Math.hypot(original.length(),original.width());
        for(int i=0;dissected&&i<24;i++) {
            double a=i/24.0,b=(i+1)/24.0;var from=route.point(a);var to=route.point(b);var mid=route.point((a+b)/2);
            // Do not extrapolate the routed reach or carve where rock stands
            // above the inherited route. Radius is a display-scale clearance,
            // not an inferred discharge or calibrated stream width.
            if(Math.hypot(mid[0]-original.x(),mid[1]-original.z())>extent+route.width()+Math.hypot(to[0]-from[0],to[1]-from[1]))continue;
            if(host.at(mid[0],mid[1])>route.longitudinalHeight((a+b)/2)+2)continue;
            double[] p=local(original,from[0],from[1]),q=local(original,to[0],to[1]);
            double core=Math.clamp(route.width()*.08,2,5);
            corridors.add(new Segment(p[0],p[1],q[0],q[1],core,core*2));
        }
        var profile=new Profile(parent.bend,parent.asymmetry,parent.length,parent.width,parent.crestRatio,corridors);
        var retained=new Deposit(original.id(),original.x(),original.z(),original.axis(),original.length(),original.width(),original.thickness(),
                Cover.TILL,DepositShape.MORAINE_REMNANT,profile);
        int n=(int)Math.ceil(extent),affected=0,samples=0;double full=0,left=0;
        if(n>120)throw new IllegalArgumentException("Moraine survey exceeds bounded local work");
        for(int z=(int)Math.floor(original.z()-n);z<=Math.ceil(original.z()+n);z++)
            for(int x=(int)Math.floor(original.x()-n);x<=Math.ceil(original.x()+n);x++) {
                double f=original.addition(x,z),r=retained.addition(x,z);full+=f;left+=r;samples++;
                if(f-r>1e-8)affected++;
            }
        var evidence=new Evidence(original,retained,full,left,affected,samples);
        var ref=new CausalGraph.Ref(original.id()+"/survey","survey");
        var bounds=new CausalGraph.Bounds(original.x()-n-1,-64,original.z()-n-1,original.x()+n+1,320,original.z()+n+1);
        var event=new CausalGraph.Event(original.id()+"/retention","geolab:observe_moraine_retention",original.id(),Map.of("survey",ref),Map.of(),bounds,1);
        var causal=COMPILER.evaluate(seed,1,List.of(event),Map.of(ref,new CausalGraph.External(EVIDENCE,evidence)));
        var outcome=causal.events().getFirst().outcome();
        Optional<Deposit> body=outcome instanceof CausalGraph.Accepted r?Optional.of((Deposit)r.facts().get("body")):Optional.empty();
        return new Plan(body,full,left,affected,causal);
    }
    /** An indexing witness on retained sediment, not at the parent center gap. */
    public static Witness witness(Deposit d) {
        int extent=(int)Math.ceil(Math.hypot(d.length(),d.width()));Witness best=null;
        for(int z=(int)Math.floor(d.z()-extent);z<=Math.ceil(d.z()+extent);z++)
            for(int x=(int)Math.floor(d.x()-extent);x<=Math.ceil(d.x()+extent);x++) {
                double h=d.addition(x,z);if(h>=1&&(best==null||h>best.thickness))best=new Witness(x,z,h);
            }
        return best;
    }
    private static double[] local(Deposit d,double x,double z){double dx=x-d.x(),dz=z-d.z();return new double[]{Math.cos(d.axis())*dx+Math.sin(d.axis())*dz,-Math.sin(d.axis())*dx+Math.cos(d.axis())*dz};}
    public static CausalGraph.Spec spec(){return new CausalGraph.Spec("geolab:observe_moraine_retention",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.OBSERVATION,5,
            Map.of("survey",EVIDENCE),Map.of("body",RETAINED),Map.of(),Set.of(),65536,c->{
        var e=c.read("survey",Evidence.class);c.charge(e.samples);
        if(e.retainedVolume>e.originalVolume+1e-7)throw new IllegalStateException("Retention created sediment");
        if(e.retainedVolume<=1e-8)return new CausalGraph.Absent("no_retained_moraine_accommodation",e.samples);
        return new CausalGraph.Accepted(Map.of("body",e.retained),List.of(),e.samples);
    });}
}
