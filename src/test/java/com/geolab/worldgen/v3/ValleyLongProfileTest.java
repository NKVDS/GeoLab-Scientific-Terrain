package com.geolab.worldgen.v3;

import java.util.List;
import java.util.Map;
import static com.geolab.worldgen.v3.ValleyLongProfile.*;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

public final class ValleyLongProfileTest {
    private static int assertions;
    public static void main(String[] args){
        var route=new ScientificTerrainV3.Outlet("geolab:test/route",0,0,240,0,180,100,42);
        Grade hanging=null,steps=null;
        for(int seed=0;seed<20;seed++){
            var outcome=run(seed,route,.8,.8,1,1);
            check(outcome instanceof CausalGraph.Accepted,"eligible route accepted");
            var grade=(Grade)((CausalGraph.Accepted)outcome).facts().get("grade");
            if(grade.kind()==Kind.HANGING_TRIBUTARY)hanging=grade;else steps=grade;
            near(grade.fraction(0),0,"upstream contract preserved");near(grade.fraction(1),1,"downstream contract preserved");
            double previous=-1;
            for(int i=0;i<=1000;i++){double f=grade.fraction(i/1000.0);check(f>=previous&&f>=0&&f<=1,"grade continuous monotone downstream");previous=f;}
            var shaped=shape(route,grade);
            for(double t:new double[]{0,.2,.5,.7,1}){
                var p=shaped.point(t);
                check(Math.abs(shaped.value(p[0],p[1])-shaped.longitudinalHeight(t))<.15,"centerline consumes its grade without lower endpoint flattening shelf");
            }
            var measured=measure(shaped,(x,z)->shaped.value(x,z));
            check(measured.visible(),"analytic grade recognized independently from realized heights");
            check(!measure(shaped,(x,z)->90).visible(),"later eroded host must not retain stale variant label");
        }
        check(hanging!=null&&steps!=null,"both variants selected");
        check(run(1,route,.1,.8,1,1) instanceof CausalGraph.Absent,"no ancient ice counterexample");
        check(run(1,route,.8,.8,0,1) instanceof CausalGraph.Absent,"unselected smooth grade allowed");
        check(run(1,new ScientificTerrainV3.Outlet("geolab:test/low",0,0,240,0,110,100,42),.8,.8,1,1) instanceof CausalGraph.Absent,"insufficient relief does not invent hanging valley");
        var a=(Grade)((CausalGraph.Accepted)run(1,route,.8,.8,1,1)).facts().get("grade");
        var b=(Grade)((CausalGraph.Accepted)run(1,route,.8,.8,1,.5)).facts().get("grade");
        double difference=0;for(int i=1;i<100;i++)difference+=Math.abs(a.fraction(i/100.0)-b.fraction(i/100.0));
        check(difference>1,"private contrast changes actual grade across the whole section");
        integration();
        System.out.println("VALLEY_LONG_PROFILE_TEST_OK assertions="+assertions);
    }
    private static void integration(){
        var atlas=new FiveScaleAtlas(19870423,new Grid(-2,-2,5,5,WORLD_CELL));
        int[] plans=new int[2],counts=new int[2];int measured=0;int profileIndex=0;
        for(String profile:List.of("typical_landscape","u_valley")){
            var model=new ScientificTerrainV3(19870423,profile,atlas);
            for(int rz=-2;rz<=2;rz++)for(int rx=-2;rx<=2;rx++){
                var site=model.site(rx,rz);
                for(var outlet:site.outlets())if(outlet.grade()!=null){
                    plans[profileIndex]++;
                    var m=measure(outlet,model::dryHeight);
                    if(m.visible()){counts[outlet.grade().kind().ordinal()]++;measured++;}
                    for(double t:new double[]{0,.2,.5,.7,1}){
                        var p=outlet.point(t);check(model.glacialBed(p[0],p[1])<=model.foundation(p[0],p[1])+1e-7,"valley recipe never adds a dam to foundation");
                    }
                }
                for(var target:model.targets(rx,rz))if(target.labels().contains("geolab:hanging_tributary")||target.labels().contains("geolab:rock_bar_steps")){
                    var outlet=site.outlets().stream().filter(o->o.grade()!=null&&o.grade().id().equals(target.id())).findFirst().orElseThrow();
                    check(measure(outlet,model::dryHeight).visible(),"locatable variant survives combined erosion and sediment");
                    check(target.labels().contains(outlet.grade().label()),"specific measured label reaches nearest index");
                }
            }
            profileIndex++;
        }
        System.out.println("VALLEY_LONG_PROFILE_COVERAGE plans="+java.util.Arrays.toString(plans)+" measured="+java.util.Arrays.toString(counts));
        check(plans[1]>plans[0],"valley profile increases eligible recipes without overriding prerequisites");
        check(counts[0]>0&&counts[1]>0&&measured>0,"both new geometries survive production terrain");
    }
    private static ScientificTerrainV3.Outlet shape(ScientificTerrainV3.Outlet r,Grade g){return new ScientificTerrainV3.Outlet(r.id(),r.x0(),r.z0(),r.x1(),r.z1(),r.h0(),r.h1(),r.width(),g);}
    private static CausalGraph.Outcome run(long seed,ScientificTerrainV3.Outlet route,double ice,double joints,double weight,double contrast){
        var rr=new CausalGraph.Ref("geolab:test","route");var ir=new CausalGraph.Ref("geolab:test","ice");var jr=new CausalGraph.Ref("geolab:test","joints");
        var event=new CausalGraph.Event("geolab:test/profile","geolab:differential_valley_erosion","geolab:test",Map.of("route",rr,"ice",ir,"joints",jr),Map.of("selection_weight",weight,"contrast",contrast),new CausalGraph.Bounds(-100,-64,-100,400,320,100),1);
        return new CausalGraph(List.of(spec())).evaluate(seed,1,List.of(event),Map.of(rr,new CausalGraph.External(ROUTE,route),ir,new CausalGraph.External(CirqueFloorIncision.ICE,ice),jr,new CausalGraph.External(CirqueFloorIncision.JOINTS,joints))).events().getFirst().outcome();
    }
    private static void near(double a,double b,String why){check(Math.abs(a-b)<1e-8,why);}
    private static void check(boolean value,String why){assertions++;if(!value)throw new AssertionError(why);}
}
