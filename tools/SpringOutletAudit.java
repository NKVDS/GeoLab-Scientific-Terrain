package com.geolab.worldgen.v3;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
public final class SpringOutletAudit {
    public static void main(String[] args) {
        long seed=19870423;
        var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new Grid(-2,-2,5,5,WORLD_CELL)));
        for(int z=-2;z<=2;z++)for(int x=-2;x<=2;x++)for(var l:model.lakes(x,z)) {
            var n=l.fractures();if(n==null||l.underground()==null)continue;
            var p=n.spring();int same=0,eligible=0;
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
                var h=model.sedimentHost(p.x()+dx,p.z()+dz);
                if((int)Math.floor(h.surface())+1==p.y()) {
                    same++;
                    if(h.jointDensity()>=.55||h.surface()-h.sedimentBottom()>=2&&h.sedimentConductivity()>=.2)eligible++;
                }
            }
            System.out.printf("%s wet=%s recharge=%.2f joints=%.2f head_column=%.2f branches=%d ports=%d same3x3=%d eligible=%d mouthJoints=%.2f%n",l.id(),l.underground().wet(),l.recharge(),model.site(x,z).conditions().jointDensity(),l.modelWaterLevel()-n.source().y(),n.paths().size(),n.springs().size(),same,eligible,model.sedimentHost(p.x(),p.z()).jointDensity());
        }
    }
}
