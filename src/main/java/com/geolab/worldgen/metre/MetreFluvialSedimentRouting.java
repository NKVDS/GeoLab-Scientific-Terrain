package com.geolab.worldgen.metre;

import java.util.*;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.Point;
import static com.geolab.worldgen.metre.MetreSurfaceFlowCompiler.*;

/** Hydraulic export proof, distinct from dry rockfall routing. Residual capacity
 * must already deduct incoming abrasive load and be independently calibrated;
 * positive water alone is not evidence that arbitrary grains can be exported. */
public final class MetreFluvialSedimentRouting {
    private MetreFluvialSedimentRouting(){}
    public record HydraulicExport(MetreSurfaceFlowCompiler.Result flow,double residualSolidCapacity,double durationSeconds,String capacityEvidence){
        public HydraulicExport {Objects.requireNonNull(flow);finite(residualSolidCapacity,durationSeconds);MetreGenerationEvents.text(capacityEvidence);if(residualSolidCapacity<=0||durationSeconds<=0)throw new IllegalArgumentException("Invalid residual transport capacity");}
        public String fingerprint(){return MetreGenerationEvents.digest(flow.fingerprint(),Double.toHexString(residualSolidCapacity),Double.toHexString(durationSeconds),capacityEvidence);}
        @Override public String toString(){return fingerprint();}
    }
    static MetreDebrisRouting.Result route(StagedMetrePatch dry,MetreErosionInventory.Source source,MetreLakeFloorCompiler.ExportIntent port,int maximumSteps,long maximumVisits){
        var model=port.hydraulic().orElseThrow();var flow=model.flow();
        if(!flow.dry().witness().patchFingerprint().equals(dry.witness().patchFingerprint())||!flow.materials().deposits().isEmpty())throw new IllegalArgumentException("Stale hydraulic sediment bed");
        boolean outlet=flow.reaches().stream().anyMatch(r->r.end()==End.BOUNDARY_EXPORT&&r.delivered()>0&&!r.samples().isEmpty()&&r.samples().get(r.samples().size()-1).point().equals(port.boundary()));
        if(!outlet)throw new IllegalArgumentException("No supplied downstream export flow");
        var work=new Work(maximumVisits);var next=new HashMap<Point,Point>();var depth=new HashMap<Point,Integer>();var queue=new ArrayDeque<Point>();queue.add(port.boundary());depth.put(port.boundary(),0);boolean limited=false;
        while(!queue.isEmpty()){Point at=queue.remove();if(depth.get(at)>=maximumSteps){limited=true;continue;}for(Point from:neighbours(dry.bounds(),at)){work.tick();if(depth.containsKey(from)||!canTravel(flow,from,at))continue;next.put(from,at);depth.put(from,depth.get(at)+1);queue.add(from);}}
        var b=source.patch().bounds();for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++){work.tick();if(Math.floor(source.patch().stagedHostHeight(x,z))>Math.floor(source.patch().stagedHeight(x,z))&&!depth.containsKey(new Point(x,z)))throw new IllegalStateException((limited?"SEARCH_EXHAUSTED_UNKNOWN":"UNRESOLVED_SEDIMENT_RECEIVER")+": every removed source column needs hydraulic delivery");}
        if(!depth.containsKey(port.sourceStart()))throw new IllegalArgumentException("Unconnected sediment source");var points=new ArrayList<Point>();Point at=port.sourceStart();while(at!=null){points.add(at);at=next.get(at);}
        return new MetreDebrisRouting.Result(MetreDebrisRouting.Status.FOUND,points,dry.stagedHeight(port.sourceStart().x(),port.sourceStart().z())-dry.stagedHeight(port.boundary().x(),port.boundary().z()),work.visits,dry.witness().patchFingerprint());
    }
    private static boolean canTravel(MetreSurfaceFlowCompiler.Result flow,Point from,Point to){
        var water=flow.standing().orElse(null);int a=wetBasin(water,from),b=wetBasin(water,to);
        if(a>=0){if(water.solutions().get(a).surfaceOutflow()<=0)return false;if(a==b)return true;
            String id=water.parents().get(a).id();return flow.reaches().stream().anyMatch(r->r.supply().origin()==Origin.LAKE_OUTLET&&id.equals(r.supply().basinId())&&r.supply().start().equals(to)&&r.input()>0);}
        double upstream=flow.energyHead(from);if(Double.isNaN(upstream))return false;
        double downstream=b>=0?water.solutions().get(b).waterLevel():flow.energyHead(to);
        return !Double.isNaN(downstream)&&downstream<=upstream+1e-9;
    }
}
