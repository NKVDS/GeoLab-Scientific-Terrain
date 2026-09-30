package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
import java.util.HashMap;
import java.util.Map;

/** Reconciles material bookkeeping with executable source and deposit geometry. */
public final class ScientificMaterialTest {
    private static int assertions;
    public static void main(String[] args){
        var atlas=new FiveScaleAtlas(19870423,new Grid(-2,-2,5,5,WORLD_CELL));
        int deposits=0,scars=0,erratics=0,tillCovers=0,centerlessCovers=0;
        // The fixed composite region has low sediment suitability, so absence
        // of talus there is legitimate. Also exercise the debris-focused profile
        // rather than weakening environmental eligibility to satisfy a fixture.
        for(String profile:new String[]{"typical_landscape","talus_rock_glacier"}){
        var model=new ScientificTerrainV3(19870423,profile,atlas);
        for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
            var plan=model.materials(rx,rz);var ledger=plan.ledger();
            if(plan.tillFabric()!=null){
                var source=ledger.sources().stream().filter(a->a.id().equals(plan.tillFabric().sourceId())).findFirst().orElseThrow();
                check(source.solidVolume()>0,"till recipe has a real credited source");
            }
            if(Boolean.getBoolean("geolab.materialDiagnostics")){
                var site=model.site(rx,rz);
                System.out.printf("MATERIAL_DIAGNOSTIC owner=%d,%d sediment=%.3f proposals=%d accepted=%d scars=%d%n",rx,rz,
                        site.conditions().sedimentSupply(),site.deposits().size(),plan.deposits().size(),plan.scars().size());
            }
            near(ledger.residual(),0,"solid volume ledger closes");
            Map<String,MaterialLedger.Transfer> transfers=new HashMap<>();
            for(var t:ledger.transfers())transfers.put(t.consumerId(),t);
            for(var d:plan.deposits()){
                var t=transfers.remove(d.id());check(t!=null,"deposit has real source debit");
                if(d.cover()==ScientificTerrainV3.Cover.TILL) {
                    check(plan.tillFabric()!=null&&t.sourceId().equals(plan.tillFabric().sourceId()),"till appearance follows the allocated source, not an unrelated palette");
                }
                near(ScientificTerrainV3.sampledVolume(d),t.bulkVolume(),"actual accepted shape consumes allocated bulk volume");
                check(d.thickness()>0,"positive accepted shape");deposits++;
                double x=d.x(),z=d.z();
                if(d.shape()==ScientificTerrainV3.DepositShape.MORAINE_REMNANT) {
                    var witness=MoraineRemnants.witness(d);
                    check(witness!=null,"accepted retained moraine has a block-scale witness");
                    x=witness.x();z=witness.z();
                }
                if(d.shape()==ScientificTerrainV3.DepositShape.TILL_COVER) {
                    tillCovers++;
                    if(d.addition(x,z)==0)centerlessCovers++;
                    // Patches and inherited channels can leave the center empty.
                    // Use the volume-accounting lattice without filling the gap
                    // or requiring >=1 continuous block from a thin cover.
                    int extent=(int)Math.ceil(Math.hypot(d.length(),d.width()));
                    double best=0;
                    for(int pz=(int)Math.floor(d.z()-extent);pz<=Math.ceil(d.z()+extent);pz++)
                        for(int px=(int)Math.floor(d.x()-extent);px<=Math.ceil(d.x()+extent);px++){
                            double addition=d.addition(px,pz);
                            if(addition>best){best=addition;x=px;z=pz;}
                        }
                    check(best>0,"funded cover has retained material on its volume-accounting lattice: "+d.id());
                }
                double delta=model.dryHeight(x,z)-model.bedrock(x,z);
                check(d.addition(x,z)>0&&delta+1e-7>=d.addition(x,z),"accepted deposit actually changes density host at retained sediment: profile="+profile+" id="+d.id()+" shape="+d.shape()+" x="+x+" z="+z+" addition="+d.addition(x,z)+" host_delta="+delta);
            }
            for(var r:plan.erratics()){
                int ax=(int)Math.floor(r.x()/768),az=(int)Math.floor(r.z()/768);
                for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if(model.containsSite(ax+dx,az+dz))
                    for(var remnant:model.site(ax+dx,az+dz).rocks())if(!remnant.erratic())
                        check(Math.hypot(r.x()-remnant.x(),r.z()-remnant.z())>=Math.hypot(r.length(),r.width())+Math.hypot(remnant.length(),remnant.width())+3,
                                "no cross-owner remnant/erratic stacking");
                var t=transfers.remove(r.id());check(t!=null,"transported boulder has erosion source");
                near(ScientificTerrainV3.sampledVolume(r),t.bulkVolume(),"actual boulder volume");
                near(t.voidFraction(),0,"solid boulder not loose deposit");erratics++;
            }
            for(var fill:plan.fills()){
                var t=transfers.remove(fill.body().id());check(t!=null,"fill has actual source debit");
                near(fill.body().volume(),t.bulkVolume(),"fill lattice volume consumes allocated bulk");
                near(ScientificTerrainV3.sampledVolume(fill.source()),t.solidVolume(),"fill removal equals solid debit");
                near(t.voidFraction(),AccommodationFill.POROSITY,"fill keeps its own medium parameter");
            }
            for(var scar:plan.scars()){
                var source=ledger.sources().stream().filter(s->s.id().equals(scar.id())||s.components().containsKey(scar.id())).findFirst().orElseThrow();
                near(ScientificTerrainV3.sampledVolume(scar.excavation()),source.components().getOrDefault(scar.id(),source.solidVolume()),"scar actually removes credited source component");
                var d=scar.excavation();
                double removed=model.glacialBed(d.x(),d.z())-model.bedrock(d.x(),d.z());
                check(removed+1e-7>=d.thickness(),"source scar consumed by actual bedrock");scars++;
            }
            check(transfers.values().stream().allMatch(t->t.bulkVolume()==0),"no positive debit for absent geometry");
            check(ledger.consumed()<=ledger.credited()+1e-7,"no material creation");
        }
        }
        System.out.printf("SCIENTIFIC_MATERIAL_COVERAGE deposits=%d scars=%d erratics=%d%n",deposits,scars,erratics);
        check(deposits>0&&scars>0&&erratics>0,"material balance must exercise all source families");
        check(tillCovers>0&&centerlessCovers>0,"exercise funded covers with genuinely empty centers");
        System.out.printf("SCIENTIFIC_MATERIAL_COVER_WITNESSES covers=%d centerless=%d%n",tillCovers,centerlessCovers);
        System.out.printf("SCIENTIFIC_MATERIAL_TEST_OK assertions=%d deposits=%d scars=%d erratics=%d%n",assertions,deposits,scars,erratics);
    }
    private static void near(double a,double b,String m){check(Math.abs(a-b)<1e-7*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),m+" "+a+" != "+b);}
    private static void check(boolean v,String m){assertions++;if(!v)throw new AssertionError(m);}
}
