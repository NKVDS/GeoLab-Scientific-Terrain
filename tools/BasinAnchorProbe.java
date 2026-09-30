import com.geolab.worldgen.v3.*;

/** Isolate the first ordinary-lake counterexample used by runtime audit. */
class BasinAnchorProbe {
    public static void main(String[] args){
        var model=new ScientificTerrainV3(19870423,"cirque_lake");
        for(var lake:model.lakes(-3,-3))if(lake.hasBlockWater()&&!lake.morphology().overdeepened()){
            var p=lake.waterAnchor();var s=model.sample(p.x(),p.z());int top=(int)Math.floor(s.surface());
            System.out.printf("ANCHOR lake=%s x=%d z=%d surface=%.12f top=%d water=%.4f passages=%s layers=%s%n",lake.id(),p.x(),p.z(),s.surface(),top,s.waterLevel(),s.passages(),s.materials());
        }
    }
}
