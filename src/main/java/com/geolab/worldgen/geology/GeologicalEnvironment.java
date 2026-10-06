package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.*;
import com.geolab.worldgen.natural.RegionalAlpineEnvironment;
import com.geolab.worldgen.natural.RegionalParentDrainage;
import java.util.*;

/** Geology is executed/audited before host freezing; climate and relief retain inherited parent fields. */
public final class GeologicalEnvironment implements MetreRegionalEnvironment.ContinuousFields {
    private final RegionalAlpineEnvironment parent;
    private final GeologicalField geology;
    public GeologicalEnvironment(long seed,RegionalParentDrainage drainage){this(seed,drainage,GeologicalField.modeForSeed(seed));}
    public GeologicalEnvironment(long seed,RegionalParentDrainage drainage,GeologicalField.Mode mode){
        parent=new RegionalAlpineEnvironment(seed,drainage);
        geology=new GeologicalField(seed,mode,(x,z)->{var c=parent.at(x,z);return new GeologicalField.ExposureClimate(c.groundAltitudeMetres()-1024,
                c.temperatureAtSeaLevelC()-c.lapseCPerMetre()*c.groundAltitudeMetres(),c.precipitationMetresPerSecond());},parent.fingerprint());
    }
    public String fingerprint(){return GeologicalHistory.digest("geological-alpine-environment-v1",parent.fingerprint(),geology.fingerprint());}
    @Override public MetreRegionalEnvironment.Control climateAt(double x,double z){return parent.at(x,z);}
    @Override public Optional<GeologicalField> geology(){return Optional.of(geology);}
    @Override public MetreRegionalEnvironment.Control at(double x,double z) {
        var c=parent.at(x,z);double y=c.groundAltitudeMetres()-1024;geology.requireExposure(x,y,z);
        var m=geology.sample(x,y,z);var p=m.properties();
        return new MetreRegionalEnvironment.Control(c.groundAltitudeMetres(),p.resistance(),p.jointDensity(),
                geology.history(x,z).parent().strikeRadians(),Math.min(1,p.conductivityMPerS()/1e-7),0,c.ancientIce(),
                c.temperatureAtSeaLevelC(),c.lapseCPerMetre(),c.precipitationMetresPerSecond(),c.snowSupply(),c.windAxis());
    }
    public MetreRegionalEnvironment freeze(long seed,StagedMetrePatch.Bounds bounds,String identity) {
        if(seed!=geology.seed())throw new IllegalArgumentException("Foreign geological seed");
        var grid=new MetreRegionalEnvironment.Grid(Math.subtractExact(bounds.minX(),16),Math.subtractExact(bounds.minZ(),16),
                (bounds.width()+31)/16+2,(bounds.depth()+31)/16+2,16);
        var controls=new ArrayList<MetreRegionalEnvironment.Control>();
        for(int z=0;z<grid.depth();z++)for(int x=0;x<grid.width();x++)controls.add(at(grid.minX()+x*16,grid.minZ()+z*16));
        return MetreRegionalEnvironment.freezeContinuous(seed,identity,fingerprint(),MetreRegionalEnvironment.Reference.scientific(),grid,controls,4096,this);
    }
}
