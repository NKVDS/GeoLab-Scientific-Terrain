package com.geolab.worldgen.v5;

import java.util.concurrent.CancellationException;

public final class S2DrySlabHistoryTest {
    private static int checks;
    public static void main(String[] args) {
        double beta=Math.toRadians(55), h=2, rhoG=2700*9.81;
        double expected=(10000+rhoG*h*Math.cos(beta)*Math.cos(beta)*Math.tan(Math.toRadians(35)))
                /(rhoG*h*Math.sin(beta)*Math.cos(beta));
        near(S2DrySlabHistory.factorOfSafety(Math.tan(beta),h,10000),expected,1e-12);
        check(expected<1,"weak shallow layer unstable at 55 degrees");
        check(S2DrySlabHistory.factorOfSafety(.5,2,10000)>1,"gentle slope stable");
        check(S2DrySlabHistory.factorOfSafety(1.5,2,1e9)>1,"strong layer stable");
        S2DrySlabHistory.Source slope=(x,z)-> {
            double y=100-1.5*Math.max(0,Math.min(40,x*4));
            return new S2DrySlabHistory.Frozen(new S2RockfallHistory.Column(y,.1),y-2);
        };
        var patch=S2DrySlabHistory.evolve(slope,-3,-3,9,9,()->false);
        int events=0; double before=0,after=0,boundary=0;
        for(int z=-3;z<6;z++) for(int x=-3;x<6;x++) {
            var node=patch.node(x,z); var e=node.outgoing();
            before+=node.frozen().bedrockY()*16+node.frozen().coverMetres()*10.4;
            after+=node.bedrockY()*16+node.coverMetres()*10.4;
            if(e!=null) {
                events++;check(e.factorOfSafety()<1,"failure criterion");
                check(node.bedrockY()>=node.frozen().rockFloorY(),"finite rock floor");
                if(outside(e.receiverGridX(),e.receiverGridZ()))boundary+=e.bedrockSolidCubicMetres()+e.strippedCoverSolidCubicMetres();
                else {
                    var r=patch.node(e.receiverGridX(),e.receiverGridZ());
                    check(node.bedrockY()+node.coverMetres()>=r.bedrockY()+r.coverMetres(),"downhill transfer stays downhill");
                }
            }
            for(var in:node.incoming())if(outside(in.sourceGridX(),in.sourceGridZ()))boundary-=in.bedrockSolidCubicMetres()+in.strippedCoverSolidCubicMetres();
            near(node.ledger().originalCoverSolid()-node.ledger().outgoingCoverSolid()+node.ledger().incomingRockSolid()
                    +node.ledger().incomingCoverSolid(),node.ledger().finalCoverSolid(),1e-10);
        }
        check(events>0,"actual release");near(before-boundary,after,1e-8);
        check(Math.round(patch.node(0,0).bedrockY())<Math.round(patch.node(0,0).frozen().bedrockY()),"visible rock scar");
        check(Math.round(patch.node(1,0).bedrockY()+patch.node(1,0).coverMetres())
                >Math.round(patch.node(1,0).frozen().bedrockY()+patch.node(1,0).frozen().coverMetres()),"visible deposit");
        var overlap=S2DrySlabHistory.evolve(slope,-1,-1,7,7,()->false);
        for(int z=-1;z<6;z++)for(int x=-1;x<6;x++)check(patch.node(x,z).equals(overlap.node(x,z)),"window-independent history");
        for(var n:S2DrySlabHistory.evolve(slope,-3,-3,9,9,1e9,()->false).nodes())check(n.outgoing()==null,"strong rock no release");
        S2DrySlabHistory.Source diagonal=(x,z)-> {
            double y=100-1.5*Math.max(0,Math.min(40,(x+z)*4/Math.sqrt(2)));
            return new S2DrySlabHistory.Frozen(new S2RockfallHistory.Column(y,.1),y-2);
        };
        check(S2DrySlabHistory.evolve(diagonal,-3,-3,9,9,()->false).nodes().stream()
                .anyMatch(n->n.outgoing()!=null && Math.abs(n.outgoing().receiverGridX()-n.outgoing().sourceGridX())==1
                && Math.abs(n.outgoing().receiverGridZ()-n.outgoing().sourceGridZ())==1),"diagonal slopes move diagonally");
        try {S2DrySlabHistory.evolve(slope,-3,-3,9,9,()->true);throw new AssertionError("cancel ignored");}
        catch(CancellationException expectedCancel){checks++;}
        check(patch.equals(S2DrySlabHistory.evolve(slope,-3,-3,9,9,()->false)),"clean deterministic retry");
        System.out.println("S2DrySlabHistoryTest checks="+checks+" synthetic_events="+events);
    }
    private static boolean outside(int x,int z){return x< -3||x>=6||z< -3||z>=6;}
    private static void near(double a,double b,double tolerance){check(Math.abs(a-b)<=tolerance, a+" vs "+b);}
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);checks++;}
}
