package com.geolab.worldgen.v3;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
/** Reuse the test renderer for one observed owner without rerunning the census. */
public final class SpringOutletPreview {
    public static void main(String[] args)throws Exception {
        var model=new ScientificTerrainV3(19870423,"typical_landscape",new FiveScaleAtlas(19870423,new Grid(-2,-2,5,5,WORLD_CELL)));
        var lake=model.lakes(-2,-2).stream().filter(l->l.underground()!=null&&l.underground().wet()&&l.fractures().springs().size()>1).findFirst().orElseThrow();
        var renderer=ScientificSubsurfaceTest.class.getDeclaredMethod("writePreview",ScientificTerrainV3.class,StaticFractureNetwork.Geometry.class,String.class);
        renderer.setAccessible(true);renderer.invoke(null,model,lake.fractures(),args[0]);
        System.out.printf("SPRING_PREVIEW_OK id=%s ports=%d seam_cells=%d file=%s%n",lake.id(),lake.fractures().springs().size(),lake.fractures().aperturePlan().additions().size(),args[0]);
    }
}
