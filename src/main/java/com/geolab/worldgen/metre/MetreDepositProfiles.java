package com.geolab.worldgen.metre;

import java.util.List;
import java.util.Objects;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.Point;

/** Explicit non-periodic metre profiles. Interpolation is a declared static
 * shape proxy; heights, widths and positions are inputs, not inferred geology. */
public final class MetreDepositProfiles {
    private MetreDepositProfiles(){}
    public record Section(Point centre,double halfWidth,double value) {
        public Section {Objects.requireNonNull(centre);finite(halfWidth,value);if(halfWidth<=0)throw new IllegalArgumentException("Nonpositive profile width");}
    }
    public record Sample(double value,double distance,double halfWidth,double along,double totalLength,double directionX,double directionZ){}
    public static void validate(List<Section> sections){
        if(sections.size()<2||sections.size()>4096)throw new IllegalArgumentException("Incomplete or excessive profile");
        for(int i=1;i<sections.size();i++)if(sections.get(i).centre().equals(sections.get(i-1).centre()))throw new IllegalArgumentException("Zero profile segment");
        for(int i=0;i<sections.size();i++)for(int j=i+1;j<sections.size();j++)if(sections.get(i).centre().equals(sections.get(j).centre()))throw new IllegalArgumentException("Repeated profile position");
    }
    static void requireComplete(StagedMetrePatch.Bounds bounds,List<Section> sections){
        for(var section:sections){var support=new MetreDebrisGeometry.Footprint(section.centre(),0,section.halfWidth(),section.halfWidth(),MetreDebrisGeometry.Shape.SOURCE_SCAR).bounds();
            if(!MetreDebrisGeometry.contains(bounds,support))throw new IllegalArgumentException("Incomplete deposit profile support; provide a full window or halo");}
    }
    public static Sample sample(List<Section> sections,int x,int z){
        double best=Double.POSITIVE_INFINITY,prefix=0,total=0,value=0,width=0,along=0,dxBest=0,dzBest=0;
        for(int i=1;i<sections.size();i++)total+=distance(sections.get(i-1).centre(),sections.get(i).centre());
        for(int i=1;i<sections.size();i++){
            var a=sections.get(i-1);var b=sections.get(i);double dx=(double)b.centre().x()-a.centre().x(),dz=(double)b.centre().z()-a.centre().z(),length=Math.hypot(dx,dz);
            double t=Math.max(0,Math.min(1,((x-(double)a.centre().x())*dx+(z-(double)a.centre().z())*dz)/(length*length)));
            double distance=Math.hypot(x-a.centre().x()-t*dx,z-a.centre().z()-t*dz);
            if(distance<best){best=distance;value=a.value()+t*(b.value()-a.value());width=a.halfWidth()+t*(b.halfWidth()-a.halfWidth());along=prefix+t*length;dxBest=dx/length;dzBest=dz/length;}
            prefix+=length;
        }
        return new Sample(value,best,width,along,total,dxBest,dzBest);
    }
    public static double thickness(List<Section> sections,int x,int z){var s=sample(sections,x,z);double r=s.distance()/s.halfWidth();return r>=1?0:s.value()*.5*(1+Math.cos(Math.PI*r));}
    static double distance(Point a,Point b){return Math.hypot((double)a.x()-b.x(),(double)a.z()-b.z());}
    static void finite(double... values){for(double v:values)if(!Double.isFinite(v))throw new IllegalArgumentException("Non-finite profile input");}
}
