package com.geolab.worldgen.v3;

import java.util.HashSet;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

public final class MoraineHistoryTest {
    private static int checks;
    private static final Cut CUT=new Cut("geolab:test/cut",0,0,100,70,.3,1,.8);
    private static final Outlet ROUTE=new Outlet("geolab:test/route",0,0,360,190,104,70,48);
    private static FiveScaleAtlas.Conditions conditions(double ice,double supply){return new FiveScaleAtlas.Conditions(.5,.6,.5,.3,ice,supply,.2,.3);}
    public static void main(String[] args){
        for(var c:new FiveScaleAtlas.Conditions[]{conditions(.1,.6),conditions(.7,0)}){
            var plan=MoraineHistory.plan(7,"geolab:test/history",CUT,ROUTE,c);
            check(plan.snapshot().isEmpty()&&plan.proposals().isEmpty(),"unsupported history cannot emit deposits");
            check(plan.causal().events().size()==6,"atomic parent and five bounded children recorded");
            check(plan.causal().events().stream().allMatch(e->e.outcome() instanceof CausalGraph.Absent),"absence propagates, not dropped history");
        }
        var shortRoute=new Outlet(ROUTE.id(),0,0,10,2,104,100,48);
        check(MoraineHistory.plan(7,"geolab:test/history",CUT,shortRoute,conditions(.7,.6)).snapshot().isEmpty(),"short route has no invented extension");
        int coexisting=0,multiple=0,both=0,empty=0,observedLeft=0,observedRight=0,acceptedSides=0,preserved=0,dissected=0;long signature=1;
        for(int seed=0;seed<256;seed++){
            var plan=MoraineHistory.plan(seed,"geolab:test/history",CUT,ROUTE,conditions(.7,.6));
            check(plan.equals(MoraineHistory.plan(seed,"geolab:test/history",CUT,ROUTE,conditions(.7,.6))),"repeat uses identical private snapshot");
            var h=plan.snapshot().orElseThrow();double previous=Double.POSITIVE_INFINITY;double previousWidth=0;
            if(h.dissected())dissected++;else preserved++;
            signature=31*signature+(h.dissected()?1:0);
            for(var margin:h.margins()){
                check(margin.reach()<previous&&margin.reach()<=h.reach(),"retreat is ordered within inherited reach");
                if(Double.isFinite(previous))check(previous-margin.reach()>previousWidth+margin.halfWidth(),"successive mother ridges have separate reaches");
                previous=margin.reach();previousWidth=margin.halfWidth();
            }
            var ids=new HashSet<String>();int lateral=0,transverse=0;var sides=new HashSet<Integer>();
            for(var p:plan.proposals()){
                check(ids.add(p.id())&&p.body().id().equals(p.id()),"independent stable consumer identities");
                check(p.historyId().equals(h.id())&&p.routeId().equals(ROUTE.id()),"typed parent route, no ID replacement guess");
                check(p.dissected()==h.dissected(),"siblings cannot select contradictory exposure stages");
                if(p.kind()==MoraineHistory.Kind.LATERAL){
                    lateral++;sides.add(p.side());check(p.body().addition(p.body().x(),p.body().z())==0,"unsurveyed intent is not executable sediment");
                    var observation=LateralMorainePlacement.plan(seed,p.body(),ROUTE,MoraineHistoryTest::valleyHost);
                    if(observation.body().isPresent()){
                        acceptedSides++;
                        var strip=observation.body().orElseThrow().geometry(LateralMorainePlacement.Strip.class);
                        check(strip.side()==p.side(),"side observation cannot silently jump to opposite side");
                        for(var section:strip.sections())check(Math.hypot(section.channelX(),section.channelZ())<=h.reach()+1,"measured side cannot pass parent front");
                    }
                    if(p.side()<0)observedLeft++;else observedRight++;
                }else{
                    transverse++;var margin=h.margins().get(p.stage());
                    var anchor=ROUTE.point(margin.reach()/Math.hypot(360,190));
                    near(anchor[0],p.body().x(),"front uses shared curved route");near(anchor[1],p.body().z(),"front uses shared curved route");
                    near(Math.cos(p.body().axis()-MoraineHistory.tangent(ROUTE,margin.reach()/Math.hypot(360,190))),0,"front transverse to inherited tangent");
                    check(margin.deposited(),"only a retained pause can propose its ridge");
                }
                signature=31*signature+p.id().hashCode();signature=31*signature+Double.doubleToLongBits(p.body().x());
                for(int k=-4;k<=4;k++)signature=31*signature+Double.doubleToLongBits(p.body().morphology().weight(k/5.0,k/9.0));
            }
            for(var event:plan.causal().events())if(event.outcome() instanceof CausalGraph.Accepted a)check(a.effects().isEmpty(),"planning neither creates material nor raises water");
            if(lateral>0&&transverse>0)coexisting++;if(transverse>1)multiple++;if(sides.size()==2)both++;if(plan.proposals().isEmpty())empty++;
        }
        check(coexisting>0&&multiple>0&&both>0&&empty>0&&observedLeft>0&&observedRight>0&&acceptedSides>0&&preserved>0&&dissected>0,"coexistence, retreat, actual sides and absent/preserved/dissected counterexamples");
        System.out.printf("MORAINE_HISTORY_TEST_OK checks=%d seeds=256 coexist=%d multiple=%d bilateral=%d empty=%d accepted_sides=%d preserved=%d dissected=%d signature=%d%n",checks,coexisting,multiple,both,empty,acceptedSides,preserved,dissected,signature);
    }
    private static double valleyHost(double x,double z){
        double distance=Double.POSITIVE_INFINITY;
        for(int i=0;i<=256;i++){var p=ROUTE.point(i/256.0);distance=Math.min(distance,Math.hypot(x-p[0],z-p[1]));}
        return 100+.006*distance*distance;
    }
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    private static void near(double a,double b,String message){check(Math.abs(a-b)<1e-8,message);}
}
