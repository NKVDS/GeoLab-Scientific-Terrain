package com.geolab.worldgen.metre;

import java.util.ArrayList;
import java.util.List;

/** Former basin/shore/outlet evidence from two executed water solves and a
 * genuinely lowered controlling escape. Never accepts an arbitrary old level
 * or turns an ordinary dry hollow into a formerly filled lake. */
public final class MetreLakeHistory {
    private MetreLakeHistory(){}
    public record Point(int x,int z) {}
    public record Result(long formerlyWetColumns,long exposedBedColumns,long exposedFineColumns,
                         List<Point> formerShore,List<Point> loweredFormerOutlet,double maximumHeadDrop,
                         boolean fullyDrained,MetreGenerationEvents.Lineage eventTree) {
        public Result {formerShore=List.copyOf(formerShore);loweredFormerOutlet=List.copyOf(loweredFormerOutlet);}
    }
    public static Result observe(StagedMetreHydrology previous,StagedMetreHydrology current,int maximumColumns,long maximumHistoryPoints){
        var old=previous.dry();var dry=current.dry();var b=dry.bounds();long count=(long)b.width()*b.depth();
        var p=old.lineage().orElseThrow();var n=dry.lineage().orElseThrow();
        if(!old.bounds().equals(b)||!p.environment().fingerprint().equals(n.environment().fingerprint())
                ||n.nodes().stream().noneMatch(node->node.id().equals(p.focus())))throw new IllegalArgumentException("Lake history lacks the same actual forward dry parent");
        if(maximumColumns<1||count>maximumColumns||maximumHistoryPoints<1)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: complete old lake observation");
        if(previous.witness().quantizedWaterBlocks()<1)throw new IllegalArgumentException("Ordinary dry basin is not old lake evidence");
        for(int i=0;i<count;i++){int x=b.minX()+i%b.width(),z=b.minZ()+i/b.width();if(Double.compare(old.stagedHostHeight(x,z),dry.stagedHostHeight(x,z))!=0||dry.stagedHeight(x,z)>old.stagedHeight(x,z))throw new IllegalArgumentException("Old lake history replaced or raised its bedrock host");}
        var oldBudgets=new java.util.HashMap<String,com.geolab.worldgen.v3.StaticBasinSolver.WaterBudget>();
        for(var input:previous.parents())oldBudgets.put(input.seedX()+","+input.seedZ(),input.budget());
        if(current.parents().size()!=previous.parents().size()||current.parents().stream().anyMatch(input->!input.budget().equals(oldBudgets.get(input.seedX()+","+input.seedZ()))))throw new IllegalArgumentException("Outlet-drainage history must hold independent water budgets fixed");
        var lowered=new ArrayList<Point>();boolean sillLowered=false;
        for(var solution:current.solutions()){
            if(solution.outletPath().stream().noneMatch(cell->previous.stagedColumn(cell.x(),cell.z()).waterFirstAirY().isPresent()))continue;
            double oldSill=Double.NEGATIVE_INFINITY,newSill=Double.NEGATIVE_INFINITY;
            for(var cell:solution.outletPath()){
                double before=bed(previous,cell.x(),cell.z()),after=bed(current,cell.x(),cell.z());oldSill=Math.max(oldSill,before);newSill=Math.max(newSill,after);
                if(after<before&&dry.stagedHeight(cell.x(),cell.z())<old.stagedHeight(cell.x(),cell.z())){var point=new Point(cell.x(),cell.z());if(!lowered.contains(point))lowered.add(point);}
            }
            if(newSill<oldSill)sillLowered=true;
        }
        if(!sillLowered||lowered.isEmpty())throw new IllegalArgumentException("Old lake drainage has no actually lowered controlling escape");
        long formerlyWet=0,exposed=0,fine=0;double drop=0;var shores=new ArrayList<Point>();
        for(int i=0;i<count;i++){
            int x=b.minX()+i%b.width(),z=b.minZ()+i/b.width();var before=previous.stagedColumn(x,z);if(before.waterFirstAirY().isEmpty())continue;formerlyWet++;
            var after=current.stagedColumn(x,z);int head=before.waterFirstAirY().getAsInt();double now=after.waterFirstAirY().isPresent()?after.waterFirstAirY().getAsInt():bed(current,x,z)+1;
            if(now<head){drop=Math.max(drop,head-now);boolean shore=false;
                for(int j:MetreLakeObservation.adjacent(b,i))if(previous.stagedColumn(b.minX()+j%b.width(),b.minZ()+j/b.width()).waterFirstAirY().isEmpty()){shore=true;break;}
                if(shore)shores.add(new Point(x,z));
                if(after.waterFirstAirY().isEmpty()){
                    exposed++;var materials=current.finalBedMaterials();if(materials.isPresent()&&previous.finalBedMaterials().isPresent()){
                        var oldLayers=previous.finalBedMaterials().orElseThrow().layersAt(x,z);
                        if(materials.orElseThrow().layersAt(x,z).stream().anyMatch(layer->layer.material()==SpatialMetreMaterialLedger.DepositMaterial.CLAY
                                &&oldLayers.stream().anyMatch(beforeLayer->beforeLayer.material()==layer.material()&&beforeLayer.source().equals(layer.source())&&beforeLayer.minY()==layer.minY()&&beforeLayer.maxY()==layer.maxY())))fine++;
                    }
                }
            }
            if((long)shores.size()+lowered.size()>maximumHistoryPoints)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: complete former shore/outlet points");
        }
        if(drop<=0||exposed==0)throw new IllegalArgumentException("No executed lake recession or exposed old bed");
        var tree=MetreGenerationEvents.append(current.lineage().orElseThrow(),MetreGenerationEvents.Stage.LAKE_HISTORY,
                MetreGenerationEvents.digest("native-lake-history-v1",previous.witness().fingerprint(),current.witness().fingerprint(),shores.toString(),lowered.toString()),previous.lineage().orElseThrow());
        return new Result(formerlyWet,exposed,fine,shores,lowered,drop,current.witness().quantizedWaterBlocks()==0,tree);
    }
    private static double bed(StagedMetreHydrology water,int x,int z){return water.finalBedMaterials().map(m->m.finalSurfaceY(water.dry(),x,z)).orElseGet(()->water.dry().stagedHeight(x,z));}
}
