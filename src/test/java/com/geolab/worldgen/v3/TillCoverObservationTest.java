package com.geolab.worldgen.v3;

import java.util.concurrent.atomic.AtomicInteger;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

public final class TillCoverObservationTest {
    private static int checks;
    public static void main(String[] args){
        var body=body(18,14);var request=new TillCover.Proposal("geolab:history",TillCover.Scenario.THICK,body);
        var thin=TillCoverObservation.observe(request,body,(x,z)->surface(body,x,z,1,false));
        check(thin.visible()&&thin.thin()&&!thin.thick()&&!thin.patchy(),"thick REQUEST can actually retain a thin continuous cover");
        var changedRequest=new TillCover.Proposal(request.historyId(),TillCover.Scenario.PATCHY,body);
        check(thin.equals(TillCoverObservation.observe(changedRequest,body,(x,z)->surface(body,x,z,1,false))),"request name cannot affect observed labels");
        var thick=TillCoverObservation.observe(request,body,(x,z)->surface(body,x,z,4,false));
        check(thick.thick()&&!thick.thin()&&thick.maxThickness()==4,"broad thick core and area share");
        var patchy=TillCoverObservation.observe(request,body,(x,z)->Math.abs(x)<=2?new MoraineObservation.Surface(null,0,100):surface(body,x,z,1,false));
        check(patchy.visible()&&patchy.thin()&&patchy.patchy()&&patchy.significantPatches()==2,"thickness and fragmentation are independent facets");
        check(Math.abs(patchy.x())>2,"anchor is on a retained patch, never in the central gap");
        var spike=TillCoverObservation.observe(request,body,(x,z)->surface(body,x,z,x==0&&z==0?12:1,false));
        check(spike.visible()&&!spike.thick()&&!spike.thin(),"single high voxel cannot certify thick blanket or strict thin maximum");
        var submerged=TillCoverObservation.observe(request,body,(x,z)->surface(body,x,z,4,true));
        check(!submerged.visible()&&submerged.labels().isEmpty(),"underwater till is not an exposed cover destination");
        var overburden=TillCoverObservation.observe(request,body,(x,z)->new MoraineObservation.Surface("geolab:younger_cover",8,108));
        check(!overburden.visible(),"unrelated top material cannot certify this cover");
        var tiny=TillCoverObservation.observe(request,body,(x,z)->Math.abs(x)<=1&&Math.abs(z)<=1?surface(body,x,z,1,false):new MoraineObservation.Surface(null,0,100));
        check(tiny.status()==TillCoverObservation.Status.SMALL_REMNANT&&tiny.labels().isEmpty(),"nine isolated columns insufficient as a cover destination");
        var calls=new AtomicInteger();var wide=body(90,90);var wideRequest=new TillCover.Proposal("geolab:history",TillCover.Scenario.THIN,wide);
        var exhausted=TillCoverObservation.observe(wideRequest,wide,(x,z)->{calls.incrementAndGet();return surface(wide,x,z,1,false);});
        check(exhausted.status()==TillCoverObservation.Status.BUDGET_EXHAUSTED&&calls.get()==0,"oversized survey rejected before sampling");
        var compiled=TillCoverObservation.compile(42,request,body,(x,z)->surface(body,x,z,1,false));
        check(compiled.observation().equals(thin)&&compiled.causal().events().size()==1,"observation is recorded in the event graph");
        int expected=0,extent=(int)Math.ceil(Math.hypot(body.length(),body.width()));
        for(int z=-extent;z<=extent;z++)for(int x=-extent;x<=extent;x++)if(body.addition(x,z)>0)expected++;
        check(thin.sampledColumns()==expected&&thin.exposedColumns()==expected,"full positive-support census, not a regular coarse lattice");
        check(!thin.labels().contains("geolab:moraine"),"blankets are not falsely labeled as moraine ridges");
        System.out.println("TILL_COVER_OBSERVATION_TEST_OK checks="+checks+" full_census_columns="+expected);
    }
    private static Deposit body(double length,double width){
        var geometry=new SampledDepositGeometry(DepositShape.TILL_COVER,3,3,new double[]{0,0,0,0,1,0,0,0,0});
        return new Deposit("geolab:cover",0,0,0,length,width,5,Cover.TILL,DepositShape.TILL_COVER,geometry);
    }
    private static MoraineObservation.Surface surface(Deposit body,int x,int z,int depth,boolean wet){
        return new MoraineObservation.Surface(body.addition(x,z)>0?body.id():null,body.addition(x,z)>0?depth:0,100+depth,wet);
    }
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
}
