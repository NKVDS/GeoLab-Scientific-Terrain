package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
import static com.geolab.worldgen.v3.HierarchicalDrainage.*;

public final class ScientificBasinMorphologyTest {
    public static void main(String[] args){
        var model=new ScientificTerrainV3(19870423,"cirque_lake",new FiveScaleAtlas(19870423,new Grid(-4,-4,9,9,WORLD_CELL)));
        int lakes=0,tarns=0,other=0,overdeepened=0;
        for(int z=-1;z<=1;z++)for(int x=-1;x<=1;x++){
            var site=model.site(x,z);var targets=model.targets(x,z);
            for(var lake:model.lakes(x,z)){
                var o=lake.morphology();
                if(lake.hasBlockWater())lakes++;
                if(o.bedrockTarn())tarns++;else other++;
                if(o.overdeepened())overdeepened++;
                check(o.wetColumns()==lake.wetCells(),"observation bound to realized water footprint");
                check(o.surfaceSpill()==lake.spill(),"observation bound to actual spill");
                if(o.history()!=null){
                    var parent=site.outlets().stream().filter(p->p.id().equals(o.history().drainageParent())).findFirst().orElseThrow();
                    check(parent.h1()==o.history().fluvialBase(),"reference inherited from parent valley, not lake head");
                }
                var target=targets.stream().filter(t->t.id().equals(lake.id()+"/basin")).findFirst();
                check(target.isPresent()==(lake.state()!=StaticBasinSolver.State.UNRESOLVED_BOUNDARY),"only unresolved domain may omit basin target");
                if(target.isPresent()){
                    var tags=target.orElseThrow().labels();
                    check(tags.contains("geolab:bedrock_tarn")== (tags.contains("geolab:lake")&&o.bedrockTarn()),"tarn label follows observation");
                    check(tags.contains("geolab:overdeepened_basin")== (tags.contains("geolab:lake")&&o.overdeepened()),"overdeepening label follows observation");
                }
            }
        }
        check(lakes>0&&tarns>0&&other>0,"natural lake and non-tarn branches present");
        // Report missing positive overdeepenings instead of forcing an inaccurate
        // label. Their process-level generation is a separate required gate.
        System.out.printf("SCIENTIFIC_BASIN_MORPHOLOGY_COVERAGE lakes=%d tarns=%d rejected=%d overdeepened=%d owners=9%n",lakes,tarns,other,overdeepened);
        System.out.println("SCIENTIFIC_BASIN_MORPHOLOGY_TEST_OK");
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
}
