package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.MetreErosionInventory;
import com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositMaterial;
import java.util.*;

/** Grain, source composition, packing and vanilla appearance are independent observations.
 * Fixed fragmentation yields are teaching inputs, never inferred from recipient demand. */
public record SedimentMaterial(SourcedRockInventory source,Process process,Grains grains,DepositMaterial proxy,
        String semantic,String clastUnitId,double porosity,double conductivityMPerS,double temperatureC,double poreIceFraction,
        String calibration) {
    public enum Process { COLLUVIAL,GLACIAL,FLUVIAL,LAKE_FLOOR }
    public record Grains(double fines,double sand,double gravel,double blocks) {
        public Grains {GeologicalMaterial.finite(fines,sand,gravel,blocks);if(Math.min(Math.min(fines,sand),Math.min(gravel,blocks))<0||Math.abs(fines+sand+gravel+blocks-1)>1e-9)throw new IllegalArgumentException("Grain fractions do not close");}
        public double fraction(int i){return switch(i){case 0->fines;case 1->sand;case 2->gravel;case 3->blocks;default->throw new IllegalArgumentException("Unknown grain");};}
    }
    public SedimentMaterial {Objects.requireNonNull(source);Objects.requireNonNull(process);Objects.requireNonNull(grains);Objects.requireNonNull(proxy);
        GeologicalMaterial.text(semantic);GeologicalMaterial.text(calibration);GeologicalMaterial.finite(porosity,conductivityMPerS,temperatureC,poreIceFraction);
        Objects.requireNonNull(clastUnitId);
        if(!clastUnitId.isEmpty()&&source.components().stream().noneMatch(e->e.rock().unitId().equals(clastUnitId)))throw new IllegalArgumentException("Unsourced transported clast");
        if(source.creditedSolidM3()<1||porosity<0||porosity>=.8||conductivityMPerS<0||poreIceFraction<0||poreIceFraction>1||temperatureC>0&&poreIceFraction>0)throw new IllegalArgumentException("Unsupported sediment conditions");}
    public static Grains productionGrains(Process process){return switch(process){
        case COLLUVIAL->new Grains(.05,.10,.50,.35);
        case GLACIAL->new Grains(.35,.35,.20,.10);
        case FLUVIAL,LAKE_FLOOR->new Grains(.20,.35,.40,.05);
    };}
    public String sourceFingerprint(){return source.fingerprint();}
    public String fingerprint(){return GeologicalHistory.digest("sourced-sediment-material-v1",source.fingerprint(),process.name(),grains.toString(),proxy.name(),semantic,clastUnitId,
            Double.toString(porosity),Double.toString(conductivityMPerS),Double.toString(temperatureC),Double.toString(poreIceFraction),calibration);}
    public double massKg(double solidM3){
        GeologicalMaterial.finite(solidM3);if(solidM3<0)throw new IllegalArgumentException("Negative sediment volume");
        if(clastUnitId.isEmpty())return solidM3*source.densityKgM3();
        double mass=0,solid=0;
        for(var component:source.components())if(component.rock().unitId().equals(clastUnitId)){mass+=component.massKg();solid+=component.solidM3();}
        return solidM3*mass/solid;
    }
    public static Process fragmentationProcess(MetreErosionInventory.Source measured,Process proposed){
        var trace=measured.patch().lineage();
        if(trace.isPresent()){
            var l=trace.orElseThrow();var parents=l.current().parents();
            if(l.current().stage()==com.geolab.worldgen.metre.MetreGenerationEvents.Stage.GLACIAL_EROSION)return Process.GLACIAL;
            if(l.current().stage()==com.geolab.worldgen.metre.MetreGenerationEvents.Stage.FLUVIAL_DRY)return Process.FLUVIAL;
            for(var node:l.nodes())if(parents.contains(node.id())){
                if(node.stage()==com.geolab.worldgen.metre.MetreGenerationEvents.Stage.GLACIAL_EROSION)return Process.GLACIAL;
                if(node.stage()==com.geolab.worldgen.metre.MetreGenerationEvents.Stage.FLUVIAL_DRY)return Process.FLUVIAL;
            }
        }
        return proposed;
    }
    public static SedimentMaterial derive(MetreErosionInventory.Source measured,Process process,int selectedGrain,double porosity,double temperatureC,int x,int z){
        return derive(measured,process,selectedGrain,porosity,temperatureC,x,z,null);
    }
    public static SedimentMaterial derive(MetreErosionInventory.Source measured,Process process,int selectedGrain,double porosity,double temperatureC,int x,int z,GeologicalMaterial allocatedClast){
        var transport=process;process=fragmentationProcess(measured,process);
        var source=measured.geologicalParticles().orElseThrow();Grains g=selectedGrain<0?productionGrains(process):new Grains(selectedGrain==0?1:0,selectedGrain==1?1:0,selectedGrain==2?1:0,selectedGrain==3?1:0);
        long bits=Long.parseUnsignedLong(GeologicalHistory.digest(source.fingerprint(),Integer.toString(x),Integer.toString(z)).substring(0,16),16);
        var clast=allocatedClast==null?source.clast((bits>>>11)*0x1.0p-53):allocatedClast;
        if(allocatedClast!=null&&source.components().stream().noneMatch(c->c.rock().equals(allocatedClast)))throw new IllegalArgumentException("Allocated clast is not measured source rock");
        DepositMaterial proxy;
        if(g.blocks()==1)proxy=rockProxy(clast.proxy());
        else if(g.gravel()>=.4)proxy=DepositMaterial.GRAVEL;
        else if(g.sand()>=.3)proxy=DepositMaterial.SAND;
        else if(g.fines()>.5)proxy=source.currentClayMineralFraction().orElse(0)>.1?DepositMaterial.CLAY:DepositMaterial.COARSE_DIRT;
        else proxy=DepositMaterial.COBBLESTONE;
        // Drained static-season snapshot: cold alone cannot manufacture pore ice.
        // Kozeny-Carman teaching estimate, harmonic grain diameter; no block-hardness inference.
        double[] sizes={1e-5,5e-4,.01,.10};double reciprocal=0;for(int i=0;i<4;i++)reciprocal+=g.fraction(i)/sizes[i];double diameter=1/reciprocal;
        double k=porosity==0?clast.properties().conductivityMPerS():Math.min(.01,1000*9.81/.001*diameter*diameter*Math.pow(porosity,3)/(180*Math.pow(1-porosity,2)));
        String semantic=transport.name().toLowerCase(Locale.ROOT)+"/fragmentation="+process.name().toLowerCase(Locale.ROOT)+"/"+(g.blocks()==1?"transported-clast/"+clast.lithology():"mineral-particle-mixture/grain="+g);
        return new SedimentMaterial(source,process,g,proxy,semantic,g.blocks()==1?clast.unitId():"",porosity,k,temperatureC,0,"harmonic-diameter-Kozeny-Carman/drained-season/uncalibrated-v1");
    }
    public static DepositMaterial rockProxy(GeologicalMaterial.Proxy p){return switch(p){
        case GRANITE->DepositMaterial.GRANITE;case DIORITE->DepositMaterial.DIORITE;case ANDESITE->DepositMaterial.ANDESITE;
        case BASALT->DepositMaterial.BASALT;case TUFF->DepositMaterial.TUFF;case SANDSTONE->DepositMaterial.SANDSTONE;case CALCITE->DepositMaterial.CALCITE;
        case DEEPSLATE->DepositMaterial.DEEPSLATE;case OBSIDIAN->DepositMaterial.OBSIDIAN;case COBBLESTONE->DepositMaterial.COBBLESTONE;case STONE->DepositMaterial.STONE;
    };}
    /** Quantized debits consume independently fixed grain yields. Rounding reserves remain unplaced. */
    public static void verify(List<com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositDebit> deposits){
        record SourceUse(SourcedRockInventory source,Process process,double[] grains,Map<String,double[]> components) {}
        var uses=new HashMap<String,SourceUse>();
        for(var d:deposits){if(d.sedimentEvidence().isEmpty())continue;var e=d.sedimentEvidence().values().iterator().next();String key=d.source().sourceId();
            var use=uses.computeIfAbsent(key,k->new SourceUse(e.source,e.process,new double[4],new HashMap<>()));
            if(!use.source.fingerprint().equals(e.source.fingerprint())||use.process!=e.process)throw new IllegalArgumentException("Conflicting fragmentation history for one source");
            var fractions=d.grainDebit();for(int i=0;i<4;i++)use.grains[i]+=fractions[i];
            for(var component:d.componentGrainDebit().entrySet()){
                double[] amounts=use.components.computeIfAbsent(component.getKey(),k->new double[4]);for(int i=0;i<4;i++)amounts[i]+=component.getValue()[i];
            }
        }
        for(var use:uses.values())for(int i=0;i<4;i++)if(use.grains[i]>use.source.creditedSolidM3()*productionGrains(use.process).fraction(i)+1e-7)
            throw new IllegalArgumentException("Grain demand exceeds independent fragmented source; no fine/clast top-up");
        for(var use:uses.values()){
            // One geological unit may retain several measured weathering/structure
            // states. Debits use unit IDs, so its stock must use the same grain.
            var stock=new TreeMap<String,Double>();
            for(var component:use.source.components())stock.merge(component.rock().unitId(),component.solidM3(),Double::sum);
            for(var component:stock.entrySet()){
                double[] debit=use.components.getOrDefault(component.getKey(),new double[4]);
                for(int i=0;i<4;i++)if(debit[i]>component.getValue()/use.source.solidM3()*use.source.creditedSolidM3()*productionGrains(use.process).fraction(i)+1e-7)
                    throw new IllegalArgumentException("Clast/endmember demand exceeds its actual source grain stock");
            }
        }
    }
}
