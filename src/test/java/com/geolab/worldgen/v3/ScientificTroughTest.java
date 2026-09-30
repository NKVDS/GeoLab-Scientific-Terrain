package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
import static com.geolab.worldgen.v3.HierarchicalDrainage.*;

public final class ScientificTroughTest {
    public static void main(String[] args){
        var model=new ScientificTerrainV3(19870423,"u_valley",new FiveScaleAtlas(19870423,new Grid(-4,-4,9,9,WORLD_CELL)));
        int visible=0,absent=0;
        for(int z=-2;z<=2;z++)for(int x=-2;x<=2;x++){
            var site=model.site(x,z);var targets=model.targets(x,z);
            check(targets.stream().filter(t->t.id().equals("geolab:valley/"+site.key().x()+"/"+site.key().z()))
                    .noneMatch(t->t.labels().contains("geolab:broad_trough")),"generic anchor must not claim trough");
            int measured=0;
            for(var p:model.drainage().paths(new Cell(3,new Tile(x,z)))){
                var o=BroadTroughObservation.observe(BroadTroughObservation.Route.from(p,site.conditions().ancientIce()),model::dryHeight);
                String id="geolab:broad_trough/"+x+"/"+z+"/"+p.id();
                var matching=targets.stream().filter(t->t.id().equals(id)).toList();
                check(o.visible()==!matching.isEmpty(),"target must follow actual observation");
                if(o.visible()){
                    measured++;visible++;var t=matching.getFirst();
                    check(t.x()==o.x()&&t.z()==o.z(),"TP anchored inside measured reach");
                    check(Math.floor(model.dryHeight(t.x(),t.z()))==o.height(),"target has measured solid height");
                }else absent++;
            }
            check(targets.stream().filter(t->t.labels().contains("geolab:broad_trough")).count()==measured,"no unobserved extra troughs");
        }
        System.out.printf("SCIENTIFIC_TROUGH_COVERAGE visible=%d absent=%d owners=25%n",visible,absent);
        check(visible>0&&absent>0,"natural valid and rejected reaches required");
        System.out.println("SCIENTIFIC_TROUGH_TEST_OK");
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
}
