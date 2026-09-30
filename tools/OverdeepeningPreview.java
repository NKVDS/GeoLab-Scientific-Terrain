import com.geolab.worldgen.v3.*;
import java.nio.file.*;
import java.util.Locale;

/** Development-only geological section export; no claim of client rendering. */
class OverdeepeningPreview {
    public static void main(String[] args)throws Exception{
        if(args.length!=1)throw new IllegalArgumentException("Usage: output.csv");
        var model=new ScientificTerrainV3(19870423,"cirque_lake",new FiveScaleAtlas(19870423,new FiveScaleAtlas.Grid(-4,-4,9,9,FiveScaleAtlas.WORLD_CELL)));
        var found=new java.util.EnumMap<Overdeepening.Kind,Overdeepening.Accepted>(Overdeepening.Kind.class);
        for(int z=-2;z<=2&&found.size()<3;z++)for(int x=-2;x<=2&&found.size()<3;x++)for(var b:model.overdeepenings(x,z).basins()){
            var lake=model.lakes(x,z).stream().filter(l->l.id().equals(b.shape().parent().id())).findFirst().orElseThrow();
            if(lake.hasBlockWater()&&lake.morphology().overdeepened())found.putIfAbsent(b.shape().kind(),b);
        }
        if(found.size()!=3)throw new IllegalStateException("Missing preview state");
        Path file=Path.of(args[0]);Files.createDirectories(file.toAbsolutePath().getParent());
        try(var writer=Files.newBufferedWriter(file)){
            writer.write("kind,along,x,z,before,rock,surface,water,reference\n");
            for(var b:found.values()){
                var s=b.shape();double cx=s.parent().x(),cz=s.parent().z();
                for(int along=-64;along<=96;along++){
                    int x=(int)Math.round(cx+along*Math.cos(s.axis())),z=(int)Math.round(cz+along*Math.sin(s.axis()));
                    var sample=model.sample(x,z);
                    writer.write(String.format(Locale.ROOT,"%s,%d,%d,%d,%.6f,%.6f,%.6f,%.6f,%.6f%n",s.kind(),along,x,z,
                            model.glacialBedBeforeSlots(x,z),model.bedrock(x,z),sample.surface(),sample.waterLevel(),s.outlet().h1()));
                }
                System.out.printf(Locale.ROOT,"OVERDEEPENING_PREVIEW_SOURCE kind=%s id=%s center=%.2f,%.2f axis=%.6f%n",s.kind(),s.id(),cx,cz,s.axis());
            }
        }
        System.out.println("OVERDEEPENING_SECTIONS_EXPORTED "+file.toAbsolutePath());
    }
}
