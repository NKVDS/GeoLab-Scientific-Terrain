package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Comparator;
import java.util.Set;
import java.util.function.Predicate;
import static com.geolab.worldgen.v3.StaticFractureNetwork.*;

/** Measured equal-elevation discharge footprint, compiled before the hydraulic
 * solve. Radii, aperture and eligibility thresholds are block-scale display
 * proxies, not calibrated spring discharge/erosion laws. No host is raised. */
public final class SpringOutletPlan {
    public static final int RADIUS=5,DEPTH=3,MAX_PORTS=7;
    public record Footprint(List<Voxel> ports,List<Voxel> cells,int sampledColumns) {
        public Footprint{ports=List.copyOf(ports);cells=List.copyOf(cells);}
        public boolean broad(){return ports.size()>1;}
    }
    public record Plan(Footprint footprint,CausalGraph.Result causal) {}
    private record Candidate(Column column,double score) {}
    private static final CausalGraph.Key<Footprint> SURVEY=new CausalGraph.Key<>("geolab:spring_outlet_survey",Footprint.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Footprint> FOOTPRINT=new CausalGraph.Key<>("geolab:spring_outlet_footprint",Footprint.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(new CausalGraph.Spec("geolab:observe_spring_outlet",CausalGraph.Scale.LOCAL,CausalGraph.Kind.OBSERVATION,6,
            Map.of("survey",SURVEY),Map.of("footprint",FOOTPRINT),Map.of(),Set.of(),256,c->{
                var survey=c.read("survey",Footprint.class);c.charge(survey.sampledColumns());
                return new CausalGraph.Accepted(Map.of("footprint",survey),List.of(),survey.sampledColumns());
            })));
    private SpringOutletPlan() {}

    /** Survey demand is independent of underground strand count. It uses the
     * existing model's recharge/head proxies; host survey and the subsequent
     * coupled hydraulic solve can still reject or dry the proposed footprint. */
    public static int complexity(double recharge,double waterColumn) {
        if(!Double.isFinite(recharge)||!Double.isFinite(waterColumn)||recharge<0)throw new IllegalArgumentException("Invalid outlet demand");
        if(recharge<10||waterColumn<2)return 1;
        return recharge>=17&&waterColumn>=4?3:2;
    }

    public static Plan observe(String id,Voxel source,Voxel anchor,Sampler host,int complexity,long seed,Predicate<Column> allowed) {
        if(complexity<1||complexity>3||host==null||allowed==null)throw new IllegalArgumentException("Invalid outlet survey");
        var base=host.at(anchor.x(),anchor.z());
        if((int)Math.floor(base.surface())+1!=anchor.y()||base.obstruction()||base.conductivity(anchor.y()-DEPTH)<=0
                ||!allowed.test(new Column(anchor.x(),anchor.z())))throw new IllegalArgumentException("Unqualified primary spring");
        int limit=complexity==1?1:Math.min(MAX_PORTS,1+2*complexity);
        List<Voxel> ports=new ArrayList<>();ports.add(anchor);
        Set<Column> seen=new HashSet<>();seen.add(new Column(anchor.x(),anchor.z()));
        PriorityQueue<Candidate> queue=new PriorityQueue<>(Comparator.comparingDouble(Candidate::score)
                .thenComparingInt(c->c.column().x()).thenComparingInt(c->c.column().z()));
        enqueue(anchor.x(),anchor.z(),anchor,base,seed,seen,queue);
        int sampled=1;
        while(ports.size()<limit&&!queue.isEmpty()) {
            var at=queue.remove().column();
            if(!allowed.test(at)||Math.abs((long)at.x()-source.x())+Math.abs((long)at.z()-source.z())>MAX_HORIZONTAL_SPAN)continue;
            var h=host.at(at.x(),at.z());sampled++;
            // Same quantized free-surface elevation is a required boundary
            // condition, not an instruction to flatten a sloping host.
            if(h.obstruction()||(int)Math.floor(h.surface())+1!=anchor.y())continue;
            boolean debris=h.surface()-h.sedimentBottom()>=2&&h.sedimentConductivity()>=.2;
            // Reuse the same conducting-medium criterion as the actual route.
            // Regional joint density is not an unrelated all-or-nothing gate
            // on the width of an already connected outlet.
            if(!debris&&h.jointDensity()<.06)continue;
            boolean permeable=true;
            int depth=depth(anchor,new Voxel(at.x(),anchor.y(),at.z()));
            for(int y=anchor.y()-depth;y<=anchor.y();y++)if(h.conductivity(y)<=0)permeable=false;
            if(!permeable)continue;
            ports.add(new Voxel(at.x(),anchor.y(),at.z()));
            enqueue(at.x(),at.z(),anchor,base,seed,seen,queue);
        }
        List<Voxel> cells=new ArrayList<>();
        for(var port:ports)for(int y=port.y()-depth(anchor,port);y<=port.y();y++)cells.add(new Voxel(port.x(),y,port.z()));
        var footprint=new Footprint(ports,cells,sampled);
        var ref=new CausalGraph.Ref(id+"/survey","survey");
        var bounds=new CausalGraph.Bounds(anchor.x()-RADIUS-1,anchor.y()-DEPTH-1,anchor.z()-RADIUS-1,anchor.x()+RADIUS+1,anchor.y()+2,anchor.z()+RADIUS+1);
        var event=new CausalGraph.Event(id+"/outlet_observation","geolab:observe_spring_outlet",id,Map.of("survey",ref),Map.of(),bounds,1);
        var result=COMPILER.evaluate(seed,1,List.of(event),Map.of(ref,new CausalGraph.External(SURVEY,footprint)));
        var accepted=(CausalGraph.Accepted)result.events().getFirst().outcome();
        return new Plan((Footprint)accepted.facts().get("footprint"),result);
    }
    /** Shallow margins join a deeper inherited throat; do not stamp the same
     * three-deep rectangular well under every receiving cell. */
    private static int depth(Voxel anchor,Voxel port) {
        return Math.max(1,DEPTH-(int)Math.floor(Math.hypot(port.x()-anchor.x(),port.z()-anchor.z())));
    }
    private static void enqueue(int x,int z,Voxel anchor,Host base,long seed,Set<Column> seen,PriorityQueue<Candidate> queue) {
        for(var column:List.of(new Column(x-1,z),new Column(x+1,z),new Column(x,z-1),new Column(x,z+1))) {
            int dx=column.x()-anchor.x(),dz=column.z()-anchor.z();
            if(Math.abs(dx)>RADIUS||Math.abs(dz)>RADIUS||!seen.add(column))continue;
            boolean debris=base.surface()-base.sedimentBottom()>=2&&base.sedimentConductivity()>=.2;
            double across=Math.abs(-Math.sin(base.jointStrike())*dx+Math.cos(base.jointStrike())*dz);
            // Joint-controlled rock follows a narrow strike band; sediment
            // permits a broader fan but must still pass per-column tests.
            if(!debris&&across>1.1)continue;
            long hash=mix(seed^((long)column.x()<<32)^column.z());
            double texture=(hash>>>11)*0x1.0p-53;
            queue.add(new Candidate(column,Math.hypot(dx,dz)+(debris?.15:1.6)*across+.65*texture));
        }
    }
    private static long mix(long h){h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;h=(h^(h>>>27))*0x94d049bb133111ebL;return h^(h>>>31);}
}
