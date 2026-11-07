package com.geolab.worldgen.v5;

import java.util.concurrent.CancellationException;

public final class S2MaterialAwareRunoffHistoryTest {
    private static int checks;
    private static S2BedrockRunoffHistory.Source hill(double multiplier,double stock) {
        return (x,z)-> {
            double bed=200-(x-.23)*(x-.23)-1.7*(z+.37)*(z+.37)+.11*x*z;
            return new S2BedrockRunoffHistory.Frozen(new S2RockfallHistory.Column(bed,0),bed-stock,multiplier);
        };
    }
    private static S2DistributedRunoff.Patch solve(double multiplier,double stock) {
        return S2DistributedRunoff.evolve(hill(multiplier,stock),-4,-4,9,9,()->false);
    }
    public static void main(String[]args) {
        check(S2MaterialAwareRunoffHistory.erodibilityMultiplier(10000)==1,"reference cohesion");
        check(S2MaterialAwareRunoffHistory.erodibilityMultiplier(2500)==1.35,"upper clamp");
        check(S2MaterialAwareRunoffHistory.erodibilityMultiplier(40000)==.75,"lower clamp");
        check(S2MaterialAwareRunoffHistory.erodibilityMultiplier(14400)==StrictMath.sqrt(10000.0/14400),"formula");
        var c=new S2RockfallHistory.Column(100,.2);
        check(new S2BedrockRunoffHistory.Frozen(c,90).erodibilityMultiplier()==1,"legacy frozen default");
        for(double invalid:new double[]{-1,Double.NaN,Double.POSITIVE_INFINITY}) {
            try {new S2BedrockRunoffHistory.Frozen(c,90,invalid);throw new AssertionError("invalid multiplier accepted");}
            catch(IllegalArgumentException expected){checks++;}
        }
        double expected=Math.min(10,S2BedrockRunoffHistory.INCISION_METRES_PER_YEAR*StrictMath.sqrt(12)*.2
                *(S2BedrockRunoffHistory.END_YEAR-S2BedrockRunoffHistory.START_YEAR)
                *StrictMath.exp(-.2/S2BedrockRunoffHistory.SHIELDING_METRES));
        check(S2BedrockRunoffHistory.detachmentDepth(c,90,12,.2)==expected,"old law exact arithmetic");
        check(S2BedrockRunoffHistory.detachmentDepth(c,90,12,.2,1)==expected,"unit multiplier law");
        check(S2BedrockRunoffHistory.detachmentDepth(c,100,12,.2,1.35)==0,"exhausted floor");
        // Synthetic factors isolate detachment below the unchanged receiver limits.
        var strong=solve(.01,100);var weak=solve(.02,100);var thin=solve(1.35,.01);
        int ordered=0,detachmentLimited=0;
        for(int z=-4;z<=4;z++)for(int x=-4;x<=4;x++) {
            var a=strong.node(x,z);var b=weak.node(x,z);var f=thin.node(x,z);
            check(a.observedAreaSquareMetres()==b.observedAreaSquareMetres(),"material does not change routing area");
            check(b.cutMetres()+1e-12>=a.cutMetres(),"weaker rock never reduces cut on fixed bare slope");
            double top=a.frozen().bedrockY(),slope=0;
            for(var e:a.outgoing()) {
                var receiver=hill(.01,100).sample(e.receiver().gridX(),e.receiver().gridZ()).terrain();
                slope+=e.waterFraction()*(top-receiver.bedrockY())/(4*Math.hypot(
                        e.receiver().gridX()-x,e.receiver().gridZ()-z));
            }
            double law=S2BedrockRunoffHistory.detachmentDepth(a.frozen(),top-100,
                    S2RunoffHistory.RUNOFF_METRES_PER_YEAR*a.observedAreaSquareMetres(),slope,.01);
            if(a.cutMetres()>0&&Math.abs(a.cutMetres()-law)<1e-11) {
                detachmentLimited++;
                if(b.cutMetres()>a.cutMetres()+1e-10)ordered++;
            }
            for(var n:new S2DistributedRunoff.Node[]{a,b,f})
                check(Double.isFinite(n.bedrockY())&&Double.isFinite(n.cutMetres())&&n.cutMetres()>=0
                        &&Double.isFinite(n.finalCoverMetres())&&n.finalCoverMetres()>=0,"finite nonnegative inventories");
            check(f.bedrockY()>=f.frozen().bedrockY()-.01,"rock floor respected");
        }
        check(detachmentLimited>0&&ordered>0,"material orders cuts in detachment-limited nodes");
        int[] polls={0};
        try {S2DistributedRunoff.evolve(hill(.02,100),-4,-4,9,9,()->++polls[0]>1200);
            throw new AssertionError("cancellation ignored");}
        catch(CancellationException expectedCancellation){checks++;}
        check(solve(.02,100).equals(weak),"cancelled retry deterministic");
        System.out.println("S2MaterialAwareRunoffHistoryTest checks="+checks+" ordered="+ordered);
    }
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
}
