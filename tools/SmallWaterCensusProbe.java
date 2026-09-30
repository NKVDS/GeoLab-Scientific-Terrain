import com.geolab.worldgen.v3.*;

/** Finds genuine bounded full-census candidates; model evidence only, no world
 * edits and no claim that their actual water blocks have already been audited. */
public final class SmallWaterCensusProbe {
    public static void main(String[] args){
        long seed=args.length==0?19870423L:Long.parseLong(args[0]);
        String profile=args.length>1?args[1]:"cirque_lake";
        var model=new ScientificTerrainV3(seed,profile);int found=0,owners=0;
        outer:for(int rz=-3;rz<=3;rz++)for(int rx=-3;rx<=3;rx++){
            owners++;
            for(var lake:model.lakes(rx,rz)){
                int size=lake.waterCells().size();
                if(lake.hasBlockWater()&&size>=8&&size<32){
                    System.out.printf("MODEL_SMALL_WATER_CANDIDATE seed=%d profile=%s owner=%d,%d id=%s water_cells=%d anchor=%s full_production_atlas=true blocks_tested=false%n",seed,profile,rx,rz,lake.id(),size,lake.waterAnchor());
                    if(++found==3)break outer;
                }
            }
            if(owners%7==0)System.out.printf("SMALL_WATER_SCAN_PROGRESS profile=%s owners=%d candidates=%d%n",profile,owners,found);
        }
        System.out.printf("SMALL_WATER_CENSUS_PROBE_DONE owners=%d candidates=%d candidate_domain=-3..3%n",owners,found);
        if(found==0)throw new IllegalStateException("No small-water fixture in this bounded domain; do not manufacture one");
    }
}
