package com.geolab.worldgen.geology;

import java.util.*;

/** Stable absolute geology; bounded province cache is an optimization, never a publishing boundary. */
public final class GeologicalField {
    public static final String RECIPE="regional-geological-materials-experiment-v7";
    public enum Mode { MINIMAL_CROSS_SECTION, SEDIMENTARY_STRUCTURE, METAMORPHIC_STRUCTURE, INTRUSIVE_SYSTEM, ANCIENT_VOLCANIC }
    private record Province(long x,long z) {}
    private final long seed;
    private final String fingerprint;
    private final Mode mode;
    public record ExposureClimate(double exposedGroundY,double meanTemperatureC,double precipitationMPerS) {}
    @FunctionalInterface public interface WeatheringFields {ExposureClimate at(double x,double z);}
    private final WeatheringFields weathering;
    private final Map<Province,GeologicalHistory> histories=new LinkedHashMap<>(16,.75f,true);
    public static Mode modeForSeed(long seed){return switch(Math.floorMod(seed,4)){case 0->Mode.SEDIMENTARY_STRUCTURE;case 1->Mode.METAMORPHIC_STRUCTURE;case 2->Mode.ANCIENT_VOLCANIC;default->Mode.INTRUSIVE_SYSTEM;};}
    public GeologicalField(long seed){this(seed,modeForSeed(seed));}
    public GeologicalField(long seed,Mode mode){this(seed,mode,null,"");}
    public GeologicalField(long seed,Mode mode,WeatheringFields weathering,String weatheringFingerprint){
        this.seed=seed;this.mode=Objects.requireNonNull(mode);this.weathering=weathering;
        String base=GeologicalHistory.digest(RECIPE,GeologicalHistory.VERSION,Long.toString(seed),mode.name());
        if(weathering!=null)GeologicalMaterial.text(weatheringFingerprint);
        fingerprint=weathering==null?base:GeologicalHistory.digest(base,SurfaceWeathering.VERSION,weatheringFingerprint);
    }
    public long seed(){return seed;} public String fingerprint(){return fingerprint;}
    public static boolean propertyProgramEnabled(){
        return Boolean.parseBoolean(System.getProperty("geolab.planningGeologicalPropertyProgram","false"));
    }
    public GeologicalHistory history(double x,double z) {
        if(!Double.isFinite(x)||!Double.isFinite(z)||Math.abs(x)>30_000_000||Math.abs(z)>30_000_000)
            throw new IllegalArgumentException("Outside declared geological parent extent");
        var key=new Province((long)Math.floor(x/4096),(long)Math.floor(z/4096));
        synchronized(histories){var h=histories.get(key);if(h!=null)return h;
            h=switch(mode){case MINIMAL_CROSS_SECTION->GeologicalHistory.crossSection(seed,key.x,key.z);
                case SEDIMENTARY_STRUCTURE->GeologicalHistory.structured(seed,key.x,key.z,false,false);
                case INTRUSIVE_SYSTEM->GeologicalHistory.intrusiveSystem(seed,key.x,key.z);
                case ANCIENT_VOLCANIC->GeologicalHistory.ancientVolcanic(seed,key.x,key.z);
                case METAMORPHIC_STRUCTURE->GeologicalHistory.structured(seed,key.x,key.z,true);};histories.put(key,h);
            if(histories.size()>128)histories.remove(histories.keySet().iterator().next());return h;}
    }
    /** Rock state before the explicitly late exposure-year weathering. */
    public GeologicalMaterial sampleBeforeExposure(double x,double y,double z){return history(x,z).sample(x,y,z);}
    public List<GeologicalHistory.RockInterval> columnBeforeExposure(int x,int z,int minY,int topY){return history(x+.5,z+.5).column(x,z,minY,topY);}
    public GeologicalMaterial sample(double x,double y,double z){return weather(history(x,z).sample(x,y,z),x,y,z);}
    /** Validate and sample the same immutable history once, before late weathering. */
    public GeologicalMaterial sampleExposed(double x,double y,double z){
        var h=history(x,z);requireExposureEnvelope(h,x,y,z);
        return weather(h.sample(x,y,z),x,y,z);
    }
    /** Exact scalar projection; history, exposure and weather receipts retain their guards. */
    public GeologicalMaterial.Properties exposedProperties(double x,double y,double z){
        var h=history(x,z);requireExposureEnvelope(h,x,y,z);
        if(propertyProgramEnabled())return weatherProperties(h.projectedProperties(x,y,z),x,y,z);
        var rock=h.sample(x,y,z);var receipt=weatheringAt(rock,x,y,z);
        return receipt==null?rock.properties():SurfaceWeathering.properties(rock,receipt);
    }
    /** No exposure-envelope assertion: the exact counterpart of sample(), including burial. */
    public GeologicalMaterial.Properties properties(double x,double y,double z){
        return weatherProperties(history(x,z).projectedProperties(x,y,z),x,y,z);
    }
    public GeologicalMaterial.Properties propertiesBeforeExposure(double x,double y,double z){
        return history(x,z).projectedProperties(x,y,z).properties();
    }
    private GeologicalMaterial.Properties weatherProperties(GeologicalHistory.PropertySample sample,double x,double y,double z){
        var receipt=weatheringAt(sample,x,y,z);
        return receipt==null?sample.properties():SurfaceWeathering.properties(sample.properties(),receipt);
    }
    private GeologicalMaterial weather(GeologicalMaterial rock,double x,double y,double z){
        var receipt=weatheringAt(rock,x,y,z);
        return receipt==null?rock:SurfaceWeathering.apply(rock,receipt);
    }
    private SurfaceWeathering.Receipt weatheringAt(GeologicalMaterial rock,double x,double y,double z){
        if(weathering==null)return null;var climate=weathering.at(x,z);int top=(int)Math.floor(climate.exposedGroundY());
        if(y<top||y>=top+1d)return null;
        return SurfaceWeathering.observe(climate.meanTemperatureC(),climate.precipitationMPerS(),rock);
    }
    private SurfaceWeathering.Receipt weatheringAt(GeologicalHistory.PropertySample sample,double x,double y,double z){
        if(weathering==null)return null;var climate=weathering.at(x,z);int top=(int)Math.floor(climate.exposedGroundY());
        if(y<top||y>=top+1d)return null;
        return SurfaceWeathering.observe(climate.meanTemperatureC(),climate.precipitationMPerS(),
                sample.properties(),sample.connectedApertureMetres());
    }
    /** Read-only projection; it carries no material, geometry or approval authority. */
    public double conductivityMPerS(double x,double y,double z){
        if(propertyProgramEnabled()) {
            var sample=history(x,z).projectedProperties(x,y,z);var receipt=weatheringAt(sample,x,y,z);
            return receipt==null?sample.properties().conductivityMPerS():SurfaceWeathering.conductivityMPerS(sample.properties(),receipt);
        }
        var rock=history(x,z).sample(x,y,z);var receipt=weatheringAt(rock,x,y,z);
        return receipt==null?rock.properties().conductivityMPerS():SurfaceWeathering.conductivityMPerS(rock,receipt);
    }
    public List<GeologicalHistory.RockInterval> column(int x,int z,int minY,int topY){
        var original=history(x+.5,z+.5).column(x,z,minY,topY);if(weathering==null)return original;
        int weatherTop=(int)Math.floor(weathering.at(x+.5,z+.5).exposedGroundY());if(weatherTop<minY||weatherTop>topY)return original;
        var result=new ArrayList<GeologicalHistory.RockInterval>();for(var span:original){
            if(weatherTop<span.minY()||weatherTop>span.maxY()){result.add(span);continue;}
            if(span.minY()<weatherTop)result.add(new GeologicalHistory.RockInterval(span.minY(),weatherTop-1,span.material()));
            result.add(new GeologicalHistory.RockInterval(weatherTop,weatherTop,weather(span.material(),x+.5,weatherTop+.5,z+.5)));
            if(weatherTop<span.maxY())result.add(new GeologicalHistory.RockInterval(weatherTop+1,span.maxY(),span.material()));
        }return List.copyOf(result);
    }
    /** Present exposed/buried snapshot is a clip of the same executed ancient history. */
    public void requireExposure(double x,double surfaceY,double z) {
        var h=history(x,z);requireExposureEnvelope(h,x,surfaceY,z);
        h.sample(x,surfaceY,z);
    }
    private static void requireExposureEnvelope(GeologicalHistory h,double x,double surfaceY,double z){
        double former=propertyProgramEnabled()?h.frame().projectedPresentY(x,h.paleoSurfaceY(),z,0):h.presentPaleoSurfaceY(x,z);
        if(surfaceY>=former)throw new IllegalArgumentException("Present ground exceeds inherited denudation envelope");
    }
    public record ExposureReceipt(String historyFingerprint,double formerSurfaceY,int presentSolidTopY,
            Map<String,Double> inheritedExportKg,String receiver) {
        public ExposureReceipt { inheritedExportKg=Map.copyOf(inheritedExportKg); }
    }
    /** Explicit metre-voxel denudation account inherited from the parent. It is outside
     * current transport stock; fractional top remainder is not credited as an extra block. */
    public ExposureReceipt exposure(int x,int z,int presentTopY) {
        var h=history(x+.5,z+.5);requireExposure(x+.5,presentTopY+.5,z+.5);
        double former=h.presentPaleoSurfaceY(x+.5,z+.5);
        var exports=new TreeMap<String,Double>();int first=Math.addExact(presentTopY,1),last=(int)Math.ceil(former-.5)-1;
        if(first<=last)for(var span:h.column(x,z,first,last)){
            var p=span.material().properties();double mass=(long)(span.maxY()-span.minY()+1)*(1-p.porosity())*p.grainDensityKgM3();
            exports.merge(span.material().unitId(),mass,Double::sum);
        }
        return new ExposureReceipt(h.fingerprint(),former,presentTopY,exports,"inherited-pre-local-epoch-export/not-spendable-sediment");
    }
    public String geometryRelation(){return "geolab:approved-geology/"+fingerprint;}
    public int cachedProvinces(){synchronized(histories){return histories.size();}}
}
