import com.geolab.worldgen.v3.*;
import java.nio.file.*;
import java.util.Locale;

/** Finite production-grid diagnostic export, never a Minecraft screenshot. */
class TalusPreview {
    public static void main(String[] args) throws Exception {
        if(args.length!=3)throw new IllegalArgumentException("Usage: output.csv ownerX ownerZ");
        int rx=Integer.parseInt(args[1]),rz=Integer.parseInt(args[2]);
        var model=new ScientificTerrainV3(19870423,"talus_rock_glacier",new FiveScaleAtlas(19870423,new FiveScaleAtlas.Grid(-4,-4,9,9,FiveScaleAtlas.WORLD_CELL)));
        var p=model.materials(rx,rz).talus().stream().filter(t->TalusAccumulation.observe(t,model::glacialBed,model::bedrock,model::dryHeight).visible()).findFirst().orElseThrow();
        var b=p.body();double r=Math.hypot(b.length(),b.width())+8;
        double x0=b.x()-r,x1=b.x()+r,z0=b.z()-r,z1=b.z()+r;
        for(var f:p.feeders()){
            var s=f.source();double q=Math.hypot(s.length(),s.width())+8;
            x0=Math.min(x0,s.x()-q);x1=Math.max(x1,s.x()+q);z0=Math.min(z0,s.z()-q);z1=Math.max(z1,s.z()+q);
        }
        Path file=Path.of(args[0]);Files.createDirectories(file.toAbsolutePath().getParent());
        try(var w=Files.newBufferedWriter(file)){
            w.write("x,z,height,water,before\n");
            for(int z=(int)Math.floor(z0);z<=Math.ceil(z1);z+=2)for(int x=(int)Math.floor(x0);x<=Math.ceil(x1);x+=2)
                w.write(String.format(Locale.ROOT,"%d,%d,%.6f,NaN,%.6f%n",x,z,model.dryHeight(x,z),model.glacialBed(x,z)));
        }
        System.out.println("TALUS_PREVIEW_EXPORTED kind="+p.kind()+" id="+p.id()+" csv="+file.toAbsolutePath());
    }
}
