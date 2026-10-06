package com.geolab.worldgen.geology;

import static com.geolab.worldgen.geology.GeologicalHistory.*;
import static com.geolab.worldgen.geology.GeologicalMaterial.*;
import com.geolab.worldgen.geology.GeologicalMaterial.Properties;
import java.util.*;

/** Explicit burial/temperature/strain episode. Isochoric/isochemical proxy, no mineral reaction solver. */
public record RegionalMetamorphism(String id,int order,Box affected,double temperatureC,double pressureGPa,
        double inheritedBurialMetres,double seconds,double deviatoricStrain,Structure foliation,Set<String> sources) {
    public RegionalMetamorphism {text(id);Objects.requireNonNull(affected);Objects.requireNonNull(foliation);
        sources=Collections.unmodifiableSet(new TreeSet<>(sources));finite(temperatureC,pressureGPa,inheritedBurialMetres,seconds,deviatoricStrain);
        if(order<0||temperatureC<0||pressureGPa<0||inheritedBurialMetres<0||seconds<=0||deviatoricStrain<0||sources.isEmpty())throw new IllegalArgumentException("Invalid inherited metamorphic episode");}
    public GeologicalMaterial apply(GeologicalMaterial original,Point epochPoint) {
        if(!affected.contains(epochPoint)||!sources.contains(original.origin()))return original;
        if(temperatureC<350||pressureGPa<.1||seconds<3.15576e12)return original;
        boolean directional=deviatoricStrain>=.15;
        Lithology type=switch(original.lithology()){
            case MUDSTONE,HORNFELS_PROXY->directional?Lithology.SCHIST_PROXY:Lithology.HORNFELS_PROXY;
            case SANDSTONE,QUARTZITE_PROXY->Lithology.QUARTZITE_PROXY;
            case CARBONATE_ROCK,MARBLE_PROXY->Lithology.MARBLE_PROXY;
            case GRANITIC_INTRUSIVE,GNEISS_PROXY->directional?Lithology.GNEISS_PROXY:original.lithology();
            default->original.lithology();
        };
        boolean foliated=directional&&(type==Lithology.SCHIST_PROXY||type==Lithology.GNEISS_PROXY);
        var n=foliated?new Structure(foliation.normalX(),foliation.normalY(),foliation.normalZ(),true,original.structure().connectedApertureMetres(),id+"/strain-and-foliation"):
                new Structure(original.structure().normalX(),original.structure().normalY(),original.structure().normalZ(),false,original.structure().connectedApertureMetres(),id+"/nonfoliated-recrystallization-proxy");
        var p=original.properties();
        return new GeologicalMaterial(original.unitId()+"/meta/"+id,type,original.origin(),
                new Properties(p.grainDensityKgM3(),p.porosity(),p.conductivityMPerS(),Math.min(1,p.resistance()+.1),p.jointDensity(),"isochoric-regional-metamorphic-teaching-v1"),
                n,original.alteration()+"/overprinted-by="+id+"/no-visible-primary-contact-claim");
    }
    public String fingerprint(){return GeologicalHistory.digest("regional-metamorphism-v1",toString());}
}
