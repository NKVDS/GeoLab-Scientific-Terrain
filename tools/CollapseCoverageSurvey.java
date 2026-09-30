import com.geolab.worldgen.v3.*;
import java.util.*;

/** Bounded multi-seed production-Atlas survey; not actual blocks or a release gate. */
class CollapseCoverageSurvey {
    public static void main(String[] args) {
        if(args.length<1)throw new IllegalArgumentException("Usage: seed [seed ...]");
        for(String input:args)for(String profile:List.of("horn_peak","talus_rock_glacier")){
            long seed=Long.parseLong(input),start=System.nanoTime();
            var model=new ScientificTerrainV3(seed,profile);
            int owners=0,pairs=0,visible=0,occluded=0;Set<Integer> counts=new TreeSet<>();
            for(int rz=-4;rz<=4&&visible<3;rz++)for(int rx=-4;rx<=4&&visible<3;rx++){
                owners++;
                for(var c:model.materials(rx,rz).collapses()){
                    pairs++;
                    var o=ShoulderCollapse.observe(c,model::glacialBed,model::bedrock,model::dryHeight);
                    counts.add(c.blocks().size());
                    var targets=model.targets(rx,rz);
                    boolean shoulder=targets.stream().anyMatch(t->t.id().equals(c.id()+"/shoulder")&&t.labels().contains("geolab:collapsed_shoulder"));
                    boolean blocks=targets.stream().anyMatch(t->t.id().equals(c.id()+"/blockfall")&&t.labels().contains("geolab:blockfall"));
                    if(shoulder!=o.shoulder()||blocks!=o.blockfall())throw new AssertionError("Observed geometry and target disagree: "+c.id());
                    if(o.shoulder()&&o.blockfall())visible++;else occluded++;
                    System.out.printf(Locale.ROOT,"SURVEY_PAIR seed=%d profile=%s owner=%d,%d fragments=%d source=%.1f,%.1f target=%.1f,%.1f shoulder=%s blockfall=%s solid=%.3f%n",
                            seed,profile,rx,rz,c.blocks().size(),c.source().x(),c.source().z(),o.x(),o.z(),o.shoulder(),o.blockfall(),c.solidVolume());
                }
            }
            System.out.printf(Locale.ROOT,"COLLAPSE_SURVEY seed=%d profile=%s owners=%d pairs=%d visible=%d occluded=%d fragment_counts=%s elapsed_ms=%.1f bounded=true actual_blocks=false%n",
                    seed,profile,owners,pairs,visible,occluded,counts,(System.nanoTime()-start)/1e6);
            // Zero is an honest bounded absence, not a license to synthesize a positive.
        }
    }
}
