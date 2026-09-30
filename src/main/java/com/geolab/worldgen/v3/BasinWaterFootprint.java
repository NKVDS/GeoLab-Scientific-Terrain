package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Bounded read-only audit selection over a solved footprint, not a terrain
 * eligibility rule. Small footprints get a full census; larger ones get
 * deterministic evenly-spaced ranks including both ends in row-major order. */
public final class BasinWaterFootprint {
    public static final int MAX_FOOTPRINT=129*129;
    private BasinWaterFootprint(){}
    public static List<StaticBasinSolver.Cell> sample(List<StaticBasinSolver.Cell> cells,int limit){
        if(cells==null||cells.size()>MAX_FOOTPRINT||limit<2||limit>64)throw new IllegalArgumentException("Invalid water footprint audit budget");
        var ordered=new ArrayList<>(cells);
        if(ordered.stream().anyMatch(java.util.Objects::isNull)||new HashSet<>(ordered).size()!=ordered.size())throw new IllegalArgumentException("Footprint must contain distinct real cells");
        ordered.sort(java.util.Comparator.comparingInt(StaticBasinSolver.Cell::z).thenComparingInt(StaticBasinSolver.Cell::x));
        if(ordered.size()<=limit)return List.copyOf(ordered);
        var result=new ArrayList<StaticBasinSolver.Cell>(limit);
        for(int i=0;i<limit;i++)result.add(ordered.get((int)((long)i*(ordered.size()-1)/(limit-1))));
        return List.copyOf(result);
    }
}
