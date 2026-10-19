package com.geolab.worldgen.metre;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.List;

/** Common native-metre datum and continuous, explicitly supplied regional
 * fields. A control grid samples fields, not landform occupancy or quotas.
 * Bilinear relief/material/climate interpolation is a declared static proxy;
 * no tectonic evolution, automatic water supply or global province discovery. */
public final class MetreRegionalEnvironment {
    public record Band(double minimumAltitude,double maximumAltitude) {
        public Band {finite(minimumAltitude,maximumAltitude);if(minimumAltitude>maximumAltitude)throw new IllegalArgumentException("Reversed elevation search band");}
        public boolean contains(double altitude){return altitude>=minimumAltitude&&altitude<=maximumAltitude;}
    }
    public record Reference(TallWorldSpec world,double seaLevelY,double metresPerBlock,
                            Band valleySearch,Band ridgeSearch,Band focalPeakSearch) {
        public Reference {
            java.util.Objects.requireNonNull(world);java.util.Objects.requireNonNull(valleySearch);
            java.util.Objects.requireNonNull(ridgeSearch);java.util.Objects.requireNonNull(focalPeakSearch);
            finite(seaLevelY,metresPerBlock);
            if(seaLevelY!=-1024||metresPerBlock!=1)throw new IllegalArgumentException("Native V4 common datum requires sea Y=-1024 and one model metre per block");
            if(!world.equals(TallWorldSpec.scientificBareRock()))throw new IllegalArgumentException("Common V4 environment requires the canonical 8192 scientific recipe");
        }
        public static Reference scientific(){return new Reference(TallWorldSpec.scientificBareRock(),-1024,1,new Band(600,1500),new Band(1800,3000),new Band(3000,3600));}
        public double altitude(double y){return (y-seaLevelY)*metresPerBlock;}
        public double worldY(double altitude){finite(altitude);return seaLevelY+altitude/metresPerBlock;}
    }
    public record Grid(int minX,int minZ,int width,int depth,int stepMetres) {
        public Grid {
            if(width<2||depth<2||stepMetres<1||(long)width*depth>65536
                    ||(long)minX+(width-1L)*stepMetres>=Integer.MAX_VALUE
                    ||(long)minZ+(depth-1L)*stepMetres>=Integer.MAX_VALUE)
                throw new IllegalArgumentException("Invalid bounded common-field control grid");
        }
        public int maxX(){return Math.toIntExact(minX+(width-1L)*stepMetres);}
        public int maxZ(){return Math.toIntExact(minZ+(depth-1L)*stepMetres);}
    }
    /** Ground altitude is already a regional host, before local erosion.
     * Ancient ice is independent of current temperature and snow supply.
     * Precipitation is a climate parameter, not credited catchment discharge. */
    public record Control(double groundAltitudeMetres,double rockResistance,double jointDensity,double jointStrike,
                          double permeability,double lateralContrast,double ancientIce,
                          double temperatureAtSeaLevelC,double lapseCPerMetre,double precipitationMetresPerSecond,
                          double snowSupply,double windAxis) {
        public Control {
            // This per-column constructor must not allocate arrays just to validate scalars.
            if(!Double.isFinite(groundAltitudeMetres)||!Double.isFinite(rockResistance)||!Double.isFinite(jointDensity)
                    ||!Double.isFinite(jointStrike)||!Double.isFinite(permeability)||!Double.isFinite(lateralContrast)
                    ||!Double.isFinite(ancientIce)||!Double.isFinite(temperatureAtSeaLevelC)||!Double.isFinite(lapseCPerMetre)
                    ||!Double.isFinite(precipitationMetresPerSecond)||!Double.isFinite(snowSupply)||!Double.isFinite(windAxis))
                throw new IllegalArgumentException("Nonfinite regional field");
            if(rockResistance<0||rockResistance>1||jointDensity<0||jointDensity>1||permeability<0||permeability>1
                    ||ancientIce<0||ancientIce>1||snowSupply<0||snowSupply>1)
                throw new IllegalArgumentException("Common field ratio outside [0,1]");
            if(Math.abs(lateralContrast)>.4||lapseCPerMetre<0||precipitationMetresPerSecond<0)throw new IllegalArgumentException("Invalid common material/climate proxy");
        }
    }
    public record Sample(double groundY,double rockResistance,double jointDensity,double jointStrike,double permeability,
                         double lateralContrast,double ancientIce,double temperatureC,double precipitationMetresPerSecond,
                         double snowSupply,double windAxis) {}
    private final long seed;
    private final String id,fingerprint;
    private final Reference reference;
    private final Grid grid;
    private final List<Control> controls;
    private final int maximumEvents;
    private final MetreGenerationEvents.Lineage root;
    @FunctionalInterface public interface ContinuousFields {
        Control at(double x,double z);
        default double groundAltitude(double x,double z){return at(x,z).groundAltitudeMetres();}
        /** Climate-only queries may avoid replaying geological material. */
        default Control climateAt(double x,double z){return at(x,z);}
        default java.util.Optional<com.geolab.worldgen.geology.GeologicalField> geology(){return java.util.Optional.empty();}
    }
    private ContinuousFields continuousFields;
    private final com.geolab.worldgen.geology.GeologicalField geology;
    private MetreRegionalEnvironment(long seed,String id,Reference reference,Grid grid,List<Control> controls,int maximumEvents){
        this(seed,id,reference,grid,controls,maximumEvents,null);
    }
    private MetreRegionalEnvironment(long seed,String id,Reference reference,Grid grid,List<Control> controls,int maximumEvents,
            com.geolab.worldgen.geology.GeologicalField geology){
        MetreGenerationEvents.text(id);java.util.Objects.requireNonNull(reference);java.util.Objects.requireNonNull(grid);
        if(controls.size()!=(long)grid.width()*grid.depth()||maximumEvents<8||maximumEvents>4096)throw new IllegalArgumentException("Incomplete common-field controls or event budget");
        this.seed=seed;this.id=id;this.reference=reference;this.grid=grid;this.controls=List.copyOf(controls);this.maximumEvents=maximumEvents;
        for(var c:controls)requireNatural(reference.worldY(c.groundAltitudeMetres()));
        this.geology=geology;
        String legacy=MetreGenerationEvents.digest("native-regional-environment-v2",Long.toString(seed),id,reference.toString(),grid.toString(),this.controls.toString(),Integer.toString(maximumEvents));
        fingerprint=geology==null?legacy:MetreGenerationEvents.digest("native-geological-environment-v1",legacy,geology.fingerprint());
        root=MetreGenerationEvents.root(this);
    }
    public static MetreRegionalEnvironment freeze(long seed,String id,Reference reference,Grid grid,List<Control> controls,int maximumEvents){return new MetreRegionalEnvironment(seed,id,reference,grid,controls,maximumEvents);}
    /** Opt-in versioned analytic fields. The immutable source must match every
     * frozen control; old grid interpolation remains unchanged. */
    public static MetreRegionalEnvironment freezeContinuous(long seed,String id,String fieldFingerprint,
            Reference reference,Grid grid,List<Control> controls,int maximumEvents,ContinuousFields fields){
        java.util.Objects.requireNonNull(fields);MetreGenerationEvents.text(fieldFingerprint);
        for(int z=0;z<grid.depth();z++)for(int x=0;x<grid.width();x++)
            if(!controls.get(z*grid.width()+x).equals(fields.at(grid.minX()+x*grid.stepMetres(),grid.minZ()+z*grid.stepMetres())))
                throw new IllegalArgumentException("Continuous fields differ from frozen controls");
        var common=new MetreRegionalEnvironment(seed,id+"/continuous/"+fieldFingerprint,reference,grid,controls,maximumEvents,fields.geology().orElse(null));
        common.continuousFields=fields;return common;
    }
    public long seed(){return seed;}public String id(){return id;}public String fingerprint(){return fingerprint;}
    public Reference reference(){return reference;}public Grid grid(){return grid;}public int maximumEvents(){return maximumEvents;}
    public MetreGenerationEvents.Lineage lineage(){return root;}
    public java.util.Optional<com.geolab.worldgen.geology.GeologicalField> geology(){return java.util.Optional.ofNullable(geology);}
    public record ElevationSummary(double minimumHostY,double maximumHostY,double seaLevelY) {}
    public ElevationSummary elevations(){return new ElevationSummary(controls.stream().mapToDouble(c->reference.worldY(c.groundAltitudeMetres())).min().orElseThrow(),
            controls.stream().mapToDouble(c->reference.worldY(c.groundAltitudeMetres())).max().orElseThrow(),reference.seaLevelY());}
    public String ancientIceEvidence(){return root.nodes().stream().filter(n->n.stage()==MetreGenerationEvents.Stage.ANCIENT_ICE).findFirst().orElseThrow().id();}
    /** Envelope limits differ from search bands; lowland valleys remain legal. */
    public MetreValleyNetwork.Settings valleySettings(){return new MetreValleyNetwork.Settings(reference.world().naturalMinY(),reference.world().naturalMaxY(),.10,100,512,500000);}
    public Sample sample(double x,double z){
        com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
        finite(x,z);if(x<grid.minX()||x>grid.maxX()||z<grid.minZ()||z>grid.maxZ())throw new IllegalArgumentException("Outside complete common regional support; no extrapolation");
        return PlanningIntegerFieldMemo.sample(this,x,z);
    }
    boolean supportsIntegerPlanningMemo(){
        return continuousFields==null||continuousFields instanceof com.geolab.worldgen.geology.GeologicalEnvironment
                ||continuousFields instanceof com.geolab.worldgen.natural.RegionalAlpineEnvironment;
    }
    boolean supportsExposedPermeabilityMemo(){
        return continuousFields instanceof com.geolab.worldgen.geology.GeologicalEnvironment;
    }
    Sample sampleUncached(double x,double z){
        if(continuousFields!=null){var c=java.util.Objects.requireNonNull(continuousFields.at(x,z));double y=reference.worldY(c.groundAltitudeMetres());requireNatural(y);
            if(continuousFields instanceof com.geolab.worldgen.geology.GeologicalEnvironment)PlanningIntegerFieldMemo.rememberControl(this,x,z,c);
            return new Sample(y,c.rockResistance(),c.jointDensity(),c.jointStrike(),c.permeability(),c.lateralContrast(),c.ancientIce(),
                    c.temperatureAtSeaLevelC()-c.lapseCPerMetre()*c.groundAltitudeMetres(),c.precipitationMetresPerSecond(),c.snowSupply(),c.windAxis());}
        double u=(x-grid.minX())/grid.stepMetres(),v=(z-grid.minZ())/grid.stepMetres();
        int ix=Math.min((int)Math.floor(u),grid.width()-2),iz=Math.min((int)Math.floor(v),grid.depth()-2);double tx=u-ix,tz=v-iz;
        Control[] c={controls.get(iz*grid.width()+ix),controls.get(iz*grid.width()+ix+1),controls.get((iz+1)*grid.width()+ix),controls.get((iz+1)*grid.width()+ix+1)};
        double[] w={(1-tx)*(1-tz),tx*(1-tz),(1-tx)*tz,tx*tz};
        double altitude=sum(c,w,Control::groundAltitudeMetres),temperature=sum(c,w,Control::temperatureAtSeaLevelC)-sum(c,w,Control::lapseCPerMetre)*altitude;
        return new Sample(reference.worldY(altitude),sum(c,w,Control::rockResistance),sum(c,w,Control::jointDensity),angle(c,w,Control::jointStrike),
                sum(c,w,Control::permeability),sum(c,w,Control::lateralContrast),sum(c,w,Control::ancientIce),temperature,
                sum(c,w,Control::precipitationMetresPerSecond),sum(c,w,Control::snowSupply),angle(c,w,Control::windAxis));
    }
    public double height(double x,double z){
        com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
        finite(x,z);if(x<grid.minX()||x>grid.maxX()||z<grid.minZ()||z>grid.maxZ())throw new IllegalArgumentException("Outside complete common regional support; no extrapolation");
        return PlanningIntegerFieldMemo.height(this,x,z);
    }
    double projectedHeightUncached(double x,double z){
        if(continuousFields instanceof com.geolab.worldgen.geology.GeologicalEnvironment
                ||continuousFields instanceof com.geolab.worldgen.natural.RegionalAlpineEnvironment){
            double y=reference.worldY(continuousFields.groundAltitude(x,z));requireNatural(y);return y;
        }
        return sampleUncached(x,z).groundY();
    }
    /** Re-read exposed rock after a local cut, keeping inherited relief separate. */
    public Sample sampleAtHeight(double x,double y,double z){return sampleAtHeight(x,y,z,false);}
    public Sample sampleBeforeExposureAtHeight(double x,double y,double z){return sampleAtHeight(x,y,z,true);}
    /** Known immutable geology only; preserve the original inherited/support checks. */
    public double permeabilityAtHeight(double x,double y,double z){
        if(!(continuousFields instanceof com.geolab.worldgen.geology.GeologicalEnvironment))
            return sampleAtHeight(x,y,z).permeability();
        sample(x,z);
        return Math.min(1,geology.conductivityMPerS(x+.5,Math.floor(y)+.5,z+.5)/1e-7);
    }
    private Sample sampleAtHeight(double x,double y,double z,boolean beforeExposure){
        var inherited=sample(x,z);if(geology==null)return inherited;
        var p=com.geolab.worldgen.geology.GeologicalField.propertyProgramEnabled()?
                beforeExposure?geology.propertiesBeforeExposure(x+.5,Math.floor(y)+.5,z+.5):geology.properties(x+.5,Math.floor(y)+.5,z+.5):
                (beforeExposure?geology.sampleBeforeExposure(x+.5,Math.floor(y)+.5,z+.5):geology.sample(x+.5,Math.floor(y)+.5,z+.5)).properties();
        double lapse=continuousFields==null?.006:
                continuousFields instanceof com.geolab.worldgen.geology.GeologicalEnvironment?PlanningIntegerFieldMemo.climate(this,x,z).lapse():continuousFields.at(x,z).lapseCPerMetre();
        return new Sample(y,p.resistance(),p.jointDensity(),inherited.jointStrike(),Math.min(1,p.conductivityMPerS()/1e-7),0,inherited.ancientIce(),
                inherited.temperatureC()+lapse*(inherited.groundY()-y),inherited.precipitationMetresPerSecond(),inherited.snowSupply(),inherited.windAxis());
    }
    public record Climate(double temperatureC,double precipitationMetresPerSecond,double snowSupply) {}
    Control climateControlUncached(double x,double z){return continuousFields.climateAt(x,z);}
    public Climate climateAtHeight(double x,double y,double z){
        finite(x,y,z);
        if(x<grid.minX()||z<grid.minZ()||x>grid.maxX()||z>grid.maxZ())throw new IllegalArgumentException("Outside frozen climate support");
        if(continuousFields!=null){var c=PlanningIntegerFieldMemo.climate(this,x,z);
            return new Climate(c.seaTemperature()-c.lapse()*reference.altitude(y),c.precipitation(),c.snow());}
        var s=sample(x,z);return new Climate(s.temperatureC()+.006*(s.groundY()-y),s.precipitationMetresPerSecond(),s.snowSupply());
    }
    public MetreCatchmentCompiler.Conditions conditions(double x,double z){var s=sample(x,z);return new MetreCatchmentCompiler.Conditions(s.rockResistance(),s.ancientIce(),s.lateralContrast());}
    public MetreCatchmentDiscovery.Host topographicHost(){return (x,z)->MetreCatchmentDiscovery.Sample.dry(height(x,z),0);}
    public record ElevationPoint(int x,int z,double groundY) {}
    public record SearchSurvey(List<ElevationPoint> eligible,long surveyedColumns,double minimumY,double maximumY,String environmentFingerprint){
        public SearchSurvey {eligible=List.copyOf(eligible);}
    }
    /** Survey actual host columns in a search band. Eligibility alone is not
     * a peak, valley, ice, water, quota or placement decision. */
    public SearchSurvey survey(Band band,StagedMetrePatch.Bounds bounds,int maximumColumns){
        java.util.Objects.requireNonNull(band);requireSupport(bounds);long n=(long)bounds.width()*bounds.depth();
        if(n>maximumColumns||maximumColumns<1)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: complete regional elevation survey");
        var eligible=new java.util.ArrayList<ElevationPoint>();double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
        for(int z=0;z<bounds.depth();z++)for(int x=0;x<bounds.width();x++){int ax=bounds.minX()+x,az=bounds.minZ()+z;double y=height(ax,az);min=Math.min(min,y);max=Math.max(max,y);if(band.contains(reference.altitude(y)))eligible.add(new ElevationPoint(ax,az,y));}
        return new SearchSurvey(eligible,n,min,max,fingerprint);
    }
    public void requireSupport(StagedMetrePatch.Bounds b){if(b.minX()<grid.minX()||b.minZ()<grid.minZ()||(long)b.minX()+b.width()-1>grid.maxX()||(long)b.minZ()+b.depth()-1>grid.maxZ())throw new IllegalArgumentException("Incomplete common environment support");}
    public void requireNatural(double y){finite(y);if(y<reference.world().naturalMinY()||y>reference.world().naturalMaxY())throw new IllegalArgumentException("Regional natural envelope exceeded; reject rather than clip: "+y);}
    /** One actual frozen host; all future operators can start from this witness. */
    public StagedMetrePatch hostPatch(StagedMetrePatch.Bounds bounds,int maximumColumns){
        requireSupport(bounds);var patch=StagedMetrePatch.sampleFinalDry((x,z)->{double y=height(x,z);return new StagedMetrePatch.DryColumn(y,y);},fingerprint,bounds,maximumColumns);
        return adopt(patch,lineage(),MetreGenerationEvents.Stage.HOST,patch.witness().patchFingerprint(),true);
    }
    /** Guarded entry for independently closed canonical processes. The caller
     * supplies closure evidence, not permission to splice a local rectangle. */
    public StagedMetrePatch stageContinuousProcess(StagedMetrePatch.FinalDrySource source,String processFingerprint,
            StagedMetrePatch.Bounds bounds,int maximumColumns,MetreGenerationEvents.Stage stage){
        if(continuousFields==null)throw new IllegalArgumentException("Continuous process entry requires the opt-in analytic host");
        MetreGenerationEvents.text(processFingerprint);requireSupport(bounds);
        var dry=StagedMetrePatch.sampleFinalDry(source,processFingerprint,bounds,maximumColumns);
        return adopt(dry,lineage(),stage,processFingerprint,true);
    }
    StagedMetrePatch adopt(StagedMetrePatch patch,MetreGenerationEvents.Lineage parents,MetreGenerationEvents.Stage stage,String evidence,boolean checkHost){
        requireSupport(patch.bounds());if(!fingerprint.equals(parents.environment().fingerprint()))throw new IllegalArgumentException("Foreign common environment");
        requireNatural(patch.witness().minSurface());requireNatural(patch.witness().maxSurface());
        if(checkHost){var b=patch.bounds();for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++)if(Double.compare(patch.stagedHostHeight(b.minX()+x,b.minZ()+z),height(b.minX()+x,b.minZ()+z))!=0)throw new IllegalArgumentException("Frozen host is unrelated to common regional field");}
        return patch.withLineage(MetreGenerationEvents.append(parents,stage,evidence));
    }
    /** One-metre samples along an explicitly adjacent region edge; scalar
     * roundoff and wrapped angular roundoff are tolerated, not real seams. No
     * assertion of drainage closure or permission to fill terrain at a seam. */
    public void requireSharedEdge(MetreRegionalEnvironment other,int maximumSamples){
        if(!reference.equals(other.reference)||seed!=other.seed)throw new IllegalArgumentException("Shared regions disagree on datum/seed");
        boolean vertical=grid.maxX()==other.grid.minX()||other.grid.maxX()==grid.minX();
        boolean horizontal=grid.maxZ()==other.grid.minZ()||other.grid.maxZ()==grid.minZ();
        if(vertical==horizontal)throw new IllegalArgumentException("Require one shared region edge");
        int lo=vertical?Math.max(grid.minZ(),other.grid.minZ()):Math.max(grid.minX(),other.grid.minX());
        int hi=vertical?Math.min(grid.maxZ(),other.grid.maxZ()):Math.min(grid.maxX(),other.grid.maxX());
        if(hi<=lo)throw new IllegalArgumentException("Regions do not share an edge span");
        if((long)hi-lo+1>maximumSamples)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: complete common seam survey");
        int edge=vertical?Math.min(grid.maxX(),other.grid.maxX()):Math.min(grid.maxZ(),other.grid.maxZ());
        for(long p=lo;p<=hi;p++){double x=vertical?edge:p,z=vertical?p:edge;if(!sameSeamSample(sample(x,z),other.sample(x,z)))throw new IllegalArgumentException("Regional height/material/history/climate seam mismatch");}
    }
    private static boolean sameSeamSample(Sample a,Sample b){
        return seamScalar(a.groundY(),b.groundY(),1e-9)
                &&seamScalar(a.rockResistance(),b.rockResistance(),1e-12)
                &&seamScalar(a.jointDensity(),b.jointDensity(),1e-12)
                &&seamAngle(a.jointStrike(),b.jointStrike())
                &&seamScalar(a.permeability(),b.permeability(),1e-12)
                &&seamScalar(a.lateralContrast(),b.lateralContrast(),1e-12)
                &&seamScalar(a.ancientIce(),b.ancientIce(),1e-12)
                &&seamScalar(a.temperatureC(),b.temperatureC(),1e-9)
                &&seamScalar(a.precipitationMetresPerSecond(),b.precipitationMetresPerSecond(),1e-18)
                &&seamScalar(a.snowSupply(),b.snowSupply(),1e-12)
                &&seamAngle(a.windAxis(),b.windAxis());
    }
    private static boolean seamScalar(double a,double b,double absoluteTolerance){
        return Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a-b)<=Math.max(absoluteTolerance,1e-12*Math.max(Math.abs(a),Math.abs(b)));
    }
    private static boolean seamAngle(double a,double b){
        return Math.abs(Math.atan2(Math.sin(a-b),Math.cos(a-b)))<=1e-10;
    }
    private static double sum(Control[] c,double[] w,java.util.function.ToDoubleFunction<Control> field){
        double tx=w[1]+w[3],tz=w[2]+w[3];double a=field.applyAsDouble(c[0]),b=field.applyAsDouble(c[2]);
        a+=(field.applyAsDouble(c[1])-a)*tx;b+=(field.applyAsDouble(c[3])-b)*tx;return a+(b-a)*tz;
    }
    private static double angle(Control[] c,double[] w,java.util.function.ToDoubleFunction<Control> field){double x=0,z=0;for(int i=0;i<4;i++){x+=w[i]*Math.cos(field.applyAsDouble(c[i]));z+=w[i]*Math.sin(field.applyAsDouble(c[i]));}if(Math.hypot(x,z)<1e-10)throw new IllegalArgumentException("Ambiguous opposed regional direction controls");return Math.atan2(z,x);}
    private static void finite(double... v){for(double n:v)if(!Double.isFinite(n))throw new IllegalArgumentException("Nonfinite regional field");}
}
