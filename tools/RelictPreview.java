import com.geolab.worldgen.v3.*;
import java.nio.file.*;
import java.util.Locale;

/** Finite Atlas geometry export; never a game screenshot or client acceptance. */
class RelictPreview {
    public static void main(String[] args) throws Exception {
        if(args.length!=3)throw new IllegalArgumentException("Usage: output.csv ownerX ownerZ");
        int rx=Integer.parseInt(args[1]),rz=Integer.parseInt(args[2]);
        var model=new ScientificTerrainV3(19870423,"talus_rock_glacier",new FiveScaleAtlas(19870423,new FiveScaleAtlas.Grid(-4,-4,9,9,FiveScaleAtlas.WORLD_CELL)));
        var p=model.materials(rx,rz).relicts().stream().filter(t->RelictTongue.observe(t,model::glacialBed,model::bedrock,model::dryHeight).visible()).findFirst().orElseThrow();
        var b=p.body();var source=p.feeder().source();double br=Math.hypot(b.length(),b.width())+10,sr=Math.hypot(source.length(),source.width())+10;
        double x0=Math.min(b.x()-br,source.x()-sr),x1=Math.max(b.x()+br,source.x()+sr),z0=Math.min(b.z()-br,source.z()-sr),z1=Math.max(b.z()+br,source.z()+sr);
        Path file=Path.of(args[0]);Files.createDirectories(file.toAbsolutePath().getParent());
        try(var writer=Files.newBufferedWriter(file)){
            writer.write("x,z,height,water,before\n");
            for(int z=(int)Math.floor(z0);z<=Math.ceil(z1);z+=2)for(int x=(int)Math.floor(x0);x<=Math.ceil(x1);x+=2)
                writer.write(String.format(Locale.ROOT,"%d,%d,%.6f,NaN,%.6f%n",x,z,model.dryHeight(x,z),model.glacialBed(x,z)));
        }
        System.out.printf(Locale.ROOT,"RELICT_PREVIEW_EXPORTED id=%s source=%.2f,%.2f body=%.2f,%.2f former_root=%.2f,%.2f displacement=%.2f csv=%s%n",p.id(),source.x(),source.z(),b.x(),b.z(),p.history().frozen().mixture().x(),p.history().frozen().mixture().z(),p.history().displacement(),file.toAbsolutePath());
    }
}
