package com.geolab.worldgen.v3;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Parent context for deposits retained inside an accepted glacial cut.
 * Deliberately has NO Outlet requirement: a potential drainage route is not
 * evidence of a dated ice margin, nor a prerequisite for a bed material cover.
 * Does not claim hydrological closure, deposit material or credit erosion.
 * Frame proportions are bounded MC survey conventions, not geological laws. */
public final class GlacialBedHistory {
    public record Frame(double x,double z,double axis,double length,double width){
        public Frame{
            for(double value:new double[]{x,z,axis,length,width})if(!Double.isFinite(value))
                throw new IllegalArgumentException("Nonfinite glacial bed frame");
            if(length<8||length>56||width<8||width>32)throw new IllegalArgumentException("Unresolved/beyond-budget glacial bed frame");
        }
    }
    public record Snapshot(String id,Cut cut,double ancientIce,double supply,Frame frame){
        public Snapshot{
            if(id==null||id.isBlank()||cut==null||frame==null)throw new IllegalArgumentException("Missing glacial bed ancestry");
            ratio(ancientIce);ratio(supply);validate(cut);
            if(ancientIce<.35||supply<=0||frame.x()!=cut.x()||frame.z()!=cut.z()||frame.axis()!=cut.axis()
                    ||frame.length()>cut.radius()*.55+1e-9||frame.width()>cut.radius()*cut.ellipticity()*.55+1e-9)
                throw new IllegalArgumentException("Glacial bed frame/conditions leave inherited support");
        }
    }
    public record Plan(Optional<Snapshot> snapshot,CausalGraph.Result causal){}
    private record Parent(Cut cut,double ancientIce,double supply){
        private Parent{validate(cut);ratio(ancientIce);ratio(supply);}
    }
    private static final CausalGraph.Key<Parent> PARENT=new CausalGraph.Key<>("geolab:accepted_glacial_cut_context",Parent.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Snapshot> HISTORY=new CausalGraph.Key<>("geolab:glacial_bed_snapshot",Snapshot.class,CausalGraph.Unit.NONE);
    private static final String SPEC="geolab:infer_glacial_bed_context";
    private static final CausalGraph COMPILER=new CausalGraph(List.of(new CausalGraph.Spec(SPEC,CausalGraph.Scale.LANDFORM,
            CausalGraph.Kind.FACT,4,Map.of("parent",PARENT),Map.of("history",HISTORY),Map.of(),Set.of(),4,c->{
        c.charge(4);var p=c.read("parent",Parent.class);
        if(p.ancientIce<.35)return new CausalGraph.Absent("no_supported_glacial_bed_history",4);
        if(p.supply<=0)return new CausalGraph.Absent("no_bed_sediment_suitability",4);
        double length=Math.min(56,p.cut.radius()*.55),width=Math.min(32,p.cut.radius()*p.cut.ellipticity()*.55);
        if(length<8||width<8)return new CausalGraph.Absent("unresolved_glacial_bed_footprint",4);
        var frame=new Frame(p.cut.x(),p.cut.z(),p.cut.axis(),length,width);
        return new CausalGraph.Accepted(Map.of("history",new Snapshot(c.eventId(),p.cut,p.ancientIce,p.supply,frame)),List.of(),4);
    })));
    private GlacialBedHistory(){}
    public static Plan plan(long seed,Cut cut,double ancientIce,double supply){
        var parent=new Parent(cut,ancientIce,supply);String id=cut.id()+"/bed_history";
        var ref=new CausalGraph.Ref(id+"/input","parent");
        var event=new CausalGraph.Event(id,SPEC,cut.id(),Map.of("parent",ref),Map.of(),
                new CausalGraph.Bounds(cut.x()-80,-64,cut.z()-80,cut.x()+80,320,cut.z()+80),1);
        var result=COMPILER.evaluate(seed,1,List.of(event),Map.of(ref,new CausalGraph.External(PARENT,parent)));
        var output=result.events().getFirst().outcome();
        return new Plan(output instanceof CausalGraph.Accepted a?Optional.of((Snapshot)a.facts().get("history")):Optional.empty(),result);
    }
    private static void ratio(double value){
        if(!Double.isFinite(value)||value<0||value>1)throw new IllegalArgumentException("Invalid glacial bed ratio");
    }
    private static void validate(Cut cut){
        if(cut==null||cut.id()==null||cut.id().isBlank())throw new IllegalArgumentException("Missing accepted cut");
        for(double value:new double[]{cut.x(),cut.z(),cut.floor(),cut.axis(),cut.radius(),cut.ellipticity()})
            if(!Double.isFinite(value))throw new IllegalArgumentException("Nonfinite glacial bed parent");
    }
}
