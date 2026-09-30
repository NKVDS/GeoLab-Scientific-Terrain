package com.geolab.worldgen.v3;

import java.util.HashSet;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

/** Actual shared-source production audit; proposal labels alone do not pass. */
public final class ScientificMoraineHistoryTest {
    private static int checks;
    public static void main(String[] args){
        int histories=0,coexist=0,multiple=0,absent=0,retained=0;
        for(long seed:new long[]{19870423L,6260681785106862296L,831L}){
            var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new Grid(-2,-2,5,5,WORLD_CELL)));
            for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
                var site=model.site(rx,rz);var material=model.materials(rx,rz);
                var supported=new java.util.LinkedHashMap<String,Deposit>();
                for(var p:material.lateralMoraines())p.body().ifPresent(d->supported.put(d.id(),d));
                for(var p:material.moraineRemnants())p.body().ifPresent(d->supported.put(d.id(),d));
                for(var p:material.tillCovers())p.proposal().ifPresent(c->supported.put(c.body().id(),c.body()));
                double demand=supported.values().stream().mapToDouble(d->sampledVolume(d)*.72).sum();
                double solid=material.ledger().sources().stream().filter(s->s.process().equals("geolab:glacial_excavation")).findFirst().orElseThrow().solidVolume();
                double share=demand>0?Math.min(1,solid/demand):0;
                check(site.moraineHistories().size()==site.cuts().size(),"each accepted parent has an explicit history result");
                var ids=new HashSet<String>();
                for(var history:site.moraineHistories()){
                    histories++;int lateral=0,transverse=0;
                    if(history.proposals().isEmpty())absent++;
                    for(var p:history.proposals()){
                        check(ids.add(p.id())&&site.deposits().contains(p.body()),"proposal independently integrated exactly once");
                        check(site.outlets().stream().anyMatch(r->r.id().equals(p.routeId())),"route is accepted graded parent");
                        var body=material.deposits().stream().filter(d->d.id().equals(p.id())).findFirst();
                        if(body.isEmpty())continue;retained++;
                        var deposit=body.orElseThrow();var transfer=material.ledger().transfers().stream().filter(t->t.consumerId().equals(p.id())).findFirst().orElseThrow();
                        check(transfer.sourceId().equals(material.tillFabric().sourceId()),"all histories spend the same actually credited ice source");
                        check(Math.abs(sampledVolume(deposit)-transfer.bulkVolume())<1e-6,"only real retained geometry is paid");
                        check(deposit.thickness()<=p.body().thickness()+1e-8,"resource competition cannot enlarge a sibling");
                        check(Math.abs(deposit.thickness()/supported.get(p.id()).thickness()-share)<1e-8,"same proportional competition, not first-child priority");
                        if(p.kind()==MoraineHistory.Kind.LATERAL){
                            lateral++;check(deposit.geometry(LateralMorainePlacement.Strip.class).side()==p.side(),"left and right preserve their own identity");
                        }else transverse++;
                    }
                    if(lateral>0&&transverse>0)coexist++;if(transverse>1)multiple++;
                }
                check(Math.abs(material.ledger().residual())<1e-6,"shared ledger closes");
            }
        }
        System.out.printf("SCIENTIFIC_MORAINE_HISTORY_COVERAGE histories=%d funded=%d coexist=%d multiple=%d absent=%d%n",histories,retained,coexist,multiple,absent);
        check(retained>0&&coexist>0&&multiple>0&&absent>0,"actual funded coexistence and absence, not just proposals");
        System.out.println("SCIENTIFIC_MORAINE_HISTORY_TEST_OK checks="+checks);
    }
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
}
