package com.geolab.worldgen.metre;

import java.util.*;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.Point;

/** Final deposited bed -> standing basins -> supplied channels -> observation
 * -> candidate. Diagnostic initial water is never reused as final occupancy. */
public final class MetreFluvialBatchCompiler {
    private MetreFluvialBatchCompiler(){}
    public record ObservedPool(MetreFluvialErosion.Pool erosion,Point centre,double finalBedY,int waterBlocks,boolean usableWetErodedPool){}
    public record Result(MetreLakeFloorCompiler.Result floor,StagedMetreHydrology water,MetreSurfaceFlowCompiler.Result flow,
                         List<MetreSurfaceFlowCompiler.Port> ports,List<ObservedPool> pools,MetreGenerationEvents.Lineage observations){
        public Result {ports=List.copyOf(ports);pools=List.copyOf(pools);}
        public SpatialMetrePlanCompiler.Geometry candidate(String slot,String alternative){
            return new SpatialMetrePlanCompiler.Geometry(slot,alternative,floor.dry(),water,floor.materials(),
                MetreGenerationEvents.append(observations,MetreGenerationEvents.Stage.CANDIDATE,slot+"/"+alternative,floor.materialTrace()));
        }
    }
    public static Result finish(MetreFluvialErosion.Result erosion,MetreLakeFloorCompiler.Result floor,
                List<StagedMetreHydrology.Parent> finalParents,List<MetreSurfaceFlowCompiler.Supply> finalSupplies,
                MetreSurfaceFlowCompiler.Parameters parameters,MetreSurfaceFlowCompiler.Limits limits,
                double nearSillTolerance,int maximumBasins,long maximumBasinVisits){
        if(!floor.dry().witness().patchFingerprint().equals(erosion.dry().witness().patchFingerprint()))throw new IllegalArgumentException("Floor does not belong to executed fluvial bed");
        var standing=floor.solve(finalParents,limits.maximumColumns(),maximumBasins,maximumBasinVisits);
        var flow=MetreSurfaceFlowCompiler.compile(floor.dry(),floor.materials(),standing,finalSupplies,parameters,limits);
        var water=standing.withSurfaceFlow(flow);var ports=MetreSurfaceFlowCompiler.observePorts(standing,nearSillTolerance,limits);var pools=new ArrayList<ObservedPool>();
        for(var p:erosion.pools()){if(p.state()!=MetreFluvialErosion.PoolState.ERODED&&p.state()!=MetreFluvialErosion.PoolState.MODEL_LIMIT_REACHED)continue;
            var centre=new Point((int)Math.round(p.impactX()),(int)Math.round(p.impactZ()));int basin=MetreSurfaceFlowCompiler.wetBasin(standing,centre);var column=standing.stagedColumn(centre.x(),centre.z());
            int depth=column.waterFirstAirY().isPresent()?column.waterFirstAirY().getAsInt()-column.solidTopY()-1:0;
            boolean supplied=basin>=0&&flow.reaches().stream().anyMatch(r->r.supply().id().equals(p.reachId())&&r.end()==MetreSurfaceFlowCompiler.End.LAKE_INLET&&standing.parents().get(basin).id().equals(r.receivingBasin())&&r.delivered()>0);
            pools.add(new ObservedPool(p,centre,floor.materials().finalSurfaceY(floor.dry(),centre.x(),centre.z()),depth,p.state()==MetreFluvialErosion.PoolState.ERODED&&p.removedBlocks()>0&&depth>0&&supplied));
        }
        var observation=MetreGenerationEvents.append(water.lineage().orElseThrow(),MetreGenerationEvents.Stage.OBSERVATION,MetreGenerationEvents.digest(ports.toString(),pools.toString()));
        return new Result(floor,water,flow,ports,pools,observation);
    }
}
