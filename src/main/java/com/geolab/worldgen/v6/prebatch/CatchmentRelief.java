// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.prebatch;

import java.util.concurrent.atomic.AtomicReferenceArray;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.*;
import static com.geolab.worldgen.v6.prebatch.FrozenPreBatchTile.CELL_STEP_M;

/**
 * Structure before water. Read the extrema of a folded basement across strike, then the
 * divides and lows along each syncline. Knots bound the spatial search, not feature count.
 * All intermediate caches are disposable and keyed in world coordinates.
 */
public final class CatchmentRelief {
    private final long seed;
    private final boolean east, fault, plateau;
    private final double tilt, base, relief;
    private final V6GeophysicalFieldSampler fields;
    private final Strain folds;
    private final AtomicReferenceArray<Tract> tracts=new AtomicReferenceArray<>(16);
    private final AtomicReferenceArray<Station> stations=new AtomicReferenceArray<>(512);
    private final AtomicReferenceArray<Sample> samples=new AtomicReferenceArray<>(512);
    private final AtomicReferenceArray<Fan> fans=new AtomicReferenceArray<>(128);

    /** A low and its two bounding highs, in one curvilinear coordinate. */
    public record Lobe(int left,int low,int right,double depth,double leftLoad,double rightLoad) {
        public int divide(double u) { return u<low ? left : right; }
        public int span(double u) { return Math.abs(low-divide(u)); }
        double fraction(double u) { return Math.abs(u-low)/span(u); }
        double load(double u) { return u<low ? leftLoad : rightLoad; }
    }

    // Knots sample correlated rock support. An uninterrupted run of rising support
    // produces only one flank, however many samples it covers.
    private static final class Strain {
        final long key;
        final int scale;
        private final AtomicReferenceArray<Band> bands=new AtomicReferenceArray<>(64);
        private record Band(int k,Lobe lobe) {}
        Strain(long key,int scale) { this.key=key; this.scale=scale; }
        private double load(int i) {
            double a=signedDouble(mix64(key+i));
            double b=signedDouble(mix64(key+i-1))+signedDouble(mix64(key+i+1));
            return 0.5+0.5*(0.67*a+0.165*b);
        }
        private int knot(int i) {
            double lo=load(i-1),mid=load(i),hi=load(i+1);
            double curvature=lo+hi-2*mid;
            double shift=curvature==0 ? 0 : Math.clamp(0.5*(lo-hi)/curvature,-0.37,0.37);
            return i*scale+(int)Math.round(shift*scale);
        }
        private boolean rising(int i) { return load(i+1)>load(i); }
        Lobe at(double u) {
            int k=(int)Math.floor(u/scale);
            if (knot(k)>u) k--;
            else if (knot(k+1)<=u) k++;
            var old=bands.get(k&63);
            if (old!=null && old.k==k) return old.lobe;
            int low=k;
            if (rising(k)) {
                while (rising(low-1)) low=advance(low,-1,k);
            } else {
                while (!rising(low)) low=advance(low,1,k);
            }
            int left=low-1,right=low+1;
            while (!rising(left-1)) left=advance(left,-1,k);
            while (rising(right)) right=advance(right,1,k);
            var result=new Lobe(knot(left),knot(low),knot(right),load(low),load(left),load(right));
            bands.set(k&63,new Band(k,result));
            return result;
        }
        private static int advance(int index,int direction,int start) {
            if (Math.abs(index-start)>=64) throw new IllegalStateException("Unbounded structural survey at "+start);
            return index+direction;
        }
    }

    private record Tract(int id,Strain profile,Strain gullies,long key) {}
    public record Axis(Lobe transverse,Lobe profile,int s,double centre,double baseM,
                       double elevationM,double slope,double confinement,double widthM) {
        public int divide() { return profile.divide(s); }
        public int low() { return profile.low; }
        public double reliefFraction() { return profile.fraction(s); }
    }
    private record Station(int s,int id,Axis axis) {}
    private record Sample(int x,int z,Section section) {}
    private record Fan(int belt,int key,Inlet inlet) {}

