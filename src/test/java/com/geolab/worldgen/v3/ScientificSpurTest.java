package com.geolab.worldgen.v3;

import java.util.HashSet;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

/** Production antecedent composition, chronological source partition and final
 * exposure. Counts here are not a replacement for client morphology review. */
public final class ScientificSpurTest {
    private static int checks;
    public static void main(String[] args){
        int accepted=0,visible=0,empty=0,changed=0,unaffected=0,connectedFinal=0;double exported=0;
        for(long seed:new long[]{19870423L,6260681785106862296L,831L}){
            var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new Grid(-2,-2,5,5,WORLD_CELL)));
            for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
                var plan=model.inheritedSpurs(rx,rz);check(plan==model.inheritedSpurs(rx,rz),"cached immutable production plan");
                if(plan.accepted().isEmpty())empty++;
                for(var a:plan.accepted()){
                    accepted++;var c=a.candidate();check(a.connection().connected(),"no disconnected proposal integrated");
                    for(var route:java.util.List.of(a.connection().left(),a.connection().right()))for(int i=1;i<route.size();i++){
                        var p=route.get(i-1);var q=route.get(i);check(q.height()<=p.height()+.15+1e-8&&Math.hypot(q.x()-p.x(),q.z()-p.z())<=1+1e-8,"bounded downhill connection witness");
                    }
                    var finalConnection=SpurConnection.measure(c,model::glacialBed);
                    if(finalConnection.connected())connectedFinal++;
                    var observed=TruncatedSpur.observe(c,(x,z)->model.inheritedBed(x,z),(x,z)->{
                        var sample=model.sample(x,z);double rock=model.bedrock(x,z);int top=(int)Math.floor(sample.surface());
                        return new TruncatedSpur.Surface(rock,sample.surface(),sample.wet(),sample.passages().stream().anyMatch(p->p.minY()<=top&&top<=p.maxY()));
                    });
                    var actual=model.observeSpurs(rx,rz).stream().filter(p->p.causal().events().getFirst().event().ownerId().equals(c.id())).findFirst().orElseThrow();
                    check(actual.survey().equals(observed),"production observation atom matches independent final sampler");
                    check(actual.causal().events().stream().allMatch(e->e.outcome() instanceof CausalGraph.Accepted v&&v.effects().isEmpty()),"observation cannot alter rock");
                    if(!observed.observations().isEmpty()){
                        visible++;var o=observed.observations().getFirst();
                        check(o.exposedFaceColumns()>=12,"actual scarp area, not three point labels");
                        var target=model.targets(rx,rz).stream().filter(t->t.id().equals(o.id())).findFirst().orElseThrow();
                        check(target.labels().contains("geolab:truncated_spur")&&target.x()==o.head().x()&&target.z()==o.head().z(),"real inherited rock head is indexed");
                    }
                    var b=c.bounds();for(int z=(int)b.minZ();z<=b.maxZ();z+=12)for(int x=(int)b.minX();x<=b.maxX();x+=12){
                        double original=model.foundation(x,z),inherited=model.inheritedBed(x,z),ice=model.glacialBed(x,z),maximum=0;
                        int ox=Math.floorDiv(x,768),oz=Math.floorDiv(z,768);
                        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if(model.containsSite(ox+dx,oz+dz))for(var p:model.inheritedSpurs(ox+dx,oz+dz).accepted())maximum=Math.max(maximum,p.candidate().removal(x,z));
                        near(original-inherited,maximum,"all neighbor cuts compose once, not additively");
                        var column=new ErosionChronology.Column(original,inherited,ice);near(column.total(),column.historicalExport()+column.iceSupply(),"chronological column closes");
                        check(ice<=inherited+1e-8&&inherited<=original+1e-8,"only erosion across stages");
                        if(maximum>0){changed++;exported+=column.historicalExport();}else{unaffected++;near(original,inherited,"outside all supports keeps macro scaffold");}
                    }
                    System.out.printf("SCIENTIFIC_SPUR seed=%d id=%s final_connected=%s observed=%s%n",seed,c.id(),finalConnection.connected(),observed);
                }
                var material=model.materials(rx,rz);var budget=material.erosion();double historical=0,ice=0,total=0;var columns=new HashSet<Long>();
                for(var cut:model.site(rx,rz).cuts()){
                    int cx=(int)Math.floor(cut.x()),cz=(int)Math.floor(cut.z());
                    for(int z=Math.max(rz*768,cz-16);z<=Math.min((rz+1)*768-1,cz+16);z++)for(int x=Math.max(rx*768,cx-16);x<=Math.min((rx+1)*768-1,cx+16);x++){
                        long key=((long)x<<32)^(z&0xffffffffL);if(!columns.add(key))continue;
                        historical+=model.foundation(x,z)-model.inheritedBed(x,z);ice+=model.inheritedBed(x,z)-model.glacialBed(x,z);total+=model.foundation(x,z)-model.glacialBed(x,z);
                    }
                }
                near(budget.historicalExport(),historical,"independent historical source-column accounting");near(budget.iceSupply(),ice,"independent ice source-column accounting");near(budget.total(),total,"independent total removal");
                check(budget.columns()==columns.size()&&budget.columns()==material.sourceColumns(),"same disjoint owner columns");
                var source=material.ledger().sources().stream().filter(s->s.process().equals("geolab:glacial_excavation")).findFirst().orElseThrow();near(source.solidVolume(),ice,"only ice-stage material can fund moraine consumers");
            }
        }
        System.out.printf("SCIENTIFIC_SPUR_COVERAGE accepted=%d observed=%d final_connected=%d absent_owners=%d changed_columns=%d unchanged_columns=%d historical_sample_volume=%.3f%n",accepted,visible,connectedFinal,empty,changed,unaffected,exported);
        check(accepted>0&&visible>0&&empty>0&&changed>0&&unaffected>0&&exported>0,"real production effects, visible examples and absence");
        check(connectedFinal==accepted,"later rock composition preserves both flank connections");
        System.out.println("SCIENTIFIC_SPUR_TEST_OK checks="+checks);
    }
    private static void near(double a,double b,String message){check(Math.abs(a-b)<=1e-7*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),message);}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
