package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Executors;

/** Finite one-metre settling tests; no Minecraft runtime or glacier claim. */
public final class S2MetreSnowRedistributionTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        controls();
        isolatedDonorAndSingleHop();
        crossingBoundaryAndProjection();
        partitionAndOrder();
        cancellationAndValidation();
        seededWindows();
        System.out.println("S2MetreSnowRedistributionTest checks=" + checks + " minecraft_tested=false");
    }

    private static S2AlpineSnowHistory.Column column(double ground, double snow) {
        return new S2AlpineSnowHistory.Column(new S2RockfallHistory.Column(ground - .25, .25), snow);
    }
    private static S2AlpineSnowHistory.Column slope(int x, int z, java.util.function.BooleanSupplier cancelled) {
        return column(100 - .7 * x + .3 * z + .02 * x * z,
                .2 + .01 * Math.floorMod(3 * x + 7 * z, 11));
    }
    private static void controls() {
        var flat = S2MetreSnowRedistribution.evolve((x,z,c)->column(100, .2 + .01*Math.floorMod(x+z, 7)),
                -4, -4, 8, 8, ()->false);
        for (var cell : flat.cells()) {
            check(cell.column().equals(column(100, .2 + .01*Math.floorMod(cell.x()+cell.z(),7))), "flat unchanged");
            check(cell.outgoing().isEmpty() && cell.incomingSnowWater()==0, "flat no artificial redistribution");
        }
        var dry = S2MetreSnowRedistribution.evolve((x,z,c)->column(100-2*x-z, 0), 0, 0, 8, 8, ()->false);
        for (var cell:dry.cells()) check(cell.finalSnowWater()==0, "snow cannot be created on steep dry terrain");
    }
    private static void isolatedDonorAndSingleHop() {
        S2MetreSnowRedistribution.SurfaceSnowSource source=(x,z,c)->column(100-2*x-.5*z, x==0&&z==0?.4:0);
        var patch=S2MetreSnowRedistribution.evolve(source,-4,-4,9,9,()->false);
        double total=0,received=0;
        int receivers=0;
        for(var cell:patch.cells()) {
            total+=cell.finalSnowWater();
            if(cell.x()!=0||cell.z()!=0) {
                received+=cell.finalSnowWater();
                if(cell.finalSnowWater()>0) {
                    receivers++;
                    check(Math.abs(cell.x())<=1 && Math.abs(cell.z())<=1, "arrival must not move twice");
                    check(source.sample(cell.x(),cell.z(),()->false).terrain().bedrockY()<100,
                            "isolated snow enters lower ground only");
                    check(cell.outgoingSnowWater()==0, "empty donor cannot forward incoming snow");
                }
            }
        }
        near(total,.4,"closed support retains original finite stock");
        near(received,patch.cell(0,0).outgoingSnowWater(),"isolated source funds receivers");
        check(receivers>1,"asymmetric slope distributes among real lower neighbours");
        check(patch.cell(0,0).finalSnowWater()>0 && patch.cell(0,0).finalSnowWater()<.4,"source partially exposed");
    }
    private static void crossingBoundaryAndProjection() {
        var extended=S2MetreSnowRedistribution.evolve(S2MetreSnowRedistributionTest::slope,-8,-8,16,16,()->false);
        double original=0,finalWater=0,in=0,out=0;
        for(var cell:extended.cells()) {
            boolean donorOwned=owned(cell.x(),cell.z());
            if(donorOwned) { original+=cell.originalSnowWater();finalWater+=cell.finalSnowWater(); }
            double outgoing=0;
            for(var f:cell.outgoing()) {
                boolean receiverOwned=owned(cell.x()+f.deltaX(),cell.z()+f.deltaZ());
                if(donorOwned&&!receiverOwned)out+=f.waterCubicMetres();
                if(!donorOwned&&receiverOwned)in+=f.waterCubicMetres();
                outgoing+=f.waterCubicMetres();
                double from=slope(cell.x(),cell.z(),()->false).terrain().bedrockY();
                double to=slope(cell.x()+f.deltaX(),cell.z()+f.deltaZ(),()->false).terrain().bedrockY();
                check(to<from,"every funded edge follows actual lower ground");
            }
            near(outgoing,cell.outgoingSnowWater(),"edge transfers fund total outgoing");
            near(cell.residual(),0,"local closure");
            var old=slope(cell.x(),cell.z(),()->false);
            check(cell.column().terrain().equals(old.terrain()),"rock and cover must remain exact");
            double error=cell.column().snowDepthMetres()-cell.column().snowEighths()/8.0;
            check(error>=-1e-14&&error<.125,"one-eighth snow projection error bounds");
            check(cell.finalSnowWater()>=0&&cell.outgoingSnowWater()<=cell.originalSnowWater(),"finite stock");
        }
        near(original+in-out,finalWater,"owned volume closes with explicit boundary exchange");
        check(in>0&&out>0,"test actually exercises both boundary directions");
    }
    private static boolean owned(int x,int z){return x>=-4&&x<4&&z>=-4&&z<4;}

    private static void partitionAndOrder() throws Exception {
        var large=S2MetreSnowRedistribution.evolve(S2MetreSnowRedistributionTest::slope,-8,-8,16,16,()->false);
        var small=S2MetreSnowRedistribution.evolve(S2MetreSnowRedistributionTest::slope,-3,-2,5,7,()->false);
        for(var cell:small.cells())check(cell.equals(large.cell(cell.x(),cell.z())),"partition-independent full diagnostics");
        var forward=new S2MetreSnowRedistribution(S2MetreSnowRedistributionTest::slope);
        var reverse=new S2MetreSnowRedistribution(S2MetreSnowRedistributionTest::slope);
        var coords=new ArrayList<int[]>();
        for(int z=-17;z<=17;z+=17)for(int x=-17;x<=17;x+=17)coords.add(new int[]{x,z});
        var expected=new ArrayList<S2MetreSnowRedistribution.Cell>();
        for(var p:coords)expected.add(forward.cell(p[0],p[1],()->false));
        Collections.reverse(coords);
        for(int i=0;i<coords.size();i++) {
            var p=coords.get(i);
            check(reverse.cell(p[0],p[1],()->false).equals(expected.get(expected.size()-1-i)),"reverse cache order");
        }
        try(var executor=Executors.newFixedThreadPool(3)) {
            var tasks=new ArrayList<java.util.concurrent.Callable<S2MetreSnowRedistribution.Cell>>();
            var concurrent=new S2MetreSnowRedistribution(S2MetreSnowRedistributionTest::slope);
            for(var p:coords)tasks.add(()->concurrent.cell(p[0],p[1],()->false));
            var futures=executor.invokeAll(tasks);
            for(int i=0;i<futures.size();i++)check(futures.get(i).get().equals(expected.get(expected.size()-1-i)),"parallel order");
        }
        int[] calls={0};
        var counted=new S2MetreSnowRedistribution((x,z,c)->{calls[0]++;return slope(x,z,c);});
        counted.sample(0,0);check(calls[0]==400,"full patch source work bound");
        counted.sample(15,15);check(calls[0]==400,"warm patch does not rerun source history");
        for(int i=1;i<=S2MetreSnowRedistribution.CACHE_LIMIT+1;i++)counted.sample(i*16,0);
        var renewed=counted.sample(0,0);
        check(renewed.equals(forward.sample(0,0)),"cache eviction cannot alter result");
    }
    private static void cancellationAndValidation() {
        var service=new S2MetreSnowRedistribution(S2MetreSnowRedistributionTest::slope);
        int[] polls={0};
        try{service.sample(-1,-1,()->++polls[0]>170);throw new AssertionError("cancellation ignored");}
        catch(CancellationException expected){checks++;}
        check(service.sample(-1,-1).equals(new S2MetreSnowRedistribution(S2MetreSnowRedistributionTest::slope).sample(-1,-1)),"retry exact");
        for(int edge:new int[]{-29_999_999,29_999_999,Integer.MAX_VALUE}) {
            try{service.sample(edge,0);throw new AssertionError("unsupported edge accepted");}
            catch(IllegalArgumentException expected){checks++;}
        }
        var flat=new S2MetreSnowRedistribution((x,z,c)->column(100,.1));
        check(flat.sample(-29_999_998,29_999_998).equals(column(100,.1)),"complete support near hard world edge");
        try {S2MetreSnowRedistribution.evolve((x,z,c)->new S2AlpineSnowHistory.Column(new S2RockfallHistory.Column(0,-1),.1),0,0,1,1,()->false);
            throw new AssertionError("negative ground cover accepted");}
        catch(IllegalArgumentException expected){checks++;}
    }
    private static void seededWindows() {
        int changedTotal=0;
        for(int[] scene:new int[][]{{73,400,400},{0,-256,-64},{74,-128,256}}) {
            long start=System.nanoTime();
            long seed=scene[0];
            var inherited=new S2InheritedRelief(seed);
            var material=new S2InheritedRockMass(seed);
            var rockfall=new S2RockfallHistory(inherited);
            var runoff=new S2RunoffHistory(rockfall);
            var slab=new S2DrySlabHistory(inherited,runoff,material);
            var talus=new S2TalusRedistribution(slab);
            var incision=new S2MaterialAwareRunoffHistory(talus,inherited,material);
            var snow=new S2AlpineSnowHistory(seed,incision::sampleSupport);
            var refined=new S2MetreSnowRedistribution(snow::sample);
            int changed=0,lost=0,gained=0,bare=0,covered=0;
            double maxWaterChange=0;
            for(int z=scene[2];z<scene[2]+16;z++)for(int x=scene[1];x<scene[1]+16;x++) {
                var actual=refined.sample(x,z);var old=snow.sample(x,z);
                check(actual.terrain().equals(old.terrain()),"seeded v15 ground preserved");
                int before=old.snowEighths(),after=actual.snowEighths();
                if(after!=before)changed++;
                if(after<before)lost++;
                if(after>before)gained++;
                if(before>0&&after==0)bare++;
                if(before==0&&after>0)covered++;
                maxWaterChange=Math.max(maxWaterChange,Math.abs(actual.snowWaterDepth()-old.snowWaterDepth()));
            }
            changedTotal+=changed;
            System.out.println("seed="+seed+" origin="+scene[1]+","+scene[2]+" changed_snow_eighths="+changed
                    +" thinner="+lost+" thicker="+gained+" became_bare="+bare+" became_covered="+covered
                    +" max_water_change="+maxWaterChange+" cold_ms="+(System.nanoTime()-start)/1e6);
        }
        check(changedTotal>0,"real seed windows must include a visible snow projection difference");
    }
    private static void near(double a,double b,String why){check(Math.abs(a-b)<=1e-10*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),why+" "+a+" != "+b);}
    private static void check(boolean okay,String why){checks++;if(!okay)throw new AssertionError(why);}
}
