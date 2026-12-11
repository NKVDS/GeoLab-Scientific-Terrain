package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.metre.MetreSummitTopology;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;

/** Per 128 m anchor tile, with a 128 m halo. Only secondary summits in the tile are published. */
public final class RankedPeakMassif {
    private static final int TILE=128, HALO=128, WIDTH=TILE+2*HALO;
    public static List<MetreSummitTopology.RankedPair> inTile(int px,int pz,IntBinaryOperator rock,Runnable checkpoint) {
        int x0=px*TILE,z0=pz*TILE;
        var bounds=new StagedMetrePatch.Bounds(x0-HALO,z0-HALO,WIDTH,WIDTH);
        var pairs=new ArrayList<MetreSummitTopology.RankedPair>();
        MetreSummitTopology.observeFinalSurface(bounds,"s2-local-massif", (x,z)->{
            if(x==bounds.minX()) checkpoint.run();
            return rock.applyAsInt(x,z);
        },3,WIDTH*WIDTH,p->{
            var s=p.secondary();
            if(s.x()>=x0 && s.x()<x0+TILE && s.z()>=z0 && s.z()<z0+TILE) pairs.add(p);
        });
        return List.copyOf(pairs);
    }
    public static String describe(MetreSummitTopology.RankedPair p) {
        return "· S02 山体主次峰：次峰 "+xyz(p.secondary())+"，与较高峰 "+xyz(p.higher())+
                " 在 Y="+p.saddle().solidTopY()+" 连通；次峰高出鞍部 "+
                (p.secondary().solidTopY()-p.saddle().solidTopY())+" m";
    }
    private static String xyz(MetreSummitTopology.Point p) {
        return "("+p.x()+","+p.solidTopY()+","+p.z()+")";
    }
    private RankedPeakMassif() {}
}
