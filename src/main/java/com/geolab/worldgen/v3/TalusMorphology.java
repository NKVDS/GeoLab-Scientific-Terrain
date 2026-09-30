package com.geolab.worldgen.v3;

import java.util.*;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Distributed supply lobes fitted to actual source/recipient facts.
 * This is a static, uncalibrated deposition proxy, not a granular-flow solver.
 * There is no noise, label quota, or water level input. */
public final class TalusMorphology {
    private TalusMorphology(){}
    public record Lobe(String sourceId,double center,double rear,double front,double width,double supplyRatio){
        public Lobe{
            Objects.requireNonNull(sourceId);finite(center,rear,front,width,supplyRatio);
            if(Math.abs(center)>=1||rear<=0||rear>1||front<=0||front>1||width<=0
                    ||width>1-Math.abs(center)+1e-9||supplyRatio<=0||supplyRatio>1)
                throw new IllegalArgumentException("Lobe exceeds inherited support or supply");
        }
        double weight(double u,double v){
            double along=u/(u<0?rear:front),side=(v-center)/width,r=along*along+side*side;
            if(r>=1)return 0;
            return supplyRatio*(1-r)*(1-r);
        }
    }
    public record Shape(List<Lobe> lobes) implements DepositGeometry {
        public Shape{
            lobes=List.copyOf(lobes);
            if(lobes.size()<2||lobes.size()>8||lobes.stream().map(Lobe::sourceId).distinct().count()!=lobes.size())
                throw new IllegalArgumentException("Apron needs distinct distributed sources");
        }
        @Override public DepositShape shape(){return DepositShape.SCREE_APRON;}
        @Override public double weight(double u,double v){
            if(Math.abs(u)>=1||Math.abs(v)>=1)return 0;
            // Smooth bounded union, not summed duplicate material. The shared
            // ledger measures this resulting field, never analytic lobe totals.
            double remaining=1;
            for(var lobe:lobes)remaining*=1-lobe.weight(u,v);
            return 1-remaining;
        }
    }
    public static Shape apron(List<Deposit> sources,Deposit body,double distance,TalusAccumulation.Heights host){
        if(sources==null||sources.size()<2||sources.size()>8||body.shape()!=DepositShape.SCREE_APRON
                ||!Double.isFinite(distance)||distance<60||distance>200)
            throw new IllegalArgumentException("Invalid apron source/receiver facts");
        double ux=Math.cos(body.axis()),uz=Math.sin(body.axis());
        var ordered=sources.stream().sorted(Comparator.comparing(Deposit::id)).toList();
        double[] centers=new double[ordered.size()],volumes=new double[ordered.size()];double maximum=0;
        for(int i=0;i<ordered.size();i++){
            var s=ordered.get(i);
            centers[i]=(-uz*(s.x()+ux*distance-body.x())+ux*(s.z()+uz*distance-body.z()))/body.width();
            volumes[i]=sampledVolume(s);maximum=Math.max(maximum,volumes[i]);
        }
        if(maximum<=0)throw new IllegalArgumentException("No source volume");
        var lobes=new ArrayList<Lobe>();
        for(int i=0;i<ordered.size();i++){
            var s=ordered.get(i);double ratio=volumes[i]/maximum,nearest=Double.POSITIVE_INFINITY;
            for(int j=0;j<ordered.size();j++)if(i!=j)nearest=Math.min(nearest,Math.abs(centers[i]-centers[j]));
            double width=Math.min(1-Math.abs(centers[i]),nearest+s.width()/body.width()*.5);
            double sourceSlope=downhill(host,s.x(),s.z(),ux,uz);
            double receiverSlope=downhill(host,s.x()+ux*distance,s.z()+uz*distance,ux,uz);
            double retained=Math.min(1,receiverSlope/Math.max(.01,sourceSlope));
            // Stronger retained slope carries the apron toe farther along its
            // inherited envelope; supply controls each source's contribution.
            lobes.add(new Lobe(s.id(),centers[i],.6+.3*Math.sqrt(ratio),.55+.45*retained,width,ratio));
        }
        return new Shape(lobes);
    }
    /** Budget scaling may alter absolute supply, but not source identities,
     * relative contributions or the recipient of a route. */
    public static boolean matches(Shape shape,List<TalusAccumulation.Feeder> feeders,Deposit body){
        if(shape.lobes().size()!=feeders.size())return false;
        double maximum=feeders.stream().mapToDouble(f->sampledVolume(f.source())).max().orElse(0);
        if(maximum<=0)return false;
        double ux=Math.cos(body.axis()),uz=Math.sin(body.axis());
        for(var feeder:feeders){
            var lobe=shape.lobes().stream().filter(l->l.sourceId().equals(feeder.source().id())).findFirst().orElse(null);
            if(lobe==null)return false;
            var end=feeder.route().getLast();double dx=end.x()-body.x(),dz=end.z()-body.z();
            if(Math.abs((ux*dx+uz*dz)/body.length())>1e-7
                    ||Math.abs((-uz*dx+ux*dz)/body.width()-lobe.center())>1e-7
                    ||Math.abs(sampledVolume(feeder.source())/maximum-lobe.supplyRatio())>1e-7)return false;
        }
        return true;
    }
    private static double downhill(TalusAccumulation.Heights h,double x,double z,double ux,double uz){
        double before=h.at(x-ux*4,z-uz*4),after=h.at(x+ux*4,z+uz*4);finite(before,after);
        return Math.max(0,(before-after)/8);
    }
    private static void finite(double... values){for(double v:values)if(!Double.isFinite(v))throw new IllegalArgumentException("Nonfinite deposition fact");}
}
