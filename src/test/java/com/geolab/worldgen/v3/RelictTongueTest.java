package com.geolab.worldgen.v3;

import java.util.*;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;
import static com.geolab.worldgen.v3.RelictTongue.*;

public final class RelictTongueTest {
    private static int assertions;
    static Candidate candidate(ThermalHistory thermal,double ridges){
        var route=new ArrayList<TalusAccumulation.Point>();for(int x=0;x<=100;x++)route.add(new TalusAccumulation.Point(x,0,260-1.1*x));
        var source=new Deposit("test:source",0,0,0,20,14,20,Cover.ROCK);
        var root=new Deposit("test:root",76,0,0,22,15,24,Cover.BLOCKS);
        var body=new Deposit("test:body",100,0,0,32,14,10,Cover.RELICT,DepositShape.RELICT_TONGUE,new Morphology(.6,ridges,.4));
        return new Candidate("test:relict","test:site",new TalusAccumulation.Feeder(source,route),root,body,thermal);
    }
    public static void main(String[] args){
        var p=candidate(new ThermalHistory("test:history",.7,.2,.4,2000),0);
        var compiled=compile(123,p);var a=compiled.accepted();check(a!=null,"explicitly frozen -> crept -> thawed body exists");
        check(compiled.causal().events().size()==3,"three independently typed atoms");
        check(a.history().displacement()==24&&a.history().descent()>20,"nonzero measured historical displacement and descent");
        check(a.currentIce()==0&&a.historicalIceLost()>0,"explicit thawed state and historical ice account");
        check(Math.abs(a.solid()-a.bulk()*(1-POROSITY))<1e-6,"current solid/void budget");
        check(Math.abs(a.solid()-sampledVolume(a.feeder().source()))<1e-6,"own source removal funded");
        check(a.body().geometry(RelictTongue.Morphology.class).ridges()==0,"ridges optional, not definitional");
        check(a.history().frozen().mixture().x()!=a.body().x(),"historical source reservoir not current terrain");
        for(var event:compiled.causal().events())if(event.outcome() instanceof CausalGraph.Accepted accepted)
            check(accepted.effects().stream().noneMatch(e->e.channel()==CausalGraph.Channel.WATER),"historical melting is not present lake recharge");
        Heights before=(x,z)->260-1.1*x;
        Heights bed=(x,z)->before.at(x,z)-a.feeder().source().addition(x,z);
        Heights surface=(x,z)->bed.at(x,z)+a.body().addition(x,z);
        var observed=observe(a,before,bed,surface);check(observed.visible()&&observed.landmarks()==5,"actual complete shape visible");
        check(!observe(a,before,bed,bed).visible(),"intent without deposit cannot label");
        check(!observe(a,before,bed,(x,z)->surface.at(x,z)+10).visible(),"unrelated blanket cannot certify");
        check(!observe(a,before,bed,(x,z)->x<30?before.at(x,z):surface.at(x,z)).visible(),"missing source scar cannot certify");
        check(!observe(a,before,bed,(x,z)->x>120?bed.at(x,z):surface.at(x,z)).visible(),"erased front cannot certify");
        check(!observe(a,before,bed,(x,z)->Double.NaN).visible(),"nonfinite realized surface fails closed");
        check(compile(123,p).accepted().equals(a),"pure deterministic repeated recipe");
        var ledger=new MaterialLedger();ledger.credit(new MaterialLedger.Source(a.feeder().source().id(),"test:historical_rock",a.solid()));
        check(Math.abs(ledger.allocate(a.feeder().source().id(),a.body().id(),a.bulk(),POROSITY)-a.bulk())<1e-6,"existing ledger accepts isolated private shape");
        check(Math.abs(ledger.snapshot().residual())<1e-6,"ledger closes without water or duplicate origin");
        for(var t:List.of(new ThermalHistory("test:never_frozen",.1,.1,.4,2000),new ThermalHistory("test:still_frozen",.8,.6,.4,2000),new ThermalHistory("test:not_thawed",.52,.42,.4,2000),new ThermalHistory("test:no_ice",.7,.2,.05,2000),new ThermalHistory("test:seasonal",.7,.2,.4,1))){
            var denied=compile(123,candidate(t,0));check(denied.accepted()==null,"missing historical/thermal condition absent");
            for(var e:denied.causal().events())if(e.outcome() instanceof CausalGraph.Accepted success)check(success.effects().stream().allMatch(effect->effect.amount()==0),"failed later atom does not excavate earlier source");
        }
        var uphill=new ArrayList<>(p.feeder().route());var q=uphill.get(50);uphill.set(50,new TalusAccumulation.Point(q.x(),q.z(),q.height()+4));
        check(compile(123,new Candidate(p.id(),p.parent(),new TalusAccumulation.Feeder(p.feeder().source(),uphill),p.root(),p.body(),p.thermal())).accepted()==null,"uphill creep rejected");
        invalid(()->new Accepted(a.id(),a.parent(),a.feeder(),a.body(),a.history(),a.solid(),a.bulk(),a.historicalIceLost(),1));
        invalid(()->new Accepted(a.id(),a.parent(),a.feeder(),a.body(),a.history(),a.solid()+2,a.bulk(),a.historicalIceLost(),0));
        invalid(()->new Frozen(p,a.solid(),a.historicalIceLost()+2,a.history().frozen().mixture()));
        invalid(()->new Deformed(a.history().frozen(),a.history().displacement()+1,a.history().descent()));
        invalid(()->new Morphology(Double.NaN,0,0));invalid(()->new ThermalHistory("test:h",.7,.2,.9,2000));invalid(()->new ThermalHistory("test:h",.7,.2,.4,-1));
        invalid(()->new Deposit("test:bad",0,0,0,20,10,10,Cover.SCREE,DepositShape.ELLIPTIC,new Morphology(.6,0,0)));
        invalid(()->new Deposit("test:bad",0,0,0,20,10,10,Cover.RELICT,DepositShape.RELICT_TONGUE));
        for(double ridges:new double[]{0,.08,.12})for(double rounding:new double[]{.35,.6,.8}){
            var m=new Morphology(rounding,ridges,.7);check(Math.abs(m.weight(0,0)-1)<1e-9,"center thickness convention");
            for(double u=-1.1;u<=1.1;u+=.013)for(double v=-1.1;v<=1.1;v+=.037){double w=m.weight(u,v);check(Double.isFinite(w)&&w>=0,"bounded nonnegative body");if(Math.abs(u)>=1||Math.abs(v)>=1)check(w==0,"compact support");}
            check(m.weight(.999999,0)<1e-8&&m.weight(0,.999999)<1e-8,"smooth edge joins bed");
        }
        for(int seed=1;seed<=5;seed++)for(int boundary=-2;boundary<=2;boundary++){
            var left=thermal(seed,3072.0*boundary-1e-5,-1700,175);var right=thermal(seed,3072.0*boundary+1e-5,-1700,175);
            check(Math.abs(left.formerlyFrozen()-right.formerlyFrozen())<1e-7,"regional thermal seam continuity");
            check(thermal(seed,200,-1700,100).formerlyFrozen()<thermal(seed,200,-1700,260).formerlyFrozen(),"elevation support is coherent");
        }
        System.out.println("RELICT_TONGUE_TEST_OK assertions="+assertions+" observed="+observed);
    }
    private static void invalid(Runnable run){try{run.run();throw new AssertionError("invalid record accepted");}catch(IllegalArgumentException expected){assertions++;}}
    private static void check(boolean ok,String why){assertions++;if(!ok)throw new AssertionError(why);}
}
