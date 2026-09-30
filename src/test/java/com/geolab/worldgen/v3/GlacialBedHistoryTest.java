package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** No host/Outlet fabrication is needed to define a retained bed context.
 * This is parent-context validation, not a funded-deposit integration test. */
public final class GlacialBedHistoryTest {
    private static int checks;
    public static void main(String[] args){
        var cut=new Cut("geolab:cut",-930,720,108,70,.73,.8,.6);
        var baseline=GlacialBedHistory.plan(42,cut,.8,.6);var s=baseline.snapshot().orElseThrow();
        check(s.cut().equals(cut)&&s.id().equals(cut.id()+"/bed_history"),"actual accepted cut is the parent, not a margin or invented route");
        check(baseline.causal().events().size()==1,"one atomic parent fact");
        check(GlacialBedHistory.plan(42,cut,.8,.6).snapshot().equals(baseline.snapshot()),"repeatable immutable context");
        check(GlacialBedHistory.plan(99,cut,.8,.6).snapshot().equals(baseline.snapshot()),"context availability is not a random fake parent history");
        check(GlacialBedHistory.plan(42,cut,Math.nextDown(.35),.6).snapshot().isEmpty(),"insufficient inherited ice");
        check(GlacialBedHistory.plan(42,cut,.35,.6).snapshot().isPresent(),"inherited ice boundary included");
        check(GlacialBedHistory.plan(42,cut,.8,0).snapshot().isEmpty(),"no suitability counterexample");
        double minimum=8/.55;
        check(GlacialBedHistory.plan(42,new Cut("geolab:tiny",0,0,100,minimum-1e-7,0,1,.6),.8,.6).snapshot().isEmpty(),"no forced stretching of an unresolved floor");
        check(GlacialBedHistory.plan(42,new Cut("geolab:minimum",0,0,100,minimum,0,1,.6),.8,.6).snapshot().isPresent(),"minimum floor frame included");
        for(int ix=-10;ix<=10;ix++)for(int iz=-10;iz<=10;iz++){
            var frame=s.frame();double u=ix*.1*frame.length()/cut.radius(),v=iz*.1*frame.width()/(cut.radius()*cut.ellipticity());
            check(u*u+v*v<1,"entire frame remains inside the inherited conservative elliptical bed envelope");
        }
        reject(()->GlacialBedHistory.plan(42,cut,Double.NaN,.6));
        reject(()->GlacialBedHistory.plan(42,cut,.8,1.01));
        reject(()->GlacialBedHistory.plan(42,new Cut("geolab:bad",0,0,100,70,Double.NaN,1,.6),.8,.6));
        reject(()->new GlacialBedHistory.Snapshot("geolab:wrong",cut,.8,.6,new GlacialBedHistory.Frame(0,0,.73,20,20)));
        reject(()->new GlacialBedHistory.Frame(0,0,0,7.99,8));
        int proposed=0,absent=0;var scenarios=java.util.EnumSet.noneOf(TillCover.Scenario.class);
        for(int seed=0;seed<64;seed++){
            int[] calls={0};var cover=TillCover.plan(seed,s,(x,z)->{calls[0]++;return 100;});
            if(cover.proposal().isEmpty()){absent++;check(calls[0]==0,"floor retention selection precedes expensive host survey");continue;}
            proposed++;var p=cover.proposal().orElseThrow();scenarios.add(p.scenario());
            check(p.historyId().equals(s.id()),"floor uses the actual independent parent");
            check(p.body().x()==cut.x()&&p.body().z()==cut.z()&&p.body().length()==s.frame().length(),"floor frame is not displaced along a fabricated route");
            check(sampledVolume(p.body())>8,"common geometry operator has positive floor material demand");
        }
        check(proposed>0&&absent>0&&scenarios.size()==3,"common operator supports three floor requests and absent-floor counterexamples");
        System.out.println("GLACIAL_BED_HISTORY_TEST_OK checks="+checks+" floor_proposals="+proposed+" absent="+absent+" outlet_required=false material_debits_tested=false");
    }
    private static void reject(Runnable action){checks++;try{action.run();throw new AssertionError("Expected invalid context rejection");}catch(IllegalArgumentException expected){}}
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
}
