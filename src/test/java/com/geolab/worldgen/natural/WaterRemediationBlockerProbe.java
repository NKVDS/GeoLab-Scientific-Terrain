package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.*;
import java.util.*;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.Point;

/** Read-only physical diagnosis against a frozen product JAR, not world/game QA. */
public final class WaterRemediationBlockerProbe {
    private static int checks;
    private static final int[][] D4={{-1,0},{0,-1},{0,1},{1,0}};

    public static void main(String[] args) {
        fixtures();
        var bounds=new StagedMetrePatch.Bounds(-1024,-512,2048,1024);
        var parent=RegionalParentDrainage.discover(73,bounds,true,true);
        double rain=0,retained=0;
        for(var node:parent.budgets().values()) {
            rain+=node.localRunoff()*3600;
            retained+=node.retainedCubicMetres();
            check(close(node.localRunoff()+node.incoming(),node.forwarded()+node.retainedCubicMetres()/3600),
                    "Every parent account conserves the declared liquid runoff");
        }
        check(close(rain,retained),"Complete upstream closure conserves rain, no missing water source");
        var failures=new TreeMap<String,Integer>();
        int routes=0,accepted=0,startUnconfined=0,noCardinalBankPair=0,noBankWithin39=0;
        int positive=0,nonCardinalDetours=0;
        double qMin=Double.POSITIVE_INFINITY,qMax=0;
        for(var t:parent.intersecting(bounds)) {
            if(!(t.upstreamDischarge()>0))continue;
            positive++;qMin=Math.min(qMin,t.upstreamDischarge());qMax=Math.max(qMax,t.upstreamDischarge());
            var start=new Point((int)t.upstream().xMetres(128),(int)t.upstream().zMetres(128));
            boolean confined=false,wide=false;
            for(int[] d:D4) {
                if(parent.height(start.x()+d[0],start.z()+d[1])>=parent.height(start.x(),start.z()))continue;
                confined|=bankCeiling(parent,start,d[0],d[1],6,false)>parent.height(start.x(),start.z());
                wide|=bankCeiling(parent,start,d[0],d[1],39,true)>parent.height(start.x(),start.z());
            }
            if(!confined)noCardinalBankPair++;
            if(!wide)noBankWithin39++;
            try {
                var route=parent.route(t);routes++;
                if(route.size()>129)nonCardinalDetours++;
                check(route.getFirst().equals(start),"No supply relocation");
                for(int i=1;i<route.size();i++) {
                    var a=route.get(i-1);var b=route.get(i);
                    check(Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z())==1,"D4 continuity");
                    check(parent.height(a.x(),a.z())>parent.height(b.x(),b.z()),"Actual bed descent");
                }
                var next=route.get(1);
                if(bankCeiling(parent,start,next.x()-start.x(),next.z()-start.z(),6,false)
                        <=parent.height(start.x(),start.z()))startUnconfined++;
            }catch(IllegalStateException unknown) {
                check(unknown.getMessage().startsWith("UNKNOWN:"),"Route remains explicitly unresolved");
            }
            try {
                var flow=parent.compile(t);
                check(parent.verifies(flow),"Accepted flow needs unchanged upstream provenance and balance");
                accepted++;
            }catch(IllegalArgumentException|IllegalStateException unknown) {
                failures.merge(unknown.getMessage(),1,Integer::sum);
            }
        }
        System.out.println("WATER_PARENT seed=73 cells="+parent.budgets().size()+" event_rain_m3="+rain
                +" event_retained_m3="+retained+" positive_transfers="+positive+" q_min="+qMin+" q_max="+qMax);
        System.out.println("WATER_ROUTES complete="+routes+" detours="+nonCardinalDetours
                +" start_unconfined="+startUnconfined+" no_downhill_cardinal_bank_pair_at_6="+noCardinalBankPair
                +" no_downhill_cardinal_bank_pair_anywhere_within_39="+noBankWithin39+" accepted="+accepted);
        failures.forEach((reason,count)->System.out.println("WATER_REJECTION count="+count+" reason="+reason));
        check(positive==143&&routes==140&&accepted==0,"Frozen .7/.8 seed73 observation reproduces");
        check(failures.getOrDefault("UNCONFINED_SECTION",0)==139,"Published unconfined failure count reproduces");
        System.out.println("WATER_REMEDIATION_BLOCKER_OK checks="+checks+" product_changed=false minecraft_runtime=false");
    }

    private static double bankCeiling(RegionalParentDrainage parent,Point p,int dx,int dz,int width,boolean nearestBank) {
        double left=Double.NEGATIVE_INFINITY,right=Double.NEGATIVE_INFINITY;
        for(int k=nearestBank?1:width;k<=width;k++) {
            left=Math.max(left,parent.height(p.x()-k*dz,p.z()+k*dx));
            right=Math.max(right,parent.height(p.x()+k*dz,p.z()-k*dx));
        }
        return Math.min(left,right);
    }

    private static void fixtures() {
        // The same routed discharge on a valley and on an inclined sheet.
        // These are numerical fixtures, never production catchment evidence.
        var valley=flowFixture(true);
        var reach=valley.reaches().getFirst();
        check(close(reach.input(),reach.lost()+reach.delivered()),"Confined physical fixture conserves discharge");
        check(reach.end()==MetreSurfaceFlowCompiler.End.PARENT_RECEIVER,"Known receiving endpoint retained");
        for(var sample:reach.samples()) {
            check(sample.headY()>sample.bedY(),"Positive depth without changing the bed");
            check(close(sample.inflow(),sample.outflow()+sample.loss()),"Each section conserves discharge");
        }
        boolean rejected=false;
        try{flowFixture(false);}catch(IllegalStateException ex){rejected="UNCONFINED_SECTION".equals(ex.getMessage());}
        check(rejected,"A strictly downhill sheet is not a channel");
        System.out.println("WATER_FIXTURE valley_conserved=true sheet_rejected=true source=explicit_numeric_fixture_not_production");
    }

    private static MetreSurfaceFlowCompiler.Result flowFixture(boolean valley) {
        var b=new StagedMetrePatch.Bounds(0,-8,17,17);
        var grid=new MetreRegionalEnvironment.Grid(0,-8,17,17,1);
        var controls=new ArrayList<MetreRegionalEnvironment.Control>();
        for(int z=-8;z<=8;z++)for(int x=0;x<17;x++)
            controls.add(new MetreRegionalEnvironment.Control(2024-.08*x+(valley?Math.abs(z):.2*z),
                    .7,.4,.2,.5,.1,.8,6,.0065,1e-7,.3,2.8));
        var common=MetreRegionalEnvironment.freeze(73,"water-blocker-fixture-"+valley,
                MetreRegionalEnvironment.Reference.scientific(),grid,controls,4096);
        var dry=common.hostPatch(b,289);
        var material=SpatialMetreMaterialLedger.forPatch(dry,List.of(
                new SpatialMetreMaterialLedger.Entry("minecraft:stone",common.fingerprint(),289,289)));
        var route=new ArrayList<Point>();for(int x=0;x<17;x++)route.add(new Point(x,0));
        var supply=new MetreSurfaceFlowCompiler.Supply("numeric-fixture",MetreSurfaceFlowCompiler.Origin.PARENT_RUNOFF,
                route.getFirst(),null,.001,"fixture-not-a-certified-catchment",common.fingerprint());
        return MetreSurfaceFlowCompiler.compileRouted(dry,material,null,List.of(supply),
                new MetreSurfaceFlowCompiler.Parameters(.04,0,8,.2,1,6),
                new MetreSurfaceFlowCompiler.Limits(289,1,17,100_000),Map.of(supply.id(),route));
    }
    private static boolean close(double a,double b){return Math.abs(a-b)<=1e-10*Math.max(1,Math.max(Math.abs(a),Math.abs(b)));}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
