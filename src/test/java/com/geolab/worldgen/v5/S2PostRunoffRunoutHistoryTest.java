package com.geolab.worldgen.v5;

import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

public final class S2PostRunoffRunoutHistoryTest {
    private static int checks;
    public static void main(String[] args) {
        S2PostRunoffRunoutHistory.Source slope=(x,z,c)->new S2RockfallHistory.Column(200-x, x==0&&z==0?4:0);
        var patch=S2PostRunoffRunoutHistory.evolve(slope,-4,-4,9,9,()->false);
        var overlap=S2PostRunoffRunoutHistory.evolve(slope,0,0,5,5,()->false);
        check(patch.node(2,0).coverMetres()>0,"existing debris travels beyond one grid edge");
        for(int z=-4;z<=4;z++)for(int x=-4;x<=4;x++) {
            var n=patch.node(x,z);
            near(n.coverMetres()*10.4,n.initial().coverMetres()*10.4+n.incomingSolidCubicMetres()-n.outgoingSolidCubicMetres(),"owned stock balance");
            check(n.coverMetres()>=0,"nonnegative inventory");
            if(x>=0&&z>=0)check(n.equals(overlap.node(x,z)),"overlapping windows exact");
        }
        var dry=S2PostRunoffRunoutHistory.evolve((x,z,c)->new S2RockfallHistory.Column(200-x,0),0,0,3,3,()->false);
        for(var n:dry.nodes())check(n.coverMetres()==0,"no material manufactured");
        var flat=new S2PostRunoffRunoutHistory((x,z,c)->new S2RockfallHistory.Column(100,.5));
        check(flat.sample(-1,-65).equals(new S2RockfallHistory.Column(100,.5)),"flat negative-coordinate column unchanged");
        var polls=new AtomicInteger();
        try {S2PostRunoffRunoutHistory.evolve(slope,0,0,5,5,()->polls.incrementAndGet()>100);throw new AssertionError("cancel ignored");}
        catch(CancellationException expected){checks++;}
        check(S2PostRunoffRunoutHistory.evolve(slope,-4,-4,9,9,()->false).equals(patch),"cancel retry deterministic");
        boundaries();
        for(int[] witness:new int[][]{{73,-128,0},{0,-256,-64},{74,-128,256}}) seeded(witness);
        System.out.println("S2PostRunoffRunoutHistoryTest checks="+checks+" minecraft_tested=false");
    }
    private static void boundaries() {
        S2PostRunoffRunoutHistory.Source source=(x,z,c)->new S2RockfallHistory.Column(100-.8*x+.13*z,
                1+.8*Math.sin(x*.07)*Math.cos(z*.11));
        var cached=new S2PostRunoffRunoutHistory(source);
        for(int x:new int[]{-65,-64,-63,-1,0,1,63,64,65})for(int z:new int[]{-65,-1,64}) {
            int gx=Math.floorDiv(x,4),gz=Math.floorDiv(z,4);
            var direct=S2PostRunoffRunoutHistory.evolve(source,gx,gz,2,2,()->false);
            double tx=Math.floorMod(x,4)/4.,tz=Math.floorMod(z,4)/4.,expected=0;
            for(int dz=0;dz<2;dz++)for(int dx=0;dx<2;dx++)
                expected+=(dx==0?1-tx:tx)*(dz==0?1-tz:tz)*direct.node(gx+dx,gz+dz).coverMetres();
            check(Double.doubleToLongBits(cached.sample(x,z).coverMetres())==Double.doubleToLongBits(expected),
                    "cache-boundary projection matches independent support solve");
        }
        var interrupted=new S2PostRunoffRunoutHistory(source);var count=new AtomicInteger();
        try{interrupted.sample(-64,64,()->count.incrementAndGet()>100);throw new AssertionError("cache cancellation ignored");}
        catch(CancellationException expected){checks++;}
        check(interrupted.sample(-64,64).equals(cached.sample(-64,64)),"cancelled cache entry cannot publish partial state");
    }
    private static void seeded(int[] w) {
        var relief=new S2InheritedRelief(w[0]);var materials=new S2InheritedRockMass(w[0]);
        var talus=new S2TalusRedistribution(new S2DrySlabHistory(relief,new S2RunoffHistory(new S2RockfallHistory(relief)),materials));
        var old=new S2MaterialAwareRunoffHistory(talus,relief,materials);
        long start=System.nanoTime();
        var original=new S2RockfallHistory.Column[1024];
        for(int z=0;z<32;z++)for(int x=0;x<32;x++)original[z*32+x]=old.sample(w[1]+x,w[2]+z);
        double baseline=(System.nanoTime()-start)/1e6;
        var runout=new S2PostRunoffRunoutHistory(old::sampleSupport);
        start=System.nanoTime();int changed=0,lower=0,higher=0;
        double maxChange=0;
        for(int z=0;z<32;z++)for(int x=0;x<32;x++) {
            var before=original[z*32+x];var after=runout.sample(w[1]+x,w[2]+z);
            check(Double.doubleToLongBits(before.bedrockY())==Double.doubleToLongBits(after.bedrockY()),"bedrock unchanged");
            if(after.surfaceTop()!=before.surfaceTop())changed++;
            if(after.surfaceTop()<before.surfaceTop())lower++;
            if(after.surfaceTop()>before.surfaceTop())higher++;
            maxChange=Math.max(maxChange,Math.abs(after.coverMetres()-before.coverMetres()));
        }
        double rework=(System.nanoTime()-start)/1e6;
        var snow=new S2AlpineSnowHistory(w[0],runout::sampleSupport);
        check(snow.sample(w[1],w[2]).terrain().equals(runout.sample(w[1],w[2])),"modern snow uses reworked ground");
        // Reverse traversal through the same published source must not choose another history.
        var reverse=new S2PostRunoffRunoutHistory(old::sampleSupport);
        for(int z=16;z>=0;z-=8)for(int x=16;x>=0;x-=8)
            check(reverse.sample(w[1]+x,w[2]+z).equals(runout.sample(w[1]+x,w[2]+z)),"request-order parity");
        if(w[0]==73)check(changed>0,"actual seed73 ground has visible block changes");
        System.out.println("seed="+w[0]+" origin="+w[1]+","+w[2]+" columns=1024 changed_ground="+changed+" lower="+lower+" higher="+higher
                +" max_cover_change_m="+maxChange+" baseline_cold_ms="+baseline+" additional_rework_ms="+rework);
    }
    private static void near(double a,double b,String why){check(Math.abs(a-b)<1e-10*Math.max(1,Math.abs(b)),why);}
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
}
