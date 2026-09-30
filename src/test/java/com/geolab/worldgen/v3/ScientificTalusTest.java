package com.geolab.worldgen.v3;

import java.util.*;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

public final class ScientificTalusTest {
    public static void main(String[] args){
        var model=new ScientificTerrainV3(19870423,"talus_rock_glacier",new FiveScaleAtlas(19870423,new Grid(-4,-4,9,9,WORLD_CELL)));
        int cones=0,aprons=0,plans=0;long start=System.nanoTime();
        var coneDimensions=new HashSet<TalusFootprint.Dimensions>();
        for(int z=-3;z<=3;z++)for(int x=-3;x<=3;x++){
            var materials=model.materials(x,z);
            for(var p:materials.talus()){
                plans++;var o=TalusAccumulation.observe(p,model::glacialBed,model::bedrock,model::dryHeight);
                var labels=model.targets(x,z).stream().filter(t->t.id().equals(p.id())).flatMap(t->t.labels().stream()).toList();
                String label=p.kind()==TalusAccumulation.Kind.CONE?"geolab:debris_cone":"geolab:scree_apron";
                check(labels.contains(label)==o.visible(),"recipe/observed variant disagreement");
                if(o.visible()){if(p.kind()==TalusAccumulation.Kind.CONE)cones++;else aprons++;}
                var source=materials.ledger().sources().stream().filter(s->s.id().equals(p.id()+"/source")).findFirst().orElseThrow();
                check(source.components().size()==p.feeders().size(),"all source components recorded");
                check(Math.abs(source.solidVolume()-p.solid())<1e-6,"aggregate supply reconciles");
                check(Math.abs(materials.ledger().residual())<1e-6,"material ledger closed");
                for(var feeder:p.feeders())for(var point:feeder.route()){
                    check(Math.abs(point.height()-model.glacialBed(point.x(),point.z()))<1e-8,"route follows measured host");
                    for(var deposit:materials.deposits())if(!deposit.id().equals(p.body().id()))
                        check(deposit.addition(point.x(),point.z())<=0,"route cannot pass through another accepted deposit");
                }
                var b=p.body();int bx=(int)Math.round(b.x()),bz=(int)Math.round(b.z());
                if(p.kind()==TalusAccumulation.Kind.CONE){
                    var rock=p.feeders().getFirst().source();double ux=Math.cos(b.axis()),uz=Math.sin(b.axis());
                    double sx=(model.glacialBed(rock.x()+4,rock.z())-model.glacialBed(rock.x()-4,rock.z()))/8;
                    double sz=(model.glacialBed(rock.x(),rock.z()+4)-model.glacialBed(rock.x(),rock.z()-4))/8;
                    double tx=(model.glacialBed(b.x()+4,b.z())-model.glacialBed(b.x()-4,b.z()))/8;
                    double tz=(model.glacialBed(b.x(),b.z()+4)-model.glacialBed(b.x(),b.z()-4))/8;
                    var expected=TalusFootprint.cone(rock,Math.hypot(b.x()-rock.x(),b.z()-rock.z()),Math.hypot(sx,sz),Math.max(0,-tx*ux-tz*uz));
                    check(Math.abs(expected.length()-b.length())<1e-7&&Math.abs(expected.width()-b.width())<1e-7,"production cone inherits measured source/host footprint");
                    coneDimensions.add(new TalusFootprint.Dimensions(b.length(),b.width()));
                }
                check(model.materialLayers(bx,bz).stream().anyMatch(l->l.sourceId().equals(b.id())),"talus reaches material volume layers");
                System.out.printf(Locale.ROOT,"TALUS_SAMPLE owner=%d,%d kind=%s sources=%d source=%.1f,%.1f body=%.1f,%.1f solid=%.1f bulk=%.1f observation=%s%n",x,z,p.kind(),p.feeders().size(),p.feeders().getFirst().source().x(),p.feeders().getFirst().source().z(),b.x(),b.z(),p.solid(),p.bulk(),o);
            }
        }
        System.out.printf("TALUS_COVERAGE plans=%d cones=%d aprons=%d elapsed_ms=%.1f%n",plans,cones,aprons,(System.nanoTime()-start)/1e6);
        check(cones>0&&aprons>0,"both actual accumulation modes must exist");
        check(coneDimensions.size()>1,"accepted production cones cannot all keep universal dimensions");
        System.out.println("SCIENTIFIC_TALUS_TEST_OK distinct_cone_footprints="+coneDimensions.size());
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
}
