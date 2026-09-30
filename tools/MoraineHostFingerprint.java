import com.geolab.worldgen.v3.*;
import java.security.MessageDigest;
import java.nio.ByteBuffer;
import java.util.HexFormat;
/** Stable ordered macro/eroded-host witness; intentionally excludes deposition. */
public final class MoraineHostFingerprint {
    public static void main(String[] args)throws Exception{
        var hash=MessageDigest.getInstance("SHA-256");int samples=0;
        for(long seed:new long[]{19870423L,6260681785106862296L,831L}){
            var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new FiveScaleAtlas.Grid(-2,-2,5,5,FiveScaleAtlas.WORLD_CELL)));
            for(int z=-720;z<=720;z+=120)for(int x=-720;x<=720;x+=120){
                hash.update(ByteBuffer.allocate(16).putDouble(model.foundation(x,z)).putDouble(model.glacialBed(x,z)).array());samples++;
            }
        }
        System.out.println("MORAINE_HOST_FINGERPRINT samples="+samples+" sha256="+HexFormat.of().formatHex(hash.digest()));
    }
}
