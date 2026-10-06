package com.geolab.worldgen.metre;

/** Writes only the exact approved partial snow voxel under the caller's write
 * lease. A whole occupied block is not credited as a cubic metre of snow. */
public final class NativeSnowBlockWriter {
    public interface Access {
        boolean matches(int y,int layers);
        boolean placeholder(int y);
        boolean setSnow(int y,int layers);
    }
    private NativeSnowBlockWriter(){}
    public static void validate(NativeMetreColumnSource.Column column,Access access){
        int layers=column.snowLayers();if(layers==0)return;
        int y=column.solidTopY();
        if(!access.matches(y,layers)&&!access.placeholder(y))
            throw new IllegalStateException("Approved snow conflicts with an edit");
    }
    public static void write(NativeMetreColumnSource.Column column,int minY,int maxY,Access access,Runnable authorization){
        int layers=column.snowLayers(),y=column.solidTopY();if(layers==0||y<minY||y>maxY)return;
        authorization.run();validate(column,access);
        if(!access.matches(y,layers)&&!access.setSnow(y,layers))
            throw new IllegalStateException("Approved seasonal snow write failed");
    }
}
