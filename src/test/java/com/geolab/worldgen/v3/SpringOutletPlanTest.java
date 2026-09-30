package com.geolab.worldgen.v3;

import java.util.HashSet;
import java.util.Set;
import static com.geolab.worldgen.v3.StaticFractureNetwork.*;

public final class SpringOutletPlanTest {
    private static int checks;
    public static void main(String[] args) {
        var source=new Voxel(0,111,0);var anchor=new Voxel(40,89,0);
        Sampler rock=(x,z)->new Host(88,88,0,.8,0,false);
        var wide=SpringOutletPlan.observe("geolab:test",source,anchor,rock,3,99,c->true);
        check(wide.footprint().ports().size()==7,"qualified host supports a visible outlet band");
        var seen=new HashSet<Voxel>();seen.add(anchor);
        for(int pass=0;pass<7;pass++)for(var p:wide.footprint().ports()) {
            if(seen.stream().anyMatch(v->distance(v,p)==1))seen.add(p);
            check(p.y()==anchor.y(),"only equal-head surface ports");
            check(Math.abs(p.z()-anchor.z())<=1,"rock follows narrow strike band");
        }
        check(seen.size()==wide.footprint().ports().size(),"all receiving ports face connected");
        check(wide.footprint().cells().size()<wide.footprint().ports().size()*(SpringOutletPlan.DEPTH+1),"margins taper instead of stamping a constant-depth well");
        for(var cell:wide.footprint().cells()) {
            check(cell.y()<=anchor.y()&&cell.y()>=anchor.y()-SpringOutletPlan.DEPTH,"bounded low mouth");
            check(wide.footprint().ports().stream().anyMatch(p->p.x()==cell.x()&&p.z()==cell.z()),"no unsupported roof excavation");
        }
        var small=SpringOutletPlan.observe("geolab:test",source,anchor,rock,1,99,c->true);
        check(small.footprint().ports().size()==1,"low complexity preserves single fissure counterexample");
        Sampler cliff=(x,z)->new Host(x==40&&z==0?88:95,88,0,.8,0,false);
        check(SpringOutletPlan.observe("geolab:test",source,anchor,cliff,3,99,c->true).footprint().ports().size()==1,"never flatten elevated neighbor to fit footprint");
        Sampler blocked=(x,z)->new Host(88,88,0,.8,0,x!=40||z!=0);
        check(SpringOutletPlan.observe("geolab:test",source,anchor,blocked,3,99,c->true).footprint().ports().size()==1,"obstruction stops widening");
        check(SpringOutletPlan.observe("geolab:test",source,anchor,rock,3,99,c->c.x()==40&&c.z()==0).footprint().ports().size()==1,"protected neighboring basin cannot become outlet");
        Sampler sparse=(x,z)->new Host(88,88,0,(x==40&&z==0)?.1:.02,0,false);
        check(SpringOutletPlan.observe("geolab:test",source,anchor,sparse,3,99,c->true).footprint().ports().size()==1,"impermeable neighbors retain point outlet");
        Sampler sediment=(x,z)->new Host(88,82,0,.1,1,false);
        check(SpringOutletPlan.observe("geolab:test",source,anchor,sediment,3,99,c->true).footprint().broad(),"permeable debris supports broad mouth without dense rock joints");
        check(wide.footprint().equals(SpringOutletPlan.observe("geolab:test",source,anchor,rock,3,99,c->true).footprint()),"repeat determinism");
        Set<Object> forms=new HashSet<>();
        for(int seed=0;seed<32;seed++)forms.add(SpringOutletPlan.observe("geolab:test",source,anchor,sediment,2,seed,c->true).footprint().ports());
        check(forms.size()>1,"qualified host has seed-dependent tie choices");
        check(SpringOutletPlan.complexity(9,6)==1&&SpringOutletPlan.complexity(20,1.5)==1,"limited supply or head retains narrow demand");
        check(SpringOutletPlan.complexity(12,3)==2&&SpringOutletPlan.complexity(20,6)==3,"demand scales independently of route branch count");
        // Negative coordinates retain actual host eligibility and connectedness.
        var negative=SpringOutletPlan.observe("geolab:negative",new Voxel(-80,111,-80),new Voxel(-40,89,-80),rock,3,99,c->true);
        check(negative.footprint().ports().size()==7,"negative coordinates");
        System.out.println("SPRING_OUTLET_PLAN_TEST_OK checks="+checks+" distinct_forms="+forms.size());
    }
    private static int distance(Voxel a,Voxel b){return Math.abs(a.x()-b.x())+Math.abs(a.y()-b.y())+Math.abs(a.z()-b.z());}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
