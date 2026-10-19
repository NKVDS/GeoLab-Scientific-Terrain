package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.MetreRegionalEnvironment;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Full material API plus an independent pre-projection weathering formula. */
public final class RunoffNumericEquivalenceTest {
    private static int checks,effectiveWeather;
    private static void equal(double expected,double actual,String why){
        checks++;
        if(Double.doubleToRawLongBits(expected)!=Double.doubleToRawLongBits(actual))
            throw new AssertionError(why+": "+expected+" != "+actual);
    }
    private static void rejects(Runnable query){
        checks++;
        try{query.run();throw new AssertionError("Missing rejection");}
        catch(IllegalArgumentException expected){}
    }
    public static void main(String[] args){
        for(long seed:new long[]{73,-74})for(var mode:GeologicalField.Mode.values())
            for(double temperature:new double[]{-60,-6,0,6,60})for(double rain:new double[]{0,8e-8}){
                var field=new GeologicalField(seed,mode,(x,z)->new GeologicalField.ExposureClimate(2000.75,temperature,rain),"numeric-test");
                for(double x:new double[]{-4096.5,-.5,.5,4096.5})for(double y:new double[]{-511.5,1100.5,1999.999,2000,2000.5,2001}){
                    var before=field.sampleBeforeExposure(x,y,x);
                    double expected=before.properties().conductivityMPerS();
                    if(y>=2000&&y<2001){
                        var receipt=SurfaceWeathering.observe(temperature,rain,before);
                        if(receipt.effective()){
                            effectiveWeather++;
                            double weakening=Math.min(.25,receipt.freezeThawCycles()*.002);
                            expected=Math.min(.01,expected*(1+5*weakening));
                        }
                    }
                    equal(expected,field.conductivityMPerS(x,y,x),"Original weathering expression");
                    equal(field.sample(x,y,x).properties().conductivityMPerS(),field.conductivityMPerS(x,y,x),"Full field projection");
                }
            }
        if(effectiveWeather==0)throw new AssertionError("No effective weather fixture");
        for(long seed:new long[]{73,74,75,76})for(boolean remediation:new boolean[]{false,true}){
            var fields=new GeologicalEnvironment(seed,null,remediation);
            var env=fields.freeze(seed,new StagedMetrePatch.Bounds(-16,-16,32,32),"numeric-regression");
            for(int z=-16;z<=16;z+=8)for(int x=-16;x<=16;x+=8){
                double host=env.height(x,z);
                for(double y:new double[]{host,Math.floor(host)+.5,host-1,host-300})
                    equal(env.sampleAtHeight(x,y,z).permeability(),env.permeabilityAtHeight(x,y,z),"Final/mineral exposure and datum");
            }
            rejects(()->env.permeabilityAtHeight(Double.NaN,0,0));
            rejects(()->env.permeabilityAtHeight(env.grid().maxX()+1,0,0));
            rejects(()->env.permeabilityAtHeight(0,Double.NaN,0));
            var cancelled=new java.util.concurrent.atomic.AtomicBoolean();
            PlanningCancellation.run(cancelled::get,()->{
                cancelled.set(true);
                try{env.permeabilityAtHeight(0,0,0);throw new AssertionError("Numeric query bypassed cancellation");}
                catch(PlanningCancellation.Cancelled expected){checks++;cancelled.set(false);}
                return null;
            });
        }
        fallback();
        System.out.println("RUNOFF_NUMERIC_EQUIVALENCE_OK checks="+checks+" effective_weather="+effectiveWeather);
    }
    private static void fallback(){
        var control=new MetreRegionalEnvironment.Control(3024,.9,.2,0,.9,0,0,6,.006,1e-8,.7,0);
        var grid=new MetreRegionalEnvironment.Grid(-16,-16,4,4,16);
        var controls=new ArrayList<MetreRegionalEnvironment.Control>();
        for(int i=0;i<16;i++)controls.add(control);
        var plain=MetreRegionalEnvironment.freeze(84,"numeric-grid",MetreRegionalEnvironment.Reference.scientific(),grid,controls,100);
        equal(.9,plain.permeabilityAtHeight(0,1234,0),"Grid inherited permeability");
        var rocks=new GeologicalField(84,GeologicalField.Mode.SEDIMENTARY_STRUCTURE);
        int[] reads={0};
        MetreRegionalEnvironment.ContinuousFields custom=new MetreRegionalEnvironment.ContinuousFields(){
            public MetreRegionalEnvironment.Control at(double x,double z){reads[0]++;return control;}
            public Optional<GeologicalField> geology(){return Optional.of(rocks);}
        };
        var env=MetreRegionalEnvironment.freezeContinuous(84,"numeric-foreign",rocks.fingerprint(),MetreRegionalEnvironment.Reference.scientific(),grid,controls,100,custom);
        int previous=reads[0];
        double numeric=env.permeabilityAtHeight(0,2000,0);
        if(reads[0]-previous!=2)throw new AssertionError("Unknown source bypassed original full query");
        equal(env.sampleAtHeight(0,2000,0).permeability(),numeric,"Foreign source fallback");
        var dry=env.hostPatch(new StagedMetrePatch.Bounds(0,0,2,2),4);
        var ledger=com.geolab.worldgen.metre.SpatialMetreMaterialLedger.forPatch(dry,List.of(
                new com.geolab.worldgen.metre.SpatialMetreMaterialLedger.Entry("geolab:rock",rocks.fingerprint(),4,4)));
        double k=Math.min(1,rocks.sample(.5,2000.5,.5).properties().conductivityMPerS()/1e-7);
        equal(k,MaterialRunoff.permeability(dry,ledger,0,0),"Bare rock runoff");
        equal(1e-8*.7*(1-.5*k),MaterialRunoff.discharge(dry,ledger,0,0),"Runoff forcing/order");
    }
}
