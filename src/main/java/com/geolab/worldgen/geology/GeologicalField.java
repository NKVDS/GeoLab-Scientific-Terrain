package com.geolab.worldgen.geology;

import java.util.*;

/** Stable absolute geology; bounded province cache is an optimization, never a publishing boundary. */
public final class GeologicalField {
    public static final String RECIPE="regional-geological-materials-experiment-v4";
    public enum Mode { MINIMAL_CROSS_SECTION, SEDIMENTARY_STRUCTURE, METAMORPHIC_STRUCTURE, INTRUSIVE_SYSTEM, ANCIENT_VOLCANIC }
    private record Province(long x,long z) {}
    private final long seed;
    private final String fingerprint;
    private final Mode mode;
    private final Map<Province,GeologicalHistory> histories=new LinkedHashMap<>(16,.75f,true);
    public GeologicalField(long seed){this(seed,switch(Math.floorMod(seed,4)){case 0->Mode.SEDIMENTARY_STRUCTURE;case 1->Mode.METAMORPHIC_STRUCTURE;case 2->Mode.ANCIENT_VOLCANIC;default->Mode.INTRUSIVE_SYSTEM;});}
    public GeologicalField(long seed,Mode mode){this.seed=seed;this.mode=Objects.requireNonNull(mode);fingerprint=GeologicalHistory.digest(RECIPE,GeologicalHistory.VERSION,Long.toString(seed),mode.name());}
    public long seed(){return seed;} public String fingerprint(){return fingerprint;}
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
    public GeologicalMaterial sample(double x,double y,double z){return history(x,z).sample(x,y,z);}
    public List<GeologicalHistory.RockInterval> column(int x,int z,int minY,int topY){return history(x+.5,z+.5).column(x,z,minY,topY);}
    /** Present exposed/buried snapshot is a clip of the same executed ancient history. */
    public void requireExposure(double x,double surfaceY,double z) {
        var h=history(x,z);if(surfaceY>=h.presentPaleoSurfaceY(x,z))throw new IllegalArgumentException("Present ground exceeds inherited denudation envelope");
        h.sample(x,surfaceY,z);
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
