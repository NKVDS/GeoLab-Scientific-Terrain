package com.geolab.worldgen.v3;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Actual production ancestry and debit checks; scenario names are not final
 * observed subtype labels, and this is not a Minecraft block audit. */
public final class ScientificTillCoverTest {
    private static int checks;
    public static void main(String[] args){
        int funded=0,absent=0,exposedLayers=0,floorCovers=0;var scenarios=EnumSet.noneOf(TillCover.Scenario.class);
        for(long seed:new long[]{19870423L,831L}){
            var model=new ScientificTerrainV3(seed,"typical_landscape");
            for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
                var site=model.site(rx,rz);int px=(int)Math.round(site.x()),pz=(int)Math.round(site.z());
                double inherited=model.glacialBed(px,pz);
                var material=model.materials(rx,rz);
                check(model.glacialBed(px,pz)==inherited,"cover cannot change the inherited rock field");
                var requested=new LinkedHashMap<String,Deposit>();
                for(var p:material.lateralMoraines())p.body().ifPresent(d->requested.put(d.id(),d));
                for(var p:material.moraineRemnants())p.body().ifPresent(d->requested.put(d.id(),d));
                for(var p:material.tillCovers())p.proposal().ifPresent(c->requested.put(c.body().id(),c.body()));
                double demand=requested.values().stream().mapToDouble(d->sampledVolume(d)*.72).sum();
                var source=material.ledger().sources().stream().filter(s->s.process().equals("geolab:glacial_excavation")).findFirst().orElseThrow();
                double share=demand>0?Math.min(1,source.solidVolume()/demand):0;
                check(Math.abs(source.solidVolume()-material.erosion().iceSupply())<1e-6,"no new cover-specific material credit");
                for(var plan:material.tillCovers()){
                    if(plan.proposal().isEmpty()){absent++;continue;}
                    var proposal=plan.proposal().orElseThrow();
                    boolean floorParent=material.bedHistories().stream().anyMatch(h->h.snapshot().map(s->s.id().equals(proposal.historyId())&&site.cuts().contains(s.cut())).orElse(false));
                    check(floorParent||site.moraineHistories().stream().anyMatch(h->h.snapshot().map(s->s.id().equals(proposal.historyId())).orElse(false)),"cover inherits an accepted cut-floor or margin parent history");
                    var optional=material.deposits().stream().filter(d->d.id().equals(proposal.body().id())).findFirst();
                    if(optional.isEmpty())continue;
                    var body=optional.orElseThrow();funded++;scenarios.add(proposal.scenario());
                    if(floorParent)floorCovers++;
                    var transfers=material.ledger().transfers().stream().filter(t->t.consumerId().equals(body.id())).toList();
                    check(transfers.size()==1&&transfers.getFirst().sourceId().equals(material.tillFabric().sourceId()),"one debit from the actual shared ice source");
                    check(Math.abs(sampledVolume(body)-transfers.getFirst().bulkVolume())<1e-6,"funded geometry reconciles to ledger");
                    check(Math.abs(body.thickness()/proposal.body().thickness()-share)<1e-8,"cover and ridges compete proportionally");
                    int bestX=0,bestZ=0;double best=0;int extent=(int)Math.ceil(Math.hypot(body.length(),body.width()));
                    for(int z=(int)Math.floor(body.z())-extent;z<=Math.ceil(body.z())+extent;z++)for(int x=(int)Math.floor(body.x())-extent;x<=Math.ceil(body.x())+extent;x++){
                        double height=body.addition(x,z);if(height>best){best=height;bestX=x;bestZ=z;}
                    }
                    if(best>=1){
                        final String identity=body.id();var layers=model.materialLayers(bestX,bestZ);
                        check(layers.stream().anyMatch(l->l.sourceId().equals(identity)&&l.cover()==Cover.TILL&&l.tillFabric().sourceId().equals(source.id())),"actual integer material layer retains source recipe");
                        exposedLayers++;
                    }
                    System.out.printf("TILL_COVER_PRODUCTION_SAMPLE seed=%d owner=%d,%d scenario=%s id=%s bulk=%.3f share=%.5f max_addition=%.3f%n",seed,rx,rz,proposal.scenario(),body.id(),sampledVolume(body),share,best);
                }
                check(Math.abs(material.ledger().residual())<1e-6,"whole owner budget closes");
            }
        }
        check(funded>0&&absent>0&&exposedLayers>0&&scenarios.size()==3,"three funded requests, ordinary-bed counterexamples and real material layers");
        check(floorCovers>0,"independent cut-floor covers are funded in production, not just an unconsumed context");
        System.out.println("SCIENTIFIC_TILL_FLOOR_COVER_COUNT funded="+floorCovers);
        System.out.printf("SCIENTIFIC_TILL_COVER_TEST_OK checks=%d funded=%d absent=%d material_layers=%d scenarios=%s full_production_atlas=true%n",checks,funded,absent,exposedLayers,scenarios);
    }
    private static void check(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
}
