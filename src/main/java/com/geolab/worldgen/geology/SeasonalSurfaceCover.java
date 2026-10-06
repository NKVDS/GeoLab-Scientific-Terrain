package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.*;
import com.geolab.worldgen.natural.RegionalParentDrainage;

/** Prior-season forcing is executed once, before hydrology, against immutable
 * final mineral geometry. Queries read frozen layer bytes, never replan climate.
 * No lateral snow transfer, thick glacier or saturated pore ice is claimed. */
public final class SeasonalSurfaceCover {
    public static final String VERSION="final-bed-prior-season-snow-v2";
    public static final double PREVIOUS_SEASON_SECONDS=180*86400d;
    public static final String EPOCH="[-180d,0): prior cold season; current water event [0,1h)";
    @FunctionalInterface public interface MineralHeight { double at(int x,int z); }
    public record Summary(long columns,long snowColumns,long layerCount,double priorWaterM3,
            double retainedSnowWaterM3,double exportedWaterM3,double unallocatedWaterM3,String epoch) {
        public Summary {
            GeologicalMaterial.finite(priorWaterM3,retainedSnowWaterM3,exportedWaterM3,unallocatedWaterM3);
            if(columns<1||snowColumns<0||snowColumns>columns||layerCount<snowColumns||layerCount>7*columns
                    ||Math.min(Math.min(priorWaterM3,retainedSnowWaterM3),Math.min(exportedWaterM3,unallocatedWaterM3))<0
                    ||Math.abs(priorWaterM3-retainedSnowWaterM3-exportedWaterM3-unallocatedWaterM3)>1e-9*Math.max(1,priorWaterM3)
                    ||Double.compare(retainedSnowWaterM3,layerCount/8d*.25)!=0||!EPOCH.equals(epoch))
                throw new IllegalArgumentException("Unclosed bounded seasonal account");
        }
    }
    private final MetreRegionalEnvironment environment;
    private final StagedMetrePatch.Bounds bounds;
    private final MineralHeight mineral;
    private final byte[] layers;
    private final Summary summary;
    private final String fingerprint;
    public SeasonalSurfaceCover(MetreRegionalEnvironment environment,StagedMetrePatch.Bounds bounds,MineralHeight mineral){
        this.environment=java.util.Objects.requireNonNull(environment);this.bounds=java.util.Objects.requireNonNull(bounds);
        this.mineral=java.util.Objects.requireNonNull(mineral);
        if(environment.geology().isEmpty())throw new IllegalArgumentException("Seasonal material requires geological recipe");
        long count=(long)bounds.width()*bounds.depth();
        if(count>4_194_304)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: finite seasonal reservoir");
        layers=new byte[(int)count];long snowy=0,totalLayers=0;double prior=0,exported=0,reserve=0;
        for(int i=0;i<layers.length;i++){
            var r=derive(bounds.minX()+i%bounds.width(),bounds.minZ()+i/bounds.width());
            layers[i]=(byte)r.snowLayers();if(layers[i]>0)snowy++;totalLayers+=layers[i];
            prior+=r.priorWaterM3();exported+=r.exportedWaterM3();reserve+=r.unallocatedWaterM3();
        }
        summary=new Summary(count,snowy,totalLayers,prior,totalLayers/8d*.25,exported,reserve,EPOCH);
        fingerprint=GeologicalHistory.digest(VERSION,environment.fingerprint(),bounds.toString(),summary.toString(),java.util.HexFormat.of().formatHex(layers));
    }
    private CryosphereMaterial.Receipt derive(int x,int z){
        double bed=mineral.at(x,z);var c=environment.climateAtHeight(x,bed,z);
        double temperature=c.temperatureC()+RegionalParentDrainage.WARM_SEASON_OFFSET_C;
        double slope=temperature>=0?0:Math.hypot((height(x+1,z)-height(x-1,z))/2,
                (height(x,z+1)-height(x,z-1))/2);
        double retention=.6*(.5+.5*c.snowSupply())*Math.max(0,1-slope/.5);
        return CryosphereMaterial.allocate(c.precipitationMetresPerSecond(),PREVIOUS_SEASON_SECONDS,
                temperature,slope,retention,0,false,EPOCH);
    }
    public CryosphereMaterial.Receipt at(int x,int z){
        var r=derive(x,z);if(r.snowLayers()!=snowLayers(x,z))throw new IllegalStateException("Stale seasonal field");
        return r;
    }
    public int snowLayers(int x,int z){return layers[index(x,z)];}
    public Summary summary(){return summary;}
    public String fingerprint(){return fingerprint;}
    private int index(int x,int z){if(!inside(x,z))throw new IllegalArgumentException("Outside approved seasonal support");
        return (z-bounds.minZ())*bounds.width()+x-bounds.minX();}
    private double height(int x,int z){return inside(x,z)?mineral.at(x,z):environment.height(x,z);}
    private boolean inside(int x,int z){return x>=bounds.minX()&&z>=bounds.minZ()
            &&(long)x<(long)bounds.minX()+bounds.width()&&(long)z<(long)bounds.minZ()+bounds.depth();}
    public double surfaceY(int x,int z){
        double bed=mineral.at(x,z);int snow=snowLayers(x,z);
        return snow==0?bed:Math.floor(bed)+1+snow/8d;
    }
}
