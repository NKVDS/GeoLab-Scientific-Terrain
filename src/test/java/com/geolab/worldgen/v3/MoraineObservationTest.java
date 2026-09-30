package com.geolab.worldgen.v3;
import java.util.List;
import java.util.Set;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;
public final class MoraineObservationTest {
    private static int checks;
    public static void main(String[] args){
        var body=new Deposit("geolab:history/margin/0",0,0,0,40,12,5,Cover.TILL,DepositShape.MORAINE_REMNANT,
                new MoraineRemnants.Profile(.3,.1,40,12,.6,List.of()));
        var p=proposal(body,0,MoraineHistory.Kind.MARGIN_RIDGE,0);
        var visible=MoraineObservation.observe(p,body,(x,z)->surface(body,x,z));
        check(visible.visible()&&visible.labels().equals(Set.of("geolab:ice_margin_moraine")),"whole visible margin not called breached");
        check(body.addition(visible.x(),visible.z())>=1,"anchor on actual parent material");
        check(!MoraineObservation.observe(p,body,(x,z)->new MoraineObservation.Surface(body.id(),5,100,true)).visible(),"submerged substrate is not exposed moraine");
        check(MoraineObservation.observe(p,body,(x,z)->new MoraineObservation.Surface(body.id(),5,100)).status()==MoraineObservation.Status.INSUFFICIENT_RELIEF,"flat material stripe is not a ridge");
        var thin=new Deposit(body.id(),body.x(),body.z(),body.axis(),body.length(),body.width(),.99,body.cover(),body.shape(),body.morphology());
        check(!MoraineObservation.observe(p,thin,(x,z)->new MoraineObservation.Surface(body.id(),1,100)).visible(),"fractional deposit crossing a voxel boundary cannot certify a block-scale ridge");
        check(MoraineObservation.observe(p,body,(x,z)->{var s=surface(body,x,z);return new MoraineObservation.Surface(s.sourceId(),s.thickness(),s.height()+.4*z);}).visible(),"cross-slope removed without requiring horizontal host");
        var compiled=MoraineObservation.compile(831,p,body,(x,z)->surface(body,x,z));
        check(compiled.observation().equals(visible)&&compiled.causal().totalWork()==640,"atomic observation has identical result and bounded work");
        check(compiled.causal().events().stream().allMatch(e->e.outcome() instanceof CausalGraph.Accepted a&&a.effects().isEmpty()),"observation cannot write terrain");
        check(!MoraineObservation.observe(p,body,(x,z)->new MoraineObservation.Surface("geolab:younger_fill",7,120)).visible(),"buried parent cannot retain its type label");
        var tiny=MoraineObservation.observe(p,body,(x,z)->new MoraineObservation.Surface(null,0,100));
        check(tiny.status()==MoraineObservation.Status.NOT_VISIBLE,"proposed shape alone is not observation");
        var budget=MoraineObservation.observe(p,body,(x,z)->surface(body,x,z),1);
        check(budget.status()==MoraineObservation.Status.BUDGET_EXHAUSTED&&budget.labels().isEmpty(),"budget exhaustion not natural absence or success");
        var profile=body.geometry(MoraineRemnants.Profile.class);
        var cut=new Deposit(body.id(),0,0,0,40,12,5,Cover.TILL,DepositShape.MORAINE_REMNANT,
                new MoraineRemnants.Profile(profile.bend(),profile.asymmetry(),40,12,.6,List.of(new MoraineRemnants.Segment(0,-20,0,20,4,7))));
        var breached=MoraineObservation.observe(p,cut,(x,z)->surface(cut,x,z));
        check(breached.visible()&&breached.breached()&&breached.labels().contains("geolab:breached_moraine"),"real low gap between retained pieces");
        var buriedGap=MoraineObservation.observe(p,cut,(x,z)->Math.abs(x)<=4?new MoraineObservation.Surface("geolab:fill",8,110):surface(cut,x,z));
        check(buriedGap.visible()&&!buriedGap.breached(),"filled-in old breach not advertised as open gap");
        var later=new MoraineObservation.Observation("geolab:history/margin/1",p.historyId(),1,MoraineHistory.Kind.MARGIN_RIDGE,
                MoraineObservation.Status.VISIBLE,40,40,102,5,9,false);
        check(MoraineObservation.sequenceMembers(List.of(visible,later)).size()==2,"two distinct visible stages form sequence");
        check(MoraineObservation.sequenceMembers(List.of(visible,visible)).isEmpty(),"duplicate same stage not sequence");
        check(MoraineObservation.sequenceMembers(List.of(visible,new MoraineObservation.Observation(later.id(),"geolab:unrelated",1,later.kind(),later.status(),40,40,102,5,9,false))).isEmpty(),"nearby unrelated histories not sequence");
        var sections=new java.util.ArrayList<LateralMorainePlacement.Section>();
        for(int i=-2;i<=2;i++)sections.add(new LateralMorainePlacement.Section(i*10,40,i*10,0,100,110,112,114));
        var side=new Deposit("geolab:history/left",0,40,0,20,5,4,Cover.TILL,DepositShape.MORAINIC_RIDGE,new LateralMorainePlacement.Strip(1,sections));
        var sidePlan=proposal(side,0,MoraineHistory.Kind.LATERAL,1);
        var sideObserved=MoraineObservation.observe(sidePlan,side,(x,z)->{
            var s=surface(side,x,z);return new MoraineObservation.Surface(s.sourceId(),s.thickness(),100+.3*z+s.thickness());
        });
        check(sideObserved.labels().contains("geolab:lateral_moraine"),"surviving final valley-side relation");
        var erasedValley=MoraineObservation.observe(sidePlan,side,(x,z)->surface(side,x,z));
        check(erasedValley.status()==MoraineObservation.Status.INSUFFICIENT_RELIEF,"historical strip cannot certify erased final valley wall");
        System.out.println("MORAINE_OBSERVATION_TEST_OK checks="+checks);
    }
    private static MoraineHistory.Proposal proposal(Deposit d,int stage,MoraineHistory.Kind kind,int side){return new MoraineHistory.Proposal(d.id(),"geolab:history","geolab:route",kind,stage,side,true,d);}
    private static MoraineObservation.Surface surface(Deposit d,int x,int z){int thickness=(int)Math.floor(d.addition(x,z));return new MoraineObservation.Surface(thickness>0?d.id():null,thickness,100+thickness);}
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
}
