import com.geolab.worldgen.v3.*;

/** Read-only census of the exact runtime audit sample footprint. */
class OverdeepeningAuditProbe {
    public static void main(String[] args){
        var model=new ScientificTerrainV3(19870423,"cirque_lake");
        for(int rz=-3;rz<=-1;rz++)for(int rx=-3;rx<=3;rx++)for(var basin:model.overdeepenings(rx,rz).basins()){
            var s=basin.shape();var lake=model.lakes(rx,rz).stream().filter(l->l.id().equals(s.parent().id())).findFirst().orElseThrow();
            if(!lake.hasBlockWater()||!lake.morphology().overdeepened())continue;
            int samples=0,low=0,coveredLow=0;double relief=0;
            for(var p:basin.candidate().columns()){
                if(Math.floorMod(p.x(),4)!=0||Math.floorMod(p.z(),4)!=0||s.removal(p.x(),p.z(),p.host())<2)continue;
                int top=(int)Math.floor(model.dryHeight(p.x(),p.z())),rock=(int)Math.floor(model.bedrock(p.x(),p.z()));
                samples++;relief=Math.max(relief,p.host()-top);
                if(rock<=s.outlet().h1()-2){if(top==rock)low++;else coveredLow++;}
            }
            System.out.printf("AUDIT_CENSUS owner=%d,%d kind=%s samples=%d exposed_low=%d covered_low=%d relief=%.3f id=%s%n",rx,rz,s.kind(),samples,low,coveredLow,relief,s.id());
        }
    }
}
