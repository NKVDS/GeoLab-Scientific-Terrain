// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.prebatch;

import java.util.concurrent.atomic.AtomicReferenceArray;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.*;

/**
 * Structural lows and intervening uplifts, shared by the regional potential and metre bed.
 * A station is a world coordinate along strike. Successive divides share the same saddle
 * from either side. Each lateral valley inherits its elevation from its own junction.
 */
public final class RangeNetwork {
    private static final int SPACING = 6600;
    private static final int HALF = 10400;
    private static final int FORK = 1980;
    private final long seed;
    private final boolean east, plateau, fault;
    private final double tilt, base, span;
    private final int offset;
    private final AtomicReferenceArray<Axis> axes = new AtomicReferenceArray<>(512);
    private final AtomicReferenceArray<Sample> samples = new AtomicReferenceArray<>(512);
    private final AtomicReferenceArray<Fork> forks = new AtomicReferenceArray<>(32);
    private record Sample(int x,int z,Section section) {}
    private record Fork(int belt,int index,Junction junction) {}

    public record Axis(int belt, int station, double centre, int low, int divide,
                       double bottom, double gradeM, double confinement, double position) {
        public int direction() { return Integer.compare(low, station); }
    }

    public record Junction(int station, int side, double origin, int length, double skew, long key) {
        public double centre(double r) {
            double sweep=Math.copySign(0.32+0.38*unitDouble(mix64(key+57)),skew)*r/(1+r/63);
            return station + skew*r + sweep + 42*bend(key,r,395) + 9*bend(key+1,r,92) + 2*bend(key+2,r,21);
        }
        private static double bend(long key,double r,int scale) {
            return wave(key,r,scale) - wave(key,0,scale);
        }
    }

    public record Section(Axis axis, Junction junction, boolean branch, double along, double across,
                          double gradeM, double rockM, double weight, double halfWidth,
                          double floodWidth, double thalweg, double bar, double hollow,
                          double junctionWeight) {
        public double bed(double inherited) { return lerp(inherited,rockM,weight); }
        public boolean floor() { return weight == 1 && Math.abs(across) <= floodWidth + 7; }
        public double sourceDistance() {
            return branch ? junction.length - along : Math.abs(axis.station-axis.divide);
        }

        /** Recurrent scour remobilises the upper gravel on low benches. No retaining fill. */
        public int sediment(int rock,int datum) {
            if (rock+2<=datum || thalweg<halfWidth*0.94 || hollow>0.22)
                return Math.clamp(datum-1-rock,0,2);
            return 2;
        }
    }

    RangeNetwork(V6GeophysicalFieldSampler fields, boolean plateau, boolean fault) {
        seed = fields.worldSeed() ^ 0x261ab017L;
        this.plateau = plateau;
        this.fault = fault;
        // Strike is independent of the weather on the day the world is created.
        double strike = unitDouble(mix64(seed+8))*Math.PI;
        east = Math.abs(Math.cos(strike)) >= Math.abs(Math.sin(strike));
        tilt = 0.64*(east ? Math.tan(strike) : 1/Math.tan(strike));
        offset = (int)(signedDouble(mix64(seed+1))*SPACING*0.5);
        var env = fields.envelope();
        span = env.maxIsostaticBaseM()-env.minIsostaticBaseM();
        base = env.minIsostaticBaseM() + span*(plateau ? 0.27 : fault ? 0.12 : 0.09);
    }

    public int station(int x,int z) { return east ? x : z; }
    public int transverse(int x,int z) { return east ? z : x; }
    public int x(int s,int t) { return east ? s : t; }
    public int z(int s,int t) { return east ? t : s; }
    public double normalX() { return (east ? -tilt : 1)/Math.hypot(1,tilt); }
    public double normalZ() { return (east ? 1 : -tilt)/Math.hypot(1,tilt); }

    // Shared C2 control points. The derivative is bounded by 3.75 / scale.
    private static double wave(long salt,double s,int scale) {
        int n = (int)Math.floor(s/scale);
        return lerp(signedDouble(mix64(salt+n)),signedDouble(mix64(salt+n+1)),
                quinticSmoothstep(s/scale-n));
    }

    private double frame(double s) {
        return offset + tilt*s + 540*wave(seed+2,s,6010) + 93*wave(seed+3,s,1280);
    }

    private double trough(int belt,double s) {
        long h = mix64(seed+29L*belt);
        return frame(s) + belt*SPACING + 405*signedDouble(h)
                + 192*wave(h+5,s,2870) + 37*wave(h+7,s,568);
    }