    /** The tributary is rooted at the receiving low. The upper divide is shared with the next valley. */
    public record Inlet(Axis mouth,Lobe saddle,int side,double reach,double rise,double skew,double width,
                        double weakness,long key) {
        public double station(double r) {
            double offset=skew*r/(1+r/Math.max(width,reach*0.16));
            double bend=gradientNoise2D(key,r/192,0)*29+gradientNoise2D(key+1,r/51,0)*6;
            return mouth.s+offset+bend;
        }
        public double climb(double r) {
            double f=Math.max(0,r/reach);
            return rise*f*(0.11+0.89*f);
        }
    }

    public record Section(Axis axis,Inlet inlet,boolean lateral,double along,double across,
                          double width,double confinement,double slope,double gradeM,
                          double weight,double valleyM,double thalweg,double radius,
                          double hollow,double junction,double bar,double shelter) {
        public double bed(double bedrock) { return lerp(bedrock,valleyM,weight); }
        public boolean floor() { return weight==1 && Math.abs(across)<=Math.max(width,radius*1.6); }
        public double length() { return lateral ? inlet.reach : axis.profile.span(axis.s); }
        public double catchmentWidth() {
            return lateral ? inlet.saddle.right-inlet.saddle.left : axis.transverse.right-axis.transverse.left;
        }
        public double upstream() { return lateral ? Math.max(0,inlet.reach-along) : Math.abs(axis.s-axis.divide()); }
        public double edge() { return Math.max(0,Math.abs(across)-width); }
    }

    CatchmentRelief(V6GeophysicalFieldSampler fields,boolean plateau,boolean fault) {
        this.fields=fields;
        this.plateau=plateau;
        this.fault=fault;
        seed=mix64(fields.worldSeed()^0x916baa33L);
        double strike=unitDouble(mix64(seed))*Math.PI;
        east=Math.abs(Math.cos(strike))>=Math.abs(Math.sin(strike));
        tilt=0.56*(east ? Math.tan(strike) : 1/Math.tan(strike));
        var env=fields.envelope();
        relief=env.maxIsostaticBaseM()-env.minIsostaticBaseM();
        base=env.minIsostaticBaseM()+relief*(plateau ? 0.27 : fault ? 0.14 : 0.09);
        double root=env.maxCrustThicknessKm()-env.minCrustThicknessKm();
        folds=new Strain(seed^0x883b1L,(int)Math.round(CELL_STEP_M*(root+1)*(plateau ? 1.58 : fault ? 0.98 : 1.22)));
    }

    public int station(int x,int z) { return east ? x : z; }
    public int transverse(int x,int z) { return east ? z : x; }
    public int x(int s,int t) { return east ? s : t; }
    public int z(int s,int t) { return east ? t : s; }
    double normalX() { return (east ? -tilt : 1)/Math.hypot(1,tilt); }
    double normalZ() { return (east ? 1 : -tilt)/Math.hypot(1,tilt); }

    private double drift(double s) {
        return tilt*s + 490*gradientNoise2D(seed+6,s/4550,0.31)+108*gradientNoise2D(seed+9,s/891,0.71);
    }
    private double warp(double s,double u) {
        return 148*gradientNoise2D(seed+12,s/1320,u/2570)+28*gradientNoise2D(seed+10,s/286,u/1550);
    }
    private double cross(double s,double t) {
        double u=t-drift(s);
        return u-warp(s,u);
    }
    public double centre(Lobe fold,int s) {
        double u=fold.low;
        // Inverse of the small lateral warp for locating PG witnesses.
        return drift(s)+u+warp(s,u+warp(s,u));
    }
    public Lobe foldAt(int x,int z) { return folds.at(cross(station(x,z),transverse(x,z))); }

