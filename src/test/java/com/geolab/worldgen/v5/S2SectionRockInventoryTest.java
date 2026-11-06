package com.geolab.worldgen.v5;

import java.util.List;
import java.util.concurrent.CancellationException;

public final class S2SectionRockInventoryTest {
    private static int checks;
    public static void main(String[] args) {
        var initial = profile(List.of(-10.,0.,10.),List.of(10.,0.,10.),5);
        var stock = S2SectionRockInventory.create(initial,List.of(2.,2.,2.),()->false);
        near(stock.remainingCubicMetres(),40);
        var a = stock.allocate(()->false);
        near(a.wetEdgeCubicMetres().get(0),10); near(a.wetEdgeCubicMetres().get(1),10);
        near(a.dryCubicMetres(),20); near(a.totalCubicMetres(),40);
        var next = profile(List.of(-10.,-5.,0.,5.,10.),List.of(10.,4.,-1.,4.,10.),3);
        var remapped = stock.remap(next,()->false);
        near(remapped.remainingCubicMetres(),25); near(remapped.initialCubicMetres(),40);
        var b = remapped.allocate(()->false);
        near(b.wetEdgeCubicMetres().get(0),4); near(b.wetEdgeCubicMetres().get(1),4);
        near(b.dryCubicMetres(),17); near(b.totalCubicMetres(),25);
        near(stock.remainingCubicMetres(),40); check(stock.profile().equals(initial),"immutable original");
        check(remapped.floorMetres().equals(stock.floorMetres()),"fixed floor retained");
        // A floor kink inside a NEW edge must be integrated, not interpolated from edge endpoints.
        var uneven = S2SectionRockInventory.create(initial,List.of(0.,2.,0.),()->false);
        near(uneven.remainingCubicMetres(),20);
        near(uneven.allocate(()->false).wetEdgeCubicMetres().get(0),7.5);
        var kinked = profile(List.of(-10.,-5.,0.,5.,10.),List.of(10.,5.,0.,5.,10.),7);
        var kinkStock = S2SectionRockInventory.create(kinked,List.of(2.,1.,2.,1.,2.),()->false);
        var coarse = kinkStock.remap(profile(List.of(-10.,0.,10.),List.of(10.,0.,10.),7),()->false);
        near(coarse.allocate(()->false).wetEdgeCubicMetres().get(0),9.9);
        near(coarse.allocate(()->false).wetEdgeCubicMetres().get(1),9.9);
        near(coarse.allocate(()->false).dryCubicMetres(),10.2);
        var thinShoulders = S2SectionRockInventory.create(kinked,List.of(2.,1.,20.,1.,2.),()->false);
        rejects(()->thinShoulders.remap(profile(List.of(-10.,0.,10.),List.of(10.,-2.1,10.),3),()->false),
                "floor violation at old knot between new vertices");
        var zero = S2SectionRockInventory.create(initial,List.of(0.,0.,0.),()->false);
        near(zero.allocate(()->false).totalCubicMetres(),0);
        rejects(()->stock.remap(profile(next.lateralMetres(),List.of(10.,4.,-2.1,4.,10.),3),()->false),"local exhaustion despite positive global stock");
        rejects(()->stock.remap(profile(next.lateralMetres(),List.of(10.,5.1,-1.,4.,10.),3),()->false),"local uplift");
        rejects(()->stock.remap(profile(List.of(-11.,0.,10.),List.of(10.,-1.,10.),3),()->false),"different support");
        rejects(()->S2SectionRockInventory.create(initial,List.of(2.,-1.,2.),()->false),"negative thickness");
        rejects(()->S2SectionRockInventory.create(initial,List.of(1e-300,2.,2.),()->false),"unrepresentable thickness");
        int[] polls={0};
        try { stock.remap(next,()->++polls[0]==5); throw new AssertionError("cancel ignored"); }
        catch(CancellationException expected) { checks++; }
        check(stock.remap(next,()->false).allocate(()->false).equals(b),"clean cancellation retry");
        try { b.wetEdgeCubicMetres().add(1.); throw new AssertionError("mutable allocation"); }
        catch(UnsupportedOperationException expected) { checks++; }
        System.out.println("S2SectionRockInventoryTest checks="+checks);
    }
    private static S2IceSectionMesh.Profile profile(List<Double>x,List<Double>bed,double level) {
        return new S2IceSectionMesh.Profile(x,bed,level,false,1e8,"explicit geometric test stock",1);
    }
    private static void rejects(Runnable action,String reason) {
        try {action.run();throw new AssertionError("accepted "+reason);}catch(IllegalArgumentException expected){checks++;}
    }
    private static void near(double a,double b){check(Math.abs(a-b)<=1e-12*Math.max(Math.abs(a),Math.abs(b)),a+" vs "+b);}
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);checks++;}
}
