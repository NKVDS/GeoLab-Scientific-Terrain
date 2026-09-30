package com.geolab.worldgen.v3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

public final class ScientificTerrainV3Test {
    private static int assertions;
    public static void main(String[] args)throws Exception{
        long start=System.nanoTime();
        var atlas=new FiveScaleAtlas(19870423,new Grid(-2,-2,5,5,WORLD_CELL));
        var terrain=new ScientificTerrainV3(19870423,"typical_landscape",atlas);
        check(ScientificTerrainV3.fractureBranchCount(9,.9,6)==1,"low water budget retains a single fissure");
        check(ScientificTerrainV3.fractureBranchCount(18,.5,6)==1,"sparsely jointed rock retains a single fissure");
        check(ScientificTerrainV3.fractureBranchCount(12,.6,2)==2,"wet jointed cirque can express a paired outlet");
        check(ScientificTerrainV3.fractureBranchCount(18,.8,4)==3,"well supplied, strongly jointed cirque can express a wider branched outlet");
        Set<String> observed=new HashSet<>();int wet=0,dry=0,rocks=0,moraines=0;
        for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
            var site=terrain.site(rx,rz);
            check(site.causal().events().stream().filter(e->e.event().specId().equals("geolab:cirque_excavation")).count()==site.cuts().size(),"actual cut operators executed");
            for(var c:site.cuts()){
                check(terrain.bedrock(c.x(),c.z())<=terrain.foundation(c.x(),c.z()),"erosion does not raise dry foundation");
            }
            for(var l:terrain.lakes(rx,rz)){
                var s=terrain.sample((int)Math.round(l.x()),(int)Math.round(l.z()));
                check(s.surface()==terrain.dryHeight((int)Math.round(l.x()),(int)Math.round(l.z())),"water never changes the dry bed");
                if(s.wet()){wet++;check(s.waterLevel()<=l.spill(),"liquid not above natural outlet");}else dry++;
            }
            for(var r:site.rocks()) {rocks++;check(r.height()>0&&r.width()>0,"bounded small rock");}
            for(var d:site.deposits())if(d.cover()==ScientificTerrainV3.Cover.TILL)moraines++;
            for(var target:terrain.targets(rx,rz))observed.addAll(target.labels());
        }
        double min=1e9,max=-1e9,seam=0;
        for(int z=-800;z<=800;z+=16)for(int x=-800;x<=800;x+=16){
            double h=terrain.dryHeight(x,z);check(Double.isFinite(h)&&h>-50&&h<319,"world height bounds");min=Math.min(min,h);max=Math.max(max,h);
        }
        for(int boundary:new int[]{-768,0,768})for(int z=-768;z<768;z+=23){
            double a=terrain.dryHeight(boundary-.001,z),b=terrain.dryHeight(boundary+.001,z);
            seam=Math.max(seam,Math.abs(a-b));check(Math.abs(a-b)<.05,"no region boundary height discontinuity");
        }
        check(rocks>0&&moraines>0,"recommended microforms present");
        check(dry>0,"legitimate dry/open cirques present");
        check(max-min>90,"alpine relief not broadly flattened");
        if(args.length>0){Path file=Path.of(args[0]);Files.createDirectories(file.toAbsolutePath().getParent());try(var writer=Files.newBufferedWriter(file)){
            writer.write("x,z,height,water\n");for(int z=-384;z<768;z+=6)for(int x=-384;x<768;x+=6){var s=terrain.sample(x,z);writer.write(x+","+z+","+s.surface()+","+s.waterLevel()+"\n");}
        }}
        System.out.printf("SCIENTIFIC_TERRAIN_TEST_OK assertions=%d wet=%d dry=%d rocks=%d moraines=%d range=%.2f..%.2f seam=%.5f labels=%s elapsed_ms=%.1f%n",assertions,wet,dry,rocks,moraines,min,max,seam,observed,(System.nanoTime()-start)/1e6);
    }
    private static void check(boolean v,String m){assertions++;if(!v)throw new AssertionError(m);}
}
