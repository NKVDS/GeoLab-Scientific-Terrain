import com.geolab.worldgen.v3.*;
/** Reproduce the runtime audit selection without loading or changing a world. */
public final class BasinAuditFootprintProbe {
    public static void main(String[] args){
        long seed=19870423L;var model=new ScientificTerrainV3(seed,"cirque_lake",new FiveScaleAtlas(seed,new FiveScaleAtlas.Grid(-2,-2,5,5,FiveScaleAtlas.WORLD_CELL)));
        int positive=0,negative=0;
        for(int rz=-2;rz<=2&&(positive==0||negative==0);rz++)for(int rx=-2;rx<=2&&(positive==0||negative==0);rx++)for(var b:model.lakes(rx,rz)){
            if(!b.hasBlockWater())continue;boolean tarn=b.morphology().bedrockTarn();if(tarn&&positive>0||!tarn&&negative>0)continue;
            int cx=(int)Math.round(b.x()),cz=(int)Math.round(b.z()),coarse=0,full=0,withSupport=0;
            for(int z=cz-60;z<=cz+60;z+=6)for(int x=cx-60;x<=cx+60;x+=6)if(b.contains(x,z)&&model.sample(x,z).wet())coarse++;
            for(int z=cz-64;z<=cz+64;z++)for(int x=cx-64;x<=cx+64;x++)if(b.contains(x,z)){
                var s=model.sample(x,z);if(!s.wet())continue;full++;int top=(int)Math.floor(s.surface());
                if(s.passages().stream().noneMatch(p->top>=p.minY()&&top<=p.maxY()))withSupport++;
            }
            System.out.printf("BASIN_AUDIT_FOOTPRINT id=%s owner=%d,%d tarn=%s coarse=%d full=%d supported=%d wet_model=%d water_blocks=%d anchor=%s%n",b.id(),rx,rz,tarn,coarse,full,withSupport,b.wetCells(),b.waterBlockCount(),b.waterAnchor());
            if(tarn)positive++;else negative++;
        }
    }
}
