package com.geolab.worldgen.v3;

import java.util.*;

/** Fixed-order/reversed-order production checks for the new immutable fields.
 * Separate model instances, no cache reflection and no production mutations. */
public final class AbrasionOrderProbe {
    public static void main(String[] args){
        long seed=19870423L;var atlas=new FiveScaleAtlas(seed,new FiveScaleAtlas.Grid(-4,-4,9,9,FiveScaleAtlas.WORLD_CELL));
        var a=new ScientificTerrainV3(seed,"cirque_lake",atlas);
        var b=new ScientificTerrainV3(seed,"cirque_lake",atlas);
        var owners=List.of(new FiveScaleAtlas.Tile(-2,0),new FiveScaleAtlas.Tile(-1,-3),new FiveScaleAtlas.Tile(1,-2),new FiveScaleAtlas.Tile(2,0));
        for(var p:owners){a.overdeepenings(p.x(),p.z());for(var s:a.site(p.x(),p.z()).slots())a.floorIncisionRealization(s);}
        for(var p:owners.reversed()){for(var s:b.site(p.x(),p.z()).slots().reversed())b.floorIncisionRealization(s);b.overdeepenings(p.x(),p.z());}
        int checks=0,columns=0,slots=0;
        for(var p:owners){
            var pa=a.overdeepenings(p.x(),p.z());var pb=b.overdeepenings(p.x(),p.z());
            require(pa.equals(pb),"order-dependent broad causal plan "+p);checks++;
            for(var cut:pa.basins()){
                var other=pb.basins().stream().filter(c->c.shape().id().equals(cut.shape().id())).findFirst().orElseThrow();
                for(var c:cut.candidate().columns()){
                    require(Double.doubleToLongBits(cut.removal(c.x(),c.z()))==Double.doubleToLongBits(other.removal(c.x(),c.z())),"broad field mismatch");checks++;columns++;
                }
            }
            for(var slot:a.site(p.x(),p.z()).slots()){
                var first=a.floorIncisionRealization(slot);var second=b.floorIncisionRealization(slot);
                require(first.equals(second),"order-dependent local field or effect "+slot.id());checks++;slots++;
            }
            for(var cut:a.site(p.x(),p.z()).cuts())for(int dx=-36;dx<=36;dx+=6)for(int dz=-36;dz<=36;dz+=6){
                double x=cut.x()+dx+.375,z=cut.z()+dz+.625;
                require(Double.doubleToLongBits(a.glacialBed(x,z))==Double.doubleToLongBits(b.glacialBed(x,z)),"final bed order mismatch");checks++;
                require(a.glacialBed(x,z)<=a.glacialBedBeforeSlots(x,z)+1e-9,"abrasion raised bed");checks++;
            }
        }
        System.out.println("ABRASION_ORDER_OK checks="+checks+" field_columns="+columns+" local_fields="+slots+" owners="+owners.size()+" finite_atlas=true seed="+seed);
    }
    private static void require(boolean value,String why){if(!value)throw new AssertionError(why);}
}
