package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

public final class ScientificRidgeTest {
    private static int assertions;
    public static void main(String[] args){
        long start=System.nanoTime();var model=new ScientificTerrainV3(19870423,"ridge_labyrinth",new FiveScaleAtlas(19870423,new Grid(-2,-2,5,5,WORLD_CELL)));
        var control=new ScientificTerrainV3(19870423,"typical_landscape",model.atlas());
        int arms=0,narrow=0,cols=0,breaches=0,junctions=0,controlArms=0,erodedColumns=0;
        for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
            var plan=model.ridges(rx,rz);arms+=plan.arms().size();
            var baseline=control.ridges(rx,rz);controlArms+=baseline.arms().size();
            check(plan.arms().size()>=baseline.arms().size(),"ridge profile weights select eligible supports rather than inventing a separate climate");
            check(plan.causal().events().stream().allMatch(e->e.event().specId().equals("geolab:residual_ridge_erosion")||e.event().specId().equals("geolab:ridge_notch_erosion")),"production uses typed parent/child ridge events");
            for(var arm:plan.arms()){
                var observed=ResidualRidgeNetwork.measure(arm,model::dryHeight);
                check(arm.crest().points().getFirst().equals(plan.junction()),"all accepted arms share an exact physical junction");
                check(!arm.crest().left().id().equals(arm.crest().right().id()),"two distinct opposing cirque parents");
                var bounds=arm.crest().bounds();
                check(bounds.minX()>=(rx-1)*768&&bounds.maxX()<=(rx+2)*768&&bounds.minZ()>=(rz-1)*768&&bounds.maxZ()<=(rz+2)*768,"spatial index neighboring-owner support bound remains valid");
                for(double along=24;along<arm.crest().length()-24;along+=12){
                    var p=arm.crest().at(along);
                    for(int offset:new int[]{-24,0,24}){
                        int x=(int)Math.round(p.x()+p.tz()*offset),z=(int)Math.round(p.z()-p.tx()*offset);
                        double before=model.glacialBedBeforeRidges(x,z),after=model.glacialBedBeforeSlots(x,z);
                        check(after<=before+1e-8,"composed ridge field cannot add a wall or lift an outlet");
                        if(before-after>=1)erodedColumns++;
                        check(after==model.glacialBedBeforeSlots(x,z),"repeat sampling independent of cache order");
                    }
                }
                var targets=model.targets(rx,rz);
                check(targets.stream().anyMatch(t->t.id().equals(arm.crest().id()+"/arete"))==(observed.narrow().size()>=6),"arete index requires a measured continuous run");
                check(targets.stream().anyMatch(t->t.id().equals(arm.crest().id()+"/cols"))==(observed.cols().size()>=2),"one surviving col cannot be called a saddle chain");
                check(targets.stream().anyMatch(t->t.id().equals(arm.crest().id()+"/breach"))==!observed.breaches().isEmpty(),"breach index uses actual depression");
                if(!observed.narrow().isEmpty()){
                    var section=observed.narrow().getFirst();check(section.leftDrop()>=12&&section.rightDrop()>=12&&section.width()<=18,"two-sided relief and narrow summit width");
                    for(int i=1;i<observed.narrow().size();i++)check(Math.abs(observed.narrow().get(i).along()-observed.narrow().get(i-1).along()-6)<1e-8,"no adding disconnected fragments to meet arete length");
                }
                System.out.printf("RIDGE_OBSERVATION owner=%d,%d arm=%s sections=%d cols=%d breaches=%d connected=%s%n",rx,rz,arm.crest().id(),observed.narrow().size(),observed.cols().size(),observed.breaches().size(),observed.connected());
            }
            for(var t:model.targets(rx,rz)){
                if(t.labels().contains("geolab:narrow_arete"))narrow++;
                if(t.labels().contains("geolab:saddle_chain"))cols++;
                if(t.labels().contains("geolab:breached_crest"))breaches++;
                if(t.labels().contains("geolab:branching_crest"))junctions++;
            }
        }
        for(int boundary:new int[]{-768,0,768})for(int z=-768;z<=768;z+=32)
            check(Math.abs(model.glacialBedBeforeSlots(boundary-.001,z)-model.glacialBedBeforeSlots(boundary+.001,z))<.05,"ridge field remains continuous across owner boundaries");
        check(arms>controlArms&&erodedColumns>0,"profile differentiation and actual erosion both measurable");
        System.out.printf("SCIENTIFIC_RIDGE_COVERAGE arms=%d control_arms=%d narrow=%d cols=%d breaches=%d junctions=%d eroded_columns=%d elapsed_ms=%.1f%n",arms,controlArms,narrow,cols,breaches,junctions,erodedColumns,(System.nanoTime()-start)/1e6);
        check(narrow>0&&cols>0&&breaches>0&&junctions>0,"Every requested ridge family must have actual geometry");
        System.out.println("SCIENTIFIC_RIDGE_TEST_OK assertions="+assertions);
    }
    private static void check(boolean ok,String why){assertions++;if(!ok)throw new AssertionError(why);}
}
