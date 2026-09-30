package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

public final class ScientificRelictTest {
    public static void main(String[] args){
        var model=new ScientificTerrainV3(19870423,"talus_rock_glacier",new FiveScaleAtlas(19870423,new Grid(-4,-4,9,9,WORLD_CELL)));
        int plans=0,visible=0,absent=0;long start=System.nanoTime();
        for(int z=-3;z<=3;z++)for(int x=-3;x<=3;x++){
            var materials=model.materials(x,z);if(materials.relicts().isEmpty())absent++;
            for(var a:materials.relicts()){
                plans++;var o=RelictTongue.observe(a,model::glacialBed,model::bedrock,model::dryHeight);
                var targets=model.targets(x,z).stream().filter(t->t.id().equals(a.id())&&t.labels().contains("geolab:relict_tongue")).toList();
                check(o.visible()==!targets.isEmpty(),"relict label requires real final geometry");
                if(o.visible())visible++;
                check(a.currentIce()==0&&a.historicalIceLost()>0&&a.history().displacement()>=16,"explicit frozen/creep/thaw history");
                check(materials.ledger().sources().stream().anyMatch(s->s.id().equals(a.feeder().source().id())&&Math.abs(s.solidVolume()-a.solid())<1e-6),"funded unique source");
                check(Math.abs(materials.ledger().residual())<1e-6,"whole owner material budget closed");
                int bx=(int)Math.round(a.body().x()),bz=(int)Math.round(a.body().z());
                check(model.materialLayers(bx,bz).stream().anyMatch(l->l.sourceId().equals(a.body().id())&&l.cover()==ScientificTerrainV3.Cover.RELICT),"relict reaches actual volume layers");
                System.out.printf("RELICT_SAMPLE owner=%d,%d solid=%.2f bulk=%.2f historical_ice=%.2f thermal=%s displacement=%.1f observed=%s%n",x,z,a.solid(),a.bulk(),a.historicalIceLost(),a.history().frozen().candidate().thermal(),a.history().displacement(),o);
            }
        }
        System.out.printf("SCIENTIFIC_RELICT_COVERAGE plans=%d visible=%d absent_owners=%d elapsed_ms=%.1f%n",plans,visible,absent,(System.nanoTime()-start)/1e6);
        check(visible>0&&absent>0,"natural positive and absent relict states required");System.out.println("SCIENTIFIC_RELICT_TEST_OK");
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
}
