package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.*;
import com.geolab.worldgen.natural.RegionalAlpineEnvironment;
import com.geolab.worldgen.natural.RegionalParentDrainage;
import java.util.*;

/** Geology is executed/audited before host freezing; climate and relief retain inherited parent fields. */
public final class GeologicalEnvironment implements MetreRegionalEnvironment.ContinuousFields {
    private final RegionalAlpineEnvironment parent;
    private final GeologicalField geology;
    private record ControlMemo(long x,long z,MetreRegionalEnvironment.Control control) {}
    // Exposure weather alternates integer and half-metre queries; one slot
    // evicts the parent needed immediately by the following climate query.
    private static final class ParentMemo {
        private final ControlMemo[] entries=new ControlMemo[4];
        private int next;
        MetreRegionalEnvironment.Control find(long x,long z){
            for(var entry:entries)if(entry!=null&&entry.x()==x&&entry.z()==z)return entry.control();
            return null;
        }
        void put(long x,long z,MetreRegionalEnvironment.Control control){
            entries[next]=new ControlMemo(x,z,control);next=(next+1)&3;
        }
    }
    private final ThreadLocal<ParentMemo> parentMemo=ThreadLocal.withInitial(ParentMemo::new);
    private final ThreadLocal<ControlMemo> materialMemo=new ThreadLocal<>();
    public GeologicalEnvironment(long seed,RegionalParentDrainage drainage){this(seed,drainage,GeologicalField.modeForSeed(seed));}
    public GeologicalEnvironment(long seed,RegionalParentDrainage drainage,GeologicalField.Mode mode){
        this(seed,drainage,mode,drainage!=null&&drainage.remediation());
    }
    public GeologicalEnvironment(long seed,RegionalParentDrainage drainage,boolean remediation){
        this(seed,drainage,GeologicalField.modeForSeed(seed),remediation);
    }
    private GeologicalEnvironment(long seed,RegionalParentDrainage drainage,GeologicalField.Mode mode,boolean remediation){
        parent=new RegionalAlpineEnvironment(seed,drainage,remediation);
        geology=new GeologicalField(seed,mode,(x,z)->PlanningIntegerFieldMemo.exposureClimate(this,x,z),parent.fingerprint());
    }
    public String fingerprint(){return GeologicalHistory.digest("geological-alpine-environment-v1",parent.fingerprint(),geology.fingerprint());}
    /** Same-JAR diagnostic until complete cold-region controls establish a benefit. */
    public static boolean numericControlsEnabled(){
        return Boolean.parseBoolean(System.getProperty("geolab.planningGeologicalNumericControls","false"));
    }
    private MetreRegionalEnvironment.Control parentAt(double x,double z){
        com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
        long bx=Double.doubleToRawLongBits(x),bz=Double.doubleToRawLongBits(z);var memo=parentMemo.get();
        var cached=memo.find(bx,bz);if(cached!=null)return cached;
        var c=parent.at(x,z);memo.put(bx,bz,c);return c;
    }
    @Override public MetreRegionalEnvironment.Control climateAt(double x,double z){return parentAt(x,z);}
    @Override public double groundAltitude(double x,double z){return parent.groundAltitude(x,z);}
    /** Original immutable weathering input, also used outside planning scopes. */
    public GeologicalField.ExposureClimate exposureClimateUncached(double x,double z){
        var c=parentAt(x,z);
        return new GeologicalField.ExposureClimate(c.groundAltitudeMetres()-1024,
                c.temperatureAtSeaLevelC()-c.lapseCPerMetre()*c.groundAltitudeMetres(),c.precipitationMetresPerSecond());
    }
    @Override public Optional<GeologicalField> geology(){return Optional.of(geology);}
    @Override public MetreRegionalEnvironment.Control at(double x,double z) {
        long bx=Double.doubleToRawLongBits(x),bz=Double.doubleToRawLongBits(z);var memo=materialMemo.get();
        if(memo!=null&&memo.x()==bx&&memo.z()==bz)return memo.control();
        var c=parentAt(x,z);double y=c.groundAltitudeMetres()-1024;
        var p=numericControlsEnabled()||GeologicalField.propertyProgramEnabled()?geology.exposedProperties(x,y,z):geology.sampleExposed(x,y,z).properties();
        var result=new MetreRegionalEnvironment.Control(c.groundAltitudeMetres(),p.resistance(),p.jointDensity(),
                geology.history(x,z).parent().strikeRadians(),Math.min(1,p.conductivityMPerS()/1e-7),0,c.ancientIce(),
                c.temperatureAtSeaLevelC(),c.lapseCPerMetre(),c.precipitationMetresPerSecond(),c.snowSupply(),c.windAxis());
        materialMemo.set(new ControlMemo(bx,bz,result));return result;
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