    public int belt(int s,int t) { return (int)Math.floor((t-frame(s))/SPACING+0.5); }
    public int forkIndex(int station) { return Math.floorDiv(station,FORK); }

    /** Broad paired flanks. Use the actual neighbouring troughs across the interfluve. */
    double support(double x,double z) {
        double s=east ? x : z, t=east ? z : x;
        int i=(int)Math.floor((t-frame(s))/SPACING+0.5);
        double a=trough(i,s);
        int side=t>a ? 1 : -1;
        double b=trough(i+side,s);
        double f=Math.abs((t-a)/(b-a));
        double crest=0.5+0.115*wave(mix64(seed+Math.min(i,i+side)),s,4600);
        double d=side>0 ? f : 1-f;
        return smoothRamp(0,1,d<crest ? d/crest : (1-d)/(1-crest));
    }

    private int control(int belt,int n) {
        return n*HALF + (int)(0.30*HALF*signedDouble(hashCoords(seed+17,belt,n)))
                + (int)(HALF*signedDouble(mix64(seed+51L*belt)));
    }

    public Axis axis(int belt,int s) {
        int slot=(s & 255)+256*(belt & 1);
        var prev=axes.get(slot);
        if (prev!=null && prev.station==s && prev.belt==belt) return prev;
        int k=Math.floorDiv(s,HALF);
        while (s<control(belt,k)) k--;
        while (s>=control(belt,k+1)) k++;
        int lowIndex=k+(k&1), highIndex=k+1-(k&1);
        int low=control(belt,lowIndex), high=control(belt,highIndex);
        double bottom=base+0.095*span*unitDouble(hashCoords(seed+11,belt,lowIndex));
        double top=base+span*((plateau ? 0.31 : 0.43)+0.16*unitDouble(hashCoords(seed+11,belt,highIndex)));
        double f=(s-low)/(double)(high-low);
        double grade=lerp(bottom,top,f*(0.18+0.82*f));
        long key=mix64(seed+137L*belt);
        double narrow=smoothRamp(-0.86,0.92,0.75*wave(key+1,s,570)+0.45*wave(key+2,s,135)
                +(fault ? 0.24 : plateau ? -0.18 : 0));
        double t=trough(belt,s) + 9*wave(key+4,s,137) + 2.6*wave(key+5,s,39);
        var axis=new Axis(belt,s,t,low,high,bottom,grade,narrow,f);
        axes.set(slot,axis);
        return axis;
    }

    public Junction junction(int belt,int k) {
        int slot=(belt&3)*8+(k&7);
        var previous=forks.get(slot);
        if (previous!=null && previous.belt==belt && previous.index==k) return previous.junction;
        long h=hashCoords(seed+31,belt,k);
        int s=k*FORK+(int)(FORK*(0.5+0.19*signedDouble(h)));
        var a=axis(belt,s);
        // A lateral watershed cannot enter across the axial divide. Site the junction
        // on a flank with enough room for a graded confluence and its flood bench.
        if (Math.abs(a.divide-s)<205) {
            int side=s-k*FORK<FORK/2 ? 1 : -1;
            s=a.divide+side*205;
            a=axis(belt,s);
        }
        int length=(int)(840+800*unitDouble(mix64(h+4)));
        int side=mix64(h+2)<0 ? -1 : 1;
        double skew=-a.direction()*(0.03+0.14*unitDouble(mix64(h+3)));
        var result=new Junction(s,side,a.centre,length,skew,h);
        forks.set(slot,new Fork(belt,k,result));
        return result;
    }

    public Section at(int x,int z) {
        int slot=(x&31)+32*(z&15);
        var sample=samples.get(slot);
        if (sample!=null && sample.x==x && sample.z==z) return sample.section;
        var section=section(x,z);
        samples.set(slot,new Sample(x,z,section));
        return section;
    }

