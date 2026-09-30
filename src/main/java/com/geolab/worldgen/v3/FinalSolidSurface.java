package com.geolab.worldgen.v3;
import java.util.List;

/** Read-only final-column support. Keeps the nominal 2.5-D envelope distinct
 * from the first solid below explicit 3-D openings; never fills a passage. */
public final class FinalSolidSurface {
    public record Opening(int minY,int maxY){
        public Opening {if(minY>maxY)throw new IllegalArgumentException("Inverted final opening");}
    }
    public record Column(int nominalY,int supportY){
        public boolean lowered(){return supportY<nominalY;}
    }
    private FinalSolidSurface(){}
    public static Column resolve(int nominal,int structuralMinimum,List<Opening> openings){
        if(nominal<=structuralMinimum||(long)nominal-structuralMinimum>1024||openings==null||openings.size()>2048)
            throw new IllegalArgumentException("Invalid bounded final column");
        for(var opening:openings)if(opening==null)throw new IllegalArgumentException("Null final opening");
        int support=nominal;
        while(support>structuralMinimum){
            long next=support;
            for(var opening:openings)if(support>=opening.minY&&support<=opening.maxY)next=Math.min(next,(long)opening.minY-1);
            if(next==support)break;
            // Column.density defines the structural bottom as solid regardless
            // of passage requests. This is that same boundary, not a new floor.
            support=(int)Math.max(structuralMinimum,next);
        }
        return new Column(nominal,support);
    }
}
