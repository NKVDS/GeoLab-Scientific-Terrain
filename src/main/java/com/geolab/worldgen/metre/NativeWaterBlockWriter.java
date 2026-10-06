package com.geolab.worldgen.metre;

/** Shared exact water-state handoff. Runtime supplies vanilla BlockStates;
 * tests can inspect writes without substituting a different planner/writer. */
public final class NativeWaterBlockWriter {
    public interface Access {
        boolean canContainWater(int y);
        boolean matchesWater(int y,int level);
        boolean setWater(int y,int level);
    }
    public static int write(NativeMetreColumnSource.Column column,int minimumY,int maximumY,Access access,Runnable authorization) {
        if(column.waterFirstAirY().isEmpty())return 0;
        int first=Math.max(minimumY,Math.addExact(column.solidTopY(),1));
        int last=Math.min(maximumY,column.waterFirstAirY().getAsInt()-1);int count=0;
        for(int y=first;y<=last;y++)if(!access.canContainWater(y))throw new IllegalStateException("Approved water conflicts with realized substrate at Y="+y);
        for(int y=first;y<=last;y++) {
            int level=column.waterLevelAt(y);if(access.matchesWater(y,level))continue;
            authorization.run();if(!access.setWater(y,level))throw new IllegalStateException("Approved water-state write failed at Y="+y);count++;
        }
        return count;
    }
    private NativeWaterBlockWriter(){}
}
