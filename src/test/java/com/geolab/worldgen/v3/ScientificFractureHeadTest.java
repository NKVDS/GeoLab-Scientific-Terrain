package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

/** Fixed real model failure, preserving the original finite-atlas fixture. */
public final class ScientificFractureHeadTest {
    private static int checks;
    public static void main(String[] args){
        long seed=6260681785106862296L;
        var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new Grid(-2,-2,5,5,WORLD_CELL)));
        var lakes=model.lakes(3,0);
        var lake=lakes.stream().filter(l->l.id().equals("geolab:site/3/0/cut/0")).findFirst().orElseThrow();
        check(lake.fractureDecision()==StaticBasinFractures.Decision.REJECTED_HEAD,"same network rejected for measured hydraulic support, not chance or hidden exception");
        check(lake.fractures()==null&&lake.underground()==null,"unsupported optional network is not carved or fake-filled");
        check(lake.state()==StaticBasinSolver.State.OVERFLOW_LAKE&&lake.hasBlockWater(),"base basin survives without fabricated support");
        check(lake.groundOutflow()==0&&Math.abs(lake.surfaceOutflow()-lake.recharge())<1e-7,"no phantom groundwater debit remains");
        check(lake.modelWaterLevel()==lake.spill(),"basin recomputed at its real spill, not stale leaking head");
        // This production basin was already at spill while leaking. Removing
        // the invalid drain redistributes flux; it must NOT invent a higher lake.
        check(lake.modelWaterLevel()==151.11681020625008,"already spilling basin retains its original head while the water budget is re-solved");
        check(model.lakes(3,0)==lakes,"immutable owner cache reuses coupled decision");
        var targets=model.targets(2,0);
        check(!targets.isEmpty(),"original triggering owner can publish its remaining real targets");
        for(var nearby:model.lakes(3,0)){
            double realized=nearby.underground()==null?0:nearby.underground().flux();
            check(Math.abs(realized-nearby.groundOutflow())<1e-7,"neighbor basin/network water debits agree");
        }
        System.out.printf("SCIENTIFIC_FRACTURE_HEAD_TEST_OK checks=%d seed=%d owner=3,0 finite_atlas=true decision=%s level=%.12f old_head=151.11681020625008 surface_flux=%.12f%n",
                checks,seed,lake.fractureDecision(),lake.modelWaterLevel(),lake.surfaceOutflow());
    }
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
}
