package com.geolab.worldgen.v3;

/** Private, dimensionless cirque geometry. Positive u points to the inherited
 * receiving valley, not an arbitrary map direction. These bounded coefficients
 * are teaching proxies, not a calibrated glacial erosion law. Water and deposits
 * are deliberately not inputs: the actual surviving host determines the spill.
 */
public final class CirqueMorphology {
    private CirqueMorphology() {}
    public record Shape(double lowPoint,double rearLength,double foreLength,
                        double leftWidth,double rightWidth,double bend,
                        double relief,double headwallPower,double sillRise) {
        public Shape {
            bounded(lowPoint,-.35,.15);bounded(rearLength,.65,1.3);bounded(foreLength,.85,1.6);
            bounded(leftWidth,.65,1.35);bounded(rightWidth,.65,1.35);bounded(bend,-.2,.2);
            bounded(relief,.12,.36);bounded(headwallPower,2,3.5);bounded(sillRise,0,16);
        }
        public double height(double u,double v,double radius,double ellipse,double slope) {
            double along=u-lowPoint;
            double a=along/(along<0?rearLength:foreLength);
            // A bent axis and independent lateral resistance replace a radial
            // flat tray. Squared terms meet with zero slope at the low point.
            double center=bend*Math.tanh(along)*Math.tanh(along);
            double cross=v/ellipse-center;
            double widening=1+.12*Math.tanh(along);
            double b=cross/((cross<0?leftWidth:rightWidth)*widening);
            double longRise=along<0?Math.pow(-a,headwallPower):a*a;
            double lateral=b*b*(1+.18*b*b);
            return radius*slope*relief*(longRise+lateral);
        }
    }
    /** Independent event draws modify inherited length, lateral resistance and
     * retention. No shared variant quota and no requirement to form a lake. */
    public static Shape inherited(double rock,double ice,double joints,double relativeStrike,
                                  double lengthDraw,double sideDraw,double retentionDraw) {
        bounded(rock,0,1);bounded(ice,0,1);bounded(joints,0,1);
        bounded(lengthDraw,0,1);bounded(sideDraw,0,1);bounded(retentionDraw,0,1);
        if(!Double.isFinite(relativeStrike))throw new IllegalArgumentException("Nonfinite strike");
        double contrast=Math.sin(2*relativeStrike)*joints*.22;
        return new Shape(-.25+.25*lengthDraw,.78+.27*rock,
                1.02+.44*ice*lengthDraw,1+contrast,.98-contrast,
                (sideDraw-.5)*.24*joints,.15+.10*rock,2.2+.8*rock,
                retentionDraw<.18?0:2+12*rock*retentionDraw);
    }
    public static Shape neutral(){return new Shape(-.1,1,1.2,1,1,0,.22,2.6,6);}
    private static void bounded(double v,double min,double max) {
        if(!Double.isFinite(v)||v<min||v>max)throw new IllegalArgumentException("Invalid cirque morphology coefficient");
    }
}