    private Section section(int x,int z) {
        int s=station(x,z), t=transverse(x,z);
        int b=belt(s,t);
        var a=axis(b,s);
        double v=t-a.centre;
        var fork=junction(b,forkIndex(s));
        double r=(t-fork.origin)*fork.side;
        double w=r>=-40 && r<=fork.length+260 ? s-fork.centre(Math.max(0,r)) : 1000;
        double lateral=1-smoothRamp(fork.length-60,fork.length+260,r);
        double sideWeight=lateral*(1-smoothRamp(36,425,Math.abs(w)))*smoothRamp(-40,0,r)
                *(1-smoothRamp(480,606,Math.abs(s-fork.station)));
        double mainWeight=1-smoothRamp(82,630,Math.abs(v));
        if (mainWeight==0 && sideWeight==0) return null;
        var mouth=axis(b,fork.station);
        double climb=Math.max(0,r)/fork.length;
        double branchGrade=mouth.gradeM + Math.max(0,r)*(0.038+(plateau ? 0.12 : 0.21)*climb);
        double reach=smoothRamp(15,85,r);
        branchGrade=lerp(a.gradeM,branchGrade,reach);
        double join=(1-smoothRamp(9,95,Math.abs(s-fork.station)))*(1-smoothRamp(5,85,Math.abs(v)));
        double mainWidth=lerp(31,7,a.confinement)*(1-0.4*a.position)+join*12;
        double branchWidth=lerp(14,5,Math.min(1,climb))+join*8;
        double tongues=gradientNoise2D(seed+76,x/37.0,z/42.0)+0.5*gradientNoise2D(seed+77,x/14.0,z/17.0);
        mainWidth*=1+0.24*tongues;
        branchWidth*=1+0.27*tongues;
        double mainRise=wall(Math.abs(v),mainWidth,a.confinement,plateau);
        double sideRise=wall(Math.abs(w),branchWidth,Math.min(1,climb),plateau);
        double mainBed=a.gradeM+mainRise, sideBed=branchGrade+sideRise;
        boolean branch=sideWeight>0 && (mainWeight==0 || r>0 && (sideBed<mainBed
                || Math.abs(w)<3.75 && Math.abs(v)>6));
        double weight=Math.max(mainWeight,sideWeight);
        double floor=branch ? sideBed : mainBed;
        if (mainWeight>0 && sideWeight>0) {
            // Fade out the weaker support before ownership of a flank changes.
            floor=lerp(mainWeight>=sideWeight ? mainBed : sideBed,Math.min(mainBed,sideBed),
                    Math.min(mainWeight,sideWeight)/weight);
        }
        double g=branch ? branchGrade : a.gradeM;
        double d=branch ? w : v;
        double flood=branch ? branchWidth : mainWidth;
        double along=branch ? Math.max(0,r) : s;
        long salt=branch ? fork.key : mix64(seed-67L*b);
        double bend=wave(salt+14,along,73)*0.67+wave(salt+15,along,28)*0.33;
        double shift=bend*Math.min(7,flood*0.36)*(1-join)+1.35*wave(salt+34,along,21)*(1-join);
        double half=branch ? 1.85+1.3*(1-Math.min(1,climb)) : 2.7+3.8*(1-a.position);
        half=Math.max(1.95,half*(1.12-0.30*a.confinement+0.26*wave(salt+16,along,56)
                +0.17*wave(salt+49,along,18)));
        double thalweg=Math.abs(d-shift);
        double bar=0;
        if (!branch && flood>14 && a.position<0.78) {
            double opening=smoothRamp(14,23,flood)*smoothRamp(-0.12,0.57,wave(salt+17,along,127))*(1-join)
                    *(1-smoothRamp(0.64,0.78,a.position))*smoothRamp(280,410,Math.abs(s-a.low));
            bar=Math.min(opening*half*1.55,Math.max(0,(flood-2*half-shift)/1.9));
            thalweg=Math.min(thalweg,Math.abs(d-shift-bar*1.9));
        }
        double hollow=branch ? 0 : (1-smoothRamp(0,280,Math.abs(s-a.low)))
                *(1-smoothRamp(0.13,1.05,Math.abs(v)/mainWidth));
        double scour=(1-smoothRamp(0.50,1.28,thalweg/half))*(branch ? 2.25 : 2.75);
        double headDistance=branch ? fork.length-along : Math.abs(s-a.divide);
        scour*=smoothRamp(65,190,headDistance);
        if (join>0 && r>0 && Math.abs(w)<5.5) {
            double tributary=2.25*(1-smoothRamp(1.6,3.7,Math.abs(w)))*smoothRamp(0,3,r);
            scour=Math.max(scour,tributary);
        }
        double cut=Math.max(scour,5.5*hollow);
        double flank=smoothRamp(flood+1,flood+36,Math.abs(d));
        floor+=flank*(4*tongues+1.15*gradientNoise2D(seed+93,x/8.0,z/11.0));
        return new Section(a,fork,branch,along,d,g,floor-1.4-cut,weight,half,flood,thalweg,bar,hollow,join);
    }

    private static double wall(double d,double width,double confinement,boolean plateau) {
        double edge=Math.max(0,d-width);
        double terrace=6*smoothRamp(3,19,edge)*(1-confinement);
        return 0.018*Math.min(width,d) + terrace
                + edge*(plateau ? 0.52 : 0.8)*(0.3+0.6*confinement)*smoothRamp(0,108,edge);
    }
}
