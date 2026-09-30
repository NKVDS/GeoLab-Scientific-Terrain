import com.geolab.worldgen.v3.*;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
public final class InfillHistoryProbe{
    public static void main(String[] args){
        var model=new ScientificTerrainV3(19870423,"cirque_lake",new FiveScaleAtlas(19870423,new Grid(-2,-2,5,5,WORLD_CELL)));
        var plan=model.materials(0,0);
        for(var fill:plan.fills())System.out.println("INFILL_HISTORY_FILL "+fill.body().id()+" "+model.observeInfill(fill));
        for(var d:model.site(0,0).deposits())if(d.cover()==ScientificTerrainV3.Cover.TILL){
            var actual=plan.deposits().stream().filter(a->a.id().equals(d.id())).findFirst();
            System.out.println("INFILL_HISTORY_MORAINE "+d.id()+" requested="+d.thickness()+" funded="+actual.map(ScientificTerrainV3.Deposit::thickness).orElse(0.0)+" x="+d.x()+" z="+d.z());
        }
    }
}
