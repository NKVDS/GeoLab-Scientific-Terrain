package com.geolab.worldgen.v3;

import java.util.EnumSet;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
import static com.geolab.worldgen.v3.HierarchicalDrainage.*;

public final class ScientificOverdeepeningTest {
    public static void main(String[] args){
        var model=new ScientificTerrainV3(19870423,"cirque_lake",new FiveScaleAtlas(19870423,new Grid(-4,-4,9,9,WORLD_CELL)));
        var visibleKinds=EnumSet.noneOf(Overdeepening.Kind.class);int plans=0,visible=0,ordinary=0,slots=0,measuredColumns=0;
        boolean retainedAdverseWitness=false;
        var owners=new java.util.ArrayList<Tile>();
        for(int z=-2;z<=2;z++)for(int x=-2;x<=2;x++)owners.add(new Tile(x,z));
        // Fixed extended-domain audit found two genuine elongated S20s beyond
        // the original window. Keep all original owners and strict labels; do
        // not deepen the old near-miss (15 low columns) to make it pass.
        owners.add(new Tile(-1,-3));owners.add(new Tile(1,-3));
        for(var owner:owners){int x=owner.x(),z=owner.z();
            var plan=model.overdeepenings(x,z);var targets=model.targets(x,z);
            for(var slot:model.site(x,z).slots())if(plan.basins().stream().anyMatch(b->b.shape().parent().id().equals(slot.parent().id())))
                check(targets.stream().noneMatch(t->t.id().equals(slot.id())),"superseded slot cannot borrow broad basin's depth");
            slots+=targets.stream().filter(t->t.labels().contains("geolab:deep_slot")).count();
            for(var b:plan.basins()){
                plans++;double actualVolume=0;int actualLow=0;
                var s=b.shape();
                if(s.id().equals("geolab:site/-2/0/cut/1/overdeepening")){
                    retainedAdverseWitness=true;
                    check(b.removedVolume()>0,"adverse-interface abrasion is retained, not erased to pass visual test");
                    double p=b.removal(-1548,165),q=b.removal(-1548,166);
                    check(Math.abs(p-q)<=1.25000001,"fixed former 4-block cliff respects spatial withdrawal");
                }
                for(var p:b.candidate().columns()){
                    double before=model.glacialBedBeforeSlots(p.x(),p.z());
                    double removal=b.removal(p.x(),p.z());if(removal<=0)continue;
                    check(removal<=s.removal(p.x(),p.z(),before)+1e-7,"actual excavation never exceeds inherited proposal");
                    check(Math.abs(removal-b.removal(p.x()+1,p.z()))<=1.25000001,"final field x slope bound");
                    check(Math.abs(removal-b.removal(p.x(),p.z()+1))<=1.25000001,"final field z slope bound");
                    double after=model.glacialBed(p.x(),p.z());
                    check(Math.abs((before-after)-removal)<1e-7,"final glacial bed exactly owns one broad excavation, no second slot");
                    check(after<=before&&after>=-48,"bounded erosion only");
                    actualVolume+=before-after;measuredColumns++;
                    if(before-after>=2&&after<=s.outlet().h1()-2)actualLow++;
                }
                check(Math.abs(actualVolume-b.removedVolume())<1e-6,"actual full-column volume equals event debit");
                check(actualLow==b.belowReferenceColumns(),"actual low footprint equals inherited plan");
                var lake=model.lakes(x,z).stream().filter(l->l.id().equals(s.parent().id())).findFirst().orElseThrow();
                if(lake.hasBlockWater()&&lake.morphology().overdeepened()){
                    visible++;visibleKinds.add(s.kind());
                    check(targets.stream().anyMatch(t->t.id().equals(lake.id()+"/basin")&&t.labels().contains("geolab:overdeepened_basin")),"visible broad structure in nearest catalog");
                    System.out.printf("OVERDEEPENING_SAMPLE owner=%d,%d kind=%s id=%s volume=%.2f low=%d coherent=%d core=%d spill=%.2f reference=%.2f%n",x,z,s.kind(),s.id(),actualVolume,actualLow, lake.morphology().coherentExcavatedColumns(),lake.morphology().broadCoreColumns(),lake.spill(),s.outlet().h1());
                }
            }
            for(var lake:model.lakes(x,z))if(lake.hasBlockWater()&&!lake.morphology().overdeepened())ordinary++;
        }
        System.out.printf("SCIENTIFIC_OVERDEEPENING_COVERAGE plans=%d visible=%d kinds=%s ordinary_lakes=%d narrow_slots=%d measured_columns=%d owners=%d%n",plans,visible,visibleKinds,ordinary,slots,measuredColumns,owners.size());
        check(visibleKinds.size()==3&&ordinary>0&&slots>0,"all three S20 shapes plus ordinary lake and genuine narrow-slot counterexamples");
        check(retainedAdverseWitness,"fixed problematic basin cannot silently disappear");
        System.out.println("SCIENTIFIC_OVERDEEPENING_TEST_OK");
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
}
