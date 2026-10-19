package com.geolab.worldgen.natural;

import java.util.List;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Independent exact crossing-contact integrals, not accepted geological history. */
public final class SparseContactDisplacementTest {
    private static int checks;
    private static final Arithmetic A=new Arithmetic(8192,n -> {});
    private static Vertex v(double x,double z){return new Vertex(A.of(x),A.of(z),ZERO,ZERO,ZERO,ZERO);}
    private static Window w(double x,double z,double low,double high){return new Window(A.of(x),A.of(z),A.of(x+1),A.of(z+1),A.of(low),A.of(high));}
    public static void main(String[] args) {
        for(double offset:new double[]{0,30_000_000})for(double epsilon:new double[]{.25,.03125,Math.ulp(1d)}) {
            var first=List.of(v(offset,offset),v(offset+1,offset),v(offset+1,offset+1));
            var second=List.of(v(offset,offset),v(offset+1,offset+1),v(offset,offset+1));
            var a=prepareContactDifference(prepareHorizontal(first,w(offset,offset,0,2),A),List.of(A.of(1-epsilon),A.of(1+epsilon),A.of(1+epsilon)),List.of(ONE,ONE,ONE),A);
            var b=prepareContactDifference(prepareHorizontal(second,w(offset,offset,0,2),A),List.of(A.of(1-epsilon),A.of(1+epsilon),A.of(1-epsilon)),List.of(ONE,ONE,ONE),A);
            for(double[] slab:new double[][]{{0,2},{0,1},{1,2},{-2,0},{2,3}}) {
                var left=contactDisplacement(a,A.of(slab[0]),A.of(slab[1]),A);var right=contactDisplacement(b,A.of(slab[0]),A.of(slab[1]),A);
                Q phase=A.add(left.phaseOnly(),right.phaseOnly()),source=A.add(left.sourceOnly(),right.sourceOnly());
                Q expectedPhase=slab[0]>=2||slab[1]<=1?ZERO:A.div(A.of(epsilon),A.of(4));
                Q expectedSource=slab[1]<=0||slab[0]>=1?ZERO:A.div(A.of(epsilon),A.of(4));
                check(phase.equals(expectedPhase)&&source.equals(expectedSource),"closed-form square crossing positive/negative displacement, translation and clipped Y");
                check(phase.signum()>=0&&source.signum()>=0,"nonnegative directional displacements");
            }
            var full=contactDisplacement(a,ZERO,A.of(2),A);var other=contactDisplacement(b,ZERO,A.of(2),A);
            check(A.add(full.phaseOnly(),other.phaseOnly()).equals(A.add(full.sourceOnly(),other.sourceOnly())),"signed integral zero really exercised");
            check(A.add(full.phaseOnly(),other.phaseOnly()).signum()>0,"zero signed integral cannot erase local mismatch");
        }
        var original=List.of(v(0,0),v(1,0),v(0,1));var horizontal=prepareHorizontal(original,w(0,0,-1,1),A);
        var diagonal=prepareContactDifference(horizontal,List.of(ZERO,ONE,ZERO),List.of(ZERO,ZERO,ONE),A);
        var fullDiagonal=contactDisplacement(diagonal,ZERO,ONE,A);
        check(fullDiagonal.phaseOnly().equals(A.div(ONE,A.of(12)))&&fullDiagonal.sourceOnly().equals(A.div(ONE,A.of(12))),"independent simplex integral of abs(x-z) is1/6, not abs of zero signed integral");
        var partialDiagonal=contactDisplacement(diagonal,A.of(.25),A.of(.75),A);
        Q partial=A.div(A.of(11),A.of(192));
        check(partialDiagonal.phaseOnly().equals(partial)&&partialDiagonal.sourceOnly().equals(partial),"independent clipped-Y integral of symmetric contact difference is11/96");
        var clippedWindow=new Window(A.of(.25),A.of(.25),A.of(.75),A.of(.75),ZERO,ONE);
        var diagonalClip=prepareContactDifference(prepareHorizontal(original,clippedWindow,A),List.of(ZERO,ONE,ZERO),List.of(ZERO,ZERO,ONE),A);
        var clipped=contactDisplacement(diagonalClip,ZERO,ONE,A);
        check(clipped.phaseOnly().equals(A.div(ONE,A.of(96)))&&clipped.sourceOnly().equals(A.div(ONE,A.of(96))),"independent horizontal clipped simplex displacement is1/48");
        var tiny=prepareContactDifference(horizontal,List.of(A.of(-Double.MIN_VALUE),A.of(Double.MIN_VALUE),A.of(Double.MIN_VALUE)),List.of(ZERO,ZERO,ZERO),A);
        var positive=contactDisplacement(tiny,A.of(-1),ONE,A);
        check(positive.phaseOnly().signum()>0&&positive.sourceOnly().signum()>0,"subnormal affine contact crossing retained exactly");
        var same=prepareContactDifference(horizontal,List.of(ZERO,ONE,A.of(.5)),List.of(ZERO,ONE,A.of(.5)),A);
        check(contactDisplacement(same,A.of(-1),A.of(2),A).equals(new ContactDisplacement(ZERO,ZERO)),"identical contacts have exact zero displacement");
        for(double shift:new double[]{-2,-.25,.25,2}) {
            var constant=prepareContactDifference(horizontal,List.of(A.of(shift),A.of(shift),A.of(shift)),List.of(ZERO,ZERO,ZERO),A);
            var measured=contactDisplacement(constant,A.of(-10),A.of(10),A);Q expected=A.div(A.of(Math.abs(shift)),A.of(2));
            check((shift>0?measured.phaseOnly():measured.sourceOnly()).equals(expected),"constant contact difference independent triangle area oracle");
            check((shift>0?measured.sourceOnly():measured.phaseOnly()).equals(ZERO),"constant order has no invented opposite displacement");
        }
        System.out.println("CONTACT_DISPLACEMENT_KERNEL_OK checks="+checks+" independent_rational_oracles=true signed_zero_positive_mismatch=true translated=true clipped_y=true subnormal=true synthetic_kernel=true accepted_history=false native=false publication=false");
    }
    private static void check(boolean value,String reason){checks++;if(!value)throw new AssertionError(reason);}
}
