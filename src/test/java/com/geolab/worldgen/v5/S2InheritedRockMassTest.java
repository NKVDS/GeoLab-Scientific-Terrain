package com.geolab.worldgen.v5;

public final class S2InheritedRockMassTest {
    private static int checks;
    public static void main(String[]args) {
        var material=new S2InheritedRockMass(73);var repeat=new S2InheritedRockMass(73);var other=new S2InheritedRockMass(74);
        double min=4,max=1;int differs=0;
        for(int z=-512;z<=512;z+=32)for(int x=-512;x<=512;x+=32) {
            var p=material.sample(x,z);check(p.verticalThicknessMetres()>1&&p.verticalThicknessMetres()<4,"finite thickness range");
            check(p.cohesionPa()>5000&&p.cohesionPa()<20000,"effective cohesion range");
            near(p.verticalThicknessMetres()*p.cohesionPa(),20000,1e-8);
            check(p.equals(repeat.sample(x,z)),"deterministic field");
            if(!p.equals(other.sample(x,z)))differs++;
            min=Math.min(min,p.verticalThicknessMetres());max=Math.max(max,p.verticalThicknessMetres());
        }
        check(min<2 && max>2 && differs>0,"strong/thin and weak/thick rock with seed variation");
        for(int boundary:new int[]{-256,-64,0,64,256}) {
            var left=material.sample(boundary-1e-6,27.3);var right=material.sample(boundary+1e-6,27.3);
            check(Math.abs(left.verticalThicknessMetres()-right.verticalThicknessMetres())<1e-5,"no tile jumps");
        }
        for(int z=-9;z<=9;z++)for(int x=-9;x<=9;x++) {
            double h=material.columnThickness(x,z);
            check(h>1&&h<4,"bounded column thickness");
            if(x%4==0&&z%4==0)near(h,material.sample(x,z).verticalThicknessMetres(),0);
        }
        // At the same slope and present rock height, material condition alone changes failure.
        double strong=S2DrySlabHistory.factorOfSafety(1.3,1.1,18000);
        double weak=S2DrySlabHistory.factorOfSafety(1.3,3.5,6000);
        check(strong>1&&weak<1,"strength/thickness affects mechanics rather than adding height noise");
        System.out.println("S2InheritedRockMassTest checks="+checks+" thickness_range_m="+min+".."+max);
    }
    private static void near(double a,double b,double tolerance){check(Math.abs(a-b)<=tolerance,a+" vs "+b);}
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);checks++;}
}
