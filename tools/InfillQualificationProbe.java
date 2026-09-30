import com.geolab.worldgen.v3.*;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

public final class InfillQualificationProbe {
  public static void main(String[] args) {
    if(args.length==1&&args[0].equals("--production-witnesses")){
      for(String profile:new String[]{"typical_landscape","cirque_lake"}){
        var model=new ScientificTerrainV3(19870423L,profile);
        for(int[] owner:new int[][]{{3,-1},{3,0},{0,3},{4,0}})
          for(var fill:model.materials(owner[0],owner[1]).fills()){
            if(fill.body().kind()!=AccommodationFill.Kind.BASIN)continue;
            var o=model.observeInfill(fill);
            System.out.printf("PRODUCTION_WITNESS profile=%s owner=%d,%d observation=%s%n",profile,owner[0],owner[1],o);
          }
      }
      return;
    }
    var atlas=new FiveScaleAtlas(19870423L,new Grid(-4,-4,9,9,WORLD_CELL));
    for(String profile:new String[]{"cirque_lake","u_valley"}) {
      var model=new ScientificTerrainV3(19870423L,profile,atlas);
      int total=0,qualified=0;
      for(int rz=-4;rz<=4;rz++) for(int rx=-4;rx<=4;rx++) for(var fill:model.materials(rx,rz).fills()) {
        if(fill.body().kind()!=AccommodationFill.Kind.BASIN) continue;
        var o=model.observeInfill(fill); total++; if(o.qualified()) qualified++;
        System.out.printf("%s %d,%d %s wet=%d shallow=%d filled=%d visible=%d thick=%.3f water=%.3f qualified=%s%n",profile,rx,rz,fill.body().id(),o.wetColumns(),o.shallowColumns(),o.infilledWetColumns(),o.visibleColumns(),o.thickness(),o.waterDepth(),o.qualified());
      }
      System.out.printf("SUMMARY %s basins=%d qualified=%d%n",profile,total,qualified);
    }
  }
}
