package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.MetreRegionalEnvironment;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.RegionalAlpineEnvironment;
import com.geolab.worldgen.natural.RegionalParentDrainage;
import java.util.ArrayList;
import java.util.concurrent.Executors;

/** Independent pre-optimization expression, including datum rounding and exposure validation. */
public final class GeologicalSamplingEquivalenceTest {
    public static void main(String[] args) throws Exception {
        int checks=0;
        for(long seed:new long[]{73,74,75,76}) {
            var drainage=RegionalParentDrainage.discover(seed,new StagedMetrePatch.Bounds(-32,-32,64,64));
            var parent=new RegionalAlpineEnvironment(seed,drainage);
            var optimized=new GeologicalEnvironment(seed,drainage);
            var rocks=optimized.geology().orElseThrow();
            var inherited=new RegionalAlpineEnvironment(seed);
            var jobs=new ArrayList<java.util.concurrent.Callable<Void>>();
            for(int i=0;i<128;i++) {
                double x=-64+(i%16)*8.5,z=-32+(i/16)*8.5;
                jobs.add(()->{
                    var c=inherited.at(x,z);
                    var oldParent=new MetreRegionalEnvironment.Control(drainage.height(x,z)+1024,c.rockResistance(),
                            c.jointDensity(),c.jointStrike(),c.permeability(),c.lateralContrast(),c.ancientIce(),
                            6,c.lapseCPerMetre(),c.precipitationMetresPerSecond(),c.snowSupply(),c.windAxis());
                    if(!oldParent.equals(parent.at(x,z)))throw new AssertionError("Host reuse changed datum/control at "+x+","+z);
                    double y=oldParent.groundAltitudeMetres()-1024;
                    rocks.requireExposure(x,y,z);
                    var oldRock=rocks.sample(x,y,z);
                    if(!oldRock.equals(rocks.sampleExposed(x,y,z)))throw new AssertionError("Exposed material changed");
                    var p=oldRock.properties();
                    var old=new MetreRegionalEnvironment.Control(oldParent.groundAltitudeMetres(),p.resistance(),p.jointDensity(),
                            rocks.history(x,z).parent().strikeRadians(),Math.min(1,p.conductivityMPerS()/1e-7),0,oldParent.ancientIce(),
                            oldParent.temperatureAtSeaLevelC(),oldParent.lapseCPerMetre(),oldParent.precipitationMetresPerSecond(),oldParent.snowSupply(),oldParent.windAxis());
                    for(int pass=0;pass<3;pass++) {
                        if(!old.equals(optimized.at(x,z)))throw new AssertionError("Memo changed geological controls");
                        if(!oldParent.equals(optimized.climateAt(x,z)))throw new AssertionError("Memo changed climate");
                    }
                    return null;
                });
            }
            try(var executor=Executors.newFixedThreadPool(4)) {
                for(var job:executor.invokeAll(jobs))job.get();
            }
            double former=rocks.history(0,0).presentPaleoSurfaceY(0,0);
            try { rocks.sampleExposed(0,former,0);throw new AssertionError("Missing exposure envelope rejection"); }
            catch(IllegalArgumentException expected) {
                if(!expected.getMessage().equals("Present ground exceeds inherited denudation envelope"))throw expected;
            }
            checks+=128*8+1;
        }
        checks+=alternatingClimateAndCancellation();
        System.out.println("GEOLOGICAL_SAMPLING_EQUIVALENCE_TEST_OK checks="+checks);
    }

    private static int alternatingClimateAndCancellation(){
        int checks=0;
        for(long seed:new long[]{73,-74,Long.MIN_VALUE,Long.MAX_VALUE})for(boolean remediation:new boolean[]{false,true}){
            var actual=new GeologicalEnvironment(seed,null,remediation);
            var expected=new RegionalAlpineEnvironment(seed,null,remediation);
            double[][] points={{-1,-1},{-.5,-.5},{0.0,0.0},{-0.0,-0.0}};
            var first=new MetreRegionalEnvironment.Control[points.length];
            for(int i=0;i<points.length;i++)first[i]=actual.climateAt(points[i][0],points[i][1]);
            for(int pass=0;pass<3;pass++)for(int i=0;i<points.length;i++){
                var value=actual.climateAt(points[i][0],points[i][1]);
                if(value!=first[i])throw new AssertionError("Alternating parent query was not reused");
                if(!expected.at(points[i][0],points[i][1]).equals(value))throw new AssertionError("Climate field changed");
                checks+=2;
            }
            for(int i=0;i<32;i++)actual.climateAt(1024*i+.5,-256*i-.5);
            for(var point:points){
                if(!expected.at(point[0],point[1]).equals(actual.climateAt(point[0],point[1])))
                    throw new AssertionError("Eviction changed climate field");
                checks++;
            }
            var cancelled=new java.util.concurrent.atomic.AtomicBoolean();
            com.geolab.worldgen.performance.PlanningCancellation.run(cancelled::get,()->{
                actual.climateAt(0,0);cancelled.set(true);
                try{actual.climateAt(0,0);throw new AssertionError("Parent memo hit ignored cancellation");}
                catch(com.geolab.worldgen.performance.PlanningCancellation.Cancelled expectedFailure){cancelled.set(false);}
                return null;
            });
            checks++;
        }
        return checks;
    }
}
