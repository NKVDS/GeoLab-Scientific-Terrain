import com.geolab.worldgen.v3.*;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
/** Source-layer exposure only; no claim of client texture or real block audit. */
public final class MoraineHistoryExposureAudit {
    public static void main(String[] args){
        int funded=0,exposed=0,coexist=0,multiple=0,whole=0,split=0;
        for(long seed:new long[]{19870423L,6260681785106862296L,831L}){
            var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new Grid(-2,-2,5,5,WORLD_CELL)));
            for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
                var site=model.site(rx,rz);var material=model.materials(rx,rz);
                for(var history:site.moraineHistories()){
                    int sides=0,fronts=0;
                    for(var proposal:history.proposals()){
                        var d=material.deposits().stream().filter(body->body.id().equals(proposal.id())).findFirst();
                        if(d.isEmpty())continue;funded++;
                        var witness=MoraineRemnants.witness(d.orElseThrow());if(witness==null)continue;
                        var layers=model.materialLayers(witness.x(),witness.z());
                        if(layers.isEmpty()||!layers.getLast().sourceId().equals(proposal.id())||layers.getLast().maxY()!=(int)Math.floor(model.dryHeight(witness.x(),witness.z())))continue;
                        exposed++;
                        if(proposal.kind()==MoraineHistory.Kind.LATERAL)sides++;
                        else {
                            fronts++;var profile=d.orElseThrow().geometry(MoraineRemnants.Profile.class);
                            if(profile.corridors().isEmpty())whole++;else split++;
                        }
                    }
                    if(sides>0&&fronts>0)coexist++;if(fronts>1)multiple++;
                }
            }
        }
        System.out.printf("MORAINE_HISTORY_EXPOSURE_AUDIT funded=%d exposed=%d coexist=%d multiple=%d preserved=%d dissected=%d%n",funded,exposed,coexist,multiple,whole,split);
        if(exposed==0||coexist==0||multiple==0||whole==0||split==0)throw new AssertionError("Incomplete final top-layer coexistence or preservation coverage");
    }
}
