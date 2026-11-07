package com.geolab.worldgen.v5;

import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

public final class S2RunoffTalusRedistributionTest {
    private static int checks;
    private static final S2BedrockRunoffHistory.Source HILL=(x,z)-> {
        double bed=200-(x-.23)*(x-.23)-1.7*(z+.37)*(z+.37)+.11*x*z;
        return new S2BedrockRunoffHistory.Frozen(new S2RockfallHistory.Column(bed,.1),bed-2);
    };

    public static void main(String[]args) {
        int gx=-4,gz=-4,width=9,depth=9;
        var patch=evolve(gx,gz,width,depth);
        var runoff=S2DistributedRunoff.evolve(HILL,gx-1,gz-1,width+2,depth+2,()->false);
        var overlap=evolve(gx+4,gz+4,5,5);
        int transferred=0;
        for(int z=gz;z<gz+depth;z++)for(int x=gx;x<gx+width;x++) {
            var node=patch.node(x,z);var direct=runoff.node(x,z);
            check(node.runoff().equals(direct),"composition preserves expanded runoff node payload");
            near(node.runoff().bedrockY(),direct.bedrockY(),0,"post-pass leaves runoff bedrock unchanged");
            check(node.finalCoverMetres()>=0,"post-pass cover is nonnegative");
            near(node.finalCoverMetres()*10.4,
                    direct.finalCoverMetres()*10.4+node.incomingSolidCubicMetres()-node.outgoingSolidCubicMetres(),
                    1e-10,"post-pass material balance");
            if(node.incomingSolidCubicMetres()>0||node.outgoingSolidCubicMetres()>0)transferred++;
            if(x>=gx+4&&z>=gz+4)check(node.equals(overlap.node(x,z)),"overlapping windows are identical");
        }
        check(transferred>0,"synthetic surface exercises talus transfers");

        var polls=new AtomicInteger();
        try {
            S2RunoffTalusRedistribution.evolve(HILL,gx,gz,width,depth,()->polls.incrementAndGet()>200);
            throw new AssertionError("cancellation ignored");
        } catch(CancellationException expected) {
            checks++;
        }
        check(evolve(gx,gz,width,depth).equals(patch),"retry after cancellation is deterministic");
        System.out.println("S2RunoffTalusRedistributionTest checks="+checks
                +" transferred_nodes="+transferred+" cancelled_after_polls="+polls.get());
    }

    private static S2RunoffTalusRedistribution.Patch evolve(int x,int z,int width,int depth) {
        return S2RunoffTalusRedistribution.evolve(HILL,x,z,width,depth,()->false);
    }
    private static void near(double actual,double expected,double tolerance,String why) {
        check(Math.abs(actual-expected)<=tolerance,why+": "+actual+" != "+expected);
    }
    private static void check(boolean ok,String why) {
        checks++;if(!ok)throw new AssertionError(why);
    }
}