    double support(double x,double z) {
        double s=east ? x : z, u=cross(s,east ? z : x);
        var f=folds.at(u);
        double root=smoothRamp(0,1,f.fraction(u));
        return lerp(0.18*f.depth,0.72+0.28*f.load(u),root);
    }
    double faultDistance(double x,double z) {
        double u=cross(east ? x : z,east ? z : x);
        var f=folds.at(u);
        return u-f.divide(u);
    }
    private Tract tract(Lobe fold) {
        int i=(int)mix64(fold.low)&15;
        var old=tracts.get(i);
        if (old!=null && old.id==fold.low) return old;
        long key=mix64(seed+fold.low);
        double root=(fold.leftLoad+fold.rightLoad)*0.5-fold.depth;
        double breadth=Math.sqrt((fold.right-fold.left)*(double)CELL_STEP_M);
        var t=new Tract(fold.low,new Strain(key,(int)Math.max(CELL_STEP_M,breadth*(3.5+root))),
                new Strain(key+17,(int)Math.max(CELL_STEP_M,breadth*(fault ? 0.40 : 0.52+0.25*root))),key);
        tracts.set(i,t);
        return t;
    }

    public Axis axis(Lobe fold,int s) {
        int slot=((int)mix64(fold.low)+s)&511;
        var cached=stations.get(slot);
        if (cached!=null && cached.id==fold.low && cached.s==s) return cached.axis;
        var t=tract(fold);
        var p=t.profile.at(s);
        double floor=base+0.19*relief*p.depth;
        double head=base+relief*((plateau ? 0.25 : 0.36)+0.27*p.load(s));
        double f=p.fraction(s);
        double rise=head-floor;
        double grade=floor+rise*f*(0.19+0.81*f);
        double slope=rise*(0.19+1.62*f)/p.span(s);
        double narrow=smoothRamp(-0.75,0.74,gradientNoise2D(t.key+5,s/891.0,0.84)
                +0.52*gradientNoise2D(t.key+9,s/169.0,0.29)+(fault ? 0.20 : plateau ? -0.24 : 0));
        double width=Math.sqrt(fold.right-fold.left)*(0.38-0.29*narrow)*(1-0.42*f);
        var axis=new Axis(fold,p,s,centre(fold,s),floor,grade,slope,narrow,width);
        stations.set(slot,new Station(s,fold.low,axis));
        return axis;
    }

    public Lobe saddle(Lobe fold,int s) { return tract(fold).gullies.at(s); }

    public Inlet inlet(Lobe fold,int s) {
        var t=tract(fold);
        var saddle=t.gullies.at(s);
        int slot=(int)hashCoords(seed,saddle.low,fold.low)&127;
        var old=fans.get(slot);
        if (old!=null && old.belt==fold.low && old.key==saddle.low) return old.inlet;
        var a=axis(fold,saddle.low);
        var first=proposal(a,saddle,-1);
        var other=proposal(a,saddle,1);
        var chosen=first==null ? other : other==null ? first
                : first.weakness*first.rise>other.weakness*other.rise ? first : other;
        fans.set(slot,new Fan(fold.low,saddle.low,chosen));
        return chosen;
    }

    private Inlet proposal(Axis a,Lobe saddle,int side) {
        double flank=a.transverse.span(a.transverse.low+side);
        double available=Math.min(saddle.low-saddle.left,saddle.right-saddle.low);
        double concentration=Math.min(saddle.leftLoad,saddle.rightLoad)-saddle.depth;
        if (concentration<=0 || available<=a.widthM || Math.abs(a.s-a.divide())<a.widthM*2) return null;
        double shoulder=flank*0.53;
        int t=(int)Math.round(a.centre+side*shoulder);
        int x=x(a.s,t),z=z(a.s,t);
        var crust=fields.crustAt(x,z);
        var stress=fields.stressAt(x,z);
        var rock=fields.lithologyAt(x,(int)Math.round(crust.isostaticBaseElevationM()),z);
        double strength=smoothRamp(70,220,rock.ucsMpa());
        double cleavage=Math.max(stress.shearProximity(),stress.thrustProximity());
        double weakness=0.48*(1-strength)+0.32*cleavage+0.20*smoothRamp(15,53,rock.beddingDipDeg());
        double rise=crust.isostaticBaseElevationM()-a.elevationM;
        if (rise<=0 || concentration+weakness*0.60<0.31) return null;
        double reach=flank*(0.33+0.28*weakness+0.12*concentration);
        double aspect=(east ? Math.cos(stress.jointStrikeRad()) : Math.sin(stress.jointStrikeRad()));
        double skew=-Integer.signum(a.low()-a.s)*(0.46+0.24*aspect*side);
        double width=Math.sqrt(available)*(0.20+0.40*weakness);
        if (reach<=width*3 || available<width*4) return null;
        return new Inlet(a,saddle,side,reach,Math.min(rise,reach*0.28),skew,width,weakness,
                hashCoords(seed,a.s,a.transverse.low));
    }

