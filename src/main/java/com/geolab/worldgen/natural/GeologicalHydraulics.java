package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.*;
import com.geolab.worldgen.metre.*;
import java.util.*;

/** Explicit finite 3D Darcy paths through final materials. Unit areas in parallel, each
 * with vertical/horizontal resistances in series. Prescribed saturated-path teaching
 * model, not a complete aquifer/head PDE; receiving head is frozen actual local terrain. */
public final class GeologicalHydraulics {
    public static final String VERSION="final-3d-material-darcy-paths-v1";
    public record Receipt(String materialFingerprint,double conductance,int paths,long segments,String fingerprint) {}
    private static final Map<String,Receipt> CACHE=new LinkedHashMap<>(16,.75f,true);
    private GeologicalHydraulics(){}
    public static Receipt floor(StagedMetreHydrology water,RegionalLakeClosure.Receiver receiver){
        var dry=water.dry();var materials=water.finalBedMaterials().orElseThrow();var field=materials.geology().orElseThrow();
        String key=NaturalDigests.digest(VERSION,water.witness().toString(),water.parent().toString(),materials.fingerprint(),receiver.toString());
        synchronized(CACHE){var old=CACHE.get(key);if(old!=null)return old;}
        var common=dry.lineage().orElseThrow().environment();var b=dry.bounds();var cells=water.solution().waterCells();
        if((long)cells.cardinality()*(b.width()+b.depth()+1)>4_000_000)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: geological path survey");
        double conductance=0;long segments=0;var facts=new ArrayList<String>();
        for(int i=cells.nextSetBit(0);i>=0;i=cells.nextSetBit(i+1)){
            int x=b.minX()+i%b.width(),z=b.minZ()+i/b.width();var route=new ArrayList<int[]>();int cx=x,cz=z;route.add(new int[]{cx,cz});
            while(cx!=receiver.boundary().x()){cx+=Integer.signum(receiver.boundary().x()-cx);route.add(new int[]{cx,cz});}
            while(cz!=receiver.boundary().z()){cz+=Integer.signum(receiver.boundary().z()-cz);route.add(new int[]{cx,cz});}
            route.add(new int[]{receiver.outside().x(),receiver.outside().z()});
            int anchor=(int)Math.floor(receiver.receivingHead())-1;
            for(var point:route)if(inside(b,point[0],point[1]))anchor=Math.min(anchor,(int)Math.floor(dry.stagedHeight(point[0],point[1]))-1);
            if(anchor<common.reference().world().minY())throw new IllegalArgumentException("Groundwater path leaves actual storage");
            int inlet=(int)Math.floor(materials.finalSurfaceY(dry,x,z));
            double resistance=vertical(dry,materials,field,x,z,anchor,inlet);var pathFacts=new ArrayList<String>();
            for(int k=0;k<route.size()-1;k++){
                var point=route.get(k);var rock=field.sample(point[0]+.5,anchor+.5,point[1]+.5);
                double conductivity=rock.properties().conductivityMPerS();resistance+=conductivity==0?Double.POSITIVE_INFINITY:1/conductivity;
                pathFacts.add(point[0]+","+anchor+","+point[1]+"/"+rock.unitId()+"/"+rock.properties()+"/"+rock.structure());
                if(++segments>4_000_000)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: finite geological paths");
            }
            resistance+=vertical(null,null,field,receiver.outside().x(),receiver.outside().z(),anchor,(int)Math.floor(receiver.receivingHead()));
            if(resistance>0&&Double.isFinite(resistance))conductance+=1/resistance;
            facts.add(x+","+z+"/anchor="+anchor+"/resistance="+Double.toHexString(resistance)+"/"+NaturalDigests.digest(pathFacts.toString()));
        }
        String fp=NaturalDigests.digest(VERSION,dry.witness().patchFingerprint(),materials.fingerprint(),receiver.toString(),facts.toString());
        var receipt=new Receipt(materials.fingerprint(),conductance,cells.cardinality(),segments,fp);
        synchronized(CACHE){CACHE.put(key,receipt);if(CACHE.size()>128)CACHE.remove(CACHE.keySet().iterator().next());}return receipt;
    }
    private static double vertical(StagedMetrePatch dry,SpatialMetreMaterialLedger materials,GeologicalField field,int x,int z,int low,int top){
        if(top<low)return 0;double resistance=0;int rockTop=dry==null?top:Math.min(top,(int)Math.floor(dry.stagedHeight(x,z)));
        if(low<=rockTop)for(var span:field.column(x,z,low,rockTop)){
            double k=span.material().properties().conductivityMPerS();if(k==0)return Double.POSITIVE_INFINITY;resistance+=((long)span.maxY()-span.minY()+1)/k;
        }
        if(materials!=null)for(var layer:materials.layersAt(x,z)){
            int first=Math.max(low,layer.minY()),last=Math.min(top,layer.maxY());if(first>last)continue;
            if(layer.sediment()==null)throw new IllegalArgumentException("Final groundwater path has no sediment evidence");
            double k=layer.sediment().conductivityMPerS();if(k==0)return Double.POSITIVE_INFINITY;resistance+=((long)last-first+1)/k;
        }return resistance;
    }
    private static boolean inside(StagedMetrePatch.Bounds b,int x,int z){return x>=b.minX()&&z>=b.minZ()&&(long)x<b.minX()+b.width()&&(long)z<b.minZ()+b.depth();}
}
