package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static com.geolab.worldgen.v3.ResidualRidgeNetwork.*;

public final class ResidualRidgeNetworkTest {
    private static int assertions;
    public static void main(String[] args){
        var left=new ScientificTerrainV3.Cut("geolab:test/left",90,-100,110,50,0,1,2);
        var right=new ScientificTerrainV3.Cut("geolab:test/right",90,100,110,50,0,1,2);
        var points=new ArrayList<Point>();for(int x=0;x<=216;x+=18)points.add(new Point(x,0,260));
        var crest=new Crest("geolab:test/crest",left,right,points);
        near(crest.length(),216,"crest length");near(crest.at(54).height(),260,"inherited height");
        var sharp=new Sculpt(crest,2,30,List.of());
        Heights base=(x,z)->260-.015*z*z;
        Heights finalHeight=(x,z)->base.at(x,z)-sharp.removal(x,z,base.at(x,z));
        for(int x=-70;x<=280;x+=2)for(int z=-70;z<=70;z+=2){
            double raw=base.at(x,z),h=finalHeight.at(x,z);check(h<=raw&&Double.isFinite(h),"erosion never adds a ridge wall");
            if(x< -64||x>280||Math.abs(z)>=60)near(h,raw,"outside compact support unchanged");
        }
        near(finalHeight.at(100,0),260,"nucleus retained, not deposited");
        check(finalHeight.at(100,24)<base.at(100,24)-20,"flank narrowing has actual geometry");
        var measurement=measure(sharp,finalHeight);check(measurement.narrow().size()>=6,"narrow arete measured from final slopes");
        var cols=new Sculpt(crest,2,30,List.of(new Notch("geolab:test/col/0",NotchKind.COL,66,12,32,22),new Notch("geolab:test/col/1",NotchKind.COL,142,12,32,24)));
        var colMeasurement=measure(cols,(x,z)->base.at(x,z)-cols.removal(x,z,base.at(x,z)));
        check(colMeasurement.cols().size()==2,"two real longitudinal lows with descending sides");
        var breach=new Sculpt(crest,2,30,List.of(new Notch("geolab:test/breach",NotchKind.BREACH,108,14,42,44)));
        check(measure(breach,(x,z)->base.at(x,z)-breach.removal(x,z,base.at(x,z))).breaches().size()==1,"deep notch measured");
        check(measure(cols,(x,z)->110).narrow().isEmpty()&&measure(cols,(x,z)->110).cols().isEmpty(),"erased intentions never gain ridge labels");
        for(int x=0;x<216;x+=2)near(sharp.removal(x,10,100),0,"does not recut lower unrelated valley");
        for(double x:new double[]{0,18,54,108,198,216})for(double z:new double[]{0,2,24,40,60}){
            double a=sharp.removal(x-1e-5,z,base.at(x-1e-5,z)),b=sharp.removal(x+1e-5,z,base.at(x+1e-5,z));
            check(Math.abs(a-b)<1e-3,"segment/end/taper continuity");
        }
        schema(crest);
        atomicNotches(crest);
        invalid(()->new Point(Double.NaN,0,0));
        invalid(()->new Notch("geolab:bad",NotchKind.COL,50,4,4,12));
        invalid(()->new Sculpt(crest,Double.NaN,30,List.of()));
        invalid(()->new Sculpt(crest,2,30,List.of(new Notch("geolab:bad",NotchKind.COL,5,12,24,12))));
        invalid(()->new Crest("geolab:bad",left,left,points));
        invalid(()->crest.nearest(Double.NaN,0));
        System.out.println("RESIDUAL_RIDGE_NETWORK_TEST_OK assertions="+assertions);
    }
    private static void atomicNotches(Crest crest){
        var compiler=new CausalGraph(List.of(spec(),notchSpec()));var cr=new CausalGraph.Ref("geolab:test","crest");var ir=new CausalGraph.Ref("geolab:test","ice");var jr=new CausalGraph.Ref("geolab:test","joints");
        var inputs=Map.of("crest",cr,"ice",ir,"joints",jr);
        var facts=Map.of(cr,new CausalGraph.External(CREST,crest),ir,new CausalGraph.External(CirqueFloorIncision.ICE,.8),jr,new CausalGraph.External(CirqueFloorIncision.JOINTS,.8));
        int accepted=0,absent=0;
        for(int seed=0;seed<20;seed++){
            var parent=new CausalGraph.Event("geolab:test/erosion","geolab:residual_ridge_erosion","geolab:test",inputs,Map.of("selection_weight",1.0,"relief_scale",1.0),crest.bounds(),1);
            var child=new CausalGraph.Event("geolab:test/notch","geolab:ridge_notch_erosion","geolab:test",Map.of("parent",new CausalGraph.Ref(parent.id(),"recipe")),Map.of("slot",1.0),crest.bounds(),1);
            var result=compiler.evaluate(seed,1,List.of(child,parent),facts);
            check(result.events().getFirst().event().id().equals(parent.id()),"parent support runs before atomic notch regardless of insertion order");
            if(result.events().getLast().outcome() instanceof CausalGraph.Accepted a){accepted++;check(a.facts().get("notch") instanceof Notch,"notch child emits its own typed geometry");}else absent++;
            var unselected=new CausalGraph.Event(parent.id(),parent.specId(),parent.ownerId(),inputs,Map.of("selection_weight",0.0,"relief_scale",1.0),crest.bounds(),1);
            var resultAbsent=compiler.evaluate(seed,1,List.of(child,unselected),facts);
            check(resultAbsent.events().getLast().outcome() instanceof CausalGraph.Absent,"no surviving parent means no invented notch");
        }
        check(accepted>0&&absent>0,"atomic notch acceptance and absence tested");
    }
    private static void invalid(Runnable r){boolean caught=false;try{r.run();}catch(IllegalArgumentException e){caught=true;}check(caught,"invalid ridge input rejected");}
    private static void schema(Crest crest){
        var compiler=new CausalGraph(List.of(spec()));var cr=new CausalGraph.Ref("geolab:test","crest");var ir=new CausalGraph.Ref("geolab:test","ice");var jr=new CausalGraph.Ref("geolab:test","joints");
        var inputs=Map.of("crest",cr,"ice",ir,"joints",jr);
        var facts=Map.of(cr,new CausalGraph.External(CREST,crest),ir,new CausalGraph.External(CirqueFloorIncision.ICE,.8),jr,new CausalGraph.External(CirqueFloorIncision.JOINTS,.8));
        boolean sawCols=false,sawBreach=false,sawUnnotched=false;
        for(int seed=0;seed<24;seed++){
            var event=new CausalGraph.Event("geolab:test/erosion","geolab:residual_ridge_erosion","geolab:test",inputs,Map.of("selection_weight",1.0,"relief_scale",1.0),crest.bounds(),1);
            var result=compiler.evaluate(seed,1,List.of(event),facts);var accepted=(CausalGraph.Accepted)result.events().getFirst().outcome();var recipe=(Recipe)accepted.facts().get("recipe");
            sawUnnotched|=recipe.proposedNotches().isEmpty();sawCols|=recipe.proposedNotches().size()==2;sawBreach|=recipe.proposedNotches().size()==1;
            check(accepted.effects().stream().allMatch(e->e.channel()==CausalGraph.Channel.BEDROCK),"ridge event only writes bedrock");
            check(result.equals(compiler.evaluate(seed,1,List.of(event),facts)),"stable typed event repeat");
        }
        check(sawCols&&sawBreach&&sawUnnotched,"all process states exercised without forcing each site");
    }
    private static void near(double a,double b,String why){check(Math.abs(a-b)<1e-8,why);}
    private static void check(boolean ok,String why){assertions++;if(!ok)throw new AssertionError(why);}
}
