package com.geolab.worldgen.v5;

import java.util.HashMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

public final class S2PostRunoffSlabHistoryTest {
    private static int checks;
    private static final S2PostRunoffSlabHistory.Source WEAK = (x,z) -> {
        double bed = 100 - 1.5 * Math.max(0, Math.min(40, x * 4.));
        return new S2PostRunoffSlabHistory.Frozen(new S2RockfallHistory.Column(bed,.1),bed-2,0,1);
    };
    private static final S2PostRunoffSlabHistory.Source HILL = (x,z) -> {
        double bed=200-(x-.23)*(x-.23)-1.7*(z+.37)*(z+.37)+.11*x*z;
        return new S2PostRunoffSlabHistory.Frozen(new S2RockfallHistory.Column(bed,.1),bed-2,0,1);
    };

    public static void main(String[] args) {
        var patch=evolve(WEAK,-3,-3,9,9);
        int events=0;
        for(var n:patch.nodes())if(n.slab().outgoing()!=null)events++;
        check(events>0,"steep weak remaining layer releases");
        balance(patch);
        balance(evolve(HILL,-4,-4,9,9));
        for(boolean exhausted:new boolean[]{false,true}) {
            S2PostRunoffSlabHistory.Source control=(x,z)-> {
                var f=WEAK.sample(x,z);
                return new S2PostRunoffSlabHistory.Frozen(f.terrain(),
                        exhausted?f.terrain().bedrockY():f.rockFloorY(),exhausted?0:1e9,1);
            };
            for(var n:evolve(control,-3,-3,9,9).nodes())
                check(n.slab().outgoing()==null,"strong or exhausted layer cannot release");
        }
        var calls=new HashMap<Long,Integer>();
        evolve((x,z)-> {
            long key=((long)x<<32)^(z&0xffffffffL);
            calls.merge(key,1,Integer::sum);
            return WEAK.sample(x,z);
        },-3,-3,9,9);
        for(int z=-8;z<11;z++)for(int x=-8;x<11;x++)
            check(calls.getOrDefault(((long)x<<32)^(z&0xffffffffL),0)==1,
                    "runoff rectangle metadata sampled once and reused by slab");
        for(int origin:new int[]{-7,3}) {
            var large=evolve(WEAK,origin,origin,9,9);
            var small=evolve(WEAK,origin+3,origin+3,5,5);
            for(int z=origin+3;z<origin+8;z++)for(int x=origin+3;x<origin+8;x++)
                check(large.node(x,z).equals(small.node(x,z)),"exact overlap identity");
        }
        var polls=new AtomicInteger();
        try {
            S2PostRunoffSlabHistory.evolve(WEAK,-3,-3,9,9,()->polls.incrementAndGet()>200);
            throw new AssertionError("cancellation ignored");
        } catch(CancellationException expected) { checks++; }
        check(evolve(WEAK,-3,-3,9,9).equals(patch),"clean retry after cancellation");
        for(int[] extent:new int[][]{{0,1},{1,0},{18,1},{1,18}}) {
            try {
                evolve(WEAK,0,0,extent[0],extent[1]);
                throw new AssertionError("invalid extent accepted");
            } catch(IllegalArgumentException expected) { checks++; }
        }
        System.out.println("S2PostRunoffSlabHistoryTest checks="+checks+" synthetic_events="+events);
    }

    private static void balance(S2PostRunoffSlabHistory.Patch patch) {
        double before=0,after=0,runoffBoundary=0,slabBoundary=0,talusBoundary=0;
        for(var n:patch.nodes()) {
            var r=n.runoff();var s=n.slab();
            check(Double.isFinite(n.bedrockY())&&Double.isFinite(n.finalCoverMetres())
                    &&n.finalCoverMetres()>=0,"finite nonnegative final cover");
            check(n.bedrockY()>=s.frozen().rockFloorY(),"original finite floor respected");
            near(s.frozen().bedrockY(),r.bedrockY(),0,"slab reads modified runoff bed");
            near(s.frozen().coverMetres(),r.finalCoverMetres(),0,"slab reads runoff cover");
            near(n.finalCoverMetres()*10.4,s.coverMetres()*10.4
                    +n.incomingTalusSolid()-n.outgoingTalusSolid(),1e-9,"talus cover ledger");
            near(s.ledger().finalCoverSolid(),s.ledger().originalCoverSolid()-s.ledger().outgoingCoverSolid()
                    +s.ledger().incomingRockSolid()+s.ledger().incomingCoverSolid(),1e-9,"slab cover ledger");
            double outgoing=r.outgoingSolid(),incoming=r.incomingSolid();
            near(r.finalCoverMetres()*10.4,r.frozen().coverMetres()*10.4+r.cutMetres()*16
                    +incoming-outgoing,1e-9,"runoff rock and cover ledger");
            before+=r.frozen().bedrockY()*16+r.frozen().coverMetres()*10.4;
            after+=n.bedrockY()*16+n.finalCoverMetres()*10.4;
            for(var e:r.outgoing())if(outside(patch,e.receiver().gridX(),e.receiver().gridZ()))
                runoffBoundary+=e.solidCubicMetres();
            for(var e:r.incoming())if(outside(patch,e.source().gridX(),e.source().gridZ()))
                runoffBoundary-=e.solidCubicMetres();
            var e=s.outgoing();
            if(e!=null) {
                check(e.endYear()==2100,"post-runoff event chronology");
                check(e.releaseDepthMetres()<=Math.max(0,s.frozen().bedrockY()-s.frozen().rockFloorY())+1e-12,
                        "event uses only original remaining stock");
                if(outside(patch,e.receiverGridX(),e.receiverGridZ()))
                    slabBoundary+=e.bedrockSolidCubicMetres()+e.strippedCoverSolidCubicMetres();
            }
            for(var in:s.incoming()) {
                check(in.endYear()==2100,"incoming event chronology");
                if(outside(patch,in.sourceGridX(),in.sourceGridZ()))
                    slabBoundary-=in.bedrockSolidCubicMetres()+in.strippedCoverSolidCubicMetres();
            }
            // Shared internal talus edges cancel; the sum is the net outward boundary flux.
            talusBoundary+=n.outgoingTalusSolid()-n.incomingTalusSolid();
        }
        near(after,before-runoffBoundary-slabBoundary-talusBoundary,1e-7,
                "whole patch rock and cover balance with open boundary flux");
    }
    private static boolean outside(S2PostRunoffSlabHistory.Patch p,int x,int z) {
        return x<p.minGridX()||z<p.minGridZ()||x>=p.minGridX()+p.width()||z>=p.minGridZ()+p.depth();
    }
    private static S2PostRunoffSlabHistory.Patch evolve(S2PostRunoffSlabHistory.Source source,
                                                       int x,int z,int width,int depth) {
        return S2PostRunoffSlabHistory.evolve(source,x,z,width,depth,()->false);
    }
    private static void near(double a,double b,double tolerance,String why) {
        check(Math.abs(a-b)<=tolerance,why+": "+a+" != "+b);
    }
    private static void check(boolean ok,String why) {checks++;if(!ok)throw new AssertionError(why);}
}
