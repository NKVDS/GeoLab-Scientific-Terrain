package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Immutable generation-time scenario, NOT a dated ice-dynamics reconstruction.
 * Accepted glacial host and inherited route constrain a shared retreat frame.
 * Independent children can coexist; material/host surveys may still reject them.
 * All numerical reach, persistence and width values are uncalibrated proxies. */
public final class MoraineHistory {
    public enum Kind { MARGIN_RIDGE, LATERAL }
    private record Parent(Cut cut,Outlet route,FiveScaleAtlas.Conditions conditions) {
        private Parent {
            for(double value:new double[]{conditions.ancientIce(),conditions.sedimentSupply()})
                if(!Double.isFinite(value)||value<0||value>1)throw new IllegalArgumentException("Invalid moraine condition ratio");
            if(!Double.isFinite(span(route)))throw new IllegalArgumentException("Nonfinite parent route");
        }
    }
    public record Margin(int stage,double reach,double halfWidth,boolean deposited) {
        public Margin {
            if(stage<0||stage>2||!Double.isFinite(reach)||reach<=0||!Double.isFinite(halfWidth)||halfWidth<=0)
                throw new IllegalArgumentException("Invalid historical margin");
        }
    }
    public record Snapshot(String id,Cut cut,Outlet route,double reach,double supply,boolean dissected,List<Margin> margins) {
        public Snapshot {margins=List.copyOf(margins);}
    }
    public record Proposal(String id,String historyId,String routeId,Kind kind,int stage,int side,boolean dissected,Deposit body) {}
    public record Plan(Optional<Snapshot> snapshot,List<Proposal> proposals,CausalGraph.Result causal) {
        public Plan {proposals=List.copyOf(proposals);}
    }
    /** An intention is not executable sediment. A measured Strip replaces it. */
    public record SideRequest(int side,double reach) implements DepositGeometry {
        public SideRequest {if(Math.abs(side)!=1||!Double.isFinite(reach)||reach<=0)throw new IllegalArgumentException("Invalid side request");}
        public DepositShape shape(){return DepositShape.SCREE_APRON;}
        public double weight(double u,double v){return 0;}
    }
    private static final CausalGraph.Key<Parent> PARENT=new CausalGraph.Key<>("geolab:moraine_parent",Parent.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Snapshot> HISTORY=new CausalGraph.Key<>("geolab:ice_margin_snapshot",Snapshot.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Proposal> PROPOSAL=new CausalGraph.Key<>("geolab:margin_deposition_proposal",Proposal.class,CausalGraph.Unit.NONE);
    private static final String HISTORY_SPEC="geolab:plan_ice_margin_history",PROPOSAL_SPEC="geolab:propose_margin_deposition";
    private static final CausalGraph COMPILER=new CausalGraph(List.of(historySpec(),proposalSpec()));
    private MoraineHistory(){}

    public static Plan plan(long seed,String id,Cut cut,Outlet route,FiveScaleAtlas.Conditions conditions){
        if(cut==null||route==null||conditions==null)throw new IllegalArgumentException("Missing inherited glacial context");
        var bounds=new CausalGraph.Bounds(cut.x()-300,-64,cut.z()-300,cut.x()+300,320,cut.z()+300);
        var ref=new CausalGraph.Ref(id+"/parent","parent");
        List<CausalGraph.Event> events=new ArrayList<>();
        events.add(new CausalGraph.Event(id,HISTORY_SPEC,cut.id(),Map.of("parent",ref),Map.of(),bounds,1));
        for(int stage=0;stage<3;stage++)events.add(child(id,"margin/"+stage,stage,0,bounds));
        for(int side:new int[]{-1,1})events.add(child(id,side<0?"left":"right",0,side,bounds));
        var causal=COMPILER.evaluate(seed,1,events,Map.of(ref,new CausalGraph.External(PARENT,new Parent(cut,route,conditions))));
        var fact=causal.facts().get(new CausalGraph.Ref(id,"history"));
        Optional<Snapshot> snapshot=fact==null?Optional.empty():Optional.of((Snapshot)fact.value());
        List<Proposal> proposals=new ArrayList<>();
        for(var event:causal.events())if(event.outcome() instanceof CausalGraph.Accepted a && a.facts().get("proposal") instanceof Proposal p)proposals.add(p);
        return new Plan(snapshot,proposals,causal);
    }
    private static CausalGraph.Event child(String id,String suffix,int stage,int side,CausalGraph.Bounds bounds){
        return new CausalGraph.Event(id+"/"+suffix,PROPOSAL_SPEC,id,Map.of("history",new CausalGraph.Ref(id,"history")),
                Map.of("stage",(double)stage,"side",(double)side),bounds,1);
    }
    private static CausalGraph.Spec historySpec(){
        return new CausalGraph.Spec(HISTORY_SPEC,CausalGraph.Scale.MASSIF,CausalGraph.Kind.FACT,4,
                Map.of("parent",PARENT),Map.of("history",HISTORY),Map.of(),Set.of(),16,c->{
            c.charge(4);var p=c.read("parent",Parent.class);var condition=p.conditions;
            if(condition.ancientIce()<.35)return new CausalGraph.Absent("no_supported_glacial_history",4);
            if(condition.sedimentSupply()<=0)return new CausalGraph.Absent("no_sediment_suitability",4);
            double span=span(p.route);
            double reach=Math.min(span*.70,p.cut.radius()*(.70+.95*condition.ancientIce()));
            if(reach<24)return new CausalGraph.Absent("insufficient_inherited_reach",4);
            List<Margin> margins=new ArrayList<>();double at=reach;
            for(int stage=0;stage<3&&at>=18;stage++){
                double t=at/span;
                // The graded route controls the local width/room; retained pauses
                // are sampled historical scenarios, not dates inferred from slope.
                double width=Math.clamp(p.route.width()*(.08+.08*condition.sedimentSupply())*(.8+.4*t),4,10);
                boolean deposited=c.random("pause",stage)<.12+.45*condition.sedimentSupply()+.22*condition.ancientIce();
                margins.add(new Margin(stage,at,width,deposited));
                double next=at*(.42+.28*c.random("retreat",stage));
                if(at-next<2*width+8)break;
                at=next;
            }
            // Select an earlier preserved versus later dissected teaching
            // snapshot ONCE for the shared drainage history. This is not a
            // calibrated elapsed time or a claim that every potential route ran.
            boolean dissected=c.random("exposure_stage",0)<.55;
            return new CausalGraph.Accepted(Map.of("history",new Snapshot(c.eventId(),p.cut,p.route,reach,condition.sedimentSupply(),dissected,margins)),List.of(),4);
        });
    }
    private static CausalGraph.Spec proposalSpec(){
        return new CausalGraph.Spec(PROPOSAL_SPEC,CausalGraph.Scale.LANDFORM,CausalGraph.Kind.FACT,5,
                Map.of("history",HISTORY),Map.of("proposal",PROPOSAL),Map.of(
                "stage",new CausalGraph.Parameter(CausalGraph.Unit.NONE,0,2),"side",new CausalGraph.Parameter(CausalGraph.Unit.NONE,-1,1)),Set.of(),4,c->{
            c.charge(1);var h=c.read("history",Snapshot.class);int side=(int)c.parameter("side"),stage=(int)c.parameter("stage");
            double span=span(h.route),reach;double width,length,thickness;DepositGeometry geometry;Kind kind;
            // Shared supply limits expression, but these are requests only. Real
            // volume is debited once by the material compiler after host survey.
            if(side==0){
                if(stage>=h.margins.size()||!h.margins.get(stage).deposited)return new CausalGraph.Absent("no_retained_pause_at_stage",1);
                var margin=h.margins.get(stage);reach=margin.reach; width=margin.halfWidth;
                length=Math.clamp(h.route.width()*(.62+.28*reach/h.reach),22,60);
                thickness=(2+5*h.supply)*(.55+.45*c.random("expression",0));
                double bow=length*(.12+.18*Math.clamp(h.cut.morphology().foreLength()-.8,0,1));
                double crest=width;width+=bow;double bend=bow/width;
                double asymmetry=.15*Math.clamp(h.cut.morphology().leftWidth()-h.cut.morphology().rightWidth(),-1,1);
                geometry=new MoraineRemnants.Profile(bend,asymmetry,length,width,crest/width,List.of());kind=Kind.MARGIN_RIDGE;
            }else{
                if(c.random("preservation",0)>=.15+.40*h.supply)return new CausalGraph.Absent("side_record_not_preserved",1);
                reach=h.reach*(.46+.18*c.random("attachment",0));
                length=Math.clamp(Math.min(reach, h.reach-reach)*.8,10,38);width=4+4*h.supply;
                thickness=(2+5*h.supply)*(.45+.4*c.random("expression",0));
                geometry=new SideRequest(side,h.reach);kind=Kind.LATERAL;
            }
            double t=reach/span;var point=h.route.point(t);double axis=tangent(h.route,t);
            double offset=side*h.route.width();
            var body=new Deposit(c.eventId(),point[0]-Math.sin(axis)*offset,point[1]+Math.cos(axis)*offset,
                    axis+(side==0?Math.PI*.5:0),length,width,thickness,Cover.TILL,geometry.shape(),geometry);
            var proposal=new Proposal(c.eventId(),h.id,h.route.id(),kind,stage,side,h.dissected,body);
            return new CausalGraph.Accepted(Map.of("proposal",proposal),List.of(),1);
        });
    }
    private static double span(Outlet route){return Math.hypot(route.x1()-route.x0(),route.z1()-route.z0());}
    static double tangent(Outlet route,double t){var a=route.point(Math.max(0,t-.001));var b=route.point(Math.min(1,t+.001));return Math.atan2(b[1]-a[1],b[0]-a[0]);}
}
