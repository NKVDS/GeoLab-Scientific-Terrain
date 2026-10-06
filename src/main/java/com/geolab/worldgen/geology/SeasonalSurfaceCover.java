package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.*;
import com.geolab.worldgen.natural.RegionalParentDrainage;

/** Immutable prior-season forcing bound to the final mineral surface. A pure query,
 * not a decoration planner or current-event rainfall credit. No lateral snow
 * transfer, thick glacier or saturated pore ice is claimed by this teaching model. */
public final class SeasonalSurfaceCover {
    public static final String VERSION="final-bed-prior-season-snow-v1";
    public static final double PREVIOUS_SEASON_SECONDS=180*86400d;
    public static final String EPOCH="[-180d,0): prior cold season; current water event [0,1h)";
    @FunctionalInterface public interface MineralHeight { double at(int x,int z); }
    private final MetreRegionalEnvironment environment;
    private final StagedMetrePatch.Bounds bounds;
    private final MineralHeight mineral;
    public SeasonalSurfaceCover(MetreRegionalEnvironment environment,StagedMetrePatch.Bounds bounds,MineralHeight mineral){
        this.environment=java.util.Objects.requireNonNull(environment);this.bounds=java.util.Objects.requireNonNull(bounds);
        this.mineral=java.util.Objects.requireNonNull(mineral);
        if(environment.geology().isEmpty())throw new IllegalArgumentException("Seasonal material requires geological recipe");
    }
    public CryosphereMaterial.Receipt at(int x,int z){
        if(!inside(x,z))throw new IllegalArgumentException("Outside approved seasonal support");
        double bed=mineral.at(x,z);var c=environment.sampleAtHeight(x,bed,z);
        double temperature=c.temperatureC()+RegionalParentDrainage.WARM_SEASON_OFFSET_C;
        // Warm columns export their finite prior water; they cannot support snow
        // beneath the current liquid event. Geometry is needed only when cold.
        double slope=temperature>=0?0:Math.hypot((height(x+1,z)-height(x-1,z))/2,
                (height(x,z+1)-height(x,z-1))/2);
        double retention=.6*(.5+.5*c.snowSupply())*Math.max(0,1-slope/.5);
        return CryosphereMaterial.allocate(c.precipitationMetresPerSecond(),PREVIOUS_SEASON_SECONDS,
                temperature,slope,retention,0,false,EPOCH);
    }
    private double height(int x,int z){return inside(x,z)?mineral.at(x,z):environment.height(x,z);}
    private boolean inside(int x,int z){return x>=bounds.minX()&&z>=bounds.minZ()
            &&(long)x<(long)bounds.minX()+bounds.width()&&(long)z<(long)bounds.minZ()+bounds.depth();}
    public double surfaceY(int x,int z){
        double bed=mineral.at(x,z);int layers=at(x,z).snowLayers();
        // Vanilla mineral blocks are full voxels; a snow layer starts on their
        // actual upper face. Its occupied voxel is not a cubic metre of snow.
        return layers==0?bed:Math.floor(bed)+1+layers/8d;
    }
}
