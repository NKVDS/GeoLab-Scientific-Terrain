package com.geolab.worldgen.v3;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** S31: source-funded material blankets, not margin ridges. These are static
 * preservation scenarios on inherited route beds or independent cut floors. Thickness, slope and
 * spatial thresholds are bounded educational proxies, not calibrated till
 * deposition laws. All candidates still need the shared material ledger. */
public final class TillCover {
    public enum Scenario { THIN, PATCHY, THICK }
    @FunctionalInterface public interface Heights {double at(double x,double z);}
    public record Proposal(String historyId,Scenario scenario,Deposit body){}
    public record Plan(Optional<Proposal> proposal,CausalGraph.Result causal){}
    private record Point(double x,double z){}
    private record Frame(double x,double z,double axis,double length,double width){}
    private record Context(String id,Cut cut,double supply,Optional<Frame> frame,boolean dissected,List<Point> route){
        private Context{route=List.copyOf(route);}
    }
    private static final CausalGraph.Key<Context> HISTORY=new CausalGraph.Key<>(
            "geolab:till_cover_history",Context.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Proposal> PROPOSAL=new CausalGraph.Key<>(
            "geolab:till_cover_proposal",Proposal.class,CausalGraph.Unit.NONE);
    private static final String SPEC="geolab:propose_retained_till_cover";
    private static final int N=33;
    private TillCover(){}

    public static Plan plan(long seed,MoraineHistory.Snapshot history,Heights host){
        if(history==null||host==null)throw new IllegalArgumentException("Missing till cover history/host");
        return plan(seed,context(history),host);
    }
    public static Plan plan(long seed,GlacialBedHistory.Snapshot history,Heights host){
        if(history==null||host==null)throw new IllegalArgumentException("Missing floor bed history/host");
        var f=history.frame();
        return plan(seed,new Context(history.id(),history.cut(),history.supply(),
                Optional.of(new Frame(f.x(),f.z(),f.axis(),f.length(),f.width())),false,List.of()),host);
    }
    private static Context context(MoraineHistory.Snapshot h){
        double span=Math.hypot(h.route().x1()-h.route().x0(),h.route().z1()-h.route().z0());
        if(!Double.isFinite(span)||!Double.isFinite(h.reach())||!Double.isFinite(h.supply())||h.supply()<0||h.supply()>1)
            throw new IllegalArgumentException("Invalid inherited till cover context");
        if(span<1||h.reach()<40||h.supply()<=0)return new Context(h.id(),h.cut(),h.supply(),Optional.empty(),h.dissected(),List.of());
        double t=h.reach()*.48/span;var center=h.route().point(t);double axis=MoraineHistory.tangent(h.route(),t);
        var frame=new Frame(center[0],center[1],axis,Math.clamp(h.reach()*.38,12,56),Math.clamp(h.route().width()*.42,10,32));
        var route=new java.util.ArrayList<Point>();
        for(int i=0;i<33;i++){var p=h.route().point((h.reach()/span)*i/32);route.add(new Point(p[0],p[1]));}
        return new Context(h.id(),h.cut(),h.supply(),Optional.of(frame),h.dissected(),route);
    }
    private static Plan plan(long seed,Context history,Heights host){
        String id=history.id()+"/bed_cover";
        var ref=new CausalGraph.Ref(id+"/history","parent");
        var bounds=new CausalGraph.Bounds(history.cut().x()-300,-64,history.cut().z()-300,
                history.cut().x()+300,320,history.cut().z()+300);
        var spec=new CausalGraph.Spec(SPEC,CausalGraph.Scale.LANDFORM,CausalGraph.Kind.FACT,5,
                Map.of("history",HISTORY),Map.of("proposal",PROPOSAL),Map.of(),Set.of(),8192,c->{
            var h=c.read("history",Context.class);
            if(h.frame().isEmpty()||h.supply()<=0)return new CausalGraph.Absent("no_resolved_ice_bed_for_till_cover",1);
            if(c.random("retention",0)>=.20+.45*h.supply())return new CausalGraph.Absent("exposed_bed_without_retained_till_cover",1);
            double pick=c.random("preservation_scenario",0);
            var scenario=pick<.40?Scenario.THIN:pick<.80?Scenario.PATCHY:Scenario.THICK;
            var body=survey(seed,id,h,scenario,host);c.charge(5*(N-2)*(N-2));
            if(sampledVolume(body)<8)return new CausalGraph.Absent("no_material_retaining_host",5*(N-2)*(N-2));
            return new CausalGraph.Accepted(Map.of("proposal",new Proposal(h.id(),scenario,body)),List.of(),5*(N-2)*(N-2));
        });
        var event=new CausalGraph.Event(id,SPEC,history.id(),Map.of("history",ref),Map.of(),bounds,1);
        var result=new CausalGraph(List.of(spec)).evaluate(seed,1,List.of(event),Map.of(ref,new CausalGraph.External(HISTORY,history)));
        var output=result.events().getFirst().outcome();
        return new Plan(output instanceof CausalGraph.Accepted a?Optional.of((Proposal)a.facts().get("proposal")):Optional.empty(),result);
    }

    static Deposit survey(long seed,String id,MoraineHistory.Snapshot h,Scenario scenario,Heights host){
        return survey(seed,id,context(h),scenario,host);
    }
    private static Deposit survey(long seed,String id,Context h,Scenario scenario,Heights host){
        var frame=h.frame().orElseThrow();double axis=frame.axis(),length=frame.length(),width=frame.width();
        double depth=switch(scenario){case THIN->1.6;case PATCHY->3.2;case THICK->6.5;};
        // Retention intensity is a continuous static-history coordinate, not
        // one fixed thickness stamped onto every instance of a scenario.
        double retained=CausalGraph.eventRandom(seed,1,h.id(),SPEC,id,1,"retained_fraction",0);
        depth*=(.65+.35*h.supply())*(.70+.30*retained);
        double[] values=new double[N*N];double ca=Math.cos(axis),sa=Math.sin(axis);
        var route=h.route();
        for(int iz=1;iz<N-1;iz++)for(int ix=1;ix<N-1;ix++){
            double u=2.0*ix/(N-1)-1,v=2.0*iz/(N-1)-1;
            double x=frame.x()+ca*u*length-sa*v*width,z=frame.z()+sa*u*length+ca*v*width;
            double bed=host.at(x,z),left=host.at(x-3,z),right=host.at(x+3,z),back=host.at(x,z-3),front=host.at(x,z+3);
            for(double y:new double[]{bed,left,right,back,front})if(!Double.isFinite(y))throw new IllegalArgumentException("Nonfinite till host");
            double slope=Math.hypot(right-left,front-back)/6;
            double gentle=1-smooth(.30,.85,slope);
            double convex=Math.max(0,bed-(left+right+back+front)*.25);
            double hostRetention=gentle*(1-smooth(.5,2.5,convex));
            double texture=.65*field(seed,id,x/17,z/17)+.35*field(seed+71,id,x/7,z/7);
            double patch=smooth(scenario==Scenario.PATCHY?.42:.16,scenario==Scenario.PATCHY?.70:.68,texture);
            double envelope=(1-smooth(.70,1,Math.abs(u)))*(1-smooth(.65,1,Math.abs(v)));
            // A later cut route removes its center from the retained cover;
            // intact historical scenarios are allowed across that same bed.
            double clearance=Math.max(3,width*.15);
            double channel=h.dissected()?smooth(clearance,clearance+4,distanceToRoute(route,x,z)):1;
            values[iz*N+ix]=hostRetention*patch*envelope*channel;
        }
        return new Deposit(id,frame.x(),frame.z(),axis,length,width,depth,Cover.TILL,DepositShape.TILL_COVER,
                new SampledDepositGeometry(DepositShape.TILL_COVER,N,N,values));
    }
    private static double distanceToRoute(List<Point> route,double x,double z){
        double best=Double.POSITIVE_INFINITY;
        for(int i=1;i<route.size();i++){
            var a=route.get(i-1);var b=route.get(i);double dx=b.x()-a.x(),dz=b.z()-a.z(),den=dx*dx+dz*dz;
            double t=den==0?0:Math.clamp(((x-a.x())*dx+(z-a.z())*dz)/den,0,1);
            best=Math.min(best,Math.hypot(x-a.x()-t*dx,z-a.z()-t*dz));
        }
        return best;
    }
    private static double field(long seed,String id,double x,double z){
        int ix=(int)Math.floor(x),iz=(int)Math.floor(z);double tx=smooth(0,1,x-ix),tz=smooth(0,1,z-iz);
        double a=random(seed,id,ix,iz),b=random(seed,id,ix+1,iz),c=random(seed,id,ix,iz+1),d=random(seed,id,ix+1,iz+1);
        return (a+(b-a)*tx)*(1-tz)+(c+(d-c)*tx)*tz;
    }
    private static double random(long seed,String id,int x,int z){
        return CausalGraph.eventRandom(seed,1,id,SPEC,id+"/retention_texture/"+x+"/"+z,1,"cell",0);
    }
    private static double smooth(double low,double high,double value){double t=Math.clamp((value-low)/(high-low),0,1);return t*t*(3-2*t);}
}
