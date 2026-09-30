package com.geolab.worldgen.v3;

import java.util.List;
import java.util.Map;
import java.util.Set;
import static com.geolab.worldgen.v3.CirqueFloorIncision.*;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

public final class CirqueFloorIncisionTest {
    private static int assertions;
    public static void main(String[] args){
        Slot slot=accepted(.7,.8,.4,1,1);
        near(slot.removal(slot.x(),slot.z(),120),slot.depth(),"center consumes excavation depth");
        near(slot.removal(slot.x(),slot.z(),100),0,"lower unrelated bed has no surviving incision host");
        for(int i=0;i<36;i++){
            double a=i*Math.PI/18,x=slot.x()+Math.cos(a)*70,z=slot.z()+Math.sin(a)*70;
            near(slot.removal(x,z,120),0,"compact support");
        }
        double x=slot.x()+Math.cos(slot.axis())*slot.length()*.5,z=slot.z()+Math.sin(slot.axis())*slot.length()*.5;
        near(slot.removal(x,z,120),slot.depth()*.5625,"longitudinal shape independent check");
        x=slot.x()-Math.sin(slot.axis())*slot.width()*.5;z=slot.z()+Math.cos(slot.axis())*slot.width()*.5;
        near(slot.removal(x,z,120),slot.depth()*.5625,"transverse shape independent check");
        check(accepted(.7,.8,.4,1,1.4).depth()>slot.depth(),"private depth parameter has physical effect");
        check(accepted(.9,.8,.4,1,1).depth()>slot.depth(),"joint density consumed");
        check(accepted(.7,.95,.4,1,1).depth()>slot.depth(),"ice intensity consumed");
        check(slot.width()>=slot.parent().radius()*Math.min(1,slot.parent().ellipticity())*.30,"local hollow is not a fracture-width knife cut");
        check(slot.depth()<slot.width()*.75,"excavation respects transverse capacity");
        // Strike is a secondary structural bias; the parent drainage axis must
        // remain dominant so a slot cannot turn across the basin.
        check(Math.abs(accepted(.7,.8,1.2,1,1).axis()-slot.axis())>.05,"strike consumed as bounded bias");
        check(Math.abs(accepted(.7,.8,1.2,1,1).axis()-.2)<.35,"parent flow axis remains dominant");
        check(run(.1,.8,.4,1,1) instanceof CausalGraph.Absent,"unfractured counterexample");
        check(run(.7,.1,.4,1,1) instanceof CausalGraph.Absent,"ice-free counterexample");
        check(run(.7,.8,.4,0,1) instanceof CausalGraph.Absent,"no selected slot counterexample");
        check(slot.equals(accepted(.7,.8,.4,1,1)),"deterministic module output");
        check(((CausalGraph.Accepted)run(.7,.8,.4,1,1)).effects().isEmpty(),"proposal is a fact, not an invented volume debit");
        var realized=CirqueFloorIncision.realize(831,slot,(px,pz)->120);
        var effect=(CausalGraph.Accepted)realized.causal().events().getFirst().outcome();
        check(effect.effects().size()==1&&effect.effects().getFirst().amount()==-realized.field().removedVolume(),"realized spatial columns own the actual erosion effect");
        check(realized.field().removedVolume()>0,"supported local hollow remains real");
        var removedHost=CirqueFloorIncision.realize(831,slot,(px,pz)->100);
        check(removedHost.field().removedVolume()==0&&removedHost.causal().events().getFirst().outcome() instanceof CausalGraph.Absent,"lost host produces absence and zero budget, not imaginary incision");
        var atlas=new FiveScaleAtlas(19870423,new Grid(-2,-2,5,5,WORLD_CELL));
        int[] counts=new int[2];int measured=0,wet=0,absent=0;
        int profileIndex=0;
        for(String profile:new String[]{"typical_landscape","cirque_lake"}){
            var model=new ScientificTerrainV3(19870423,profile,atlas);
            for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
                var site=model.site(rx,rz);counts[profileIndex]+=site.slots().size();
                for(var e:site.causal().events())if(e.event().specId().equals("geolab:directional_floor_incision")&&e.outcome() instanceof CausalGraph.Absent)absent++;
                for(var s:site.slots()){
                    boolean superseded=model.overdeepenings(rx,rz).basins().stream().anyMatch(b->b.shape().parent().id().equals(s.parent().id()));
                    if(superseded){
                        check(model.targets(rx,rz).stream().noneMatch(t->t.id().equals(s.id())),"whole-floor replacement cannot masquerade as narrow slot");
                        continue;
                    }
                    double before=model.glacialBedBeforeSlots(s.x(),s.z()),after=model.glacialBed(s.x(),s.z());
                    check(before-after>=model.floorIncisionRemoval(s,s.x(),s.z())-1e-7,"accommodated slot reaches physical bed");
                    check(after<=before,"slot never raises a dam");
                    if(before-after>5)measured++;
                }
                for(var target:model.targets(rx,rz))if(target.labels().contains("geolab:deep_slot")){
                    var s=model.sample((int)target.x(),(int)target.z());
                    check(s.wet()&&s.waterLevel()-s.surface()>=6,"deep slot command anchor is genuinely submerged");
                    wet++;
                }
            }
            profileIndex++;
        }
        check(counts[0]>0&&counts[1]>counts[0],"lake profile selects more eligible floor-incision events");
        check(measured>0&&wet>0&&absent>0,"actual geometry, wet target and absence all exercised");
        System.out.printf("CIRQUE_FLOOR_INCISION_TEST_OK assertions=%d composite=%d lake_profile=%d measured=%d wet_targets=%d absent=%d%n",assertions,counts[0],counts[1],measured,wet,absent);
    }
    private static Slot accepted(double joints,double ice,double strike,double weight,double factor){
        return (Slot)((CausalGraph.Accepted)run(joints,ice,strike,weight,factor)).facts().get("slot");
    }
    private static CausalGraph.Outcome run(double joints,double ice,double strike,double weight,double factor){
        var parent=new ScientificTerrainV3.Cut("geolab:test/cut",0,0,120,60,.2,.9,2,
                new CirqueMorphology.Shape(0,1,1,1,1,0,.22,2.6,6));
        var event=new CausalGraph.Event("geolab:test/slot","geolab:directional_floor_incision","geolab:test",
                Map.of("parent",new CausalGraph.Ref("geolab:test/inputs","parent"),"joints",new CausalGraph.Ref("geolab:test/inputs","joints"),
                       "strike",new CausalGraph.Ref("geolab:test/inputs","strike"),"ice",new CausalGraph.Ref("geolab:test/inputs","ice")),
                Map.of("selection_weight",weight,"depth_factor",factor),new CausalGraph.Bounds(-100,0,-100,100,200,100),1);
        var facts=Map.of(new CausalGraph.Ref("geolab:test/inputs","parent"),new CausalGraph.External(PARENT,parent),
                new CausalGraph.Ref("geolab:test/inputs","joints"),new CausalGraph.External(JOINTS,joints),
                new CausalGraph.Ref("geolab:test/inputs","strike"),new CausalGraph.External(STRIKE,strike),
                new CausalGraph.Ref("geolab:test/inputs","ice"),new CausalGraph.External(ICE,ice));
        return new CausalGraph(List.of(spec())).evaluate(831,1,List.of(event),facts).events().getFirst().outcome();
    }
    private static void near(double a,double b,String message){check(Math.abs(a-b)<1e-8,message);}
    private static void check(boolean value,String message){assertions++;if(!value)throw new AssertionError(message);}
}
