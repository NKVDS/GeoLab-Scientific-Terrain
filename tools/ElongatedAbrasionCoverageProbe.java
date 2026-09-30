package com.geolab.worldgen.v3;

/** Coverage audit only: no generator parameter changes or label relaxation. */
public final class ElongatedAbrasionCoverageProbe {
    public static void main(String[] args){
        long seed=19870423L;int candidates=0,visible=0;
        var model=new ScientificTerrainV3(seed,"cirque_lake",new FiveScaleAtlas(seed,
                new FiveScaleAtlas.Grid(-4,-4,9,9,FiveScaleAtlas.WORLD_CELL)));
        for(int z=-3;z<=3;z++)for(int x=-3;x<=3;x++){
            for(var b:model.overdeepenings(x,z).basins())if(b.shape().kind()==Overdeepening.Kind.FLOW_ELONGATED){
                candidates++;var s=b.shape();
                System.out.printf("ELONGATED_BUDGET owner=%d,%d id=%s volume=%.3f below_reference=%d axis=%.6f length=%.3f width=%.3f depth=%.3f%n",
                        x,z,s.id(),b.removedVolume(),b.belowReferenceColumns(),s.axis(),s.length(),s.width(),s.depth());
                if(b.belowReferenceColumns()<16)continue;
                var lake=model.lakes(x,z).stream().filter(l->l.id().equals(s.parent().id())).findFirst().orElseThrow();
                System.out.println("ELONGATED_LAKE id="+s.id()+" water="+lake.hasBlockWater()+" observation="+lake.morphology());
                if(lake.hasBlockWater()&&lake.morphology().overdeepened()){
                    visible++;System.out.println("ELONGATED_VISIBLE_WITNESS owner="+x+","+z+" id="+s.id());
                }
            }
            System.out.println("ELONGATED_OWNER_COMPLETE "+x+","+z);
        }
        System.out.println("ELONGATED_COVERAGE_DONE owners=49 candidates="+candidates+" visible="+visible);
        if(visible==0)throw new AssertionError("No final elongated S20 in fixed extended domain; do not retune to pass");
    }
}
