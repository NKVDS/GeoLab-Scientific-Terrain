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
            final double before=prior;
            if(!ids.add(l.id())||!l.id().equals(l.material().unitId())||!l.material().origin().equals(l.id()+"/deposition-and-lithification"))failures.add("Unbound sediment origin");
            if(Double.isFinite(prior)&&l.baseY()!=prior&&!h.unconformities().stream().anyMatch(u->u.beforeTopY()==before&&u.afterTopY()==l.baseY()
                    &&u.order()<r.depositionOrder())||r.depositionOrder()<=last)failures.add("Unwitnessed gap or reversed sediment chronology");
            prior=l.topY();last=r.lithificationOrder();
            double solids=r.solidSupplyM3()+r.cementSolidM3();
            if(!close(r.depositedBulkM3()*(1-r.initialPorosity()),r.solidSupplyM3())
                    ||!close(r.consolidatedBulkM3()*(1-r.finalPorosity()),solids)
                    ||!close((l.topY()-l.baseY())*l.historicalAreaM2(),r.consolidatedBulkM3()))failures.add("Sediment/cement/compaction solid account mismatch");
            if(l.material().properties().porosity()!=r.finalPorosity())failures.add("Final lithification properties mismatch");
        }
        if(!h.unconformities().isEmpty()){
            checks.add("unconformity-removal");
            for(var u:h.unconformities()){
                var l=h.layers().stream().filter(x->x.id().equals(u.erodedUnit())).findFirst().orElse(null);
                if(l==null||u.beforeTopY()!=l.topY()||u.afterTopY()<l.baseY()||u.order()<=l.result().lithificationOrder()
                        ||!close(u.removedSolidKgPerM2(),(u.beforeTopY()-u.afterTopY())*(1-l.material().properties().porosity())*l.material().properties().grainDensityKgM3()))
                    failures.add("Unconformity has no matching actual removed country interval");
            }
        }
        if(h.volcanism().isPresent()){
            checks.add("ancient-volcanic-paleo-emplacement");checks.add("ash-consolidation-and-burial");
            var paleo=h.volcanism().get();
            if(!h.parent().allowed().contains(Background.ANCIENT_VOLCANIC))failures.add("Parent prohibits ancient volcanism");
            // Mixed intrusive/eruptive templates require explicit shared epoch and source routing.
            if(!h.intrusions().isEmpty()||!h.metamorphism().isEmpty())failures.add("Unsupported mixed paleo-volcanic epochs");
            if(h.layers().stream().noneMatch(l->l.material().lithology()==GeologicalMaterial.Lithology.MUDSTONE
                    &&l.topY()==PaleoVolcanicSection.COUNTRY_TOP&&l.result().lithificationOrder()<paleo.surface().order()))failures.add("No matching pre-eruptive lithified country");
            failures.addAll(paleo.inspect());
        }
        if(!h.intrusions().isEmpty()){
            checks.add("intrusive-age-composition");checks.add("finite-magma-and-wall-opening");checks.add("cooling-and-conditional-contact");
            if(!h.parent().allowed().contains(Background.INTRUSIVE))failures.add("Parent prohibits intrusion");
            var spent=new HashMap<String,Double>();var credits=new HashMap<String,MagmaSupply>();
            int priorIntrusiveAge=last;
            for(var d:h.intrusions()){
                var b=d.body();var a=d.accommodation();
                if(!ids.add(d.id())||d.emplacementOrder()<=priorIntrusiveAge||!d.rock().origin().equals(d.id()+"/emplaced-and-cooled"))failures.add("Intrusion precedes country or has forged origin");
                priorIntrusiveAge=d.coolingOrder();
                if(b.minY()<h.layers().get(0).baseY()||b.maxY()>h.paleoSurfaceY())failures.add("Intrusion outside existing buried country");
                double width=2*d.halfWidth(),face=d.kind()==IntrusionKind.DIKE_X?(b.maxY()-b.minY())*(b.maxZ()-b.minZ()):(b.maxX()-b.minX())*(b.maxZ()-b.minZ());
                double sweptNegative=d.kind()==IntrusionKind.SPHERICAL_STOCK?d.occupiedVolumeM3()/2:-a.leftDisplacementX()*face;
                double sweptPositive=d.kind()==IntrusionKind.SPHERICAL_STOCK?d.occupiedVolumeM3()/2:a.rightDisplacementX()*face;
                if(d.kind()==IntrusionKind.SPHERICAL_STOCK&&(!close(b.maxY()-b.minY(),width)||!close(b.maxZ()-b.minZ(),width)))failures.add("Stock geometry is not the supported finite sphere");
                var phase=d.phaseVolume();
                if(width*phase.liquidUsedM3()/d.occupiedVolumeM3()>h.parent().maximumOpeningMetres()||a.leftDisplacementX()>=0||a.rightDisplacementX()<=0
                        ||!close(a.rightDisplacementX()-a.leftDisplacementX(),width)
                        ||!close(sweptNegative,a.sweptLeftM3())||!close(sweptPositive,a.sweptRightM3())
                        ||!close(a.sweptLeftM3()+a.sweptRightM3(),d.occupiedVolumeM3()))failures.add("Country accommodation does not match measured opening");
                if(phase.wallReturnedM3()<0||!close(phase.liquidUsedM3()-phase.wallReturnedM3(),phase.coldSolidM3()))failures.add("Unaccounted phase volume change");
                var old=credits.putIfAbsent(d.supply().id(),d.supply());if(old!=null&&!old.equals(d.supply()))failures.add("Conflicting magma source");
                spent.merge(d.supply().id(),phase.magmaUsedKg(),Double::sum);
                var expected=d.supply().silicaWeightFraction()>.66?GeologicalMaterial.Lithology.GRANITIC_INTRUSIVE:
                        d.supply().silicaWeightFraction()>.52?GeologicalMaterial.Lithology.INTERMEDIATE_INTRUSIVE:GeologicalMaterial.Lithology.MAFIC_INTRUSIVE_PROXY;
                if(d.rock().lithology()!=expected)failures.add("Intrusive composition/proxy mismatch");
                double centre=d.kind()==IntrusionKind.SPHERICAL_STOCK?d.cooling().sphereTemperature(0,width/2,d.cooling().elapsedSeconds()):d.cooling().temperature(0,width/2,d.cooling().elapsedSeconds());
                if(centre>d.cooling().countryC()+30)failures.add("Ancient snapshot still hot; no modern heat permission/result");
                if(d.kind()==IntrusionKind.DIKE_X&&!close(d.rock().structure().normalX(),1)
                        ||d.kind()==IntrusionKind.SILL_Y&&!close(d.rock().structure().normalY(),1))failures.add("Wrong sheet/bedding contact normal");
            }
            for(var e:spent.entrySet())if(e.getValue()>credits.get(e.getKey()).massKg()*(1+1e-12))failures.add("Magma supply reused/overdrawn");
        }
        if(!h.frame().changes().isEmpty()){
            checks.add("shared-structural-frame");
            int rockAge=h.intrusions().stream().mapToInt(Intrusion::coolingOrder).max().orElse(last);
            for(var c:h.frame().changes())if(c.order()<=rockAge)failures.add("This kinematic recipe requires structure after its country/intrusive formation");
        }
        if(!h.metamorphism().isEmpty()){
            checks.add("conditional-regional-metamorphism");
            if(!h.parent().allowed().contains(Background.METAMORPHIC))failures.add("Parent prohibits regional metamorphism");
            var origins=new HashMap<String,Integer>();h.layers().forEach(l->origins.put(l.material().origin(),l.result().lithificationOrder()));
            h.intrusions().forEach(d->origins.put(d.rock().origin(),d.coolingOrder()));int age=-1;
            for(var m:h.metamorphism()){
                if(m.order()<=age||m.sources().stream().anyMatch(s->!origins.containsKey(s)||origins.get(s)>=m.order()))failures.add("Metamorphic source/order mismatch");
                if(!close(m.pressureGPa(),2700*9.81*m.inheritedBurialMetres()/1e9)&&Math.abs(m.pressureGPa()-2700*9.81*m.inheritedBurialMetres()/1e9)>.1*m.pressureGPa())failures.add("Pressure not supported by inherited burial");
                age=m.order();
            }
        }
        return new Audit(checks,failures);
    }
    static boolean close(double a,double b){return Math.abs(a-b)<=1e-10*Math.max(1,Math.max(Math.abs(a),Math.abs(b)));}
}
