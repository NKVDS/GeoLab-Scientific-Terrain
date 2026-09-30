package com.geolab.worldgen.v3;

import java.util.List;
import static com.geolab.worldgen.v3.ScientificTerrainV3.Deposit;

/** Private receiving-footprint estimate from real distributed source lanes and
 * measured slope change. Coefficients are bounded teaching proxies, not a
 * calibrated runout law. No seed, water target or variant quota enters here. */
public final class TalusFootprint {
    public record Dimensions(double length,double width) {}
    private TalusFootprint() {}
    public static Dimensions cone(Deposit source,double distance,double sourceSlope,double receivingSlope){
        if(source==null||source.cover()!=ScientificTerrainV3.Cover.ROCK
                ||!Double.isFinite(source.length())||source.length()<1||source.length()>30
                ||!Double.isFinite(source.width())||source.width()<1||source.width()>24
                ||!Double.isFinite(distance)||distance<60||distance>180
                ||!Double.isFinite(sourceSlope)||sourceSlope<=0||!Double.isFinite(receivingSlope)||receivingSlope<0)
            throw new IllegalArgumentException("Invalid concentrated runout facts");
        double retained=Math.min(1,receivingSlope/sourceSlope);
        // Source support and measured slope retention set the receiving envelope.
        // The material ledger, not this estimate, sets its affordable thickness.
        return new Dimensions(source.length()+distance*.08*(1+retained),
                source.width()+distance*.04*(2-retained));
    }
    public static Dimensions apron(List<Deposit> sources,double axis,double distance,
                                   double sourceSlope,double receivingSlope){
        if(sources==null||sources.size()<2||!Double.isFinite(axis)||!Double.isFinite(distance)||distance<60||distance>180
                ||!Double.isFinite(sourceSlope)||sourceSlope<=0||!Double.isFinite(receivingSlope)||receivingSlope<0)
            throw new IllegalArgumentException("Invalid distributed runout facts");
        double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY,sourceWidth=0;
        for(var source:sources){
            double lateral=-Math.sin(axis)*source.x()+Math.cos(axis)*source.z();
            min=Math.min(min,lateral);max=Math.max(max,lateral);sourceWidth+=source.width();
        }
        // Preserve the inherited feeding breadth, with modest downstream spread.
        // An old universal 52-block half-width reserved unrelated adjacent ground
        // even when the actual source lanes needed much less of the footslope.
        double width=(max-min)*.5+sourceWidth/sources.size()+distance*.04;
        if(width<16||width>60)throw new IllegalArgumentException("Distributed source span outside local support");
        double retainedGradient=Math.min(1,receivingSlope/sourceSlope);
        double length=Math.min(width/1.6,12+distance*.06*(1+retainedGradient));
        return new Dimensions(length,width);
    }
}
