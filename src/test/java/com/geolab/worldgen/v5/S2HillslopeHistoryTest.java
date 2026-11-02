package com.geolab.worldgen.v5;

import java.util.concurrent.CancellationException;
import java.util.concurrent.Executors;

public final class S2HillslopeHistoryTest {
    private static int checks;
    private static S2HillslopeHistory.Patch run(S2HillslopeHistory.HeightSource source,int x,int z,int w,int h,int step,int count,double d,double rate) {
        return S2HillslopeHistory.evolve(source,x,z,w,h,step,count,1000,d,rate,()->false);
    }
    public static void main(String[] args) throws Exception {
        var field=new S2InheritedRelief(73);
        var p=run(field::elevation,-8,-8,17,17,8,8,.015,.00005);
        var shifted=run(field::elevation,-11,-10,24,23,8,8,.015,.00005);
        for(int z=-8;z<=8;z++)for(int x=-8;x<=8;x++) {
            check(p.node(x,z).equals(shifted.node(x,z)),"window altered history");
            var node=p.node(x,z);double previous=0,totalProduction=0;
            for(int epoch=0;epoch<8;epoch++) {
                var e=node.history().get(epoch);totalProduction+=e.producedSolid();
                near(previous+e.producedSolid()-e.netOutward(),e.retainedSolid(),1e-10,"local inventory");
                near((node.initialY()-e.bedrockY())*64,totalProduction,1e-9,"rock source");
                check(e.retainedSolid()>=0,"negative stock");previous=e.retainedSolid();
                if(x<8)near(e.east(),p.node(x+1,z).history().get(epoch).west()*-1,0,"shared E flux");
                if(z<8)near(e.south(),p.node(x,z+1).history().get(epoch).north()*-1,0,"shared S flux");
            }
        }
        double totalSource=0,finalStock=0,boundary=0;
        for(int z=-8;z<=8;z++)for(int x=-8;x<=8;x++) {
            var n=p.node(x,z);finalStock+=n.history().get(7).retainedSolid();
            for(var e:n.history()) {
                totalSource+=e.producedSolid();
                if(x==-8)boundary+=e.west();if(x==8)boundary+=e.east();
                if(z==-8)boundary+=e.north();if(z==8)boundary+=e.south();
            }
        }
        near(totalSource-boundary,finalStock,1e-9,"open patch inventory");
        // No relief means no transport; disabling production must not conjure sediment.
        for(var n:run((x,z)->100,0,0,5,5,8,4,.015,.00005).nodes())
            for(var e:n.history())near(Math.abs(e.west())+Math.abs(e.east())+Math.abs(e.north())+Math.abs(e.south()),0,0,"flat flux");
        for(var n:run(field::elevation,0,0,5,5,8,4,.015,0).nodes())near(n.coverMetres(),0,0,"no source");
        var noTransport=run(field::elevation,-8,-8,17,17,8,8,0,.00005);
        double minDelta=0,maxDelta=0;
        for(int z=-8;z<=8;z++)for(int x=-8;x<=8;x++) {
            var n=p.node(x,z);var off=noTransport.node(x,z);
            var weather=S2WeatheringHistory.evolve(n.initialY(),.00005,1000,8,()->false);
            near(off.bedrockY(),weather.bedrockY(),0,"disabled transport bedrock");
            near(off.coverMetres(),weather.coverMetres(),1e-15,"disabled transport cover");
            double delta=n.coverMetres()-off.coverMetres();minDelta=Math.min(minDelta,delta);maxDelta=Math.max(maxDelta,delta);
        }
        check(minDelta<0&&maxDelta>0,"missing erosion/deposition response");
        var plane=run((x,z)->100+.2*x,0,0,5,5,8,4,.015,.00005);
        for(var n:plane.nodes())for(var e:n.history()) {
            check(e.west()>=0&&e.east()<=0,"uphill transfer");near(e.north(),0,1e-12,"plane transverse drift");
        }
        // An asymmetric analytic host and its 90-degree rotation must agree after coordinate rotation.
        S2HillslopeHistory.HeightSource analytic=(x,z)->100+.002*x*x+.001*z*z+.1*x;
        var a=run(analytic,-3,-3,7,7,8,4,.015,.00005);
        var b=run((x,z)->analytic.elevation(-z,x),-3,-3,7,7,8,4,.015,.00005);
        for(int z=-3;z<=3;z++)for(int x=-3;x<=3;x++)near(a.node(-z,x).coverMetres(),b.node(x,z).coverMetres(),1e-12,"90 degree bias");
        // Report rather than conceal the finite-time-step and spatial discretization error.
        var coarseTime=run(field::elevation,-8,-8,17,17,8,4,.015,.00005);
        var fineTime=p;
        var finestTime=run(field::elevation,-8,-8,17,17,8,16,.015,.00005);
        var fineSpace=run(field::elevation,-16,-16,33,33,4,8,.015,.00005);
        double timeError=0,timeErrorFine=0,spaceError=0;
        for(int z=-8;z<=8;z++)for(int x=-8;x<=8;x++) {
            timeError=Math.max(timeError,Math.abs(coarseTime.node(x,z).coverMetres()-fineTime.node(x,z).coverMetres()));
            timeErrorFine=Math.max(timeErrorFine,Math.abs(fineTime.node(x,z).coverMetres()-finestTime.node(x,z).coverMetres()));
            spaceError=Math.max(spaceError,Math.abs(fineTime.node(x,z).coverMetres()-fineSpace.node(2*x,2*z).coverMetres()));
        }
        check(timeErrorFine < timeError * .6, "time refinement failed to reduce error");
        check(p.node(0,0).equals(run(field::elevation,0,0,1,1,8,8,.015,.00005).node(0,0)), "single-node patch differs");
        try {run(field::elevation,0,0,1,1,4,4,.015,.00005);throw new AssertionError("unstable dt accepted");}
        catch(IllegalArgumentException expected){checks++;}
        var service=new S2HillslopeHistory(field);
        // Check the actual column consumer at both sides of positive and negative cache boundaries.
        for(int wx:new int[]{-65,-64,-63,63,64,65})for(int wz:new int[]{-1,0,1}) {
            int gx=Math.floorDiv(wx,8),gz=Math.floorDiv(wz,8);
            double tx=Math.floorMod(wx,8)/8.0,tz=Math.floorMod(wz,8)/8.0,cut=0,cover=0;
            for(int iz=0;iz<2;iz++)for(int ix=0;ix<2;ix++) {
                var n=shifted.node(gx+ix,gz+iz);double weight=(ix==0?1-tx:tx)*(iz==0?1-tz:tz);
                cut+=weight*(n.initialY()-n.bedrockY());cover+=weight*n.coverMetres();
            }
            var column=service.sample(wx,wz);
            near(column.bedrockY(),field.elevation(wx,wz)-cut,0,"column reconstruction bed");
            near(column.coverMetres(),cover,0,"column reconstruction cover");
        }
        var left=service.sample(-1,7);var right=service.sample(64,7);
        try {service.sample(160,160,()->true);throw new AssertionError("ignored cancel");}catch(CancellationException expected){checks++;}
        final int[] calls={0};
        try {S2HillslopeHistory.evolve(field::elevation,0,0,9,9,8,4,1000,.015,.00005,()->++calls[0]>8);throw new AssertionError("late cancel");}catch(CancellationException expected){checks++;}
        final int[] jobCalls={0};
        try {service.sample(400,400,()->++jobCalls[0]>8);throw new AssertionError("job late cancel");}
        catch(CancellationException expected){checks++;}
        check(service.sample(400,400).equals(new S2HillslopeHistory(field).sample(400,400)),"partial cache publication");
        check(left.equals(new S2HillslopeHistory(field).sample(-1,7)),"retry changed");
        try(var pool=Executors.newFixedThreadPool(4)) {
            var one=pool.submit(()->service.sample(-1,7));var two=pool.submit(()->service.sample(64,7));
            check(one.get().equals(left)&&two.get().equals(right),"concurrent changes");
        }
        for(int i=0;i<18;i++)service.sample(i*64,256);
        check(left.equals(service.sample(-1,7)),"eviction changed");
        for(int edge:new int[]{-30_000_000,30_000_000})check(Double.isFinite(service.sample(edge,edge).bedrockY()),"world support edge");
        try{p.nodes().clear();throw new AssertionError("mutable");}catch(UnsupportedOperationException expected){checks++;}
        System.out.printf(java.util.Locale.ROOT,"S2_HILLSLOPE_OK checks=%d cover_delta=[%.9f,%.9f] time4to8=%.9f time8to16=%.9f space8to4=%.9f source=%.9f final=%.9f boundary=%.9f%n",checks,minDelta,maxDelta,timeError,timeErrorFine,spaceError,totalSource,finalStock,boundary);
    }
    private static void near(double a,double b,double tolerance,String message){check(Math.abs(a-b)<=tolerance,message+": "+a+" / "+b);}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
