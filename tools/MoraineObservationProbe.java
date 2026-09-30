import com.geolab.worldgen.v3.*;
/** Minimal final-index regression at the first failing fixed owner. */
public final class MoraineObservationProbe {
    public static void main(String[] args){
        long seed=6260681785106862296L;
        var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new FiveScaleAtlas.Grid(-2,-2,5,5,FiveScaleAtlas.WORLD_CELL)));
        var material=model.materials(1,1);
        for(var c:model.observeMoraines(1,1)){
            var o=c.observation();var d=material.deposits().stream().filter(b->b.id().equals(o.id())).findFirst().orElseThrow();
            System.out.printf("OBSERVATION_INDEX_PROBE id=%s body_thickness=%.8f status=%s visible_sections=%d anchor=%d,%d%n",o.id(),d.thickness(),o.status(),o.visibleSections(),o.x(),o.z());
        }
    }
}
