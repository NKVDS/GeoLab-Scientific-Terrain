package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.MetreErosionInventory;
import java.util.*;

/** Finite planning allocator. Production is independent of recipient demand.
 * One m3 per grain/unit is conservatively reserved for aggregate debit rounding.
 * Rare clasts below the available voxel credit cannot be enlarged. */
public final class SedimentAllocation {
    public record Choice(int grain,GeologicalMaterial clast) {}
    private final SourcedRockInventory source;
    private final double[] remaining;
    private final TreeMap<String,Double> clasts;
    public SedimentAllocation(MetreErosionInventory.Source measured,SedimentMaterial.Process process){
        source=measured.geologicalParticles().orElseThrow();var production=SedimentMaterial.productionGrains(SedimentMaterial.fragmentationProcess(measured,process));
        remaining=new double[4];for(int i=0;i<4;i++)remaining[i]=Math.max(0,source.creditedSolidM3()*production.fraction(i)-1);
        var grouped=new TreeMap<String,Double>();for(var e:source.components())grouped.merge(e.rock().unitId(),e.solidM3(),Double::sum);
        clasts=new TreeMap<>();grouped.forEach((unit,solid)->clasts.put(unit,Math.max(0,solid/source.solidM3()*source.creditedSolidM3()*production.blocks()-1)));
    }
    private SedimentAllocation(SedimentAllocation original){source=original.source;remaining=original.remaining.clone();clasts=new TreeMap<>(original.clasts);}
    public SedimentAllocation copy(){return new SedimentAllocation(this);}
    public Choice take(double solidM3,double quantile,boolean intactOnly){
        GeologicalMaterial.finite(solidM3,quantile);if(solidM3<=0||quantile<0||quantile>=1)throw new IllegalArgumentException("Invalid finite sediment draw");
        double[] weights=new double[4];double sum=0,clastSum=0;
        for(double available:clasts.values())if(available>=solidM3)clastSum+=available;
        for(int i=0;i<4;i++)if((!intactOnly||i==3)&&remaining[i]>=solidM3&&(i!=3||clastSum>0)){weights[i]=remaining[i];sum+=weights[i];}
        if(sum==0)return null;
        double selected=quantile*sum;int grain=3;
        for(int i=0;i<4;i++)if(weights[i]>0){grain=i;selected-=weights[i];if(selected<0)break;}
        GeologicalMaterial clast=null;
        if(grain==3){
            double target=quantile*clastSum;String chosen=null;
            for(var e:clasts.entrySet())if(e.getValue()>=solidM3){chosen=e.getKey();target-=e.getValue();if(target<0)break;}
            if(chosen==null)throw new IllegalStateException("No eligible source unit for clast");
            clasts.put(chosen,clasts.get(chosen)-solidM3);
            String unit=chosen;var variants=source.components().stream().filter(e->e.rock().unitId().equals(unit)).toList();
            double variantTarget=quantile*variants.stream().mapToDouble(SourcedRockInventory.Endmember::solidM3).sum();
            for(var v:variants){clast=v.rock();variantTarget-=v.solidM3();if(variantTarget<0)break;}
        }
        remaining[grain]-=solidM3;return new Choice(grain,clast);
    }
}
