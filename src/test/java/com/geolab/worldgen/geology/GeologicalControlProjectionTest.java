package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.MetreRegionalEnvironment;
import com.geolab.worldgen.metre.PlanningIntegerFieldMemo;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/** Independent pre-projection weather formula, field rejection and mixed-cache controls. */
public final class GeologicalControlProjectionTest {
    private static int checks;
    private static final String PROPERTY="geolab.planningGeologicalNumericControls";

    public static void main(String[] args){
        String previous=System.getProperty(PROPERTY);
        try { weatherOracle(); fieldsAndFailures(); controlsAndMemo(); }
        finally {if(previous==null)System.clearProperty(PROPERTY);else System.setProperty(PROPERTY,previous);}
        System.out.println("GEOLOGICAL_CONTROL_PROJECTION_OK checks="+checks);
    }

    private static void weatherOracle(){
        var rock=GeologicalHistory.structured(73,0,0,false,false).sample(0,0,0);
        for(int cycles:new int[]{0,1,125,126,1000})for(double wet:new double[]{0,.01}){
            var receipt=new SurfaceWeathering.Receipt(cycles,.02,wet,.02,"projection-oracle");
            var p=rock.properties();
            double weakening=Math.min(.25,cycles*.002);
            var expected=receipt.effective()?new GeologicalMaterial.Properties(p.grainDensityKgM3(),p.porosity(),
                    Math.min(.01,p.conductivityMPerS()*(1+5*weakening)),p.resistance()*(1-weakening),p.jointDensity(),
                    p.calibration()+"/"+SurfaceWeathering.VERSION):p;
            equal(expected,SurfaceWeathering.properties(rock,receipt));
            var material=SurfaceWeathering.apply(rock,receipt);
            equal(expected,material.properties());
            var old=receipt.effective()?new GeologicalMaterial(rock.unitId()+"/exposure-weathered",rock.lithology(),
                    rock.origin(),expected,rock.structure(),rock.alteration()+"/"+SurfaceWeathering.VERSION+"/"+receipt):rock;
            check(old.equals(material),"full material identity unchanged");
        }
    }

    private static void fieldsAndFailures(){
        for(var mode:GeologicalField.Mode.values())for(long seed:new long[]{73,-74}){
            var field=new GeologicalField(seed,mode,(x,z)->new GeologicalField.ExposureClimate(0,-2,1e-8),"projection-test");
            for(double x:new double[]{-4096.5,-1,-.5,-0d,0d,.5,4095.5,4096})
                for(double z:new double[]{-.5,0,4096})for(double y:new double[]{-1024,-1,0,.5,1})
                    sameOutcome(()->field.sampleExposed(x,y,z).properties(),()->field.exposedProperties(x,y,z));
            double former=field.history(0,0).presentPaleoSurfaceY(0,0);
            for(double y:new double[]{former,former+1,Double.NaN,Double.POSITIVE_INFINITY,-1e9})
                sameOutcome(()->field.sampleExposed(0,y,0).properties(),()->field.exposedProperties(0,y,0));
            for(double x:new double[]{30_000_001,Double.NaN,Double.NEGATIVE_INFINITY})
                sameOutcome(()->field.sampleExposed(x,0,0).properties(),()->field.exposedProperties(x,0,0));
            var noWeather=new GeologicalField(seed,mode);
            sameOutcome(()->noWeather.sampleExposed(0,0,0).properties(),()->noWeather.exposedProperties(0,0,0));
        }
        for(var climate:new GeologicalField.ExposureClimate[]{
                new GeologicalField.ExposureClimate(0,Double.NaN,1e-8),
                new GeologicalField.ExposureClimate(0,-2,-1e-8),
                new GeologicalField.ExposureClimate(0,-2,Double.POSITIVE_INFINITY)}){
            var field=new GeologicalField(73,GeologicalField.Mode.INTRUSIVE_SYSTEM,(x,z)->climate,"invalid-weather");
            sameOutcome(()->field.sampleExposed(0,.5,0).properties(),()->field.exposedProperties(0,.5,0));
        }
    }

    private static void controlsAndMemo(){
        var bounds=new StagedMetrePatch.Bounds(-8,-8,17,17);
        for(long seed:new long[]{72,73,74,75})for(boolean remediation:new boolean[]{false,true}){
            System.setProperty(PROPERTY,"false");
            var old=new GeologicalEnvironment(seed,null,remediation);
            var expected=old.freeze(seed,bounds,"projection-environment");
            System.setProperty(PROPERTY,"true");
            var source=new GeologicalEnvironment(seed,null,remediation);
            var actual=source.freeze(seed,bounds,"projection-environment");
            check(expected.fingerprint().equals(actual.fingerprint()),"environment identity unchanged");
            try(var scope=PlanningIntegerFieldMemo.open(actual,bounds)){
                for(int pass=0;pass<2;pass++)for(int z=-8;z<=8;z++)for(int x=-8;x<=8;x++){
                    System.setProperty(PROPERTY,"false");
                    var sample=expected.sample(x,z);
                    var climate=expected.climateAtHeight(x,700,z);
                    System.setProperty(PROPERTY,"true");
                    equal(sample,actual.sample(x,z));
                    bits(sample.groundY(),actual.height(x,z));
                    equal(climate,actual.climateAtHeight(x,700,z));
                }
                var cancelled=new AtomicBoolean();
                PlanningCancellation.run(cancelled::get,()->{
                    actual.sample(0,0);cancelled.set(true);
                    try{actual.height(0,0);throw new AssertionError("Cancellation bypassed on height hit");}
                    catch(PlanningCancellation.Cancelled expectedFailure){checks++;}
                    cancelled.set(false);return null;
                });
                check(scope.statistics().hits()>0&&scope.statistics().climateHits()>0,"mixed full/height/climate cache exercised");
            }
            check(PlanningIntegerFieldMemo.globalRetainedBytes()==0,"memo bytes released");
            for(double[] point:new double[][]{{-.5,.5},{-0d,-0d},{4096.5,-4096.5}}){
                System.setProperty(PROPERTY,"false");
                var control=old.at(point[0],point[1]);
                System.setProperty(PROPERTY,"true");
                equal(control,source.at(point[0],point[1]));
            }
        }
    }

    private static void sameOutcome(Supplier<?> old,Supplier<?> projected){
        Object expected;
        try{expected=old.get();}
        catch(RuntimeException failure){
            try{projected.get();throw new AssertionError("Lost rejection: "+failure);}
            catch(RuntimeException actual){check(failure.getClass()==actual.getClass()&&java.util.Objects.equals(failure.getMessage(),actual.getMessage()),"same rejection");}
            return;
        }
        equal(expected,projected.get());
    }
    private static void bits(double expected,double actual){check(Double.doubleToRawLongBits(expected)==Double.doubleToRawLongBits(actual),"raw double bits unchanged");}
    private static void equal(Object expected,Object actual){check(expected.equals(actual),"value/identity changed: "+expected+" / "+actual);}
    private static void check(boolean valid,String message){checks++;if(!valid)throw new AssertionError(message);}
}
