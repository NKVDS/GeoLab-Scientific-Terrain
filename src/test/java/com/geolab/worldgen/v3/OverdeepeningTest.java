package com.geolab.worldgen.v3;

import java.util.List;
import java.util.Map;

public final class OverdeepeningTest {
    private static int assertions;
    private static final ScientificTerrainV3.Cut PARENT=new ScientificTerrainV3.Cut("test:cirque",0,0,100,42,0,1,2,
            new CirqueMorphology.Shape(0,1,1,1,1,0,.22,2.6,6));
    private static final ScientificTerrainV3.Outlet ROUTE=new ScientificTerrainV3.Outlet("test:route",0,0,200,0,115,78,40);
    public static void main(String[] args){
        flowApplicability();
        for(var kind:Overdeepening.Kind.values()){
            var c=Overdeepening.candidate("test:basin/"+kind.name().toLowerCase(),PARENT,ROUTE,kind,.8,.5,(x,z)->100);
            var plan=Overdeepening.compile(7,"test:owner",List.of(c),1);
            check(plan.basins().size()==1,"eligible broad ice erosion accepted");
            var a=plan.basins().getFirst();var s=a.shape();
            double volume=0;for(var p:c.columns()){
                double change=a.removal(p.x(),p.z());volume+=change;
                check(change<=s.removal(p.x(),p.z(),p.host())+1e-8,"spatial accommodation cannot exceed proposal budget");
                if(change>0)check(Overdeepening.mayAffect(PARENT,p.x(),p.z()),"broad-phase query contains every eroded column");
            }
            check(Math.abs(volume-a.removedVolume())<1e-8,"all-column measured volume");
            check(a.belowReferenceColumns()>=16,"below independent downstream reference");
            check(s.removal(0,0,100)>22,"reaches beneath outlet reference without using lake depth");
            check(s.removal(0,0,85)==0,"unrelated lower valley remains unmodified");
            check(s.removal(0,0,-49)==0,"no cut below supported world bed");
            check(s.removal(s.length()+1,0,100)==0,"compact support");
            var bounds=s.bounds();
            for(int i=0;i<=20;i++){
                double z=bounds.minZ()+(bounds.maxZ()-bounds.minZ())*i/20;
                check(a.removal(bounds.minX()-1e-6,z)==0&&a.removal(bounds.maxX()+1e-6,z)==0,"interpolation cannot escape declared x support");
                double x=bounds.minX()+(bounds.maxX()-bounds.minX())*i/20;
                check(a.removal(x,bounds.minZ()-1e-6)==0&&a.removal(x,bounds.maxZ()+1e-6)==0,"interpolation cannot escape declared z support");
            }
            check(Overdeepening.compile(7,"test:owner",List.of(c),0).basins().isEmpty(),"ordinary cirque counterexample");
            var weak=Overdeepening.candidate("test:weak",PARENT,ROUTE,kind,.2,.5,(x,z)->100);
            check(Overdeepening.compile(7,"test:owner",List.of(weak),1).basins().isEmpty(),"insufficient ice remains absent");
            for(int i=0;i<100;i++){
                double theta=i*Math.PI/50,px=s.length()*Math.cos(theta),pz=s.width()*Math.sin(theta);
                check(Math.abs(s.removal(px*.999999,pz*.999999,100)-s.removal(px*1.000001,pz*1.000001,100))<1e-5,"smooth zero edge");
            }
            check(kind==Overdeepening.Kind.ASYMMETRIC ? s.removal(10,0,100)>s.removal(-10,0,100)
                    : s.removal(10,0,100)==s.removal(-10,0,100),"directed asymmetry only in assigned morphology");
            var event=plan.causal().events().getFirst();var output=(CausalGraph.Accepted)event.outcome();
            check(output.effects().size()==1&&output.effects().getFirst().channel()==CausalGraph.Channel.BEDROCK
                    &&output.effects().getFirst().amount()==-volume,"one actual erosion effect, no water/deposit write");
            check(plan.equals(Overdeepening.compile(7,"test:owner",List.of(c),1)),"deterministic identity");
            rejects(()->new Overdeepening.Accepted(c,a.removedVolume()+10,a.belowReferenceColumns()),"forged volume");
            rejects(()->new Overdeepening.Accepted(c,a.removedVolume(),a.belowReferenceColumns()+1),"forged low area");
            rejects(()->new Overdeepening.Candidate(s,c.columns().subList(1,c.columns().size()),.8,.5),"missing sample");
            var wrong=new java.util.ArrayList<>(c.columns());wrong.set(0,wrong.get(1));
            rejects(()->new Overdeepening.Candidate(s,wrong,.8,.5),"duplicate sample");
            rejects(()->Overdeepening.compile(7,"test:owner",List.of(c,c),1),"duplicate owner source");
            var other=Overdeepening.candidate("test:other",PARENT,ROUTE,kind,.8,.5,(x,z)->100);
            var reversed=Overdeepening.compile(7,"test:owner",List.of(other,c),1);
            check(reversed.equals(Overdeepening.compile(7,"test:owner",List.of(c,other),1)),"event order isolation");
        }
        var lowRoute=new ScientificTerrainV3.Outlet("test:low",0,0,200,0,115,0,40);
        var insufficient=Overdeepening.candidate("test:insufficient",PARENT,lowRoute,Overdeepening.Kind.BROAD,.8,.5,(x,z)->100);
        var shallow=Overdeepening.compile(0,"test:owner",List.of(insufficient),1).basins();
        check(shallow.size()==1&&shallow.getFirst().removedVolume()>0&&shallow.getFirst().belowReferenceColumns()==0,
                "real abrasion survives without deepening to obtain an overdeepened label");
        rejects(()->new Overdeepening.Shape("test:bad",PARENT,ROUTE,Overdeepening.Kind.BROAD,Math.PI,30,30,30,0),"opposite flow");
        rejects(()->new Overdeepening.Shape("test:bad",PARENT,ROUTE,Overdeepening.Kind.BROAD,0,30,10,30,0),"broad must be broad");
        rejects(()->new Overdeepening.Shape("test:bad",PARENT,ROUTE,Overdeepening.Kind.FLOW_ELONGATED,0,30,30,30,0),"elongated needs aspect");
        rejects(()->new Overdeepening.Shape("test:bad",PARENT,ROUTE,Overdeepening.Kind.ASYMMETRIC,0,30,30,30,0),"asymmetric needs directed asymmetry");
        rejects(()->new Overdeepening.Shape("test:bad",PARENT,ROUTE,Overdeepening.Kind.BROAD,0,90,90,30,0),"cannot leave parent");
        rejects(()->Overdeepening.candidate("test:bad",PARENT,ROUTE,Overdeepening.Kind.BROAD,Double.NaN,.5,(x,z)->100),"invalid history");
        System.out.println("OVERDEEPENING_TEST_OK assertions="+assertions);
    }
    private static void flowApplicability(){
        for(var kind:Overdeepening.Kind.values())for(double length:new double[]{0,.711295306974,Math.nextDown(1.0),1,Math.nextUp(1.0),2}){
            var outlet=new ScientificTerrainV3.Outlet("test:boundary",0,0,length,0,115,78,40);
            int[] calls={0};
            var result=Overdeepening.candidateIfApplicable("test:boundary",PARENT,outlet,kind,.8,.5,
                    (x,z)->{calls[0]++;return 100;});
            check(result.isPresent()==(length>=1),"exact one-block applicability boundary");
            if(length<1){
                check(calls[0]==0,"inapplicable flow must not sample host");
                rejects(()->Overdeepening.candidate("test:strict",PARENT,outlet,kind,.8,.5,(x,z)->100),
                        "strict shape validation remains intact");
                check(Overdeepening.compile(7,"test:owner",result.stream().toList(),1).basins().isEmpty(),
                        "short flow has no excavation effect");
            }else{
                var c=result.orElseThrow();
                check(calls[0]==c.columns().size()&&calls[0]>0,"eligible flow samples exactly once");
                check(c.shape().outlet().equals(outlet),"inherited outlet is never stretched");
                check(c.equals(Overdeepening.candidate("test:boundary",PARENT,outlet,kind,.8,.5,(x,z)->100)),
                        "eligible morphology and columns unchanged");
            }
        }
        var invalid=new ScientificTerrainV3.Outlet("test:nonfinite",0,0,Double.NaN,0,115,78,40);
        rejects(()->Overdeepening.candidateIfApplicable("test:bad",PARENT,invalid,Overdeepening.Kind.BROAD,.8,.5,(x,z)->100),
                "nonfinite flow is not ordinary absence");
    }
    private static void check(boolean ok,String why){assertions++;if(!ok)throw new AssertionError(why);}
    private static void rejects(Runnable run,String why){try{run.run();}catch(IllegalArgumentException expected){assertions++;return;}throw new AssertionError(why);}
}
