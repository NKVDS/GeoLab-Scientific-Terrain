package com.geolab.worldgen.v3;

/** Shared compact whole-bed/local-hollow proposal in the inherited flow frame.
 * Parent asymmetry and bending are reused, not redrawn independently per child.
 * All coefficients are bounded geometric proxies, not measured erosion rates. */
public final class GlacialAbrasionProfile {
    private GlacialAbrasionProfile(){}
    public static double weight(double u,double v,CirqueMorphology.Shape parent,int power){
        if(Math.abs(u)>=1||Math.abs(v)>=1)return 0;
        double low=parent.lowPoint()*.55;
        // This monotone warp fixes both ends at +/-1; the inherited low point
        // can move inside the footprint without leaking outside query bounds.
        double a=u-low*(1-u*u);
        double maxLength=Math.max(parent.rearLength(),parent.foreLength());
        a/=a<0?parent.rearLength()/maxLength:parent.foreLength()/maxLength;
        double bend=parent.bend()*.8*(1-u*u);
        double b=v-bend*(1-v*v);
        double maxWidth=Math.max(parent.leftWidth(),parent.rightWidth());
        b/=b<0?parent.leftWidth()/maxWidth:parent.rightWidth()/maxWidth;
        double radius=a*a+b*b;if(radius>=1)return 0;
        return Math.pow(1-radius,power);
    }
}
