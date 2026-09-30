import com.geolab.worldgen.v3.*;
/** Read-only deterministic model evidence for the packaged peak audit failure. */
public final class PeakBlockMismatchProbe {
    public static void main(String[] args){
        long seed=19870423L;var model=new ScientificTerrainV3(seed,"horn_peak");
        System.out.println("PEAK_BLOCK_PROBE full_production_atlas=true");
        for(int z=-1328;z<=-1326;z++)for(int x=-621;x<=-619;x++){
            var sample=model.sample(x,z);
            System.out.printf("PEAK_BLOCK_POINT x=%d z=%d foundation=%.12f inherited=%.12f ice=%.12f final=%.12f sample=%s%n",x,z,model.foundation(x,z),model.inheritedBed(x,z),model.glacialBed(x,z),model.dryHeight(x,z),sample);
        }
    }
}
