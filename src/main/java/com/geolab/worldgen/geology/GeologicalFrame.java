package com.geolab.worldgen.geology;

import static com.geolab.worldgen.geology.GeologicalHistory.*;
import java.util.*;

/** Invertible, volume-preserving teaching kinematics, shared by all rock and contact queries.
 * Fold is vertical shear bending, not an elastic strain/stress solution. Fault has explicit throw. */
public final class GeologicalFrame {
    public sealed interface Change permits Fold,Fault {
        String id(); int order(); Point forward(Point p); Point inverse(Point p);
        GeologicalMaterial.Structure normal(GeologicalMaterial.Structure n,Point p);
    }
    public record Fold(String id,int order,double amplitudeMetres,double wavelengthMetres,double strikeRadians) implements Change {
        public Fold { GeologicalMaterial.text(id);GeologicalMaterial.finite(amplitudeMetres,wavelengthMetres,strikeRadians);
            if(order<0||amplitudeMetres<0||wavelengthMetres<4||amplitudeMetres/wavelengthMetres>.3)throw new IllegalArgumentException("Unsupported fold kinematics"); }
        public double offset(Point p){return offset(p.x(),p.z());}
        private double offset(double x,double z){return amplitudeMetres*Math.sin(2*Math.PI*(x*Math.cos(strikeRadians)+z*Math.sin(strikeRadians))/wavelengthMetres);}
        public Point forward(Point p){return new Point(p.x(),p.y()+offset(p),p.z());}
        public Point inverse(Point p){return new Point(p.x(),p.y()-offset(p),p.z());}
        public GeologicalMaterial.Structure normal(GeologicalMaterial.Structure n,Point p){
            double d=amplitudeMetres*2*Math.PI/wavelengthMetres*Math.cos(2*Math.PI*(p.x()*Math.cos(strikeRadians)+p.z()*Math.sin(strikeRadians))/wavelengthMetres);
            double x=n.normalX()-n.normalY()*d*Math.cos(strikeRadians),y=n.normalY(),z=n.normalZ()-n.normalY()*d*Math.sin(strikeRadians),length=Math.sqrt(x*x+y*y+z*z);
            return new GeologicalMaterial.Structure(x/length,y/length,z/length,n.foliated(),n.connectedApertureMetres(),n.evidence()+"/fold="+id);
        }
    }
    public record Fault(String id,int order,double planeX,double throwMetres,double damageHalfWidthMetres,
            double connectedApertureMetres) implements Change {
        public Fault {GeologicalMaterial.text(id);GeologicalMaterial.finite(planeX,throwMetres,damageHalfWidthMetres,connectedApertureMetres);
            if(order<0||damageHalfWidthMetres<=0||connectedApertureMetres<0||connectedApertureMetres>=1)throw new IllegalArgumentException("Invalid fault displacement/damage");}
        public Point forward(Point p){return new Point(p.x(),p.y()+(p.x()>=planeX?throwMetres:0),p.z());}
        public Point inverse(Point p){return new Point(p.x(),p.y()-(p.x()>=planeX?throwMetres:0),p.z());}
        public GeologicalMaterial.Structure normal(GeologicalMaterial.Structure n,Point p){
            return Math.abs(p.x()-planeX)>damageHalfWidthMetres?n:new GeologicalMaterial.Structure(n.normalX(),n.normalY(),n.normalZ(),n.foliated(),
                    Math.max(n.connectedApertureMetres(),connectedApertureMetres),n.evidence()+"/fault-damage="+id);
        }
    }
    private final List<Change> changes;
    public GeologicalFrame(List<Change> changes){this.changes=List.copyOf(changes);int last=-1;var ids=new HashSet<String>();
        for(var c:this.changes)if(c.order()<=last||!ids.add(c.id()))throw new IllegalArgumentException("Unordered/reused deformation event");else last=c.order();}
    public static GeologicalFrame unchanged(){return new GeologicalFrame(List.of());}
    public List<Change> changes(){return changes;}
    public Point atEpoch(Point present,int order){Point p=present;for(int i=changes.size()-1;i>=0;i--){var c=changes.get(i);if(c.order()>order)p=c.inverse(p);}return p;}
    public Point present(Point historic,int order){Point p=historic;for(var c:changes)if(c.order()>order)p=c.forward(p);return p;}
    public GeologicalMaterial.Structure presentNormal(GeologicalMaterial.Structure n,Point historic,int order){return normalUntil(n,historic,order,Integer.MAX_VALUE);}
    public GeologicalMaterial.Structure normalUntil(GeologicalMaterial.Structure n,Point historic,int order,int endOrder){Point p=historic;
        for(var c:changes)if(c.order()>order&&c.order()<=endOrder){n=c.normal(n,p);p=c.forward(p);}return n;}
    public double presentY(double x,double historicY,double z,int order){return present(new Point(x,historicY,z),order).y();}
    /** Exact Y projection: these changes leave X/Z invariant. Full present() is
     * retained for point consumers and as an independent ordered-transform oracle. */
    public double projectedPresentY(double x,double historicY,double z,int order){
        if(!Double.isFinite(x)||!Double.isFinite(historicY)||!Double.isFinite(z))
            throw new IllegalArgumentException("Nonfinite geology");
        double y=historicY;
        for(var change:changes)if(change.order()>order){
            if(change instanceof Fold fold)y=y+fold.offset(x,z);
            else if(change instanceof Fault fault)y=y+(x>=fault.planeX()?fault.throwMetres():0);
            else return presentY(x,historicY,z,order);
            if(!Double.isFinite(y))throw new IllegalArgumentException("Nonfinite geology");
        }
        return y;
    }
    public String fingerprint(){return GeologicalHistory.digest("shared-geological-frame-v1",changes.toString());}
}
