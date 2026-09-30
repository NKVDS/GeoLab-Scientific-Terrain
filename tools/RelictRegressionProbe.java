import com.geolab.worldgen.v3.*;
import java.util.*;

/** Read-only before/after diagnostic. Run separately against archived and current classes. */
class RelictRegressionProbe {
    public static void main(String[] args)throws Exception{
        var model=new ScientificTerrainV3(19870423,"talus_rock_glacier",new FiveScaleAtlas(19870423,new FiveScaleAtlas.Grid(-4,-4,9,9,FiveScaleAtlas.WORLD_CELL)));
        var site=model.site(3,1);var p=model.materials(3,1);
        System.out.println("RELCTS="+p.relicts().size()+" events="+p.relictEvents());
        for(var d:p.deposits())System.out.printf("DEPOSIT %s %.3f %.3f %.4f%n",d.id(),d.x(),d.z(),d.thickness());
        for(var f:p.fills())System.out.println("FILL "+f.body());
        var deposits=p.deposits().stream().filter(d->!d.id().contains("relict")).toList();
        var scars=p.scars().stream().filter(s->!s.id().contains("relict")).toList();
        var method=ScientificTerrainV3.class.getDeclaredMethod("relictCandidate",ScientificTerrainV3.Site.class,String.class,List.class,List.class,List.class,List.class);method.setAccessible(true);
        var c=(RelictTongue.Candidate)method.invoke(model,site,"geolab:site/3/1/relict_tongue",deposits,p.erratics(),scars,p.fills());
        System.out.println("CANDIDATE="+c);
        if(c!=null)System.out.println("COMPILE="+RelictTongue.compile(19870423,c));
        for(int z=992;z<=1080;z+=8)System.out.printf("OLD_ROUTE x=%d z=%d glacial=%.6f before=%.6f%n",2384,z,model.glacialBed(2384,z),model.glacialBedBeforeSlots(2384,z));
    }
}
