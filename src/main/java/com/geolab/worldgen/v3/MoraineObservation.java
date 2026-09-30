package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Bounded final-column observations, not type names copied from proposals.
 * Classification thresholds describe block-scale teaching visibility, not
 * measured frequencies or a physical chronology. No terrain/material writes. */
public final class MoraineObservation {
    public static final int MAX_SAMPLES=256;
    public enum Status { VISIBLE, NOT_VISIBLE, INSUFFICIENT_RELIEF, BUDGET_EXHAUSTED }
    public record Surface(String sourceId,int thickness,double height,boolean submerged) {
        public Surface(String sourceId,int thickness,double height){this(sourceId,thickness,height,false);}
        public Surface {if(thickness<0||!Double.isFinite(height))throw new IllegalArgumentException("Invalid final surface observation");}
    }
    @FunctionalInterface public interface Sampler {Surface at(int x,int z);}
    private record Request(MoraineHistory.Proposal proposal,Deposit body,Sampler sampler) {}
    public record Compiled(Observation observation,CausalGraph.Result causal) {}
    private static final CausalGraph.Key<Request> REQUEST=new CausalGraph.Key<>("geolab:moraine_survey_request",Request.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Observation> OBSERVED=new CausalGraph.Key<>("geolab:observed_moraine",Observation.class,CausalGraph.Unit.NONE);
    private static final String SPEC="geolab:observe_final_moraine";
    private static final CausalGraph COMPILER=new CausalGraph(List.of(new CausalGraph.Spec(SPEC,CausalGraph.Scale.LOCAL,
            CausalGraph.Kind.OBSERVATION,9,Map.of("request",REQUEST),Map.of("observation",OBSERVED),Map.of(),Set.of(),640,c->{
        // Reserve the complete bounded survey before executing it: 369 crest
        // weights, at most 256 final columns, and fixed classification work.
        c.charge(640);var r=c.read("request",Request.class);
        return new CausalGraph.Accepted(Map.of("observation",observe(r.proposal,r.body,r.sampler)),List.of(),640);
    })));
    public static Compiled compile(long seed,MoraineHistory.Proposal proposal,Deposit body,Sampler sampler){
        String id=proposal.id()+"/final_observation";double radius=Math.hypot(body.length(),body.width());
        var ref=new CausalGraph.Ref(id+"/input","request");
        var event=new CausalGraph.Event(id,SPEC,proposal.historyId(),Map.of("request",ref),Map.of(),
                new CausalGraph.Bounds(body.x()-radius,-64,body.z()-radius,body.x()+radius,320,body.z()+radius),1);
        var result=COMPILER.evaluate(seed,1,List.of(event),Map.of(ref,new CausalGraph.External(REQUEST,new Request(proposal,body,sampler))));
        return new Compiled((Observation)result.facts().get(new CausalGraph.Ref(id,"observation")).value(),result);
    }
    private record Cell(int x,int z){}
    private record Station(double u,int x,int z,Surface surface,boolean visible){}
    public record Observation(String id,String historyId,int stage,MoraineHistory.Kind kind,Status status,
                              int x,int z,double height,int visibleSections,int samples,boolean breached) {
        public boolean visible(){return status==Status.VISIBLE;}
        public Set<String> labels(){
            if(!visible())return Set.of();
            var labels=new LinkedHashSet<String>();
            labels.add(kind==MoraineHistory.Kind.LATERAL?"geolab:lateral_moraine":"geolab:ice_margin_moraine");
            if(breached)labels.add("geolab:breached_moraine");
            return Set.copyOf(labels);
        }
    }
    private static final class Survey {
        final Sampler sampler;final int budget;final Map<Cell,Surface> columns=new HashMap<>();
        Survey(Sampler sampler,int budget){this.sampler=sampler;this.budget=budget;}
        Surface at(int x,int z){
            var key=new Cell(x,z);var cached=columns.get(key);if(cached!=null)return cached;
            if(columns.size()>=budget)throw new Exhausted();
            var value=sampler.at(x,z);if(value==null)throw new IllegalArgumentException("Missing final column");
            columns.put(key,value);return value;
        }
    }
    private static final class Exhausted extends RuntimeException {}
    private MoraineObservation(){}

    public static Observation observe(MoraineHistory.Proposal proposal,Deposit accepted,Sampler sampler){
        return observe(proposal,accepted,sampler,MAX_SAMPLES);
    }
    static Observation observe(MoraineHistory.Proposal proposal,Deposit accepted,Sampler sampler,int budget){
        if(proposal==null||accepted==null||sampler==null||budget<1||budget>MAX_SAMPLES||!proposal.id().equals(accepted.id())||accepted.cover()!=Cover.TILL)
            throw new IllegalArgumentException("Moraine observation needs its allocated body and bounded final sampler");
        boolean lateral=proposal.kind()==MoraineHistory.Kind.LATERAL;
        if(lateral&&!(accepted.morphology() instanceof LateralMorainePlacement.Strip)||!lateral&&!(accepted.morphology() instanceof MoraineRemnants.Profile))
            throw new IllegalArgumentException("Unsurveyed or wrong parent geometry");
        var survey=new Survey(sampler,budget);int visible=0;Station witness=null;boolean breached=false;
        try{
            var stations=new ArrayList<Station>();
            var exposedCells=new LinkedHashSet<Cell>();
            for(int i=-4;i<=4;i++){
                double u=i*.18;Station best=null;double maximum=0;
                // Locate each cross-section's true curved crest in the accepted
                // geometry, never the original straight proposal centerline.
                for(int k=-20;k<=20;k++){
                    double v=k*.045,weight=accepted.morphology().weight(u,v);
                    if(weight>maximum){maximum=weight;var p=point(accepted,u,v);best=new Station(u,p[0],p[1],null,false);}
                }
                if(best==null){var p=point(accepted,u,spine(accepted,u));best=new Station(u,p[0],p[1],null,false);}
                var surface=survey.at(best.x,best.z);
                boolean exposed=!surface.submerged()&&surface.sourceId()!=null&&surface.sourceId().equals(accepted.id())&&surface.thickness()>=1
                        &&accepted.addition(best.x,best.z)>=1&&exposedCells.add(new Cell(best.x,best.z));
                var station=new Station(u,best.x,best.z,surface,exposed);stations.add(station);
                if(exposed){visible++;if(witness==null||surface.thickness()>witness.surface.thickness())witness=station;}
            }
            if(witness==null)return result(proposal,Status.NOT_VISIBLE,null,visible,survey,false);
            if(visible<3)return result(proposal,Status.INSUFFICIENT_RELIEF,witness,visible,survey,false);
            if(lateral){
                var strip=accepted.geometry(LateralMorainePlacement.Strip.class);
                if(strip.side()!=proposal.side())throw new IllegalArgumentException("Allocated side changed identity");
                int supported=0;
                // Recheck the inherited valley-side relation on final heights,
                // not only on the historical evidence inside the Strip.
                for(var section:strip.sections()){
                    int x=(int)Math.round(section.x()),z=(int)Math.round(section.z());
                    var center=survey.at(x,z);
                    var channel=survey.at((int)Math.round(section.channelX()),(int)Math.round(section.channelZ()));
                    double nx=-Math.sin(accepted.axis())*strip.side()*accepted.width(),nz=Math.cos(accepted.axis())*strip.side()*accepted.width();
                    var inner=survey.at((int)Math.round(x-nx),(int)Math.round(z-nz));
                    var outer=survey.at((int)Math.round(x+nx),(int)Math.round(z+nz));
                    if(center.height()-channel.height()>=5&&outer.height()>inner.height()&&inner.height()-channel.height()>=3)supported++;
                }
                if(supported<3)return result(proposal,Status.INSUFFICIENT_RELIEF,witness,visible,survey,false);
            }else{
                var profile=accepted.geometry(MoraineRemnants.Profile.class);
                int convexSections=0;
                // A surviving material stripe is not automatically a ridge.
                // Remove the local cross-slope by comparing the crest with
                // the line joining its two final shoulders (block-scale proxy).
                for(var station:stations)if(station.visible){
                    double halfWidth=accepted.width()*Math.min(profile.crestRatio(),1-Math.abs(spine(accepted,station.u)));
                    double nx=-Math.sin(accepted.axis())*halfWidth,nz=Math.cos(accepted.axis())*halfWidth;
                    var left=survey.at((int)Math.round(station.x-nx),(int)Math.round(station.z-nz));
                    var right=survey.at((int)Math.round(station.x+nx),(int)Math.round(station.z+nz));
                    if(station.surface.height()-(left.height()+right.height())*.5>=.75)convexSections++;
                }
                if(convexSections<3)return result(proposal,Status.INSUFFICIENT_RELIEF,witness,visible,survey,false);
                // An event's 'dissected' flag is insufficient. A visible low
                // interval must lie between retained, exposed pieces on both
                // sides of the same mother crest. Burial cannot qualify it.
                if(!profile.corridors().isEmpty())for(int i=1;i<stations.size()-1;i++){
                    var gap=stations.get(i);
                    if(gap.visible||accepted.addition(gap.x,gap.z)>1e-8)continue;
                    Station left=null,right=null;
                    for(int j=i-1;j>=0;j--)if(stations.get(j).visible){left=stations.get(j);break;}
                    for(int j=i+1;j<stations.size();j++)if(stations.get(j).visible){right=stations.get(j);break;}
                    if(left!=null&&right!=null&&gap.surface.height()+1<=Math.min(left.surface.height(),right.surface.height()))breached=true;
                }
            }
            return result(proposal,Status.VISIBLE,witness,visible,survey,breached);
        }catch(Exhausted e){return result(proposal,Status.BUDGET_EXHAUSTED,null,visible,survey,false);}
    }
    /** Require multiple visibly retained stages, not just multiple old records.
     * Each member keeps its own actual anchor; no target is put between ridges. */
    public static Set<String> sequenceMembers(List<Observation> observations){
        var ids=new LinkedHashSet<String>();
        for(var a:observations)if(a.visible()&&a.kind()==MoraineHistory.Kind.MARGIN_RIDGE)
            for(var b:observations)if(b.visible()&&b.kind()==MoraineHistory.Kind.MARGIN_RIDGE&&a.stage()!=b.stage()
                    &&a.historyId().equals(b.historyId())&&Math.hypot(a.x()-b.x(),a.z()-b.z())>=8){ids.add(a.id());break;}
        return Set.copyOf(ids);
    }
    private static Observation result(MoraineHistory.Proposal p,Status status,Station witness,int visible,Survey survey,boolean breached){
        return new Observation(p.id(),p.historyId(),p.stage(),p.kind(),status,witness==null?0:witness.x,witness==null?0:witness.z,
                witness==null?Double.NaN:witness.surface.height(),visible,survey.columns.size(),breached);
    }
    private static double spine(Deposit d,double u){
        return d.morphology() instanceof MoraineRemnants.Profile p?p.bend()*u*u+p.asymmetry()*u*(1-u*u):0;
    }
    private static int[] point(Deposit d,double u,double v){
        double along=u*d.length(),across=v*d.width();return new int[]{(int)Math.round(d.x()+Math.cos(d.axis())*along-Math.sin(d.axis())*across),
                (int)Math.round(d.z()+Math.sin(d.axis())*along+Math.cos(d.axis())*across)};
    }
}
