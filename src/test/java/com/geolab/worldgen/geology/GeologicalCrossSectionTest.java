package com.geolab.worldgen.geology;

import static com.geolab.worldgen.geology.GeologicalHistory.*;
import java.util.*;

/** Analytic cross-section and deliberately forged histories. Pure model evidence only. */
public final class GeologicalCrossSectionTest {
    private static int assertions;
    public static void main(String[] args) {
        var h=crossSection(73,0,0);var d=h.intrusions().get(0);double centre=(d.body().minX()+d.body().maxX())/2;
        check(h.audit().accepted()&&h.audit().checks().size()==4,"conditional country and intrusion checks");
        check(h.sample(centre,1000,2048).lithology()==GeologicalMaterial.Lithology.GRANITIC_INTRUSIVE,"actual finite body changed rock");
        check(h.sample(centre+100,1000,2048).lithology()==GeologicalMaterial.Lithology.SANDSTONE,"country remains sourced sandstone");
        check(h.sample(centre+6.01,1000,2048).lithology()==GeologicalMaterial.Lithology.QUARTZITE_PROXY,"sufficient heat transforms sandy host");
        check(h.sample(centre+6.01,-3000,2048).lithology()==GeologicalMaterial.Lithology.MARBLE_PROXY,"carbonate contact differs from sandy contact");
        var cold=new Cooling(500,150,1e-6,3.15576e13,450,"same-slab-insufficient-heat");
        var noMetamorph=new GeologicalHistory(h.parent(),h.layers(),List.of(new Intrusion(d.id(),d.body(),d.supply(),d.accommodation(),cold,d.emplacementOrder(),d.coolingOrder(),d.rock())),h.paleoSurfaceY());
        check(noMetamorph.sample(centre+6.01,1000,2048).lithology()==GeologicalMaterial.Lithology.SANDSTONE,"insufficient heat creates no aureole");
        check(d.priorCountryPoint(new Point(centre+6,1000,2048)).x()==centre,"right wall maps to predike split");
        check(d.priorCountryPoint(new Point(centre-6.001,1000,2048)).x()<centre,"left wall maps to original country");
        int cx=(int)Math.floor(centre);
        for(int x:new int[]{cx-20,cx-7,cx,cx+7,cx+20}){
            var spans=h.column(x,2048,-2048,3800);int next=-2048;
            for(var r:spans){check(r.minY()==next,"intervals join");next=r.maxY()+1;
                for(int y=r.minY();y<=r.maxY();y++)check(r.material().equals(h.sample(x+.5,y+.5,2048.5)),"point reader matches full frozen column");}
            check(next==3801&&spans.size()<12,"compressed intervals cover without truncation");
        }
        reject("forged origin",()->{var r=d.rock();var forged=new GeologicalMaterial(r.unitId(),r.lithology(),"named-but-not-executed",r.properties(),r.structure(),r.alteration());
            new GeologicalHistory(h.parent(),h.layers(),List.of(new Intrusion(d.id(),d.body(),d.supply(),d.accommodation(),d.cooling(),10,11,forged)),10000);});
        reject("older than country",()->new GeologicalHistory(h.parent(),h.layers(),List.of(new Intrusion(d.id(),d.body(),d.supply(),d.accommodation(),d.cooling(),1,2,d.rock())),10000));
        reject("deleted country",()->new GeologicalHistory(h.parent(),h.layers(),List.of(new Intrusion(d.id(),d.body(),d.supply(),new Accommodation(0,0,0,0,"no-opening"),d.cooling(),10,11,d.rock())),10000));
        reject("unfunded magma",()->new GeologicalHistory(h.parent(),h.layers(),List.of(new Intrusion(d.id(),d.body(),new MagmaSupply("empty",1,2400,.71),d.accommodation(),d.cooling(),10,11,d.rock())),10000));
        reject("parent denied",()->new GeologicalHistory(new Parent("sediment-only",Set.of(Background.SEDIMENTARY),false,32,0),h.layers(),h.intrusions(),10000));
        reject("unsupported country",()->h.sample(100,20000,2048));
        var l=h.layers().get(0);var r=l.result();var bad=new Sedimentation(r.sourceId(),r.cementSourceId(),r.solidSupplyM3(),r.cementSolidM3(),r.initialPorosity(),r.finalPorosity(),r.depositedBulkM3(),r.consolidatedBulkM3()*2,r.grainDensityKgM3(),r.paleoEnvironment(),r.depositionOrder(),r.lithificationOrder());
        var wrongLayers=new ArrayList<>(h.layers());wrongLayers.set(0,new Layer(l.id(),l.baseY(),l.topY(),l.material(),bad,l.historicalAreaM2()));
        reject("compaction created solids",()->new GeologicalHistory(h.parent(),wrongLayers,h.intrusions(),10000));
        check(!h.fingerprint().equals(noMetamorph.fingerprint()),"thermal recipe changes evidence identity");
        System.out.println("GEOLOGICAL_CROSS_SECTION_OK assertions="+assertions+" pure_model=true actual_game=false");
    }
    private static void check(boolean yes,String message){assertions++;if(!yes)throw new AssertionError(message);}
    private static void reject(String message,Runnable work){assertions++;try{work.run();throw new AssertionError("Accepted "+message);}catch(IllegalArgumentException expected){}}
}