    public Section at(int x,int z) {
        int i=(x&31)+(z&15)*32;
        var prev=samples.get(i);
        if (prev!=null && prev.x==x && prev.z==z) return prev.section;
        var p=project(x,z);
        samples.set(i,new Sample(x,z,p));
        return p;
    }

    private Section project(int x,int z) {
        int s=station(x,z),t=transverse(x,z);
        var fold=foldAt(x,z);
        var a=axis(fold,s);
        double v=t-a.centre, distance=Math.abs(v);
        var j=inlet(fold,s);
        double r=j==null ? 0 : (t-j.mouth.centre)*j.side;
        double w=j==null ? Double.POSITIVE_INFINITY : s-j.station(Math.max(0,r));
        double buffer=Math.min(fold.span(t<a.centre ? fold.low-1 : fold.low+1)*0.76,
                Math.sqrt(fold.right-fold.left)*(plateau ? 5.8 : 7.4));
        double main=1-smoothRamp(a.widthM+12,buffer,distance);
        double side=0,join=0;
        if (j!=null) {
            double rest=Math.min(j.saddle.right-s,s-j.saddle.left);
            double left=j.saddle.low-j.saddle.left,right=j.saddle.right-j.saddle.low;
            double acrossSupport=Math.min(Math.sqrt(j.reach)*15,2*left*right/(left+right));
            side=(1-smoothRamp(j.width+8,acrossSupport,Math.abs(w)))
                    *smoothRamp(0,acrossSupport*0.38,rest)
                    *smoothRamp(-j.width,0,r)*(1-smoothRamp(j.reach,j.reach+buffer*0.55,r));
            join=(1-smoothRamp(j.width,j.width*4,Math.abs(s-j.mouth.s)))
                    *(1-smoothRamp(a.widthM,a.widthM*3,distance));
        }
        if (main==0 && side==0) return null;
        long key=tract(fold).key;
        double asymmetry=gradientNoise2D(key+27,x/65.0,z/79.0);
        double braid=gradientNoise2D(key+19,s/154.0,0.48);
        double frac=a.reliefFraction(),narrow=a.confinement;
        double width=a.widthM*(1+0.26*asymmetry+0.32*join);
        double wavelength=2.8*Math.sqrt(fold.right-fold.left);
        double axisBend=gradientNoise2D(key+43,s/wavelength,0.62)
                +0.22*gradientNoise2D(key+45,5*s/wavelength,0.43);
        double bend=axisBend*Math.min(width*0.45,wavelength*0.052)*(1-join);
        // Spacing follows the local valley width. Lateral roughness shares
        // the same field on both sides of the channel junction.
        double riffle=gradientNoise2D(key+78,s/19.0,0.33);
        double spurRelief=gradientNoise2D(key+64,x/16.0,z/14.0);
        double opening=1+0.24*riffle-0.17*spurRelief;
        double radius=Math.min(width*0.82,Math.sqrt(width)*(0.62+0.65*(1-frac))
                *(1+0.34*gradientNoise2D(key+35,s/57.0,0.48))*opening);
        radius=Math.max(1.6,radius);
        double bar=Math.max(0,Math.min((width-Math.abs(bend)-radius)*0.84,radius*3.8))
                *smoothRamp(0.08,0.6,Math.abs(braid))*(1-join)
                *(1-smoothRamp(0.035,0.11,a.slope))*(1-smoothRamp(0.65,0.91,frac));
        double d=v-bend;
        double barOffset=Math.copySign(bar,braid);
        double toe=Math.min(Math.abs(d),Math.abs(d-barOffset));
        double scour=notch(toe,radius,1.80+1.25*(1-frac)+0.64*riffle);
        double pond=1-smoothRamp(0,Math.max(1,width*9),Math.abs(s-a.low()));
        double hollow=pond*(1-smoothRamp(0.14,1.05,distance/Math.max(1,width)))*(1-0.7*narrow);
        double bed=a.elevationM+bank(distance,width,narrow,asymmetry)-Math.max(scour,hollow*5);
        double grade=a.elevationM, slope=a.slope;
        double along=s,across=v;
        boolean lateral=false;
        if (side>0) {
            // The tributary approach and the trunk use one receiving section.
            double f=Math.max(0,r/j.reach);
            double sw=j.width*(1-0.42*Math.min(1,f))*(1+0.21*asymmetry+0.25*join);
            double overlapMain=1-smoothRamp(width,2*width,distance);
            double farSide=smoothRamp(sw,2*sw,Math.abs(w));
            double pivot=smoothRamp(j.width*0.45,j.width*2.4,r)*(1-overlapMain*farSide);
            // Away from the two thalwegs blend the shoulders, but never import
            // a higher upstream trunk stage into a flatter approaching inlet.
            double approach=j.mouth.elevationM+j.climb(r);
            double branchGrade=lerp(Math.min(grade,approach),approach,pivot);
            branchGrade=lerp(branchGrade,grade,overlapMain*farSide);
            double spur=gradientNoise2D(j.key+41,r/24.0,0.53);
            double sr=Math.max(1.52,Math.sqrt(sw)*(0.88-0.36*Math.min(1,f))
                    *(1+0.34*spur-0.18*spurRelief));
            double clearance=Math.abs(w);
            double other=branchGrade+bank(clearance,sw,f,asymmetry)-notch(clearance,sr,2.42-0.57*f+0.48*spur);
            // The remote sidewall of an oblique tributary cannot lower the
            // opposite bank of its receiver upstream of their common bed.
            side*=1-overlapMain*farSide;
            // Outside the tributary section, use its outer slope only. The
            // downstream low cannot incise a second channel across the bench.
            if (clearance>sw && distance<=width) other=Math.max(other,grade);
            double weight=Math.max(main,side);
            double overlap=Math.min(main,side)/weight;
            double intersection=Math.min(bed,other);
            lateral=main==0 || r>0 && other<bed && toe>radius*0.57
                    && (clearance<=sw || distance>width && side>=main);
            bed=lerp(main>=side ? bed : other,intersection,overlap);
            if (lateral) {
                grade=branchGrade;
                width=sw;
                radius=sr;
                narrow=smoothRamp(0,1,f);
                slope=j.rise/j.reach*(0.11+1.78*f);
                toe=clearance;
                along=Math.max(0,r);
                across=w;
                barOffset=0;
                hollow=0;
            }
        }
        double weight=Math.max(main,side);
        double rough=smoothRamp(width*0.55,width*2.7,Math.abs(across));
        bed+=rough*(2.7*asymmetry+1.4*gradientNoise2D(key+32,x/12.0,z/17.0));
        return new Section(a,j,lateral,along,across,width,narrow,slope,grade,weight,bed,
                toe,radius,hollow,join,barOffset,asymmetry);
    }

    private static double notch(double offset,double radius,double depth) {
        return depth*(1-smoothRamp(0.45,1.32,offset/radius));
    }

    private double bank(double distance,double width,double confinement,double asymmetry) {
        double wall=Math.max(0,distance-width);
        double rise=wall*(plateau ? 0.43 : 0.75)*(0.42+0.55*Math.min(1,confinement));
        double slope=(0.035+0.18*confinement)*(1+0.36*asymmetry);
        return Math.min(distance,width)*slope+rise*smoothRamp(0,96,wall);
    }
}
