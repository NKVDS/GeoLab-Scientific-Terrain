package com.geolab.worldgen.geology;

import static com.geolab.worldgen.geology.GeologicalHistory.*;
import java.util.*;

/** Conditional object checks. Measures geometry and outcomes instead of accepting event names. */
public final class GeologicalChecks {
    private GeologicalChecks() {}
    public static Audit inspect(GeologicalHistory h) {
        var checks=new LinkedHashSet<String>();var failures=new ArrayList<String>();
        checks.add("parent-and-stratigraphy");
        if(!h.parent().allowed().contains(Background.SEDIMENTARY)||h.layers().isEmpty())failures.add("Missing permitted sourced country rock");
        var ids=new HashSet<String>();int last=-1;double prior=Double.NaN;
        for(var l:h.layers()){
            var r=l.result();
            if(!ids.add(l.id())||!l.id().equals(l.material().unitId())||!l.material().origin().equals(l.id()+"/deposition-and-lithification"))failures.add("Unbound sediment origin");
            if(Double.isFinite(prior)&&l.baseY()!=prior||r.depositionOrder()<=last)failures.add("Unwitnessed gap or reversed sediment chronology");
            prior=l.topY();last=r.lithificationOrder();
            double solids=r.solidSupplyM3()+r.cementSolidM3();
            if(!close(r.depositedBulkM3()*(1-r.initialPorosity()),r.solidSupplyM3())
                    ||!close(r.consolidatedBulkM3()*(1-r.finalPorosity()),solids)
                    ||!close((l.topY()-l.baseY())*l.historicalAreaM2(),r.consolidatedBulkM3()))failures.add("Sediment/cement/compaction solid account mismatch");
            if(l.material().properties().porosity()!=r.finalPorosity())failures.add("Final lithification properties mismatch");
        }
        if(!h.intrusions().isEmpty()){
            checks.add("intrusive-age-composition");checks.add("finite-magma-and-wall-opening");checks.add("cooling-and-conditional-contact");
            if(!h.parent().allowed().contains(Background.INTRUSIVE))failures.add("Parent prohibits intrusion");
            var spent=new HashMap<String,Double>();var credits=new HashMap<String,MagmaSupply>();
            for(var d:h.intrusions()){
                var b=d.body();var a=d.accommodation();
                if(!ids.add(d.id())||d.emplacementOrder()<=last||!d.rock().origin().equals(d.id()+"/emplaced-and-cooled"))failures.add("Intrusion precedes country or has forged origin");
                if(b.minY()<h.layers().get(0).baseY()||b.maxY()>h.paleoSurfaceY())failures.add("Intrusion outside existing buried country");
                double width=b.maxX()-b.minX(),face=(b.maxY()-b.minY())*(b.maxZ()-b.minZ());
                if(width>h.parent().maximumOpeningMetres()||a.leftDisplacementX()>=0||a.rightDisplacementX()<=0
                        ||!close(a.rightDisplacementX()-a.leftDisplacementX(),width)
                        ||!close(-a.leftDisplacementX()*face,a.sweptLeftM3())||!close(a.rightDisplacementX()*face,a.sweptRightM3())
                        ||!close(a.sweptLeftM3()+a.sweptRightM3(),b.volume()))failures.add("Country accommodation does not match measured opening");
                var old=credits.putIfAbsent(d.supply().id(),d.supply());if(old!=null&&!old.equals(d.supply()))failures.add("Conflicting magma source");
                spent.merge(d.supply().id(),b.volume()*d.rock().properties().grainDensityKgM3(),Double::sum);
                var expected=d.supply().silicaWeightFraction()>.66?GeologicalMaterial.Lithology.GRANITIC_INTRUSIVE:
                        d.supply().silicaWeightFraction()>.52?GeologicalMaterial.Lithology.INTERMEDIATE_INTRUSIVE:GeologicalMaterial.Lithology.MAFIC_INTRUSIVE_PROXY;
                if(d.rock().lithology()!=expected)failures.add("Intrusive composition/proxy mismatch");
                double centre=d.cooling().temperature(0,width/2,d.cooling().elapsedSeconds());
                if(centre>d.cooling().countryC()+30)failures.add("Ancient snapshot still hot; no modern heat permission/result");
                if(!close(d.rock().structure().normalX(),1))failures.add("Wrong sheet contact normal");
            }
            for(var e:spent.entrySet())if(e.getValue()>credits.get(e.getKey()).massKg()*(1+1e-12))failures.add("Magma supply reused/overdrawn");
        }
        return new Audit(checks,failures);
    }
    static boolean close(double a,double b){return Math.abs(a-b)<=1e-10*Math.max(1,Math.max(Math.abs(a),Math.abs(b)));}
}
