package com.geolab.worldgen.metre;

import com.geolab.worldgen.geology.GeologicalEnvironment;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.List;

/** Selector characterization; source-funded production publication is tested separately. */
public final class LakeTopologyPrefilterTest {
    private static int checks;
    private static void check(boolean value,String why) {
        checks++;
        if(!value)throw new AssertionError(why);
    }
    public static void main(String[] args) {
        var originalTopology = System.getProperty("geolab.compiledCatchmentTopology");
        try {
            System.clearProperty("geolab.compiledCatchmentTopology");
            check(SeededV4WetAssembler.compiledCatchmentTopologyEnabled(), "Equivalent primitive topology is enabled without launch flags");
            System.setProperty("geolab.compiledCatchmentTopology", "false");
            check(!SeededV4WetAssembler.compiledCatchmentTopologyEnabled(), "Independent old selector remains available for regression");
        } finally {
            if (originalTopology == null) System.clearProperty("geolab.compiledCatchmentTopology");
            else System.setProperty("geolab.compiledCatchmentTopology", originalTopology);
        }
        var bounds=new StagedMetrePatch.Bounds(-8,-8,17,17);
        for(long seed:new long[]{72,73,74,75}) {
            var env=new GeologicalEnvironment(seed,null,true).freeze(seed,bounds,"topology-prefilter-test");
            double low=Double.POSITIVE_INFINITY;
            for(int z=-8;z<=8;z++)for(int x=-8;x<=8;x++)low=Math.min(low,env.height(x,z));
            final double base=low-64;
            for(int shape=0;shape<4;shape++) {
                final int selected=shape;
                var dry=env.stageContinuousProcess((x,z)-> {
                    int r=Math.max(Math.abs(x),Math.abs(z));
                    double y=base+switch(selected) {
                        case 0 -> 0;
                        case 1 -> x+z;
                        case 2 -> r<=3?2*r:12-r;
                        default -> r<=3?.25*r:1.5-.125*r;
                    };
                    return new StagedMetrePatch.DryColumn(env.height(x,z),y);
                },"selector-shape-"+shape,bounds,289,MetreGenerationEvents.Stage.DETACHMENT);
                var ledger=SpatialMetreMaterialLedger.forPatch(dry,List.of(
                        new SpatialMetreMaterialLedger.Entry("geolab:geological-substrate","selector",289,289)));
                for(boolean closed:new boolean[]{false,true}) {
                    var original=SeededV4WetAssembler.selectLegacyCatchment(env,dry,ledger,seed,closed,false);
                    var filtered=SeededV4WetAssembler.selectClosedCatchmentUntraced(env,dry,ledger,seed,closed,true);
                    check(original.equals(filtered),"Exact sink, budget, outlets, receipt and identity");
                    for(boolean prune:new boolean[]{false,true})check(original.equals(
                            SeededV4WetAssembler.selectCompiledCatchment(env,dry,ledger,seed,closed,prune)),
                            "Compiled topology preserves complete legacy water model");
                    if(shape==2) {
                        double volume=0;
                        for(int z=-3;z<=3;z++)for(int x=-3;x<=3;x++)
                            volume+=com.geolab.worldgen.geology.MaterialRunoff.discharge(dry,ledger,x,z)*3600;
                        check(volume>0&&volume<1,"Small basin has positive, subthreshold open runoff");
                        check(original.isPresent()==closed,"Closed basin survives; open basin remains below its budget threshold");
                    }
                    if(shape!=2)check(original.isEmpty(),"Flat/sloping/subthreshold negative geometry");
                }
                if(shape==0) {
                    var erosion=env.stageContinuousProcess((x,z)->new StagedMetrePatch.DryColumn(
                            env.height(x,z),env.height(x,z)-4),"selector-sediment-source",
                            new StagedMetrePatch.Bounds(0,0,1,1),1,MetreGenerationEvents.Stage.DETACHMENT);
                    var source=new MetreErosionInventory.Source("selector-sediment",erosion);
                    var deposit=SpatialMetreMaterialLedger.sampleDeposit(dry,"selector-cover",source.resource(),
                            SpatialMetreMaterialLedger.DepositMaterial.CLAY,.25,
                            (x,z)->dry.stagedHeight(x,z)+(x==0&&z==0?1:0),289);
                    try {
                        SpatialMetreMaterialLedger.forPatch(dry,ledger.entries(),List.of(deposit));
                        throw new AssertionError("Unevidenced geological deposit was accepted");
                    }catch(IllegalArgumentException expected) {
                        check(expected.getMessage().equals(
                                "Geological deposits require source/grain/physical evidence before settlement"),
                                "Ledger rejects unevidenced deposits before selector execution");
                    }
                    var physical=deposit.withSediment(source,com.geolab.worldgen.geology.SedimentMaterial.Process.COLLUVIAL,-1);
                    var covered=SpatialMetreMaterialLedger.forPatch(dry,ledger.entries(),List.of(physical));
                    check(SeededV4WetAssembler.selectLegacyCatchment(env,dry,covered,seed,true,false).equals(
                            SeededV4WetAssembler.selectClosedCatchmentUntraced(env,dry,covered,seed,true,true)),
                            "Source-backed deposited surface preserves empty result");
                    try {
                        PlanningCancellation.run(()->true,()->
                                SeededV4WetAssembler.selectClosedCatchmentUntraced(env,dry,ledger,seed,true,true));
                        throw new AssertionError("Cancelled empty search returned normally");
                    }catch(PlanningCancellation.Cancelled expected){checks++;}
                }
            }
        }
        System.out.println("LAKE_TOPOLOGY_PREFILTER_OK checks="+checks+" production_publication=false");
    }
}
