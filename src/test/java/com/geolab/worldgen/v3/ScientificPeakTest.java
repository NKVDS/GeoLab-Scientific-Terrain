package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

public final class ScientificPeakTest {
    public static void main(String[] args){
        long start=System.nanoTime();var atlas=new FiveScaleAtlas(19870423,new Grid(-2,-2,5,5,WORLD_CELL));
        var model=new ScientificTerrainV3(19870423,"horn_peak",atlas);
        var control=new ScientificTerrainV3(19870423,"typical_landscape",atlas);
        int horns=0,asymmetric=0,toothed=0,cuts=0,controlCuts=0;
        for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
            var plan=model.peaks(rx,rz);cuts+=plan.recipe().cuts().size();
            var controlPlan=control.peaks(rx,rz);controlCuts+=controlPlan.recipe().cuts().size();
            check(plan.support().equals(controlPlan.support()),"same seed/profile pair inherits the same physical crown host");
            check(model.site(rx,rz).conditions().equals(control.site(rx,rz).conditions()),"profile does not rewrite climate/geology facts");
            check(plan.causal().events().stream().allMatch(e->e.event().parameters().get("selection_weight")==.75),"horn profile actually wires its declared event weight");
            check(controlPlan.causal().events().stream().allMatch(e->e.event().parameters().get("selection_weight")==.4),"control actually wires its lower event weight");
            check(plan.recipe().cuts().containsAll(controlPlan.recipe().cuts()),"higher weight cannot remove an accepted same-host cut");
            check(plan.causal().events().stream().allMatch(e->e.event().specId().equals("geolab:peak_flank_erosion")||e.event().specId().equals("geolab:peak_crown_notching")),"production consumes typed crown parent and child");
            var m=model.observePeak(rx,rz);if(m.horn())horns++;if(m.asymmetric())asymmetric++;if(m.toothed())toothed++;
            check(m==model.observePeak(rx,rz),"bounded immutable final observation cache");
            System.out.printf("PEAK_OBSERVATION owner=%d,%d proposed_cuts=%d closed=%s horn=%s asymmetric=%s toothed=%s faces=%d radius=%.1f..%.1f teeth=%d%n",rx,rz,plan.recipe().cuts().size(),m.closed(),m.horn(),m.asymmetric(),m.toothed(),m.effectiveFaces(),m.minRadius(),m.maxRadius(),m.teeth().size());
            var labels=model.targets(rx,rz).stream().filter(t->t.id().endsWith("/peak")).flatMap(t->t.labels().stream()).toList();
            check(labels.contains("geolab:horn")==m.horn(),"index reflects measured horn, not cirque count");
            check(labels.contains("geolab:asymmetric_horn")==m.asymmetric(),"asymmetric index agrees with final shape");
            check(labels.contains("geolab:toothed_summit")==m.toothed(),"toothed index agrees with final shape");
            for(int dz=-80;dz<=80;dz+=8)for(int dx=-80;dx<=80;dx+=8){
                double x=plan.support().summit().x()+dx,z=plan.support().summit().z()+dz;
                double before=model.glacialBedBeforePeaks(x,z),after=model.glacialBedBeforeRidges(x,z);
                check(after<=before+1e-8&&Double.isFinite(after),"summit geometry cannot add rock");
                if(Math.abs(dx)==80&&Math.abs(dz)==80)check(Math.abs(after-before)<1e-8,"outer crown corner remains raw host");
            }
        }
        for(int boundary:new int[]{-768,0,768})for(int z=-768;z<=768;z+=32)
            check(Math.abs(model.glacialBedBeforeRidges(boundary-.001,z)-model.glacialBedBeforeRidges(boundary+.001,z))<.05,"crown field cannot introduce owner seams");
        System.out.printf("SCIENTIFIC_PEAK_COVERAGE cuts=%d control_cuts=%d horns=%d asymmetric=%d toothed=%d elapsed_ms=%.1f%n",cuts,controlCuts,horns,asymmetric,toothed,(System.nanoTime()-start)/1e6);
        // Raising a probability need not add an outcome in these same nine
        // owners. Wiring, physical-host invariance and per-object monotonicity
        // are checked above; PeakCrownTest crosses each actual random threshold.
        check(cuts>0&&horns>0&&asymmetric>0&&toothed>0,"new peak variants must actually exist in final terrain");
        System.out.println("SCIENTIFIC_PEAK_TEST_OK");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
