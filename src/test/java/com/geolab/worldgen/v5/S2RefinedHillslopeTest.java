package com.geolab.worldgen.v5;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Executors;

public final class S2RefinedHillslopeTest {
    private static int checks;
    private static S2HillslopeHistory.Patch patch(S2InheritedRelief field,int spacing,int steps) {
        int half=64/spacing;
        return S2HillslopeHistory.reference(field::elevation,-half,-half,2*half+1,2*half+1,
                spacing,steps,1000,.015,.00005,()->false);
    }
    public static void main(String[] args) throws Exception {
        for(long seed:new long[]{73,74,0}) {
            var f=new S2InheritedRelief(seed);
            var grid8=patch(f,8,32);var grid4=patch(f,4,32);var grid2=patch(f,2,32);
            var reference=patch(f,2,64);
            var selected=patch(f,4,16);var old=patch(f,8,8);
            double coarse=0,fine=0,meanCoarse=0,meanFine=0,oldError=0,newError=0,timeError=0,referenceTimeError=0;
            int changed=0;
            for(int z=-8;z<=8;z++)for(int x=-8;x<=8;x++) {
                double a=grid8.node(x,z).coverMetres(),b=grid4.node(2*x,2*z).coverMetres(),c=grid2.node(4*x,4*z).coverMetres();
                coarse=Math.max(coarse,Math.abs(a-c));fine=Math.max(fine,Math.abs(b-c));
                meanCoarse+=Math.abs(a-c);meanFine+=Math.abs(b-c);
                var refined=selected.node(2*x,2*z);var previous=old.node(x,z);var ref=reference.node(4*x,4*z);
                oldError=Math.max(oldError,Math.abs(previous.coverMetres()-ref.coverMetres()));
                newError=Math.max(newError,Math.abs(refined.coverMetres()-ref.coverMetres()));
                timeError=Math.max(timeError,Math.abs(refined.coverMetres()-b));
                referenceTimeError=Math.max(referenceTimeError,Math.abs(ref.coverMetres()-c));
                if(Math.round(refined.bedrockY()+refined.coverMetres())!=Math.round(previous.bedrockY()+previous.coverMetres())
                        || Math.round(refined.bedrockY())!=Math.round(previous.bedrockY()))changed++;
            }
            // Actual metre-column consumer, not merely the solver vertices.
            var oldSampler=new S2HillslopeHistory(f);var newSampler=S2HillslopeHistory.refined(f);
            int changedColumns=0;
            for(int z=-64;z<64;z++)for(int x=-64;x<64;x++) {
                var a=oldSampler.sample(x,z);var b=newSampler.sample(x,z);
                check(b.coverMetres()>=0 && b.rockTop()<=b.surfaceTop(),"invalid generated column");
                if(a.rockTop()!=b.rockTop() || a.surfaceTop()!=b.surfaceTop())changedColumns++;
            }
            check(fine<coarse && meanFine<meanCoarse,"spatial refinement not improving seed "+seed);
            check(newError<oldError,"selected model not improving against finer reference seed "+seed);
            check(referenceTimeError<coarse,"reference time error dominates spatial comparison");
            double produced=0,stock=0,exported=0;
            for(int z=-16;z<=16;z++)for(int x=-16;x<=16;x++) {
                var n=selected.node(x,z);double previous=0,rockProduced=0;
                for(int k=0;k<16;k++) {
                    var e=n.history().get(k);produced+=e.producedSolid();rockProduced+=e.producedSolid();
                    near(previous+e.producedSolid()-e.netOutward(),e.retainedSolid(),1e-10,"node ledger");
                    near((n.initialY()-e.bedrockY())*16,rockProduced,1e-9,"rock source");
                    check(e.retainedSolid()>=0,"negative inventory");previous=e.retainedSolid();
                    if(x<16)near(e.east(),-selected.node(x+1,z).history().get(k).west(),0,"shared east flux");
                    if(z<16)near(e.south(),-selected.node(x,z+1).history().get(k).north(),0,"shared south flux");
                    if(x==-16)exported+=e.west();if(x==16)exported+=e.east();
                    if(z==-16)exported+=e.north();if(z==16)exported+=e.south();
                }
                stock+=previous;
            }
            near(produced-exported,stock,1e-8,"open-domain ledger");
            System.out.printf(java.util.Locale.ROOT,
                    "S2_REFINEMENT seed=%d max8to2=%.9f max4to2=%.9f mae8to2=%.9f mae4to2=%.9f old_vs_ref=%.9f new_vs_ref=%.9f time4m16to32=%.9f time2m32to64=%.9f changed_nodes=%d/289 changed_columns=%d/16384%n",
                    seed,coarse,fine,meanCoarse/289,meanFine/289,oldError,newError,timeError,referenceTimeError,changed,changedColumns);
        }
        var f=new S2InheritedRelief(73);var service=S2HillslopeHistory.refined(f);
        var large=S2HillslopeHistory.evolve(f::elevation,-16,-16,33,33,4,16,1000,.015,.00005,()->false);
        var shifted=S2HillslopeHistory.evolve(f::elevation,-15,-15,30,31,4,16,1000,.015,.00005,()->false);
        for(int z=-15;z<15;z++)for(int x=-15;x<15;x++)check(large.node(x,z).equals(shifted.node(x,z)),"shifted window changed history");
        check(large.node(0,0).equals(S2HillslopeHistory.evolve(f::elevation,0,0,1,1,4,16,1000,.015,.00005,()->false).node(0,0)),"one-node window");
        for(int wx:new int[]{-65,-64,-63,-1,0,1,63,64,65,255,256,257}) {
            int gz=-1,gx=Math.floorDiv(wx,4);
            var local=S2HillslopeHistory.evolve(f::elevation,gx-1,gz-1,4,4,4,16,1000,.015,.00005,()->false);
            double tx=Math.floorMod(wx,4)/4.0,tz=.75,cut=0,cover=0;
            for(int iz=0;iz<2;iz++)for(int ix=0;ix<2;ix++) {
                var n=local.node(gx+ix,gz+iz);double w=(ix==0?1-tx:tx)*(iz==0?1-tz:tz);
                cut+=w*(n.initialY()-n.bedrockY());cover+=w*n.coverMetres();
            }
            var col=service.sample(wx,-1);
            near(col.bedrockY(),f.elevation(wx,-1)-cut,0,"boundary column rock");near(col.coverMetres(),cover,0,"boundary column cover");
        }
        int[] calls={0};
        try {service.sample(800,800,()->++calls[0]>90);throw new AssertionError("mid-evolution cancel");}
        catch(CancellationException expected){checks++;}
        var retry=service.sample(800,800);
        check(retry.equals(S2HillslopeHistory.refined(f).sample(800,800)),"cancelled cache publication");
        try(var pool=Executors.newFixedThreadPool(2)) {
            var a=pool.submit(()->service.sample(-1,-1));var b=pool.submit(()->service.sample(64,64));
            check(a.get().equals(service.sample(-1,-1))&&b.get().equals(service.sample(64,64)),"concurrent output");
        }
        for(int i=0;i<18;i++)service.sample(i*64,1000);
        check(retry.equals(service.sample(800,800)),"cache eviction changed result");
        for(int edge:new int[]{-30_000_000,30_000_000})check(Double.isFinite(service.sample(edge,edge).bedrockY()),"world support");
        // Reference-only work budgets must not leak into the legacy/production public solver.
        try {S2HillslopeHistory.evolve(f::elevation,0,0,1,1,2,32,1000,.015,.00005,()->false);throw new AssertionError("reference budget leaked");}
        catch(IllegalArgumentException expected){checks++;}
        String legacy=legacyHash();
        System.out.println("S2_REFINED_HILLSLOPE_OK checks="+checks+" legacy_sha256="+legacy);
    }
    private static String legacyHash() throws Exception {
        var d=MessageDigest.getInstance("SHA-256");var f=new S2InheritedRelief(73);
        var p=S2HillslopeHistory.evolve(f::elevation,-8,-8,17,17,8,8,1000,.015,.00005,()->false);
        d.update(p.toString().getBytes(StandardCharsets.UTF_8));var s=new S2HillslopeHistory(f);
        for(int x:new int[]{-129,-65,-64,-1,0,1,63,64,129})for(int z:new int[]{-1,0,17})
            d.update(s.sample(x,z).toString().getBytes(StandardCharsets.UTF_8));
        String hash=HexFormat.of().formatHex(d.digest());
        check(hash.equals("8ceb4b2defd66a45d80f47e9d8388671af9f78ba4345491c0ffda9a1f77f571d"),
                "v4 changed from independently compiled parent d2f0b91");
        return hash;
    }
    private static void near(double a,double b,double tolerance,String message){check(Math.abs(a-b)<=tolerance,message+": "+a+" / "+b);}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
