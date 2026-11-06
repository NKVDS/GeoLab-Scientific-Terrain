package com.geolab.worldgen.v5;

import java.util.concurrent.CancellationException;

public final class S2TalusRedistributionTest {
    private static int checks;
    public static void main(String[]args) {
        S2TalusRedistribution.Source mound=(x,z)->new S2RockfallHistory.Column(Math.max(0,20-x*4),x==0&&z==0?4:0);
        var p=S2TalusRedistribution.evolve(mound,-4,-8,17,17,()->false);
        double finalSolid=0,net=0;int spread=0;
        for(int z=-8;z<=8;z++)for(int x=-4;x<=12;x++) {
            var n=p.node(x,z);finalSolid+=n.coverMetres()*10.4;net+=n.incomingSolidCubicMetres()-n.outgoingSolidCubicMetres();
            near(n.initial().coverMetres()*10.4+n.incomingSolidCubicMetres()-n.outgoingSolidCubicMetres(),n.coverMetres()*10.4,1e-11);
            check(n.coverMetres()>=0,"nonnegative cover");if(x>1&&n.coverMetres()>0)spread++;
        }
        near(finalSolid,41.6,1e-11);near(net,0,1e-11);check(spread>0,"transport goes beyond one-hop receiver");
        check(p.node(0,0).coverMetres()<4,"pile flattens");
        var overlap=S2TalusRedistribution.evolve(mound,0,-4,9,9,()->false);
        for(int z=-4;z<=4;z++)for(int x=0;x<=8;x++)check(p.node(x,z).equals(overlap.node(x,z)),"independent window identical");
        var flat=S2TalusRedistribution.evolve((x,z)->new S2RockfallHistory.Column(10,2),-2,-2,5,5,()->false);
        for(var n:flat.nodes())check(n.coverMetres()==2 && n.incomingSolidCubicMetres()==0 && n.outgoingSolidCubicMetres()==0,"stable flat identity");
        var bare=S2TalusRedistribution.evolve((x,z)->new S2RockfallHistory.Column(x*20,0),-2,-2,5,5,()->false);
        for(var n:bare.nodes())check(n.coverMetres()==0,"no rock erosion/invented sediment");
        // Independent one-pass radial-pile flux: each demand is excess head * 10.4 / 16.
        var one=S2TalusRedistribution.evolve((x,z)->new S2RockfallHistory.Column(0,x==0&&z==0?10:0),-2,-2,5,5,1,()->false);
        double expected=4*(10-S2TalusRedistribution.REPOSE_GRADE*4)*10.4/16
                +4*(10-S2TalusRedistribution.REPOSE_GRADE*4*Math.sqrt(2))*10.4/16;
        near(one.node(0,0).outgoingSolidCubicMetres(),expected,1e-12);
        for(var n:one.nodes())check(n.coverMetres()<=10,"no new global height maximum on flat bed");
        var rotated=S2TalusRedistribution.evolve((x,z)->mound.sample(-z,x),-8,-12,17,17,()->false);
        for(int z=-8;z<=8;z++)for(int x=-4;x<=12;x++)near(p.node(x,z).coverMetres(),rotated.node(z,-x).coverMetres(),1e-12);
        try{S2TalusRedistribution.evolve(mound,-4,-8,17,17,()->true);throw new AssertionError("cancel ignored");}
        catch(CancellationException stopped){checks++;}
        int[] polls={0};
        try{S2TalusRedistribution.evolve(mound,-4,-8,17,17,()->++polls[0]==2000);throw new AssertionError("mid-pass cancel ignored");}
        catch(CancellationException stopped){checks++;}
        check(p.equals(S2TalusRedistribution.evolve(mound,-4,-8,17,17,()->false)),"deterministic retry");
        System.out.println("S2TalusRedistributionTest checks="+checks+" downstream_cells_beyond_one_hop="+spread+" retained_solid_m3="+finalSolid);
    }
    private static void near(double a,double b,double tolerance){check(Math.abs(a-b)<=tolerance,a+" vs "+b);}
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;}
}
