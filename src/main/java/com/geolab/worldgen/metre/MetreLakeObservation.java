package com.geolab.worldgen.metre;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.BitSet;

/** Read-only observations from final deposited solids and quantized water.
 * Local corner/neck counts are contour proxies, not an inferred regional
 * shoreline taxonomy. No named proposal manufactures its own observation. */
public final class MetreLakeObservation {
    private MetreLakeObservation(){}
    public record Lake(int firstAirY,int columns,long waterBlocks,int maximumDepth,double centroidX,double centroidZ) {}
    public record Shore(int wetX,int wetZ,int dryX,int dryZ,double bankRiseMetres,double solidGradientMetres,
                        String material,String actualDepositId,String proposedOrigin) {}
    public record Control(int x,int z,double spillLevel,String material,String depositId,String proposedOrigin,
                          String sourceIdentity,String historyEvidence) {}
    public record Result(List<Lake> lakes,List<Shore> shores,List<Control> controls,long bareColumns,long thinCoveredColumns,
                         long thickCoveredColumns,long wetFineColumns,long dryFineColumns,long subVoxelWetColumns,int convexLandCorners,
                         int concaveLandCorners,int oneMetreNecks,List<String> waterStates,MetreGenerationEvents.Lineage eventTree) {
        public Result {lakes=List.copyOf(lakes);shores=List.copyOf(shores);controls=List.copyOf(controls);waterStates=List.copyOf(waterStates);}
    }
    public static Result observe(MetreLakeFloorCompiler.Result floor,StagedMetreHydrology water,int maximumColumns,long maximumShoreEdges){
        java.util.Objects.requireNonNull(floor);java.util.Objects.requireNonNull(water);water.requireMaterials(floor.materials());
        if(!water.witness().dryFingerprint().equals(floor.dry().witness().patchFingerprint()))throw new IllegalArgumentException("Lake observation has stale water");
        var b=floor.dry().bounds();long count=(long)b.width()*b.depth();if(maximumColumns<1||count>maximumColumns||maximumShoreEdges<1)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: lake observations");
        var origin=new java.util.HashMap<String,MetreLakeFloorCompiler.Settlement>();for(var s:floor.settlements())origin.put(s.id(),s);
        int[] heads=new int[(int)count];java.util.Arrays.fill(heads,Integer.MIN_VALUE);var wet=new BitSet((int)count);long bare=0,thin=0,thick=0,wetFine=0,dryFine=0;
        for(int i=0;i<count;i++){
            int x=b.minX()+i%b.width(),z=b.minZ()+i/b.width();var column=water.stagedColumn(x,z);if(column.waterFirstAirY().isPresent()){heads[i]=column.waterFirstAirY().getAsInt();wet.set(i);}
            var layers=floor.materials().layersAt(x,z);if(layers.isEmpty())bare++;else{
                var layer=layers.get(0);if((long)layer.maxY()-layer.minY()+1<=2)thin++;else thick++;
                if(layer.material()==SpatialMetreMaterialLedger.DepositMaterial.CLAY){if(wet.get(i))wetFine++;else dryFine++;}
            }
        }
        var continuous=new BitSet((int)count);for(var solution:water.solutions())continuous.or(solution.waterCells());continuous.andNot(wet);long subVoxelWet=continuous.cardinality();
        var lakes=new ArrayList<Lake>();var seen=new BitSet((int)count);
        for(int start=wet.nextSetBit(0);start>=0;start=wet.nextSetBit(start+1)){
            if(seen.get(start))continue;var queue=new ArrayDeque<Integer>();queue.add(start);seen.set(start);int columns=0,depth=0;long volume=0;double sx=0,sz=0;
            while(!queue.isEmpty()){
                int i=queue.remove(),x=b.minX()+i%b.width(),z=b.minZ()+i/b.width();columns++;sx+=x;sz+=z;
                int d=heads[i]-water.stagedColumn(x,z).solidTopY()-1;volume+=d;depth=Math.max(depth,d);
                for(int j:adjacent(b,i))if(wet.get(j)&&!seen.get(j)){if(heads[j]!=heads[i])throw new IllegalStateException("Connected realized lakes have unequal heads");seen.set(j);queue.add(j);}
            }
            lakes.add(new Lake(heads[start],columns,volume,depth,sx/columns,sz/columns));
        }
        var shores=new ArrayList<Shore>();int convex=0,concave=0,necks=0;
        for(int i=0;i<count;i++){
            int x=b.minX()+i%b.width(),z=b.minZ()+i/b.width();var adjacent=adjacent(b,i);int wetNeighbours=0;for(int j:adjacent)if(wet.get(j))wetNeighbours++;
            if(!wet.get(i))continue;
            if(adjacent.size()==4&&((wet.get(i-1)&&wet.get(i+1)&&!wet.get(i-b.width())&&!wet.get(i+b.width()))
                    ||(!wet.get(i-1)&&!wet.get(i+1)&&wet.get(i-b.width())&&wet.get(i+b.width()))))necks++;
            for(int j:adjacent)if(!wet.get(j)){
                if(shores.size()>=maximumShoreEdges)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: complete shoreline edges");
                int dx=b.minX()+j%b.width(),dz=b.minZ()+j/b.width();var layers=floor.materials().layersAt(dx,dz);
                var originLayer=layers.isEmpty()?floor.materials().layersAt(x,z):layers;
                String material="minecraft:stone",id="",kind="BEDROCK";if(!originLayer.isEmpty()){var l=originLayer.get(0);material=l.material().blockId();id=l.depositId();var s=origin.get(id);kind=s==null?"FUNDED_DEPOSIT":s.proposedKind().name();}
                shores.add(new Shore(x,z,dx,dz,floor.materials().finalSurfaceY(floor.dry(),dx,dz)-heads[i],Math.abs(floor.materials().finalSurfaceY(floor.dry(),dx,dz)-floor.materials().finalSurfaceY(floor.dry(),x,z)),material,id,kind));
            }
        }
        for(int z=0;z+1<b.depth();z++)for(int x=0;x+1<b.width();x++){
            int i=z*b.width()+x,n=(wet.get(i)?1:0)+(wet.get(i+1)?1:0)+(wet.get(i+b.width())?1:0)+(wet.get(i+b.width()+1)?1:0);
            if(n==3)convex++;else if(n==1)concave++;
        }
        var controls=new ArrayList<Control>();for(var solution:water.solutions()){
            if(solution.outletPath().isEmpty())continue;var point=solution.outletPath().stream().max(java.util.Comparator.comparingDouble(p->floor.materials().finalSurfaceY(floor.dry(),p.x(),p.z()))).orElseThrow();
            var layers=floor.materials().layersAt(point.x(),point.z());String material="minecraft:stone",id="",kind="BEDROCK",source="",history=floor.materialTrace().environment().fingerprint();
            if(!layers.isEmpty()){var l=layers.get(0);material=l.material().blockId();id=l.depositId();source=l.source().sourceId();var s=origin.get(id);kind=s==null?"FUNDED_DEPOSIT":s.proposedKind().name();if(s!=null)history=s.historyEvidence();}
            controls.add(new Control(point.x(),point.z(),solution.spillLevel(),material,id,kind,source,history));
        }
        var states=water.solutions().stream().map(s->s.state().name()).toList();
        String evidence=MetreGenerationEvents.digest("native-lake-observation-v1",water.witness().fingerprint(),floor.materials().fingerprint(),lakes.toString(),shores.toString(),controls.toString());
        var tree=MetreGenerationEvents.append(water.lineage().orElseThrow(),MetreGenerationEvents.Stage.OBSERVATION,evidence,floor.materialTrace());
        return new Result(lakes,shores,controls,bare,thin,thick,wetFine,dryFine,subVoxelWet,convex,concave,necks,states,tree);
    }
    static List<Integer> adjacent(StagedMetrePatch.Bounds b,int i){
        var result=new ArrayList<Integer>(4);int x=i%b.width(),z=i/b.width();if(x>0)result.add(i-1);if(x+1<b.width())result.add(i+1);if(z>0)result.add(i-b.width());if(z+1<b.depth())result.add(i+b.width());return result;
    }
}
