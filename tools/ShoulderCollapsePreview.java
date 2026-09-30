import com.geolab.worldgen.v3.*;
import java.nio.file.*;
import java.util.Locale;

/** Read-only finite-grid geometry export, not a client screenshot or release gate. */
class ShoulderCollapsePreview {
    public static void main(String[] args) throws Exception {
        if(args.length!=3)throw new IllegalArgumentException("Usage: output.csv ownerX ownerZ");
        int rx=Integer.parseInt(args[1]),rz=Integer.parseInt(args[2]);
        var atlas=new FiveScaleAtlas(19870423,new FiveScaleAtlas.Grid(-3,-3,7,7,FiveScaleAtlas.WORLD_CELL));
        var model=new ScientificTerrainV3(19870423,"horn_peak",atlas);
        var collapse=model.materials(rx,rz).collapses().stream().filter(c->{
            var o=ShoulderCollapse.observe(c,model::glacialBed,model::bedrock,model::dryHeight);
            return o.shoulder()&&o.blockfall();
        }).findFirst().orElseThrow(()->new IllegalArgumentException("No observable pair in requested owner"));
        double x0=collapse.source().x()-24,x1=collapse.source().x()+24,z0=collapse.source().z()-24,z1=collapse.source().z()+24;
        for(var body:collapse.bodies()){
            double r=Math.hypot(body.length(),body.width())+8;
            x0=Math.min(x0,body.x()-r);x1=Math.max(x1,body.x()+r);
            z0=Math.min(z0,body.z()-r);z1=Math.max(z1,body.z()+r);
        }
        Path file=Path.of(args[0]);Files.createDirectories(file.toAbsolutePath().getParent());
        try(var w=Files.newBufferedWriter(file)){
            w.write("x,z,height,water,before\n");
            for(int z=(int)Math.floor(z0);z<=Math.ceil(z1);z++)for(int x=(int)Math.floor(x0);x<=Math.ceil(x1);x++)
                w.write(String.format(Locale.ROOT,"%d,%d,%.6f,NaN,%.6f%n",x,z,model.dryHeight(x,z),model.glacialBed(x,z)));
        }
        System.out.println("COLLAPSE_PREVIEW_EXPORTED id="+collapse.id()+" source="+collapse.source()+" csv="+file.toAbsolutePath());
    }
}
