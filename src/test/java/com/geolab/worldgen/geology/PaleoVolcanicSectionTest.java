package com.geolab.worldgen.geology;

import static com.geolab.worldgen.geology.GeologicalHistory.*;
import static com.geolab.worldgen.geology.PaleoVolcanicSection.*;
import java.util.*;

/** Independent voxel reader, physical receipts, and false-history rejection. No gameplay claim. */
public final class PaleoVolcanicSectionTest {
    private static long checks;
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static void reject(Runnable action){checks++;try{action.run();}catch(IllegalArgumentException expected){return;}throw new AssertionError("Invalid volcanic evidence accepted");}
    private static PaleoVolcanicSection copy(PaleoVolcanicSection p,List<Pulse> pulses,AshResult ash,Map<Cell,List<Unit>> units,double eroded){
        return new PaleoVolcanicSection(p.surface(),units,pulses,ash,p.burial(),eroded,p.burialRock());
    }
    public static void main(String[] args){
        var history=GeologicalHistory.ancientVolcanic(82,0,0);var p=history.volcanism().orElseThrow();
        check(history.audit().accepted(),"History rejected");check(!history.parent().modernVolcanism(),"Ancient rock creates modern volcano");
        check(!history.audit().checks().contains("finite-magma-and-wall-opening"),"Irrelevant intrusive checker loaded");
        check(p.pulses().size()==2&&p.ash().cementInputKg()>0,"Missing finite episodes/cement");
        var facies=EnumSet.noneOf(Facies.class);double lava=0,ash=0;
        for(var e:p.units().entrySet())for(var u:e.getValue()){
            facies.add(u.facies());if(u.order()<p.ash().order())lava+=u.massKg();else ash+=u.massKg()-u.cementKg();
            int x=e.getKey().x(),z=e.getKey().z();
            for(int y=u.minY();y<=u.maxY();y++){
                double actualY=history.frame().presentY(x+.5,y+.5,z+.5,0);
                check(history.sample(x+.5,actualY,z+.5).unitId().equals(u.rock().unitId()),"Late structures alter source identity");
            }
        }
        check(facies.size()==5,"Missing flow or ash facies");
        check(GeologicalChecks.close(lava,p.pulses().stream().mapToDouble(Pulse::solidifiedMagmaKg).sum()),"Lava mass");
        check(GeologicalChecks.close(ash,p.ash().emittedAshKg()),"Ash mass");
        check(p.ash().looseBulkM3()>p.ash().lithifiedBulkM3(),"Consolidation not executed");
        // Entire metre columns, including burial/country contacts and negative province.
        for(var h:List.of(history,GeologicalHistory.ancientVolcanic(82,-1,-1))){
            long px=h.volcanism().orElseThrow().surface().provinceX(),pz=h.volcanism().orElseThrow().surface().provinceZ();
            for(int dx:new int[]{0,1000,1450,1592,1600,1664,1792,2040}){
                int x=Math.toIntExact(px*4096)+dx,z=Math.toIntExact(pz*4096)+960;var column=h.column(x,z,-2048,3999);
                for(var span:column)for(int y=span.minY();y<=span.maxY();y++)check(span.material().equals(h.sample(x+.5,y+.5,z+.5)),"Compiled volcanic column differs at "+x+","+y+","+z);
            }
        }
        var first=p.pulses().get(0);var rest=new ArrayList<>(p.pulses());
        rest.set(0,new Pulse(first.id(),first.order(),new MagmaSupply(first.magma().id(),first.solidifiedMagmaKg()*.5,2600,.49),first.steps(),first.solidifiedMagmaKg(),first.surfaceFingerprint(),first.cooling()));
        reject(()->copy(p,rest,p.ash(),p.units(),p.inheritedErodedCountryKg()));
        var steps=new ArrayList<>(first.steps());var s=steps.get(0);steps.set(0,new Step(s.ordinal(),s.cell(),s.beforeTopY()+1,s.afterTopY()+1));
        reject(()->copy(p,List.of(new Pulse(first.id(),first.order(),first.magma(),steps,first.solidifiedMagmaKg(),first.surfaceFingerprint(),first.cooling()),p.pulses().get(1)),p.ash(),p.units(),p.inheritedErodedCountryKg()));
        var a=p.ash();var cold=new AshConditions(a.conditions().coldFallCooling(),a.conditions().coldFallCooling(),86400,700,.6);
        reject(()->copy(p,p.pulses(),new AshResult(a.id(),a.order(),a.magma(),a.emittedAshKg(),a.volatileExportKg(),a.cementInputKg(),a.looseBulkM3(),a.lithifiedBulkM3(),cold),p.units(),p.inheritedErodedCountryKg()));
        reject(()->copy(p,p.pulses(),new AshResult(a.id(),a.order(),a.magma(),a.emittedAshKg(),a.volatileExportKg(),0,a.looseBulkM3(),a.lithifiedBulkM3(),a.conditions()),p.units(),p.inheritedErodedCountryKg()));
        reject(()->copy(p,p.pulses(),a,p.units(),p.inheritedErodedCountryKg()+10000));
        var forbidden=new Parent("prohibits-volcanism",Set.of(Background.SEDIMENTARY),false,0,0);
        reject(()->new GeologicalHistory(forbidden,history.layers(),List.of(),10000,history.frame(),List.of(),List.of(),p));
        var field=new GeologicalField(82,GeologicalField.Mode.ANCIENT_VOLCANIC);
        check(field.history(1600,960).fingerprint().equals(history.fingerprint()),"Parent field mismatch");
        check(!field.exposure(1600,960,400).inheritedExportKg().isEmpty(),"No actual exhumation account");
        System.out.println("PALEO_VOLCANIC_OK checks="+checks+" facies="+facies.size()+" finite_sources=true actual_game=false");
    }
}
