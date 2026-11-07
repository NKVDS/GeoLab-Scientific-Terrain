package com.geolab.worldgen.v5;

import java.util.concurrent.CancellationException;

public final class S2BedrockRunoffHistoryTest {
    private static int checks;
    private static final S2BedrockRunoffHistory.Source HILL=(x,z)-> {
        double bed=200-(x-.23)*(x-.23)-1.7*(z+.37)*(z+.37)+.11*x*z;
        return new S2BedrockRunoffHistory.Frozen(new S2RockfallHistory.Column(bed,0),bed-2);
    };
    public static void main(String[]args) {
        var p=evolve(HILL,-4,-4,9,9);var big=evolve(HILL,-8,-8,17,17);
        int cuts=0;double change=0,boundary=0;
        for(int z=-4;z<=4;z++)for(int x=-4;x<=4;x++) {
            var n=p.node(x,z);check(n.equals(big.node(x,z)),"overlapping computation windows");
            double cut=n.frozen().bedrockY()-n.bedrockY();
            check(cut>=0 && cut<=2,"finite bedrock stock");check(n.finalCoverMetres()>=0,"nonnegative cover");
            near(-cut*16+(n.finalCoverMetres()-n.frozen().coverMetres())*10.4,
                    n.incomingSolid()-n.outgoingSolid(),1e-10,"node solid balance");
            change+=-cut*16+(n.finalCoverMetres()-n.frozen().coverMetres())*10.4;
            if(cut>0)cuts++;
            if(n.outgoing()!=null) {
                var e=n.outgoing();var t=big.node(e.receiver().gridX(),e.receiver().gridZ());
                check(t.incoming().contains(e),"receiver retains event");
                check(n.bedrockY()+n.finalCoverMetres()>=t.bedrockY()+t.finalCoverMetres(),"no edge reversal");
                near(e.detachedRockCubicMetres(),cut*16,0,"ledger matches geometric rock loss");
                check(e.startYear()==1100 && e.endYear()==2100,"sequential declared interval");
                if(outside(e.receiver()))boundary-=e.solidCubicMetres();
            }
            for(var e:n.incoming())if(outside(e.source()))boundary+=e.solidCubicMetres();
        }
        check(cuts>0,"bare hill actually incises");near(change,boundary,1e-9,"open patch boundary balance");
        var c=new S2RockfallHistory.Column(100,0);
        near(S2BedrockRunoffHistory.detachmentDepth(c,90,4,.5),1,1e-15,"reference dimensional law");
        near(S2BedrockRunoffHistory.detachmentDepth(c,99.9,4,.5),100-99.9,0,"stock cap");
        near(S2BedrockRunoffHistory.detachmentDepth(c,101,4,.5),0,0,"prior history below floor cannot regrow rock");
        near(S2BedrockRunoffHistory.detachmentDepth(c,90,0,.5),0,0,"dry condition");
        near(S2BedrockRunoffHistory.detachmentDepth(c,90,4,0),0,0,"zero slope");
        near(S2BedrockRunoffHistory.detachmentDepth(new S2RockfallHistory.Column(100,.5),90,4,.5),Math.exp(-1),1e-15,"cover shielding");
        var covered=evolve((x,z)->new S2BedrockRunoffHistory.Frozen(
                new S2RockfallHistory.Column(HILL.sample(x,z).terrain().bedrockY(),100),-10000),-4,-4,9,9);
        for(var n:covered.nodes())check(n.detachedRock()==0,"thick cover shields rock and is entrained first");
        for(var n:evolve((x,z)->new S2BedrockRunoffHistory.Frozen(new S2RockfallHistory.Column(100-x-.123456*z,0),-10000),-4,-4,9,9).nodes())
            check(!n.upstreamComplete() && n.detachedRock()==0,"incomplete upstream cannot incise");
        for(var n:evolve((x,z)->new S2BedrockRunoffHistory.Frozen(c,90),-4,-4,9,9).nodes())
            check(n.outgoing()==null,"unresolved flat cannot incise");
        for(var n:evolve((x,z)->new S2BedrockRunoffHistory.Frozen(HILL.sample(x,z).terrain(),HILL.sample(x,z).terrain().bedrockY()),-4,-4,9,9).nodes())
            check(n.outgoing()==null,"exhausted rock cannot be reused");
        // Reflect physical geometry, including a non-axis-aligned slope. No exact slope ties.
        var mirrored=evolve((x,z)->HILL.sample(-x,z),-4,-4,9,9);
        for(int z=-4;z<=4;z++)for(int x=-4;x<=4;x++) {
            near(p.node(x,z).bedrockY(),mirrored.node(-x,z).bedrockY(),1e-12,"reflection bed");
            near(p.node(x,z).finalCoverMetres(),mirrored.node(-x,z).finalCoverMetres(),1e-12,"reflection sediment");
        }
        final int[] calls={0};
        try { S2BedrockRunoffHistory.evolve(HILL,0,0,3,3,()->++calls[0]>750);throw new AssertionError("ignored cancellation"); }
        catch(CancellationException expected){checks++;}
        check(evolve(HILL,-4,-4,9,9).equals(p),"retry identity");
        System.out.println("S2BedrockRunoffHistoryTest checks="+checks+" incised_nodes="+cuts);
    }
    private static boolean outside(S2RunoffHistory.Point p){return p.gridX()<-4||p.gridX()>4||p.gridZ()<-4||p.gridZ()>4;}
    private static S2RunoffHistory.Patch evolve(S2BedrockRunoffHistory.Source s,int x,int z,int w,int d){return S2BedrockRunoffHistory.evolve(s,x,z,w,d,()->false);}
    private static void near(double a,double b,double tol,String why){check(Math.abs(a-b)<=tol,why+" "+a+" != "+b);}
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
}
