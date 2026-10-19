package com.geolab.worldgen.metre;

import com.geolab.worldgen.geology.GeologicalEnvironment;
import com.geolab.worldgen.geology.LakeTopologyPublicationParityTest;
import com.geolab.worldgen.natural.NaturalTerrainField;
import com.geolab.worldgen.natural.RegionalAlpineEnvironment;
import com.geolab.worldgen.natural.RegionalParentDrainage;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/** Compare the projection to independently invoked complete controls and publications. */
public final class UncachedHeightProjectionTest {
    private static final String PROPERTY = "geolab.uncachedHeightProjection";
    private static int checks;

    public static void main(String[] args) {
        String original = System.getProperty(PROPERTY);
        try {
            System.clearProperty(PROPERTY);
            check(!PlanningIntegerFieldMemo.uncachedHeightProjectionEnabled(), "Unmeasured candidate defaults off");
            System.setProperty(PROPERTY, "true");
            var bounds = new StagedMetrePatch.Bounds(-128, -128, 257, 257);
            for(long seed : new long[]{72,73,74,75}) for(boolean remediation : new boolean[]{false,true}) {
                var natural = new NaturalTerrainField(seed,true,remediation);
                for(double x : new double[]{-4096,-1024,Math.nextDown(-1024d),-128,-0d,0,.5,
                        Math.nextDown(1024d),1024,Math.nextUp(1024d),4096,0x1.0p53,-0x1.0p53})
                    for(double z : new double[]{-128,0,Math.nextUp(0d),.5,128,4096})
                        bits(natural.at(x,z).groundAltitudeMetres(),natural.groundAltitude(x,z));
                var parent = new RegionalAlpineEnvironment(seed,null,remediation);
                var geology = new GeologicalEnvironment(seed,null,remediation);
                compare(parent,parent.freeze(seed,bounds,"height-parent/"+seed+"/"+remediation));
                compare(geology,geology.freeze(seed,bounds,"height-geology/"+seed+"/"+remediation));
            }
            for(boolean remediation : new boolean[]{false,true}) {
                var drainage = RegionalParentDrainage.discover(73,bounds,true,remediation);
                var parent = new RegionalAlpineEnvironment(73,drainage,remediation);
                compare(parent,parent.freeze(73,bounds,"height-drainage/"+remediation));
                var geology = new GeologicalEnvironment(73,drainage,remediation);
                compare(geology,geology.freeze(73,bounds,"height-drained-geology/"+remediation));
            }
            genericAndGridFallback();
            check(PlanningIntegerFieldMemo.globalRetainedBytes()==0
                    && PlanningIntegerFieldMemo.globalActiveScopes()==0,"No scope retention");
            System.out.println("UNCACHED_HEIGHT_PROJECTION_OK checks="+checks+" actual_game=false");
            LakeTopologyPublicationParityTest.main(new String[]{"uncached-height"});
        } finally {
            if(original==null) System.clearProperty(PROPERTY); else System.setProperty(PROPERTY,original);
        }
    }

    private static void compare(MetreRegionalEnvironment.ContinuousFields oracle,MetreRegionalEnvironment common) {
        String fingerprint=common.fingerprint();
        for(int pass=0;pass<2;pass++) for(int z=-128;z<=128;z+=13) for(int x=-128;x<=128;x+=11)
            bits(common.reference().worldY(oracle.at(x,z).groundAltitudeMetres()),common.height(x,z));
        for(double x : new double[]{-128,-.5,-0d,0,.5,Math.nextUp(.5),128,common.grid().maxX()})
            bits(common.reference().worldY(oracle.at(x,.5).groundAltitudeMetres()),common.height(x,.5));
        var b=new StagedMetrePatch.Bounds(-33,-34,67,69);
        System.setProperty(PROPERTY,"false"); var off=common.hostPatch(b,67*69);
        System.setProperty(PROPERTY,"true"); var on=common.hostPatch(b,67*69);
        check(off.witness().equals(on.witness()),"Host witness");
        check(off.lineage().orElseThrow().fingerprint().equals(on.lineage().orElseThrow().fingerprint())
                &&off.lineage().orElseThrow().nodes().equals(on.lineage().orElseThrow().nodes()),"Host lineage");
        for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++)
            bits(off.stagedHostHeight(x,z),on.stagedHostHeight(x,z));
        try(var scope=PlanningIntegerFieldMemo.open(common,b)) {
            common.height(-2,3);
            var sample=common.sample(-2,3);
            bits(common.reference().worldY(oracle.at(-2,3).groundAltitudeMetres()),sample.groundY());
            check(scope.statistics().hits()>0,"Existing sample prewarming retained");
        }
        reject(()->common.height(Double.NaN,0));
        reject(()->common.height(common.grid().maxX()+1d,0));
        var cancel=new AtomicBoolean();
        try {
            PlanningCancellation.run(cancel::get,()->{cancel.set(true);return common.height(0,0);});
            throw new AssertionError("Cancelled height survey admitted");
        } catch(PlanningCancellation.Cancelled expected){checks++;}
        check(fingerprint.equals(common.fingerprint()),"Frozen identity unchanged");
    }

    private static void genericAndGridFallback() {
        var c=new MetreRegionalEnvironment.Control(1900,.5,.2,.25,.1,0,.4,6,.006,1e-8,.5,.25);
        var grid=new MetreRegionalEnvironment.Grid(-16,-16,4,4,16);
        var controls=new ArrayList<MetreRegionalEnvironment.Control>();for(int i=0;i<16;i++)controls.add(c);
        var plain=MetreRegionalEnvironment.freeze(73,"height-grid",MetreRegionalEnvironment.Reference.scientific(),grid,controls,128);
        bits(plain.sample(.5,.5).groundY(),plain.height(.5,.5));
        var fail=new AtomicBoolean();
        MetreRegionalEnvironment.ContinuousFields generic=(x,z)->{if(fail.get())throw new IllegalArgumentException("generic rejection");return c;};
        var common=MetreRegionalEnvironment.freezeContinuous(73,"height-generic","height-generic-v1",
                MetreRegionalEnvironment.Reference.scientific(),grid,controls,128,generic);
        fail.set(true);reject(()->common.height(0,0));
    }
    private static void reject(Runnable action) {
        try{action.run();throw new AssertionError("Invalid input admitted");}
        catch(IllegalArgumentException expected){checks++;}
    }
    private static void bits(double expected,double actual) {
        check(Double.doubleToRawLongBits(expected)==Double.doubleToRawLongBits(actual),
                "Height bits differ "+Double.toHexString(expected)+" vs "+Double.toHexString(actual));
    }
    private static void check(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
}
