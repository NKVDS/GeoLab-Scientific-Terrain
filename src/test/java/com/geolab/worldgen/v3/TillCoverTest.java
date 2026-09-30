package com.geolab.worldgen.v3;

import java.util.EnumSet;
import java.util.List;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

public final class TillCoverTest {
    private static int checks;
    private static final Cut CUT=new Cut("geolab:test/cut",0,0,100,70,0,1,.8);
    private static final Outlet ROUTE=new Outlet("geolab:test/route",0,0,250,0,100,70,48);
    private static MoraineHistory.Snapshot history(boolean cut){return new MoraineHistory.Snapshot("geolab:test/history",CUT,ROUTE,100,.7,cut,List.of());}
    public static void main(String[] args){
        grid();
        for(var scenario:TillCover.Scenario.values()){
            var body=TillCover.survey(7,"geolab:test/cover",history(false),scenario,(x,z)->100);
            check(body.shape()==DepositShape.TILL_COVER&&body.cover()==Cover.TILL,"material cover is separate from ridge shape");
            check(sampledVolume(body)>8,"gentle former bed retains a bounded material body");
            var cut=TillCover.survey(7,"geolab:test/cover",history(true),scenario,(x,z)->100);
            for(int i=-15;i<=15;i++){
                var point=ROUTE.point((history(true).reach()*.48+i)/250);
                check(cut.addition(point[0],point[1])==0,"same dissected history follows the actual curved inherited route");
            }
            var cliff=TillCover.survey(7,"geolab:test/cover",history(false),scenario,(x,z)->100+2*x);
            check(sampledVolume(cliff)==0,"no blanket over unsupported steep bed");
            double volume=0;
            for(int z=-64;z<=64;z++)for(int x=-32;x<=128;x++){
                double a=body.addition(x,z);volume+=a;
                check(a>=0&&a<=body.thickness(),"bounded nonnegative cover");
                check(cut.addition(x,z)<=a+1e-12,"later erosion cannot manufacture till");
            }
            check(Math.abs(volume-sampledVolume(body))<1e-8,"same integer columns as material ledger");
            check(body.equals(TillCover.survey(7,"geolab:test/cover",history(false),scenario,(x,z)->100)),"immutable repeated host survey");
            check(body.thickness()!=TillCover.survey(8,"geolab:test/cover",history(false),scenario,(x,z)->100).thickness(),"same scenario does not stamp one fixed thickness");
            var ledger=new MaterialLedger();ledger.credit(new MaterialLedger.Source("geolab:test/source","geolab:glacial_excavation",10));
            double allocated=ledger.allocate("geolab:test/source",body.id(),volume,.28);
            check(allocated*(1-.28)<=10+1e-10&&Math.abs(ledger.snapshot().residual())<1e-9,"no fabricated material top-up");
        }
        var scenarios=EnumSet.noneOf(TillCover.Scenario.class);int absent=0;
        for(int seed=0;seed<40;seed++){
            int[] calls={0};var p=TillCover.plan(seed,history(false),(x,z)->{calls[0]++;return 100;});
            if(p.proposal().isPresent())scenarios.add(p.proposal().orElseThrow().scenario());else{absent++;check(calls[0]==0,"occupancy precedes expensive host survey");}
            check(p.equals(TillCover.plan(seed,history(false),(x,z)->100)),"private event stream deterministic");
            check(p.causal().events().stream().allMatch(e->!(e.outcome() instanceof CausalGraph.Accepted a)||a.effects().isEmpty()),"proposal cannot bypass material allocation");
        }
        check(scenarios.size()==3&&absent>0,"three scenarios and explicit uncovered-bed counterexample");
        var shortHistory=new MoraineHistory.Snapshot("geolab:test/short",CUT,ROUTE,20,.7,false,List.of());
        check(TillCover.plan(7,shortHistory,(x,z)->{throw new AssertionError("short host sampled");}).proposal().isEmpty(),"short history safely absent");
        System.out.printf("TILL_COVER_TEST_OK checks=%d scenarios=%s absent=%d%n",checks,scenarios,absent);
    }
    private static void grid(){
        double[] values={0,0,0,0,1,0,0,0,0};
        var grid=new SampledDepositGeometry(DepositShape.TILL_COVER,3,3,values);values[4]=0;
        check(grid.weight(0,0)==1,"input grid defensively copied");
        check(grid.weight(1,0)==0&&grid.weight(-1,0)==0&&grid.weight(0,1)==0,"zero compact support");
        check(grid.weight(1-1e-5,0)<1e-10,"smooth compact boundary");
        boolean rejected=false;try{new SampledDepositGeometry(DepositShape.TILL_COVER,3,3,new double[]{1,0,0,0,0,0,0,0,0});}catch(IllegalArgumentException expected){rejected=true;}
        check(rejected,"nonzero grid boundary rejected");
    }
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
}
