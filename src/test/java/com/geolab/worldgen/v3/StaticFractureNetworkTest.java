package com.geolab.worldgen.v3;

import java.util.List;
import static com.geolab.worldgen.v3.StaticFractureNetwork.*;

public final class StaticFractureNetworkTest {
    private static int assertions;
    private static Host host(int x,int z,double strike,double joints,boolean blocked){
        double surface=x<5?100:x>35?88:118;
        return new Host(surface,surface-7,strike,joints,1.4,blocked);
    }
    public static void main(String[] args){
        Voxel source=new Voxel(0,101,0),spring=new Voxel(40,89,0);
        Settings settings=new Settings(3,8192,7781);
        var graph=plan("geolab:test",source,spring,(x,z)->host(x,z,0,.8,false),settings);
        check(graph.status()==Status.CONNECTED,"route should exist");
        check(graph.paths().size()>=2,"multiple genuinely distinct paths");
        check(graph.conductance()>0&&graph.residual()<1e-7,"actual conductance solve");
        check(graph.springs().size()>1,"higher-complexity host has a real widened discharge footprint");
        double totalOutlet=0;
        for(var port:graph.springs()) {
            check(port.y()==spring.y()&&graph.voxels().contains(port),"every equal-head port is actually carved");
            check(graph.outletConductance(port)>0,"every listed port has an outward hydraulic connection");
            totalOutlet+=graph.outletConductance(port);
        }
        check(Math.abs(totalOutlet-graph.conductance())<1e-7,"multiple outlets share one source budget");
        for(var v:graph.aperturePlan().additions())check(graph.voxels().contains(v),"surveyed seam is part of solved geometry");
        for(List<Voxel> path:graph.paths()){
            check(path.getFirst().equals(source)&&path.getLast().equals(spring),"real endpoint bindings");
            for(int i=1;i<path.size();i++){
                Voxel a=path.get(i-1),b=path.get(i);
                check(Math.abs(a.x()-b.x())+Math.abs(a.y()-b.y())+Math.abs(a.z()-b.z())==1,"face-connected voxels");
                if(b.x()!=source.x()&&b.x()!=spring.x())check(b.y()+2<=host(b.x(),b.z(),0,.8,false).surface(),"rock roof retained");
            }
        }
        double head=110,flux=graph.conductance()*(head-graph.receivingHead());
        var wet=graph.fill(head,flux);
        check(wet.wet()&&wet.voxels().size()==graph.voxels().size(),"wet state mapped to all physical voxels");
        check(Math.abs(wet.flux()-flux)<1e-8,"source budget matches network leakage");
        var dry=graph.fill(100,0);
        check(!dry.wet()&&dry.voxels().values().stream().allMatch(f->f==Fill.AIR),"no supply produces dry fractures not invented water");
        for(var entry:wet.voxels().entrySet())check(wet.at(entry.getKey().x(),entry.getKey().z()).stream().anyMatch(s->s.minY()<=entry.getKey().y()&&s.maxY()>=entry.getKey().y()&&s.fill()==Fill.WATER),"span consumes every water voxel");
        var changed=plan("geolab:test",source,spring,(x,z)->host(x,z,Math.PI*.5,.8,false),settings);
        check(changed.status()==Status.CONNECTED,"rotated joints still can route");
        check(Math.abs(changed.conductance()-graph.conductance())>1e-5,"joint direction actually affects conductance");
        var blocked=plan("geolab:test",source,spring,(x,z)->host(x,z,0,.8,x==20),settings);
        check(blocked.status()!=Status.CONNECTED&&blocked.voxels().isEmpty(),"impermeable barrier yields no route, not straight pipe");
        var none=plan("geolab:test",source,spring,(x,z)->new Host(118,118,0,0,0,false),settings);
        check(none.status()!=Status.CONNECTED,"missing jointed medium cannot create a wet tunnel");
        var limited=plan("geolab:test",source,spring,(x,z)->host(x,z,0,.8,false),new Settings(1,2,7781));
        check(limited.status()==Status.SEARCH_BUDGET,"search budget distinct from proven no route");
        var again=plan("geolab:test",source,spring,(x,z)->host(x,z,0,.8,false),settings);
        check(again.paths().equals(graph.paths()),"same inputs same paths");
        check(again.fill(head,flux).voxels().equals(wet.voxels()),"same inputs same fill");
        var oneStrand=plan("geolab:single_strand",source,spring,(x,z)->host(x,z,0,.33,false),new Settings(1,8192,7781,3));
        check(oneStrand.paths().size()==1&&oneStrand.springs().size()>1,"one underground strand can feed a broad outlet without inventing extra routes");
        Voxel obliqueSource=new Voxel(-100,131,100),obliqueSpring=new Voxel(20,101,170);
        Sampler longHost=(x,z)->new Host(x< -90?130:x>10?100:160,90,.83,.30,.08,false);
        var longRoute=plan("geolab:oblique",obliqueSource,obliqueSpring,longHost,new Settings(1,4096,721));
        check(longRoute.status()==Status.CONNECTED,"long oblique low-conductance route must fit explicit candidate budget");
        try{graph.fill(head,flux*.1);throw new AssertionError("excess recharge consumed");}catch(IllegalArgumentException expected){assertions++;}
        check(graph.supportsWetHead(head),"valid funded head supports every network voxel");
        double marginalHead=source.y()+5e-7;
        check(!graph.supportsWetHead(marginalHead),"positive source wetness alone does not satisfy path clearance");
        try{graph.fill(marginalHead,graph.conductance()*(marginalHead-graph.receivingHead()));
            throw new AssertionError("unsupported path head silently consumed or discarded budget");
        }catch(IllegalStateException expected){assertions++;}
        System.out.println("STATIC_FRACTURE_NETWORK_TEST_OK assertions="+assertions+" branches="+graph.paths().size()+" voxels="+graph.voxels().size()+" expansions="+graph.expansions());
    }
    private static void check(boolean v,String m){assertions++;if(!v)throw new AssertionError(m);}
}
