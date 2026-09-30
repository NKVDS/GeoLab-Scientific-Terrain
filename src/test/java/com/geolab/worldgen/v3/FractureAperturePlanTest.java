package com.geolab.worldgen.v3;

import java.util.HashSet;
import java.util.Set;
import static com.geolab.worldgen.v3.StaticFractureNetwork.*;

public final class FractureAperturePlanTest {
    private static int checks;
    public static void main(String[] args) {
        Set<Voxel> route=new HashSet<>();for(int x=-64;x<=64;x++)route.add(new Voxel(x,80,0));
        var source=new Voxel(-70,101,0);var spring=new Voxel(70,89,0);
        Sampler dense=(x,z)->new Host(110,105,0,.85,0,false);
        var plan=FractureAperturePlan.observe(route,source,spring,dense,9981,4096-route.size());
        check(!plan.additions().isEmpty()&&!plan.budgetLimited(),"strong joint host expresses variable aperture");
        Set<Voxel> connected=new HashSet<>(route);
        for(int pass=0;pass<3;pass++)for(var v:plan.additions())if(connected.contains(new Voxel(v.x(),v.y()+1,v.z())))connected.add(v);
        check(connected.size()==route.size()+plan.additions().size(),"all seams connected to inherited route");
        int one=0,two=0,none=0;
        for(int x=-64;x<=64;x++) {
            int n=0;for(var v:plan.additions())if(v.x()==x)n++;
            if(n==0)none++;else if(n==1)one++;else if(n==2)two++;else throw new AssertionError("unbounded opening");
        }
        check(one>0&&two>0,"qualified dense segment has variable aperture, not a constant tube");
        boolean narrowSeen=none>0;
        for(long seed=0;seed<32;seed++) {
            var varied=FractureAperturePlan.observe(route,source,spring,dense,seed,1000);
            for(int x=-64;x<=64;x++)if(!varied.additions().contains(new Voxel(x,79,0)))narrowSeen=true;
        }
        check(narrowSeen,"unchanged one-block segments occur across seeds; not forced into every dense seam");
        for(var v:plan.additions()) {
            check(v.z()==0&&v.y()<80&&v.y()>=78,"thin vertical seam, not round tube inflation");
            check(v.y()+2<=dense.at(v.x(),v.z()).surface(),"rock roof retained");
        }
        Sampler tight=(x,z)->new Host(110,105,0,.02,0,false);
        check(FractureAperturePlan.observe(route,source,spring,tight,9981,1000).additions().isEmpty(),"impermeable rock cannot open");
        Sampler blocked=(x,z)->new Host(110,105,0,.85,0,true);
        check(FractureAperturePlan.observe(route,source,spring,blocked,9981,1000).additions().isEmpty(),"obstruction respected");
        Sampler debris=(x,z)->new Host(110,70,0,.85,1,false);
        check(FractureAperturePlan.observe(route,source,spring,debris,9981,1000).additions().isEmpty(),"joint aperture not indiscriminately assigned to sediment");
        var limited=FractureAperturePlan.observe(route,source,spring,dense,9981,1);
        check(limited.additions().size()==1&&limited.budgetLimited(),"bounded additions explicitly report limit");
        check(FractureAperturePlan.observe(route,source,spring,dense,9981,1000).additions().equals(plan.additions()),"repeat independent of hash set order");
        Sampler moderate=(x,z)->new Host(110,105,0,.33,0,false);
        var mid=FractureAperturePlan.observe(route,source,spring,moderate,9981,1000);
        check(mid.additions().size()<plan.additions().size(),"joint density affects realized aperture extent");
        for(int x=-128;x<128;x++)check(Math.abs(FractureAperturePlan.field(x+1,-16,99)-FractureAperturePlan.field(x,-16,99))<.1,"smooth field including negative cell boundaries");
        System.out.printf("FRACTURE_APERTURE_PLAN_TEST_OK checks=%d one=%d two=%d three=%d additions=%d moderate=%d%n",checks,none,one,two,plan.additions().size(),mid.additions().size());
    }
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
