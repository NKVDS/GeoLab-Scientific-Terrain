import com.geolab.worldgen.v3.*;
import java.nio.file.*;
import java.util.Locale;

/** Read-only seeded geometry export, not a Minecraft screenshot or client QA. */
class PeakCrownPreview {
    public static void main(String[] args) throws Exception {
        if(args.length!=3)throw new IllegalArgumentException("Usage: output.csv ownerX ownerZ");
        int rx=Integer.parseInt(args[1]),rz=Integer.parseInt(args[2]);
        var atlas=new FiveScaleAtlas(19870423,new FiveScaleAtlas.Grid(-2,-2,5,5,FiveScaleAtlas.WORLD_CELL));
        var model=new ScientificTerrainV3(19870423,"horn_peak",atlas);
        var plan=model.peaks(rx,rz);var observation=PeakCrown.measure(plan,model::dryHeight);
        int cx=(int)Math.round(observation.summit().x()),cz=(int)Math.round(observation.summit().z());
        Path file=Path.of(args[0]);Files.createDirectories(file.toAbsolutePath().getParent());
        try(var w=Files.newBufferedWriter(file)){
            w.write("x,z,height,water,before\n");
            for(int z=cz-112;z<=cz+112;z+=2)for(int x=cx-112;x<=cx+112;x+=2)
                w.write(String.format(Locale.ROOT,"%d,%d,%.6f,NaN,%.6f%n",x,z,model.dryHeight(x,z),model.glacialBedBeforePeaks(x,z)));
        }
        System.out.println("PEAK_PREVIEW_EXPORTED "+observation+" csv="+file.toAbsolutePath());
    }
}
