import com.geolab.worldgen.v3.*;
import java.nio.file.*;
import java.util.*;

/** Read-only export using APIs shared by the played and candidate JARs. */
class LandscapeFeedbackBaseline {
    public static void main(String[] args)throws Exception{
        if(args.length!=2)throw new IllegalArgumentException("seed output.csv");
        long seed=Long.parseLong(args[0]);
        var model=new ScientificTerrainV3(seed,"typical_landscape");
        var lakes=new ArrayList<ScientificTerrainV3.Lake>();
        for(int z=-1;z<=1&&lakes.size()<3;z++)for(int x=-1;x<=1&&lakes.size()<3;x++)
            for(var lake:model.lakes(x,z))if(lakes.size()<3&&lake.wetCells()>20)lakes.add(lake);
        if(lakes.size()!=3)throw new IllegalStateException("Need three wet basins for comparison");
        try(var out=Files.newBufferedWriter(Path.of(args[1]))){
            out.write("sample,x,z,foundation,bedrock,height,water,cover\n");
            for(int i=0;i<lakes.size();i++){
                var lake=lakes.get(i);int cx=(int)Math.round(lake.x()),cz=(int)Math.round(lake.z());
                System.out.printf(Locale.ROOT,"BASELINE sample=%d id=%s center=%d,%d spill=%.3f wet_cells=%d%n",i,lake.id(),cx,cz,lake.spill(),lake.wetCells());
                for(int z=cz-96;z<=cz+96;z+=3)for(int x=cx-96;x<=cx+96;x+=3){
                    var s=model.sample(x,z);
                    out.write(String.format(Locale.ROOT,"%d,%d,%d,%.6f,%.6f,%.6f,%.6f,%s%n",i,x,z,model.foundation(x,z),model.bedrock(x,z),s.surface(),s.waterLevel(),s.cover()));
                }
            }
        }
        System.out.println("BASELINE_EXPORTED seed="+seed+" samples=3 file="+args[1]+" NOT_CLIENT_SCREENSHOT");
    }
}
