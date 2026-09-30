package com.geolab.worldgen.v3;

import java.util.List;

/** Reuses the bounded downhill corridor solver. No new incision is granted to
 * rescue a disconnected flank, and no artificial water is placed. */
public final class SpurConnection {
    public record Result(boolean connected,String reason,List<TalusAccumulation.Point> left,List<TalusAccumulation.Point> right){
        public Result {left=List.copyOf(left);right=List.copyOf(right);}
    }
    private SpurConnection(){}
    public static Result measure(SpurDissection.Candidate c,TalusAccumulation.Heights finalHeight){
        var left=flank(c,-1,finalHeight);if(left.isEmpty())return new Result(false,"left_flank_has_no_downhill_parent_connection",left,List.of());
        var right=flank(c,1,finalHeight);return new Result(!right.isEmpty(),right.isEmpty()?"right_flank_has_no_downhill_parent_connection":"two_connected_flanks",left,right);
    }
    private static List<TalusAccumulation.Point> flank(SpurDissection.Candidate c,int sign,TalusAccumulation.Heights h){
        double along=sign*c.halfWidth()*1.6,out=c.outward()+32;
        double sx=c.x()-c.tz()*c.side()*out+c.tx()*along,sz=c.z()+c.tx()*c.side()*out+c.tz()*along;
        double parentLength=Math.hypot(c.parent().x1()-c.parent().x0(),c.parent().z1()-c.parent().z0());
        double t=Math.clamp(.12+c.station()*.075+along/parentLength,0,1);var end=c.parent().point(t);
        double distance=Math.hypot(end[0]-sx,end[1]-sz);if(distance<8||distance>200)return List.of();
        var route=TalusRouting.route(sx,sz,Math.atan2(end[1]-sz,end[0]-sx),distance,12,h,(x,z)->false);
        if(route.isEmpty()||route.getFirst().height()-route.getLast().height()<24)return List.of();
        // The shared route samples endpoints; also check midpoints to reject
        // an intervening sub-column ridge, rather than stepping through it.
        for(int i=1;i<route.size();i++){
            var a=route.get(i-1);var b=route.get(i);double mid=h.at((a.x()+b.x())*.5,(a.z()+b.z())*.5);
            if(mid>a.height()+.15||b.height()>mid+.15)return List.of();
        }
        return route;
    }
}
