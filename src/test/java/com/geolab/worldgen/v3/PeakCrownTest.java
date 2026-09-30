package com.geolab.worldgen.v3;

import java.util.List;
import static com.geolab.worldgen.v3.PeakCrown.*;

public final class PeakCrownTest {
    private static int assertions;
    public static void main(String[] args){
        List<ScientificTerrainV3.Cut> parents=List.of(parent(0),parent(1),parent(2));
        var support=new Support("geolab:test/crown",new Point(0,0,260),parents,0,0,110,true);
        var empty=new Recipe(support,List.of());
        var plan=new Plan(support,empty,null);
        Heights pyramid=(x,z)->260-.9*Math.hypot(x,z);
        var m=measure(plan,pyramid);
        check(m.horn()&&m.closed()&&!m.asymmetric()&&!m.toothed(),"symmetric isolated multi-sided summit");
        check(m.equals(measure(plan,(x,z)->Math.floor(pyramid.at(Math.round(x),Math.round(z))))),"predicted and actual integer surface use identical classification");
        check(!measure(plan,(x,z)->260).horn(),"a flat plateau with three nearby cirques is not a horn");
        check(!measure(plan,(x,z)->260-Math.abs(z)).closed(),"a ridge without closed summit is not a peak");
        Heights uneven=(x,z)->260-Math.hypot(x*(x>0?.45:1.4),z);
        check(measure(plan,uneven).asymmetric(),"unequal slope widths make a measured asymmetric horn");
        var notched=new Recipe(support,List.of(new Cut("geolab:tooth/a",-10,0,0,6,28,26),new Cut("geolab:tooth/b",11,0,0,6,28,26)));
        Heights broad=(x,z)->260-.35*Math.abs(x)-1.3*Math.abs(z);
        Heights toothed=(x,z)->broad.at(x,z)-notched.removal(x,z,broad.at(x,z));
        check(measure(new Plan(support,notched,null),toothed).toothed(),"independent final peaks and connecting high saddles qualify teeth");
        check(!measure(new Plan(support,notched,null),pyramid).toothed(),"a notch recipe without its actual geometry earns no tooth label");
        var oneSided=new Support("geolab:test/side",support.summit(),List.of(
                new ScientificTerrainV3.Cut("geolab:a",100,-20,110,45,0,1,2),
                new ScientificTerrainV3.Cut("geolab:b",100,0,110,45,0,1,2),
                new ScientificTerrainV3.Cut("geolab:c",100,20,110,45,0,1,2)),0,0,110,false);
        check(!measure(new Plan(oneSided,new Recipe(oneSided,List.of()),null),pyramid).horn(),"three parents on one side do not enclose a horn");
        var cut=new Cut("geolab:test/cut",26,0,0,40,48,32);
        var recipe=new Recipe(support,List.of(cut));
        for(int x=-120;x<=120;x+=2)for(int z=-120;z<=120;z+=2){
            double base=pyramid.at(x,z),r=recipe.removal(x,z,base);
            check(r>=0&&r<=32,"bounded erosion only");
            if(Math.abs(x)>100||Math.abs(z)>60)check(r==0,"finite footprint");
            check(recipe.removal(x,z,110)==0,"lower basin floors preserved");
        }
        for(int i=0;i<100;i++){
            double x=-14+i*.8;check(Math.abs(cut.removal(x-1e-5,0)-cut.removal(x+1e-5,0))<1e-3,"smooth compact cut edge");
        }
        var site=new ScientificTerrainV3.Site(new FiveScaleAtlas.Tile(0,0),1,0,0,
                new FiveScaleAtlas.Conditions(.8,.6,.8,0,.8,.6,.5,0),parents,List.of(),List.of(),List.of(),List.of(),null,null);
        var active=compile(1,site,pyramid,1);
        check(active.recipe().cuts().size()==3,"parent flank and child crown cuts both execute");
        check(active.causal().equals(compile(1,site,pyramid,1).causal()),"same identity has stable atomic results");
        for(var evaluated:active.causal().events()){
            var event=evaluated.event();boolean flank=event.specId().equals("geolab:peak_flank_erosion");
            double draw=CausalGraph.eventRandom(1,1,event.ownerId(),event.specId(),event.id(),event.randomRevision(),flank?"flank":"notches",0);
            var below=compile(1,site,pyramid,Math.max(0,draw-1e-10));
            var above=compile(1,site,pyramid,Math.min(1,draw+1e-10));
            check(below.recipe().cuts().stream().noneMatch(c->c.id().equals(event.id())||c.id().startsWith(event.id()+"/")),"below actual event draw produces no selected cut");
            check(above.recipe().cuts().stream().filter(c->c.id().equals(event.id())||c.id().startsWith(event.id()+"/")).count()==(flank?1:2),"crossing actual event threshold changes geometry");
        }
        var compiler=new CausalGraph(List.of(flankSpec(),teethSpec()));
        var events=new java.util.ArrayList<>(active.causal().events().stream().map(CausalGraph.Evaluated::event).toList());
        var facts=new java.util.HashMap<>(active.causal().facts());
        for(var event:events)facts.keySet().removeIf(ref->ref.eventId().equals(event.id()));
        java.util.Collections.reverse(events);
        check(active.causal().equals(compiler.evaluate(1,1,events,facts)),"child order cannot execute before its typed parent");
        check(compile(1,site,pyramid,0).recipe().cuts().isEmpty(),"zero selection does not manufacture erosion");
        check(compile(1,site,(x,z)->110,1).recipe().cuts().isEmpty(),"erased parent propagates absence to crown child");
        invalid(()->new Cut("geolab:bad",0,0,0,0,20,10));
        invalid(()->new Cut("geolab:bad",0,0,0,20,20,Double.NaN));
        invalid(()->new Support("geolab:bad",support.summit(),List.of(parents.getFirst(),parents.getFirst()),0,0,110,true));
        invalid(()->new Support("geolab:bad",support.summit(),parents,0,0,110,false));
        invalid(()->new Recipe(support,List.of(new Cut("geolab:bad",200,0,0,20,20,10))));
        System.out.println("PEAK_CROWN_TEST_OK assertions="+assertions);
    }
    private static ScientificTerrainV3.Cut parent(int i){double a=i*Math.PI*2/3;return new ScientificTerrainV3.Cut("geolab:test/cirque/"+i,Math.cos(a)*110,Math.sin(a)*110,110,45,a,1,2);}
    private static void invalid(Runnable action){boolean thrown=false;try{action.run();}catch(IllegalArgumentException e){thrown=true;}check(thrown,"invalid crown input rejected");}
    private static void check(boolean ok,String message){assertions++;if(!ok)throw new AssertionError(message);}
}
