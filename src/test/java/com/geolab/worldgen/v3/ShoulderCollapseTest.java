package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.List;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;
import static com.geolab.worldgen.v3.ShoulderCollapse.*;

public final class ShoulderCollapseTest {
    private static int assertions;
    public static void main(String[] args){
        scatterCoverage();
        var source=new Deposit("geolab:test/source",0,0,0,14,10,20,Cover.ROCK);
        List<Deposit> bodies=List.of(new Deposit("geolab:test/matrix",80,0,0,20,12,2,Cover.BLOCKS),
                block("geolab:test/block/0",68,-5),block("geolab:test/block/1",80,5),block("geolab:test/block/2",92,-5));
        List<Point> route=new ArrayList<>();for(int i=0;i<=80;i++)route.add(new Point(i,0,220-i*.8));
        var candidate=new Candidate("geolab:test/collapse","geolab:test/crown",new PeakCrown.Point(-60,0,280),source,bodies,route);
        var compiled=compile(42,candidate,.8,1);var accepted=compiled.accepted();check(accepted!=null,"complete source/runout pair accepted");
        near(accepted.solidVolume(),sampledVolume(accepted.source()),"only allocated rock is actually removed");
        near(accepted.solidVolume(),accepted.bodies().stream().mapToDouble(d->sampledVolume(d)*(1-porosity(d))).sum(),"separate matrix and solid-fragment budgets");
        check(accepted.blocks().size()==3&&accepted.source().thickness()>=6,"visible shoulder and independent angular blocks");
        check(compiled.causal().equals(compile(42,candidate,.8,1).causal()),"seeded atomic repeat");
        check(compile(42,candidate,.8,0).accepted()==null,"unselected parent cannot create deposit or scar");
        check(compile(42,candidate,.2,1).accepted()==null,"weak structural evidence is a legitimate absence");
        var blocked=new ArrayList<>(route);blocked.set(40,new Point(40,0,route.get(39).height()+2));
        check(compile(42,new Candidate(candidate.id(),candidate.parent(),candidate.summit(),source,bodies,blocked),.8,1).accepted()==null,"uphill corridor rejects entire transaction");
        for(var body:accepted.bodies())for(int z=-35;z<=35;z++)for(int x=35;x<=125;x++){
            double v=body.addition(x,z);check(Double.isFinite(v)&&v>=0,"finite positive realized geometry");
            if(Math.hypot(x-body.x(),z-body.z())>Math.hypot(body.length(),body.width()))near(v,0,"compact footprint");
        }
        var block=accepted.blocks().getFirst();near(block.addition(block.x(),block.z()),block.thickness(),"angular block has actual independent crown");
        for(double edge:new double[]{-1,1}){
            double x=block.x()+block.length()*edge;
            check(Math.abs(block.addition(x-1e-6,block.z())-block.addition(x+1e-6,block.z()))<1e-4,"block edge blends continuously to substrate");
        }
        Heights before=(x,z)->220-.8*x;
        Heights bed=(x,z)->before.at(x,z)-accepted.source().addition(x,z);
        Heights after=(x,z)->bed.at(x,z)+accepted.bodies().stream().mapToDouble(d->d.addition(x,z)).sum();
        var observed=observe(accepted,before,bed,after);check(observed.shoulder()&&observed.blockfall(),"final source and block surfaces are independently visible");
        check(!observe(accepted,before,before,before).shoulder()&&!observe(accepted,before,before,before).blockfall(),"unrealized recipe yields neither label");
        check(!observe(accepted,before,bed,(x,z)->after.at(x,z)+20).blockfall(),"an unrelated high overlay is not evidence of individual block fragments");
        check(!observe(accepted,before,bed,(x,z)->after.at(x,z)-20).shoulder(),"an unrelated deeper cut is not evidence of the accepted source scar");
        var compiler=new CausalGraph(List.of(detachmentSpec(),settlementSpec()));
        var events=new ArrayList<>(compiled.causal().events().stream().map(CausalGraph.Evaluated::event).toList());
        var facts=new java.util.HashMap<>(compiled.causal().facts());for(var event:events)facts.keySet().removeIf(ref->ref.eventId().equals(event.id()));
        java.util.Collections.reverse(events);check(compiled.causal().equals(compiler.evaluate(42,1,events,facts)),"detachment precedes settlement regardless of caller event order");
        invalid(()->new Detachment(candidate,sampledVolume(source)+1));
        invalid(()->new Candidate(candidate.id(),candidate.parent(),candidate.summit(),source,List.of(bodies.getFirst()),route));
        invalid(()->new Candidate(candidate.id(),candidate.parent(),candidate.summit(),source,bodies,List.of(route.getFirst(),route.getLast())));
        invalid(()->new Point(0,0,Double.NaN));
        invalid(()->new Accepted(accepted.id(),accepted.parent(),accepted.summit(),accepted.source(),accepted.bodies(),accepted.route(),accepted.solidVolume()+1,accepted.bulkVolume()));
        System.out.println("SHOULDER_COLLAPSE_TEST_OK assertions="+assertions);
    }
    private static Deposit block(String id,double x,double z){return new Deposit(id,x,z,0,4,3,7,Cover.BLOCKS,DepositShape.ANGULAR_BLOCK);}
    private static void scatterCoverage(){
        java.util.Set<Integer> counts=new java.util.HashSet<>();
        for(int seed=0;seed<100;seed++){
            var bodies=scatterBodies(seed,"geolab:scatter",-500,80,.7,.8);
            check(bodies.equals(scatterBodies(seed,"geolab:scatter",-500,80,.7,.8)),"scatter is reproducible");
            check(bodies.size()>=4&&bodies.size()<=6,"bounded observable fragment set");
            validateForTest(bodies);counts.add(bodies.size()-1);
            var rotated=scatterBodies(seed,"geolab:scatter",0,0,0,.8);
            double minAcross=Double.POSITIVE_INFINITY,maxAcross=Double.NEGATIVE_INFINITY;
            java.util.Set<Double> widths=new java.util.HashSet<>(),angles=new java.util.HashSet<>();
            for(int i=1;i<bodies.size();i++){
                var body=bodies.get(i);var local=rotated.get(i);
                near(body.x(),-500+Math.cos(.7)*local.x()-Math.sin(.7)*local.z(),"corridor rotates without chunk/world-axis bias");
                near(body.z(),80+Math.sin(.7)*local.x()+Math.cos(.7)*local.z(),"corridor translates coherently");
                check(local.x()*local.x()/324+local.z()*local.z()/100<=1+1e-9,"fragment anchor inside bounded recipient ellipse");
                minAcross=Math.min(minAcross,local.z());maxAcross=Math.max(maxAcross,local.z());
                widths.add(body.width());angles.add(body.axis());
                for(int j=1;j<i;j++){
                    var other=bodies.get(j);
                    check(Math.hypot(body.x()-other.x(),body.z()-other.z())+1e-9>=1+Math.max(body.length(),body.width())+Math.max(other.length(),other.width()),"fragment cores do not stack into one disguised body");
                }
            }
            check(widths.size()==bodies.size()-1&&angles.size()==bodies.size()-1,"independent fragment dimensions and orientation");
            check(maxAcross>minAcross,"not a single preset row");
        }
        check(counts.size()>=2,"different parents can retain different fragment counts");
        invalid(()->scatterBodies(1,"bad id",0,0,0,.5));
        invalid(()->scatterBodies(1,"geolab:scatter",0,0,Double.NaN,.5));
    }
    private static void validateForTest(List<Deposit> bodies){
        check(bodies.getFirst().shape()==DepositShape.ELLIPTIC,"shared matrix remains first");
        var matrix=bodies.getFirst();
        for(var b:bodies)check(Math.hypot(b.x()-matrix.x(),b.z()-matrix.z())+Math.hypot(b.length(),b.width())<=48,"scatter fits accepted support contract");
    }
    private static void invalid(Runnable r){boolean bad=false;try{r.run();}catch(IllegalArgumentException e){bad=true;}check(bad,"invalid collapse input rejected");}
    private static void near(double a,double b,String message){check(Math.abs(a-b)<1e-7*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),message);}
    private static void check(boolean ok,String message){assertions++;if(!ok)throw new AssertionError(message);}
}
