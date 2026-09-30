package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

public final class ScientificCollapseTest {
    public static void main(String[] args){
        long start=System.nanoTime();var atlas=new FiveScaleAtlas(19870423,new Grid(-3,-3,7,7,WORLD_CELL));
        var model=new ScientificTerrainV3(19870423,"horn_peak",atlas);int pairs=0,shoulders=0,blockfalls=0;
        for(int rz=-2;rz<=2;rz++)for(int rx=-2;rx<=2;rx++){
            var plan=model.materials(rx,rz);
            System.out.printf("COLLAPSE_OWNER x=%d z=%d pairs=%d%n",rx,rz,plan.collapses().size());
            for(var collapse:plan.collapses()){
                pairs++;var observed=ShoulderCollapse.observe(collapse,model::glacialBed,model::bedrock,model::dryHeight);
                if(observed.shoulder())shoulders++;if(observed.blockfall())blockfalls++;
                System.out.printf("COLLAPSE_OBSERVATION owner=%d,%d source=%.1f,%.1f target=%.1f,%.1f solid=%.1f bulk=%.1f removal=%.1f blocks=%d shoulder=%s blockfall=%s%n",rx,rz,collapse.source().x(),collapse.source().z(),observed.x(),observed.z(),collapse.solidVolume(),collapse.bulkVolume(),observed.removal(),observed.exposedBlocks(),observed.shoulder(),observed.blockfall());
                check(Math.abs(plan.ledger().residual())<1e-6,"material ledger remains closed");
                var labels=model.targets(rx,rz).stream().flatMap(t->t.labels().stream()).toList();
                check(labels.contains("geolab:collapsed_shoulder")==observed.shoulder(),"shoulder label requires actual scar");
                check(labels.contains("geolab:blockfall")==observed.blockfall(),"blockfall label requires actual exposed fragments");
                for(var body:collapse.bodies()){
                    var debit=plan.ledger().transfers().stream().filter(t->t.consumerId().equals(body.id())).findFirst().orElseThrow();
                    check(Math.abs(debit.bulkVolume()-ScientificTerrainV3.sampledVolume(body))<1e-6,"every body has a reconciled source debit");
                    int x=(int)Math.round(body.x()),z=(int)Math.round(body.z());
                    check(model.materialLayers(x,z).stream().anyMatch(l->l.sourceId().equals(body.id())),"body reaches actual material intervals");
                }
            }
        }
        System.out.printf("SCIENTIFIC_COLLAPSE_COVERAGE pairs=%d shoulders=%d blockfalls=%d elapsed_ms=%.1f%n",pairs,shoulders,blockfalls,(System.nanoTime()-start)/1e6);
        check(pairs>0&&shoulders>0&&blockfalls>0,"new source and deposit families must exist, not only names");
        System.out.println("SCIENTIFIC_COLLAPSE_TEST_OK");
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
}
