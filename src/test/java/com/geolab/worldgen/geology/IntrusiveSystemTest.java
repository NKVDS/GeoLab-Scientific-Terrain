package com.geolab.worldgen.geology;

import static com.geolab.worldgen.geology.GeologicalHistory.*;
import java.util.*;

/** Multiple emplacement and finite heat/mass checks, independent of block appearance. */
public final class IntrusiveSystemTest {
    private static int checks;
    public static void main(String[] args){
        var h=intrusiveSystem(75,0,0);check(h.intrusions().size()==4,"four measured intrusive episodes");
        var sill=h.intrusions().get(1);var stock=h.intrusions().get(2);
        check(sill.kind()==IntrusionKind.SILL_Y&&sill.rock().structure().normalY()==1,"sill follows contemporary flat bedding before later fold");
        check(stock.occupiedVolumeM3()<stock.body().volume(),"stock is a finite sphere, not its bounding box");
        for(var d:h.intrusions()){
            var phase=d.phaseVolume();check(Math.abs(phase.liquidUsedM3()-phase.wallReturnedM3()-phase.coldSolidM3())<1e-5,"liquid/solid density change has an explicit wall return");
            check(phase.magmaUsedKg()<=d.supply().massKg(),"each body consumes finite supply");
        }
        // The late mafic sheet opens across an already crystallized stock, displacing both surviving halves.
        var p=h.frame().present(new Point(1056,200,1024),0);
        check(h.sample(p.x(),p.y(),p.z()).lithology()==GeologicalMaterial.Lithology.MAFIC_INTRUSIVE_PROXY,"late dike actually cuts older stock");
        var country=h.frame().present(new Point(1000,200,1024),0);
        check(h.sample(country.x(),country.y(),country.z()).unitId().equals(stock.id()),"remaining stock has the same identity");
        for(int x:new int[]{424,600,1000,1050,1056,1100,1500,1600})for(int z:new int[]{500,1024,1550}){
            var spans=h.column(x,z,-2048,3900);int next=-2048;
            for(var span:spans){check(span.minY()==next,"emplacement ray spans join");next=span.maxY()+1;
                for(int y=span.minY();y<=span.maxY();y++)check(span.material().equals(h.sample(x+.5,y+.5,z+.5)),"backward ray maps agree across displaced strata and multiple intrusions");}
            check(next==3901,"no height reduction for complex geology");
        }
        var field=new GeologicalField(75,GeologicalField.Mode.INTRUSIVE_SYSTEM);
        String before=field.sample(1023.5,200,1024.5).unitId(),after=field.sample(1024.5,200,1024.5).unitId();
        check(before.equals(after)&&before.equals(stock.id()),"large body crosses absolute publishing boundary without another identity");
        // Numerical integral of the analytic sphere temperature: excess sensible heat is finite and conserved.
        var c=stock.cooling();double radius=stock.halfWidth(),seconds=radius*radius/c.diffusivityM2S()*.3,step=radius/40,total=0;
        for(int i=0;i<600;i++){double r=(i+.5)*step;total+=4*Math.PI*r*r*(c.sphereTemperature(r,radius,seconds)-c.countryC())*step;}
        double expected=stock.occupiedVolumeM3()*(c.magmaC()-c.countryC());check(Math.abs(total-expected)/expected<2e-4,"finite spherical sensible heat conserved under diffusion");
        var bodies=new ArrayList<>(h.intrusions());var supply=new MagmaSupply(stock.supply().id(),stock.phaseVolume().magmaUsedKg(),stock.supply().densityKgM3(),stock.supply().silicaWeightFraction());
        for(int i=0;i<3;i++){var d=bodies.get(i);bodies.set(i,new Intrusion(d.id(),d.body(),supply,d.accommodation(),d.cooling(),d.emplacementOrder(),d.coolingOrder(),d.rock(),d.kind()));}
        reject(()->new GeologicalHistory(h.parent(),h.layers(),bodies,10000,h.frame(),List.of(),h.unconformities()),"shared magma double spending");
        var r=sill.rock();var wrong=new GeologicalMaterial(r.unitId(),r.lithology(),r.origin(),r.properties(),new GeologicalMaterial.Structure(1,0,0,false,.0001,"wrong-bedding"),r.alteration());
        var bad=new ArrayList<>(h.intrusions());bad.set(1,new Intrusion(sill.id(),sill.body(),sill.supply(),sill.accommodation(),sill.cooling(),sill.emplacementOrder(),sill.coolingOrder(),wrong,sill.kind()));
        reject(()->new GeologicalHistory(h.parent(),h.layers(),bad,10000,h.frame(),List.of(),h.unconformities()),"wrong sill normal");
        System.out.println("INTRUSIVE_SYSTEM_OK checks="+checks+" shared_magma=true finite_heat=true actual_game=false");
    }
    private static void check(boolean yes,String m){checks++;if(!yes)throw new AssertionError(m);}
    private static void reject(Runnable r,String m){checks++;try{r.run();throw new AssertionError(m);}catch(IllegalArgumentException expected){}}
}
