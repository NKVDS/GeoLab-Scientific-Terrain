package com.geolab.worldgen.v3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

/** Fixed production domain, final columns and real published anchors, not mock labels. */
public final class ScientificMoraineObservationTest {
    private static int checks;
    public static void main(String[] args){
        int surveyed=0,visible=0,invisible=0,checkedErratics=0,checkedGenericDebris=0;Map<String,Integer> labels=new HashMap<>();
        for(long seed:new long[]{19870423L,6260681785106862296L,831L}){
            var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new Grid(-2,-2,5,5,WORLD_CELL)));
            for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
                var compiled=model.observeMoraines(rx,rz);var observed=compiled.stream().map(MoraineObservation.Compiled::observation).toList();
                check(compiled==model.observeMoraines(rx,rz),"immutable bounded owner cache reuses result");
                var bodies=new HashMap<String,Deposit>();for(var d:model.materials(rx,rz).deposits())bodies.put(d.id(),d);
                var targets=model.targets(rx,rz);var seen=new HashSet<String>();
                for(var t:targets)if(t.labels().contains("geolab:erratic")||t.labels().equals(java.util.Set.of("geolab:debris"))){
                    if(t.labels().contains("geolab:erratic"))checkedErratics++;else checkedGenericDebris++;
                    var expected=t.labels().contains("geolab:erratic")?Cover.ERRATIC:bodies.get(t.id()).cover();
                    var actual=model.sample((int)t.x(),(int)t.z());
                    check(t.x()==Math.rint(t.x())&&t.z()==Math.rint(t.z()),"material targets use surveyed integer columns");
                    check(MaterialExposure.ownsTop(actual,t.id(),expected),"published debris/erratic retains owned dry uncut top layer");
                }
                for(var t:targets)if(t.labels().contains("geolab:moraine")){
                    check(t.x()==Math.rint(t.x())&&t.z()==Math.rint(t.z()),"generic and specialized anchors use the exact surveyed integer column");
                    var s=model.moraineSurface((int)Math.floor(t.x()),(int)Math.floor(t.z()));
                    check(t.id().equals(s.sourceId())&&!s.submerged()&&s.thickness()>=1,"command-floor column retains its actual parent material");
                }
                for(var c:compiled){
                    surveyed++;var o=c.observation();
                    check(seen.add(o.id())&&bodies.containsKey(o.id()),"one observation per actual funded body");
                    check(c.causal().totalWork()==640&&o.samples()<=MoraineObservation.MAX_SAMPLES,"bounded atomic evidence");
                    check(c.causal().events().stream().allMatch(e->e.outcome() instanceof CausalGraph.Accepted a&&a.effects().isEmpty()),"read-only atom");
                    check(o.status()!=MoraineObservation.Status.BUDGET_EXHAUSTED,"normal fixed production domain fits survey budget");
                    var target=targets.stream().filter(t->t.id().equals(o.id())).findFirst();
                    if(!o.visible()){
                        invisible++;check(o.labels().isEmpty(),"no specialized label from invisible proposal");
                        if(target.isPresent())check(target.orElseThrow().labels().stream().noneMatch(ScientificMoraineObservationTest::specialized),"generic fallback cannot inherit unverified labels");
                        continue;
                    }
                    visible++;check(o.visibleSections()>=3&&target.isPresent(),"visible observation indexed once");
                    var t=target.orElseThrow();var actual=model.sample(o.x(),o.z());int top=(int)Math.floor(actual.surface());
                    check(!actual.wet()&&!actual.materials().isEmpty(),"anchor is not underwater or empty");
                    var layer=actual.materials().getLast();
                    check(layer.sourceId().equals(o.id())&&layer.cover()==Cover.TILL&&layer.maxY()==top,"anchor is final solid till of this parent");
                    check(actual.passages().stream().noneMatch(p->p.minY()<=top&&p.maxY()>=top),"anchor not removed by a passage");
                    check(t.x()==o.x()&&t.z()==o.z()&&t.labels().containsAll(o.labels()),"published target uses measured anchor and tags");
                    check(bodies.get(o.id()).addition(t.x(),t.z())>0,"target inside actual deposit, not gap");
                    for(String label:t.labels())if(specialized(label))labels.merge(label,1,Integer::sum);
                    if(t.labels().contains("geolab:moraine_sequence"))check(observed.stream().anyMatch(b->b.visible()&&b.kind()==MoraineHistory.Kind.MARGIN_RIDGE
                            &&b.historyId().equals(o.historyId())&&b.stage()!=o.stage()&&Math.hypot(b.x()-o.x(),b.z()-o.z())>=8),"sequence has another distinct visible stage in SAME history");
                }
                System.out.printf("MORAINE_OBSERVATION_OWNER seed=%d owner=%d,%d surveyed=%d visible=%d labels=%s%n",seed,rx,rz,surveyed,visible,labels);
            }
        }
        System.out.printf("SCIENTIFIC_MORAINE_OBSERVATION_COVERAGE surveyed=%d visible=%d invisible=%d labels=%s%n",surveyed,visible,invisible,labels);
        for(String label:new String[]{"geolab:lateral_moraine","geolab:ice_margin_moraine","geolab:breached_moraine","geolab:moraine_sequence"})check(labels.getOrDefault(label,0)>0,"real production reachability: "+label);
        check(invisible>0,"production includes nonvisible counterexample");
        check(checkedErratics>0&&checkedGenericDebris>0,"material witness assertions cover both actual production families");
        System.out.printf("MATERIAL_EXPOSURE_PRODUCTION_COVERAGE erratics=%d generic_debris=%d%n",checkedErratics,checkedGenericDebris);
        System.out.println("SCIENTIFIC_MORAINE_OBSERVATION_TEST_OK checks="+checks);
    }
    private static boolean specialized(String s){return s.equals("geolab:lateral_moraine")||s.equals("geolab:ice_margin_moraine")||s.equals("geolab:breached_moraine")||s.equals("geolab:moraine_sequence");}
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
}
