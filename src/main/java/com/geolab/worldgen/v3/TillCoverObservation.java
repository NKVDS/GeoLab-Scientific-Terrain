package com.geolab.worldgen.v3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Complete bounded integer-column census of an accepted material cover.
 * Thickness and fragmentation are independent observed facets, not the
 * requested scenario. Thresholds are MC teaching visibility conventions,
 * not geological thickness units or a calibrated deposition model. */
public final class TillCoverObservation {
    public static final int MAX_COLUMNS=20000;
    public enum Status { VISIBLE, NO_EXPOSED_MATERIAL, SMALL_REMNANT, BUDGET_EXHAUSTED }
    public record Observation(String id,String historyId,Status status,int x,int z,double height,
                              int exposedColumns,int sampledColumns,int significantPatches,
                              int maxThickness,int thickColumns,boolean thin,boolean thick,boolean patchy){
        public boolean visible(){return status==Status.VISIBLE;}
        public Set<String> labels(){
            if(!visible())return Set.of();
            var labels=new LinkedHashSet<String>();labels.add("geolab:till_cover");
            if(thin)labels.add("geolab:thin_till_cover");
            if(thick)labels.add("geolab:thick_till_cover");
            if(patchy)labels.add("geolab:patchy_till_cover");
            return Set.copyOf(labels);
        }
    }
    public record Compiled(Observation observation,CausalGraph.Result causal){}
    private record Request(TillCover.Proposal proposal,Deposit body,MoraineObservation.Sampler sampler){}
    private static final CausalGraph.Key<Request> REQUEST=new CausalGraph.Key<>("geolab:till_cover_census_request",Request.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Observation> OBSERVED=new CausalGraph.Key<>("geolab:observed_till_cover",Observation.class,CausalGraph.Unit.NONE);
    private static final String SPEC="geolab:observe_final_till_cover";
    private static final CausalGraph COMPILER=new CausalGraph(List.of(new CausalGraph.Spec(SPEC,CausalGraph.Scale.LOCAL,
            CausalGraph.Kind.OBSERVATION,9,Map.of("request",REQUEST),Map.of("observation",OBSERVED),Map.of(),Set.of(),MAX_COLUMNS*50,c->{
        // Reserve bounded geometry, column reads, flood fills and core checks.
        c.charge(MAX_COLUMNS*50);var r=c.read("request",Request.class);
        return new CausalGraph.Accepted(Map.of("observation",observe(r.proposal,r.body,r.sampler)),List.of(),MAX_COLUMNS*50);
    })));
    private TillCoverObservation(){}
    public static Compiled compile(long seed,TillCover.Proposal proposal,Deposit body,MoraineObservation.Sampler sampler){
        validate(proposal,body,sampler);String id=body.id()+"/final_observation";double radius=Math.hypot(body.length(),body.width());
        var ref=new CausalGraph.Ref(id+"/input","request");
        var event=new CausalGraph.Event(id,SPEC,proposal.historyId(),Map.of("request",ref),Map.of(),
                new CausalGraph.Bounds(body.x()-radius,-64,body.z()-radius,body.x()+radius,320,body.z()+radius),1);
        var result=COMPILER.evaluate(seed,1,List.of(event),Map.of(ref,new CausalGraph.External(REQUEST,new Request(proposal,body,sampler))));
        return new Compiled((Observation)result.facts().get(new CausalGraph.Ref(id,"observation")).value(),result);
    }
    public static Observation observe(TillCover.Proposal proposal,Deposit body,MoraineObservation.Sampler sampler){
        validate(proposal,body,sampler);
        double radius=Math.hypot(body.length(),body.width());
        if(radius>70)return absent(proposal,body,Status.BUDGET_EXHAUSTED,0,0);
        int x0=(int)Math.floor(body.x()-radius),z0=(int)Math.floor(body.z()-radius);
        int nx=(int)Math.ceil(body.x()+radius)-x0+1,nz=(int)Math.ceil(body.z()+radius)-z0+1;
        if((long)nx*nz>MAX_COLUMNS)return absent(proposal,body,Status.BUDGET_EXHAUSTED,0,0);
        int[] depths=new int[nx*nz];double[] heights=new double[depths.length];
        int exposed=0,sampled=0,max=0,thickColumns=0;
        for(int z=0;z<nz;z++)for(int x=0;x<nx;x++){
            if(body.addition(x+x0,z+z0)<=0)continue;
            var s=sampler.at(x+x0,z+z0);sampled++;
            if(s==null)throw new IllegalArgumentException("Missing final till-cover column");
            if(s.submerged()||!body.id().equals(s.sourceId())||s.thickness()<1)continue;
            int i=z*nx+x;depths[i]=s.thickness();heights[i]=s.height();exposed++;
            max=Math.max(max,s.thickness());if(s.thickness()>=3)thickColumns++;
        }
        if(exposed==0)return absent(proposal,body,Status.NO_EXPOSED_MATERIAL,exposed,sampled);
        if(exposed<16)return absent(proposal,body,Status.SMALL_REMNANT,exposed,sampled);
        // Four-neighbour components count actual owned top-material columns;
        // overburden, lake water and explicit openings can split the blanket.
        int[] groups=new int[depths.length];var sizes=new ArrayList<Integer>();sizes.add(0);
        var queue=new ArrayDeque<Integer>();int significant=0,largest=0;
        for(int start=0;start<depths.length;start++)if(depths[start]>0&&groups[start]==0){
            int group=sizes.size(),count=0;groups[start]=group;queue.add(start);
            while(!queue.isEmpty()){
                int i=queue.removeFirst();count++;int x=i%nx,z=i/nx;
                for(int next:new int[]{x>0?i-1:-1,x+1<nx?i+1:-1,z>0?i-nx:-1,z+1<nz?i+nx:-1})
                    if(next>=0&&depths[next]>0&&groups[next]==0){groups[next]=group;queue.add(next);}
            }
            sizes.add(count);if(count>=8)significant++;
            if(count>sizes.get(largest))largest=group;
        }
        if(sizes.get(largest)<16)return absent(proposal,body,Status.SMALL_REMNANT,exposed,sampled);
        // A lone high voxel does not make a thick blanket. Require an actual
        // 3x3 thick core and a substantial share of retained exposed area.
        int core=-1;
        for(int z=1;z<nz-1;z++)for(int x=1;x<nx-1;x++){
            int i=z*nx+x;if(groups[i]!=largest||depths[i]<3)continue;boolean full=true;
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if(depths[i+dz*nx+dx]<3)full=false;
            if(full&&(core<0||depths[i]>depths[core]))core=i;
        }
        boolean thick=core>=0&&thickColumns*4>=exposed,thin=max<=2,patchy=significant>=2;
        int anchor=thick?core:-1,bestNeighbours=-1;
        if(anchor<0)for(int i=0;i<depths.length;i++)if(groups[i]==largest){
            int neighbours=0,x=i%nx,z=i/nx;
            for(int dz=-2;dz<=2;dz++)for(int dx=-2;dx<=2;dx++)
                if(x+dx>=0&&x+dx<nx&&z+dz>=0&&z+dz<nz&&groups[(z+dz)*nx+x+dx]==largest)neighbours++;
            if(neighbours>bestNeighbours){bestNeighbours=neighbours;anchor=i;}
        }
        return new Observation(body.id(),proposal.historyId(),Status.VISIBLE,x0+anchor%nx,z0+anchor/nx,heights[anchor],
                exposed,sampled,significant,max,thickColumns,thin,thick,patchy);
    }
    private static Observation absent(TillCover.Proposal p,Deposit d,Status status,int exposed,int sampled){
        return new Observation(d.id(),p.historyId(),status,0,0,0,exposed,sampled,0,0,0,false,false,false);
    }
    private static void validate(TillCover.Proposal p,Deposit d,MoraineObservation.Sampler sampler){
        if(p==null||p.body()==null||p.historyId()==null||p.historyId().isBlank()||d==null||sampler==null||!p.body().id().equals(d.id())
                ||d.shape()!=DepositShape.TILL_COVER||d.cover()!=Cover.TILL||!Double.isFinite(d.x())||!Double.isFinite(d.z())
                ||!Double.isFinite(d.length())||!Double.isFinite(d.width())||d.length()<=0||d.width()<=0)
            throw new IllegalArgumentException("Invalid accepted till-cover observation ancestry/geometry");
    }
}
