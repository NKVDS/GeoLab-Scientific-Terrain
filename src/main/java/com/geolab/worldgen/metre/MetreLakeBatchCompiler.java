package com.geolab.worldgen.metre;

import java.util.List;

/** V4 basin/floor/water/shore composition. Each caller supplies independently
 * measured stock and recharge, rather than a quota of named lakes. Existing
 * mountain/cirque output is the original parent and remains the host. */
public final class MetreLakeBatchCompiler {
    private MetreLakeBatchCompiler(){}
    public record Request(List<MetreLakeFloorCompiler.Body> bodies,List<MetreLakeFloorCompiler.ProtectedChannel> channels,List<MetreLakeFloorCompiler.ExportIntent> exports,
                          List<StagedMetreHydrology.Parent> waterParents,int maximumColumns,int maximumBodies,
                          int maximumRouteSteps,long maximumRouteEdges,int maximumBasins,long maximumVisits,long maximumShoreEdges) {
        public Request {bodies=List.copyOf(bodies);channels=List.copyOf(channels);exports=List.copyOf(exports);waterParents=List.copyOf(waterParents);}
    }
    public record Result(MetreLakeFloorCompiler.Result floor,StagedMetreHydrology water,MetreLakeObservation.Result observations) {
        public SpatialMetrePlanCompiler.Geometry candidate(String slotId,String alternative){
            var geometry=floor.candidate(slotId,alternative,water);
            var trace=MetreGenerationEvents.append(geometry.lineage(),MetreGenerationEvents.Stage.CANDIDATE,
                    MetreGenerationEvents.digest(slotId,alternative,observations.eventTree().fingerprint()),observations.eventTree(),floor.materialTrace());
            return new SpatialMetrePlanCompiler.Geometry(slotId,alternative,geometry.dry(),geometry.water(),geometry.materials(),trace);
        }
        public SpatialMetrePlanCompiler.Geometry candidate(String slotId,String alternative,MetreLakeHistory.Result history){
            var waterTrace=water.lineage().orElseThrow();if(history.eventTree().current().stage()!=MetreGenerationEvents.Stage.LAKE_HISTORY
                    ||history.eventTree().nodes().stream().noneMatch(node->node.id().equals(waterTrace.focus())))throw new IllegalArgumentException("Old lake history does not describe this current water result");
            var geometry=candidate(slotId,alternative);var trace=MetreGenerationEvents.append(geometry.lineage(),MetreGenerationEvents.Stage.CANDIDATE,
                    MetreGenerationEvents.digest(slotId,alternative,history.eventTree().fingerprint()),history.eventTree(),floor.materialTrace());
            return new SpatialMetrePlanCompiler.Geometry(slotId,alternative,geometry.dry(),geometry.water(),geometry.materials(),trace);
        }
    }
    public static Result compile(StagedMetrePatch finalBasin,MetreErosionInventory inventory,Request request){
        var floor=MetreLakeFloorCompiler.compile(finalBasin,inventory,request.bodies(),request.channels(),request.exports(),request.maximumColumns(),request.maximumBodies(),
                request.maximumRouteSteps(),request.maximumRouteEdges(),request.maximumVisits());
        var water=floor.solve(request.waterParents(),request.maximumColumns(),request.maximumBasins(),request.maximumVisits());
        return new Result(floor,water,MetreLakeObservation.observe(floor,water,request.maximumColumns(),request.maximumShoreEdges()));
    }
}
