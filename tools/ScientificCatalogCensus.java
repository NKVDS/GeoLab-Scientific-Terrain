import com.geolab.worldgen.v3.*;
import java.util.*;

/** Read-only candidate-JAR census: observed catalog is not client/shape approval. */
class ScientificCatalogCensus {
    private record Anchor(String profile, int ownerX, int ownerZ, NearestLandformSearch.Target target) {}
    public static void main(String[] args) {
        String profile=args.length==0?"typical_landscape":args[0];
        int extent=args.length<2?3:Integer.parseInt(args[1]);
        if(extent<1||extent>4)throw new IllegalArgumentException("Bounded census extent 1..4");
        var model=new ScientificTerrainV3(19870423,profile);
        var catalog=new TreeMap<String,List<Anchor>>();
        int owners=0,objects=0,crossOwner=0,maxHalo=0;
        var ids=new HashSet<String>();
        for(int z=-extent;z<=extent;z++)for(int x=-extent;x<=extent;x++) {
            owners++;
            for(var target:model.targets(x,z)) {
                if(!ids.add(target.id()))throw new AssertionError("Duplicate owner catalog identity "+target.id());
                int ax=(int)Math.floor(target.x()/768),az=(int)Math.floor(target.z()/768);
                int halo=Math.max(Math.abs(ax-x),Math.abs(az-z));
                maxHalo=Math.max(maxHalo,halo);if(halo>0)crossOwner++;
                if(halo>1)throw new AssertionError("Production one-owner halo misses "+target.id());
                objects++;
                var anchor=new Anchor(profile,x,z,target);
                for(var label:target.labels())catalog.computeIfAbsent(label,k->new ArrayList<>()).add(anchor);
            }
        }
        for(var entry:catalog.entrySet()) {
            var nearest=entry.getValue().stream().min(Comparator.comparingDouble((Anchor a)->Math.hypot(a.target.x(),a.target.z())).thenComparing(a->a.target.id())).orElseThrow();
            var t=nearest.target;
            System.out.printf(Locale.ROOT,"CATALOG_OBSERVED profile=%s label=%s count=%d owner=%d,%d anchor=%.3f,%.3f,%.3f id=%s distance_from_origin=%.3f%n",
                profile,entry.getKey(),entry.getValue().size(),nearest.ownerX,nearest.ownerZ,t.x(),t.groundY(),t.z(),t.id(),Math.hypot(t.x(),t.z()));
        }
        System.out.printf("CATALOG_CENSUS_OK profile=%s seed=19870423 owners=%d objects=%d cross_owner=%d max_owner_halo=%d labels=%d%n",profile,owners,objects,crossOwner,maxHalo,catalog.size());
        System.out.println("BOUNDED_CENSUS_ONLY: absence here is not global absence; nearest within census is not a production nearest proof; labels are not shape or client approval");
    }
}
