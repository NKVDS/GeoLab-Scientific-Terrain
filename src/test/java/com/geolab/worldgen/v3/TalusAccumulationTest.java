package com.geolab.worldgen.v3;

import java.util.*;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;
import static com.geolab.worldgen.v3.TalusAccumulation.*;

public final class TalusAccumulationTest {
    private static int checks;
    public static void main(String[] args){
        for(var kind:Kind.values()){
            var p=candidate(kind);var result=compile(42,p);var accepted=result.accepted();check(accepted!=null,"viable routed body exists");
            check(result.causal().equals(compile(42,p).causal()),"deterministic event graph");
            near(accepted.solid(),accepted.bulk()*(1-POROSITY),"solid/bulk reconciliation");
            near(accepted.solid(),accepted.feeders().stream().mapToDouble(f->sampledVolume(f.source())).sum(),"accepted source scars not oversized");
            Heights before=(x,z)->220-.5*x;
            Heights bed=(x,z)->before.at(x,z)-accepted.feeders().stream().mapToDouble(f->f.source().addition(x,z)).sum();
            Heights top=(x,z)->bed.at(x,z)+accepted.body().addition(x,z);
            var observed=observe(accepted,before,bed,top);check(observed.visible(),"final body and every source visible "+observed);
            check(!observe(accepted,before,before,before).visible(),"recipe without execution cannot produce variant");
            check(!observe(accepted,before,bed,(x,z)->top.at(x,z)+5).visible(),"unrelated overlay cannot certify body");
            check(!observe(accepted,before,bed,(x,z)->top.at(x,z)-5).visible(),"unrelated erosion cannot certify source");
            var body=accepted.body();
            near(body.addition(body.x(),body.z()),body.thickness(),"center thickness convention");
            for(int z=-65;z<=65;z++)for(int x=30;x<=165;x++){
                double v=body.addition(x,z);check(Double.isFinite(v)&&v>=0,"bounded nonnegative geometry");
                if(Math.hypot(x-body.x(),z-body.z())>Math.hypot(body.length(),body.width()))near(v,0,"finite support");
            }
            for(double edge:new double[]{-1,1}){
                double x=body.x()+edge*body.length();
                check(Math.abs(body.addition(x-1e-6,body.z())-body.addition(x+1e-6,body.z()))<1e-4,"edge no cliff to substrate");
            }
            var badRoute=new ArrayList<>(p.feeders().getFirst().route());var prev=badRoute.get(49);badRoute.set(50,new Point(50,prev.z(),prev.height()+1));
            var feeds=new ArrayList<>(p.feeders());feeds.set(0,new Feeder(feeds.getFirst().source(),badRoute));
            check(compile(42,new Candidate(p.id(),p.parent(),p.kind(),feeds,p.body())).accepted()==null,"uphill feeder rejects entire distributed body");
            var forged=new ArrayList<>(accepted.feeders());forged.set(0,new Feeder(forged.getFirst().source(),badRoute));
            invalid(()->new Accepted(accepted.id(),accepted.parent(),accepted.kind(),forged,accepted.body(),accepted.solid(),accepted.bulk()));
            var tiny=p.feeders().stream().map(f->{var s=f.source();return new Feeder(new Deposit(s.id(),s.x(),s.z(),s.axis(),s.length(),s.width(),.1,s.cover()),f.route());}).toList();
            check(compile(42,new Candidate(p.id(),p.parent(),p.kind(),tiny,p.body())).accepted()==null,"insufficient local supply is a real absence without coarse-region veto");
            invalid(()->new Accepted(accepted.id(),accepted.parent(),accepted.kind(),accepted.feeders(),accepted.body(),accepted.solid()+1,accepted.bulk()));
            invalid(()->new Supply(p,1));
            var eventList=new ArrayList<>(result.causal().events().stream().map(CausalGraph.Evaluated::event).toList());
            var facts=new HashMap<>(result.causal().facts());for(var e:eventList)facts.keySet().removeIf(r->r.eventId().equals(e.id()));Collections.reverse(eventList);
            check(result.causal().equals(new CausalGraph(List.of(supplySpec(),settlementSpec())).evaluate(42,1,eventList,facts)),"caller order cannot reverse supply/settlement");
        }
        var fan=candidate(Kind.CONE).body();
        check(fan.addition(116,fan.width()*.7)>0&&fan.addition(84,fan.width()*.7)==0,"fan widens downslope rather than symmetric ellipse");
        var apron=candidate(Kind.APRON);
        invalid(()->new Candidate(apron.id(),apron.parent(),apron.kind(),List.of(apron.feeders().getFirst()),apron.body()));
        invalid(()->new Point(0,0,Double.NaN));
        System.out.println("TALUS_ACCUMULATION_TEST_OK assertions="+checks);
    }
    private static Candidate candidate(Kind kind){
        boolean apron=kind==Kind.APRON;var feeders=new ArrayList<Feeder>();String id="geolab:test/"+kind.name().toLowerCase(Locale.ROOT);
        for(int i=0;i<(apron?3:1);i++){
            double z=apron?(i-1)*28:0;var source=new Deposit(id+"/source/"+i,0,z,0,apron?10:20,apron?8:14,20,Cover.ROCK);
            var route=new ArrayList<Point>();for(int x=0;x<=100;x++)route.add(new Point(x,z,220-.5*x));feeders.add(new Feeder(source,route));
        }
        var body=new Deposit(id+"/body",100,0,0,apron?22:32,apron?52:24,8,Cover.SCREE,apron?DepositShape.SCREE_APRON:DepositShape.TALUS_FAN);
        return new Candidate(id,"geolab:test",kind,feeders,body);
    }
    private static void invalid(Runnable r){boolean rejected=false;try{r.run();}catch(IllegalArgumentException e){rejected=true;}check(rejected,"invalid input rejected");}
    private static void near(double a,double b,String why){check(Math.abs(a-b)<1e-7*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),why);}
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
}
