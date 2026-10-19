package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class FineCatchmentChannelSurveyTest {
    private static int checks;

    public static void main(String[] args) {
        valley();
        sheet();
        saddleAndFlat();
        negativeOwnership();
        rejectsIncompleteEvidence();
        System.out.println("FINE_CATCHMENT_SURVEY_OK checks="+checks+" integrated=false");
    }

    private static void valley() {
        var b=new StagedMetrePatch.Bounds(0,-8,33,17);
        var credits=List.of(credit(0,-1,16_384,"south"),credit(0,0,32_768,"north"));
        var result=FineCatchmentChannelSurvey.survey(b,(x,z)->100-.1*x+Math.abs(z),credits);
        invariant(result);
        check(result.receiver(10,1).orElseThrow()[1]==0,"side slope converges to valley floor");
        check(result.receiver(10,0).orElseThrow()[0]==11,"floor descends downstream");
        check(result.accumulatedDischarge(20,0)>result.accumulatedDischarge(10,0),"thalweg gathers fine runoff");
        check(result.banks(10,0,3,.5).isPresent(),"actual valley has two local banks");
        check(result.termini().stream().allMatch(t->t.end()==FineCatchmentChannelSurvey.End.OPEN_BOUNDARY_UNKNOWN),
                "finite valley exits remain unknown");
        check(result.shares().stream().allMatch(s->s.outsideDischarge()>0),"unsurveyed parent rainfall remains outside");
        var changed=FineCatchmentChannelSurvey.survey(b,(x,z)->100-.1*x+Math.abs(z)+((x==5&&z==0)?.01:0),credits);
        check(!result.fingerprint().equals(changed.fingerprint()),"bed change changes evidence");
    }

    private static void sheet() {
        var b=new StagedMetrePatch.Bounds(0,0,13,13);
        var result=FineCatchmentChannelSurvey.survey(b,(x,z)->100-.1*x+.2*z,List.of(credit(0,0,16_384,"sheet")));
        invariant(result);
        check(result.banks(6,6,5,.05).isEmpty(),"inclined sheet is not a contained channel");
        check(result.termini().stream().allMatch(t->t.end()==FineCatchmentChannelSurvey.End.OPEN_BOUNDARY_UNKNOWN),
                "sheet exits cannot claim a closed basin");
        check(result.shares().getFirst().observedDischarge()==169,"one square metre receives one parent-weighted unit");
    }

    private static void saddleAndFlat() {
        var b=new StagedMetrePatch.Bounds(0,0,11,11);
        FineCatchmentChannelSurvey.Bed twoPits=(x,z)->{
            if(x<2||x>8||z<2||z>8)return 0;
            if(x==2||x==8||z==2||z==8)return 20;
            return 5+Math.min((x-4)*(x-4)+(z-5)*(z-5),(x-6)*(x-6)+(z-5)*(z-5));
        };
        var result=FineCatchmentChannelSurvey.survey(b,twoPits,List.of(credit(0,0,16_384,"saddle")));
        invariant(result);
        check(result.termini().stream().anyMatch(t->t.x()==4&&t.z()==5&&t.end()==FineCatchmentChannelSurvey.End.CLOSED_MINIMUM),
                "first enclosed saddle basin is topologically closed");
        check(result.termini().stream().anyMatch(t->t.x()==6&&t.z()==5&&t.end()==FineCatchmentChannelSurvey.End.CLOSED_MINIMUM),
                "second enclosed saddle basin is separately closed");
        check(result.termini().stream().anyMatch(t->t.end()==FineCatchmentChannelSurvey.End.OPEN_BOUNDARY_UNKNOWN),
                "outer incomplete region stays unknown");
        var flat=FineCatchmentChannelSurvey.survey(b,(x,z)->{
            if(x<2||x>8||z<2||z>8)return 0;
            if(x==2||x==8||z==2||z==8)return 20;
            return 5;
        },List.of(credit(0,0,16_384,"flat")));
        invariant(flat);
        check(flat.termini().stream().anyMatch(t->t.x()==5&&t.z()==5&&t.end()==FineCatchmentChannelSurvey.End.FLAT_UNKNOWN),
                "equal-height interior shelf cannot be routed artificially");
        check(flat.receiver(5,5).isEmpty(),"flat column has no fabricated descent");
    }

    private static void negativeOwnership() {
        var b=new StagedMetrePatch.Bounds(-129,-1,4,3);
        var credits=new ArrayList<>(List.of(credit(-2,-1,16_384,"a"),credit(-1,-1,32_768,"b"),
                credit(-2,0,49_152,"c"),credit(-1,0,65_536,"d")));
        var r=FineCatchmentChannelSurvey.survey(b,(x,z)->-x+2*z,credits);
        invariant(r);
        Map<String,Integer> counts=new HashMap<>();
        for(int z=-1;z<=1;z++)for(int x=-129;x<=-126;x++) {
            int ownerX=Math.floorDiv(x,128),ownerZ=Math.floorDiv(z,128);
            String key=ownerX+","+ownerZ;
            counts.merge(key,1,Integer::sum);
            double expected=credits.stream().filter(c->c.x()==ownerX&&c.z()==ownerZ).findFirst().orElseThrow().discharge()/16_384;
            check(r.localDischarge(x,z)==expected,"negative coordinate has floorDiv parent owner");
        }
        for(var share:r.shares()) {
            int cells=counts.get(share.credit().x()+","+share.credit().z());
            check(share.observedColumns()==cells,"parent ownership is disjoint");
            near(share.observedDischarge()+share.outsideDischarge(),share.credit().discharge(),"complete parent account retained");
        }
        Collections.reverse(credits);
        var reordered=FineCatchmentChannelSurvey.survey(b,(x,z)->-x+2*z,credits);
        check(r.fingerprint().equals(reordered.fingerprint()),"input order does not change evidence");
        var lineage=new ArrayList<>(credits);
        lineage.replaceAll(c->c.x()==-2&&c.z()==-1?credit(-2,-1,16_384,"changed"):c);
        check(!r.fingerprint().equals(FineCatchmentChannelSurvey.survey(b,(x,z)->-x+2*z,lineage).fingerprint()),
                "inherited account lineage affects fingerprint");
        var returned=r.receiver(-128,0).orElseThrow();returned[0]=123456;
        check(r.receiver(-128,0).orElseThrow()[0]!=123456,"receiver accessor does not expose storage");
    }

    private static void rejectsIncompleteEvidence() {
        var b=new StagedMetrePatch.Bounds(0,0,3,3);
        var c=credit(0,0,16_384,"single");
        rejects(()->FineCatchmentChannelSurvey.survey(b,(x,z)->x+z,List.of()),"missing credit");
        rejects(()->FineCatchmentChannelSurvey.survey(b,(x,z)->x+z,List.of(c,c)),"duplicate credit");
        rejects(()->FineCatchmentChannelSurvey.survey(b,(x,z)->x+z,List.of(c,credit(1,0,1,"foreign"))),"foreign credit");
        rejects(()->FineCatchmentChannelSurvey.survey(b,(x,z)->Double.NaN,List.of(c)),"nonfinite bed");
        rejects(()->new FineCatchmentChannelSurvey.ParentCredit(0,0,-1,"negative"),"negative rain");
        rejects(()->new FineCatchmentChannelSurvey.ParentCredit(0,0,1," "),"missing lineage");
        rejects(()->FineCatchmentChannelSurvey.survey(new StagedMetrePatch.Bounds(0,0,129,129),(x,z)->x+z,List.of(c)),"work budget");
        rejects(()->FineCatchmentChannelSurvey.survey(new StagedMetrePatch.Bounds(0,0,2,3),(x,z)->x+z,List.of(c)),"no interior");
    }

    private static FineCatchmentChannelSurvey.ParentCredit credit(int x,int z,double q,String lineage) {
        return new FineCatchmentChannelSurvey.ParentCredit(x,z,q,lineage);
    }

    private static void invariant(FineCatchmentChannelSurvey.Result r) {
        var b=r.bounds();int columns=0;double input=0,terminal=0;int terminalColumns=0;
        for(int z=b.minZ();z<(long)b.minZ()+b.depth();z++)for(int x=b.minX();x<(long)b.minX()+b.width();x++) {
            columns++;input+=r.localDischarge(x,z);
            var to=r.receiver(x,z);
            if(to.isPresent()) {
                int[] point=to.orElseThrow();
                check(Math.abs(x-point[0])+Math.abs(z-point[1])==1,"receiver is D4 adjacent");
                check(r.bed(point[0],point[1])<r.bed(x,z),"receiver is strictly downhill");
            }
            check(r.contributingColumns(x,z)>=1,"every cell is owned by graph");
        }
        for(var end:r.termini()) {terminal+=end.discharge();terminalColumns+=end.contributingColumns();}
        check(columns==terminalColumns,"terminal catchments partition observed support");
        near(input,terminal,"local rainfall equals terminal discharge");
        double shares=0;for(var s:r.shares())shares+=s.observedDischarge();
        near(input,shares,"parent shares equal allocated fine rainfall");
    }

    private static void near(double got,double expected,String label) {
        check(Double.isFinite(got)&&Double.isFinite(expected)&&Math.abs(got-expected)<=1e-10*Math.max(1,Math.abs(expected)),label);
    }
    private static void check(boolean okay,String label) {checks++;if(!okay)throw new AssertionError(label);}
    private static void rejects(Runnable action,String label) {
        boolean rejected=false;try{action.run();}catch(IllegalArgumentException|IllegalStateException ex){rejected=true;}
        check(rejected,label);
    }
}
