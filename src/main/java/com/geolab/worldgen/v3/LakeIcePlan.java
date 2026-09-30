package com.geolab.worldgen.v3;

import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/** Generation-only, sparse ice snapshots. Coverage and persistence scores are
 * educational display proxies, not freezing thermodynamics or moving ice. */
public final class LakeIcePlan {
    public enum Mode { OPEN_WATER, SHORE_ICE, SURFACE_PATCH }
    public record Snapshot(Mode mode,BitSet ice,int root,int waterCells,int eligibleCells,
                           int targetCells,int shoreVisits,int frontierOffers) {
        public Snapshot{
            if(mode==null||ice==null||waterCells<0||eligibleCells<0||eligibleCells>waterCells||targetCells<0||targetCells>waterCells
                    ||shoreVisits<0||shoreVisits>waterCells||frontierOffers<0||ice.cardinality()>Math.min(targetCells,eligibleCells)
                    ||frontierOffers>4*ice.cardinality()||(ice.isEmpty()!=(mode==Mode.OPEN_WATER))
                    ||(ice.isEmpty()?root!=-1:root<0||!ice.get(root)))throw new IllegalArgumentException("Invalid ice snapshot accounting");
            ice=(BitSet)ice.clone();
        }
        @Override public BitSet ice(){return (BitSet)ice.clone();}
        public boolean contains(int cell){return ice.get(cell);}
        public int count(){return ice.cardinality();}
    }
    public record Plan(Snapshot snapshot,CausalGraph.Result causal) {}
    private record Choice(int index,double score,int adjacency) {}
    record Shore(int[] distance,int visits) {}
    private static final CausalGraph.Key<Snapshot> SURVEY=new CausalGraph.Key<>("geolab:lake_ice_survey",Snapshot.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Snapshot> SNAPSHOT=new CausalGraph.Key<>("geolab:lake_ice_snapshot",Snapshot.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(new CausalGraph.Spec("geolab:observe_lake_ice",CausalGraph.Scale.LOCAL,CausalGraph.Kind.OBSERVATION,7,
            Map.of("survey",SURVEY),Map.of("snapshot",SNAPSHOT),Map.of(),Set.of(),500_000,c->{
                var s=c.read("survey",Snapshot.class);int work=s.waterCells()+s.shoreVisits()+s.frontierOffers();c.charge(work);
                return new CausalGraph.Accepted(Map.of("snapshot",s),List.of(),work);
            })));
    private LakeIcePlan() {}

    /** Compatibility entry point; the production caller supplies protected
     * active-water routes through plan(), rather than assuming all wet is free. */
    public static BitSet compile(long seed,String lakeId,StaticBasinSolver.Grid grid,
                                 StaticBasinSolver.BlockWater water,double level,double windAxis,double supply) {
        return plan(seed,lakeId,grid,water,level,windAxis,supply,new BitSet()).snapshot().ice();
    }
    public static Plan plan(long seed,String lakeId,StaticBasinSolver.Grid grid,
                            StaticBasinSolver.BlockWater water,double level,double windAxis,double supply,BitSet protectedWater) {
        if(lakeId==null||!lakeId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")||grid==null||water==null||protectedWater==null
                ||grid.step()!=1||protectedWater.length()>grid.size()||water.columns().length()>grid.size()
                ||!Double.isFinite(windAxis)||!Double.isFinite(supply)||supply<0||supply>1)
            throw new IllegalArgumentException("Invalid block-scale lake ice facts");
        if(water.hasWater()&&!Double.isFinite(level))throw new IllegalArgumentException("Wet lake needs finite water level");
        var snapshot=build(seed,lakeId,grid,water,level,windAxis,supply,protectedWater);
        var p=grid.position(0);var q=grid.position(grid.size()-1);
        var bounds=new CausalGraph.Bounds(p.x()-1.0,-64,p.z()-1.0,q.x()+1.0,320,q.z()+1.0);
        var ref=new CausalGraph.Ref(lakeId+"/ice_survey","survey");
        var event=new CausalGraph.Event(lakeId+"/ice_observation","geolab:observe_lake_ice",lakeId,Map.of("survey",ref),Map.of(),bounds,1);
        var causal=COMPILER.evaluate(seed,1,List.of(event),Map.of(ref,new CausalGraph.External(SURVEY,snapshot)));
        var accepted=(CausalGraph.Accepted)causal.events().getFirst().outcome();
        return new Plan((Snapshot)accepted.facts().get("snapshot"),causal);
    }
    private static Snapshot build(long seed,String lakeId,StaticBasinSolver.Grid grid,StaticBasinSolver.BlockWater water,
                                  double level,double windAxis,double supply,BitSet protectedWater) {
        BitSet wet=water.columns();int waterCount=wet.cardinality();
        int target=(int)Math.floor(waterCount*(.01+.07*supply));
        if(waterCount==0||target==0||supply==0||random(seed,lakeId,"permit")>.72*supply)
            return open(waterCount,0,target,0);
        var shore=shoreDistances(grid,wet);
        Mode proposed=random(seed,lakeId,"snapshot_kind")<.25*supply?Mode.SURFACE_PATCH:Mode.SHORE_ICE;
        BitSet eligible=(BitSet)wet.clone();eligible.andNot(protectedWater);
        // A retained local surface patch keeps a real open-water margin. A
        // shoreline snapshot instead must originate at an actual dry neighbor,
        // never at the artificial edge of the sampled domain.
        if(proposed==Mode.SURFACE_PATCH)for(int i=eligible.nextSetBit(0);i>=0;i=eligible.nextSetBit(i+1))
            if(shore.distance()[i]<3||shore.distance()[i]==Integer.MAX_VALUE)eligible.clear(i);
        int eligibleCount=eligible.cardinality();
        double[] scores=new double[grid.size()];int root=-1;double best=Double.NEGATIVE_INFINITY;
        var center=grid.position(grid.height()/2*grid.width()+grid.width()/2);
        for(int i=eligible.nextSetBit(0);i>=0;i=eligible.nextSetBit(i+1)) {
            var p=grid.position(i);double depth=Math.max(0,level-grid.bed(i));
            double edge=shore.distance()[i];
            double upwind=((p.x()-center.x())*Math.cos(windAxis)+(p.z()-center.z())*Math.sin(windAxis))/64.0;
            // Retain the previous depth/shore/wind preference as an explicitly
            // uncalibrated snapshot score, rather than claiming an energy solve.
            double score=2.2/(1+edge)+1/(1+depth)+.25*random(seed,lakeId,"cell/"+p.x()+"/"+p.z())-.15*Math.max(0,upwind);
            scores[i]=score;
            if((proposed==Mode.SURFACE_PATCH||shore.distance()[i]==1)&&(score>best||(score==best&&(root<0||i<root)))){best=score;root=i;}
        }
        if(root<0)return open(waterCount,eligibleCount,target,shore.visits());
        BitSet ice=new BitSet(grid.size());ice.set(root);
        int[] adjacency=new int[grid.size()];
        PriorityQueue<Choice> frontier=new PriorityQueue<>(Comparator.comparingDouble(Choice::score).reversed().thenComparingInt(Choice::index));
        int offers=offerNeighbors(root,grid,eligible,ice,scores,adjacency,frontier);
        int count=1,limit=Math.min(target,eligibleCount);
        while(count<limit&&!frontier.isEmpty()) {
            var choice=frontier.remove();int i=choice.index();
            if(ice.get(i)||choice.adjacency()!=adjacency[i])continue;
            // Membership in this frontier is a hard adjacency condition, not
            // merely a score bonus allowing a jump across dry/protected cells.
            ice.set(i);count++;
            offers+=offerNeighbors(i,grid,eligible,ice,scores,adjacency,frontier);
        }
        return new Snapshot(proposed,ice,root,waterCount,eligibleCount,target,shore.visits(),offers);
    }
    private static int offerNeighbors(int cell,StaticBasinSolver.Grid grid,BitSet eligible,BitSet ice,double[] scores,int[] adjacency,PriorityQueue<Choice> frontier) {
        int offered=0;
        for(int next:neighbors(cell,grid.width(),grid.height()))if(eligible.get(next)&&!ice.get(next)) {
            int adjacent=++adjacency[next];
            frontier.add(new Choice(next,scores[next]+1.35*adjacent,adjacent));offered++;
        }
        return offered;
    }
    /** One multi-source traversal; each wet cell is queued at most once. Dry
     * neighbors are physical shores. Missing data outside the grid is not. */
    static Shore shoreDistances(StaticBasinSolver.Grid grid,BitSet wet) {
        int[] distance=new int[grid.size()];Arrays.fill(distance,Integer.MAX_VALUE);
        int[] queue=new int[grid.size()];int tail=0;
        for(int i=wet.nextSetBit(0);i>=0;i=wet.nextSetBit(i+1)) {
            for(int neighbor:neighbors(i,grid.width(),grid.height()))if(!wet.get(neighbor)) {
                distance[i]=1;queue[tail++]=i;break;
            }
        }
        for(int head=0;head<tail;head++)for(int next:neighbors(queue[head],grid.width(),grid.height()))
            if(wet.get(next)&&distance[next]==Integer.MAX_VALUE) {distance[next]=distance[queue[head]]+1;queue[tail++]=next;}
        return new Shore(distance,tail);
    }
    static int[] neighbors(int i,int width,int height) {
        int x=i%width,z=i/width,n=0;int[] a=new int[4];
        if(x>0)a[n++]=i-1;if(x+1<width)a[n++]=i+1;if(z>0)a[n++]=i-width;if(z+1<height)a[n++]=i+width;
        return Arrays.copyOf(a,n);
    }
    private static Snapshot open(int water,int eligible,int target,int visits){return new Snapshot(Mode.OPEN_WATER,new BitSet(),-1,water,eligible,target,visits,0);}
    private static double random(long seed,String id,String draw){return CausalGraph.eventRandom(seed,1,id,"geolab:lake_ice_snapshot",id+"/"+draw,1,"snapshot",0);}
}
