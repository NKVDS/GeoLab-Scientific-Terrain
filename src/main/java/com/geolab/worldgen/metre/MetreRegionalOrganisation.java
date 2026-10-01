package com.geolab.worldgen.metre;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Immutable macro-field -> work-window -> actual regional drainage entry.
 * Control cells describe the supplied continuous regional field; windows
 * partition work, not landforms, quotas, watersheds or material inventories.
 * Macro ranges are exact for the declared piecewise bilinear HOST proxy.
 * Fine discovery always samples one native metre and resolves across every
 * internal work edge before extracting one closed topographic subcatchment.
 * No automatic geological provinces or production PlanSource is implied. */
public final class MetreRegionalOrganisation {
    private MetreRegionalOrganisation() {}

    public record Settings(int windowSideMetres, int maximumControlCells,
                           int maximumWindows, int maximumFieldSamples) {
        public Settings {
            if(windowSideMetres<3||windowSideMetres>510||maximumControlCells<1
                    ||maximumControlCells>65536||maximumWindows<1||maximumWindows>65536
                    ||maximumFieldSamples<1)
                throw new IllegalArgumentException("Invalid fixed regional organisation budgets");
        }
    }
    public record AltitudeRange(double minimumMetres,double maximumMetres) {
        public AltitudeRange {
            if(!Double.isFinite(minimumMetres)||!Double.isFinite(maximumMetres)||minimumMetres>maximumMetres)
                throw new IllegalArgumentException("Invalid regional altitude range");
        }
        public boolean intersects(MetreRegionalEnvironment.Band band) {
            Objects.requireNonNull(band);
            return maximumMetres>=band.minimumAltitude()&&minimumMetres<=band.maximumAltitude();
        }
    }
    /** Inclusive samples of a continuous control cell; shared edges have no area credit. */
    public record ControlCell(int column,int row,StagedMetrePatch.Bounds samples,AltitudeRange altitude) {}
    /** Globally anchored, half-open integer column support. Distinct windows never own the same column. */
    public record Window(String id,long column,long row,StagedMetrePatch.Bounds columns,AltitudeRange altitude) {}

    public static final class Frozen {
        private final MetreRegionalEnvironment common;
        private final StagedMetrePatch.Bounds domain;
        private final Settings settings;
        private final List<ControlCell> cells;
        private final List<Window> windows;
        private final String fingerprint;
        private final int sampledFieldPoints;
        private final MetreGenerationEvents.Lineage lineage;
        private Frozen(MetreRegionalEnvironment common,StagedMetrePatch.Bounds domain,Settings settings,
                       List<ControlCell> cells,List<Window> windows,int sampledFieldPoints) {
            this.common=common;this.domain=domain;this.settings=settings;
            this.cells=List.copyOf(cells);this.windows=List.copyOf(windows);this.sampledFieldPoints=sampledFieldPoints;
            fingerprint=MetreGenerationEvents.digest("native-regional-organisation-v1",common.fingerprint(),
                    domain.toString(),Integer.toString(settings.windowSideMetres()),cells.toString(),windows.toString());
            lineage=MetreGenerationEvents.append(common.lineage(),MetreGenerationEvents.Stage.REGIONAL_ORGANISATION,fingerprint);
        }
        public MetreRegionalEnvironment commonEnvironment(){return common;}
        public StagedMetrePatch.Bounds domain(){return domain;}
        public List<ControlCell> controlCells(){return cells;}
        public List<Window> windows(){return windows;}
        public String fingerprint(){return fingerprint;}
        public int sampledFieldPoints(){return sampledFieldPoints;}
        public MetreGenerationEvents.Lineage lineage(){return lineage;}
        /** Conservative macro eligibility, not a discovered landform or guaranteed eligible raster column. */
        public List<Window> windows(MetreRegionalEnvironment.Band band) {
            Objects.requireNonNull(band);return windows.stream().filter(w->w.altitude().intersects(band)).toList();
        }
        public MetreRegionalEnvironment.SearchSurvey survey(Window window,MetreRegionalEnvironment.Band band,int maximumColumns) {
            if(!windows.contains(window))throw new IllegalArgumentException("Foreign regional work window");
            return common.survey(band,window.columns(),maximumColumns);
        }
        public StagedMetrePatch hostPatch(StagedMetrePatch.Bounds bounds,int maximumColumns) {
            if(!MetrePeakCrown.contains(domain,bounds))throw new IllegalArgumentException("Host support leaves organised region");
            var host=StagedMetrePatch.sampleFinalDry((x,z)->{double y=common.height(x,z);return new StagedMetrePatch.DryColumn(y,y);},common.fingerprint(),bounds,maximumColumns);
            return common.adopt(host,lineage,MetreGenerationEvents.Stage.HOST,host.witness().patchFingerprint(),true);
        }
        /** Complete fine scan over this domain plus one actual external halo.
         * Internal windows are never observed boundaries. Outer open support
         * remains UNKNOWN; budget failure is never a partial/no-result claim. */
        public Drainage discoverTopographic(MetreCatchmentDiscovery.TopographicSettings budget) {
            Objects.requireNonNull(budget);
            long required=(domain.width()+2L)*(domain.depth()+2L);
            if(required>4_194_304||required>budget.maximumSamples())
                throw unknown("complete one-metre regional scan requires "+required+" samples including halo");
            var search=new MetreCatchmentDiscovery.Search(domain.minX(),domain.minZ(),domain.width(),domain.depth());
            var found=MetreCatchmentDiscovery.discoverRegionalTopographic(search,common.topographicHost(),budget,settings.windowSideMetres());
            var actual=MetreGenerationEvents.append(lineage,MetreGenerationEvents.Stage.REGIONAL_DRAINAGE,found.evidence().fingerprint());
            return new Drainage(this,found,actual);
        }
    }
    /** Private construction keeps organisation and drainage evidence together. */
    public static final class Drainage {
        private final Frozen region;
        private final MetreCatchmentDiscovery.Discovered catchment;
        private final MetreGenerationEvents.Lineage lineage;
        private Drainage(Frozen region,MetreCatchmentDiscovery.Discovered catchment,MetreGenerationEvents.Lineage lineage) {
            this.region=region;this.catchment=catchment;this.lineage=lineage;
        }
        public MetreCatchmentDiscovery.Discovered catchment(){return catchment;}
        public MetreGenerationEvents.Lineage lineage(){return lineage;}
        public MetreCatchmentCompiler.MaskedCompiled compile(String id,String outletId,MetreCatchmentCompiler.Settings settings) {
            var common=region.common;
            var parent=new MetreCatchmentCompiler.MaskedParent(id,common.fingerprint(),catchment,outletId,common.valleySettings());
            return MetreCatchmentCompiler.compile(parent,common,settings).withRegionalContext(lineage);
        }
    }

    /** Explicit complete support; no generation outside the supplied field.
     * Macro control spacing remains independent of one-metre fine sampling. */
    public static Frozen freeze(MetreRegionalEnvironment common,StagedMetrePatch.Bounds domain,Settings settings) {
        Objects.requireNonNull(common);Objects.requireNonNull(domain);Objects.requireNonNull(settings);
        if(domain.width()<3||domain.depth()<3)throw new IllegalArgumentException("Regional domain must support D8 discovery");
        common.requireSupport(halo(domain));
        var grid=common.grid();long x0=Math.floorDiv(domain.minX(),settings.windowSideMetres()),z0=Math.floorDiv(domain.minZ(),settings.windowSideMetres());
        long x1=Math.floorDiv(lastX(domain),settings.windowSideMetres()),z1=Math.floorDiv(lastZ(domain),settings.windowSideMetres());
        if((x1-x0+1)*(z1-z0+1)>settings.maximumWindows())throw unknown("complete regional window organisation");
        int ix0=cellIndex(domain.minX(),grid.minX(),grid.stepMetres(),grid.width());
        int iz0=cellIndex(domain.minZ(),grid.minZ(),grid.stepMetres(),grid.depth());
        int ix1=cellIndex(lastX(domain),grid.minX(),grid.stepMetres(),grid.width());
        int iz1=cellIndex(lastZ(domain),grid.minZ(),grid.stepMetres(),grid.depth());
        if((ix1-ix0+1L)*(iz1-iz0+1L)>settings.maximumControlCells())throw unknown("complete regional control-cell organisation");
        var budget=new FieldBudget(settings.maximumFieldSamples());var cells=new ArrayList<ControlCell>();
        for(int z=iz0;z<=iz1;z++)for(int x=ix0;x<=ix1;x++){
            int left=Math.max(domain.minX(),Math.toIntExact(grid.minX()+(long)x*grid.stepMetres()));
            int right=Math.min(lastX(domain),Math.toIntExact(grid.minX()+(x+1L)*grid.stepMetres()));
            int bottom=Math.max(domain.minZ(),Math.toIntExact(grid.minZ()+(long)z*grid.stepMetres()));
            int top=Math.min(lastZ(domain),Math.toIntExact(grid.minZ()+(z+1L)*grid.stepMetres()));
            var support=bounds(left,bottom,right,top);
            cells.add(new ControlCell(x,z,support,corners(common,support,budget)));
        }
        var windows=new ArrayList<Window>();
        for(long z=z0;z<=z1;z++)for(long x=x0;x<=x1;x++){
            int left=Math.toIntExact(Math.max(domain.minX(),x*settings.windowSideMetres()));
            int bottom=Math.toIntExact(Math.max(domain.minZ(),z*settings.windowSideMetres()));
            int right=Math.toIntExact(Math.min(lastX(domain),(x+1)*settings.windowSideMetres()-1));
            int top=Math.toIntExact(Math.min(lastZ(domain),(z+1)*settings.windowSideMetres()-1));
            var support=bounds(left,bottom,right,top);
            // Include interior control knots and clipped edges: four window
            // corners alone would miss a high/low control inside the window.
            var altitude=range(common,support,budget);
            String id="regional-window/"+MetreGenerationEvents.digest(common.fingerprint(),Long.toString(x),Long.toString(z),support.toString());
            windows.add(new Window(id,x,z,support,altitude));
        }
        return new Frozen(common,domain,settings,cells,windows,budget.used);
    }
    private static AltitudeRange range(MetreRegionalEnvironment common,StagedMetrePatch.Bounds b,FieldBudget budget) {
        var g=common.grid();double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
        int ix0=cellIndex(b.minX(),g.minX(),g.stepMetres(),g.width()),ix1=cellIndex(lastX(b),g.minX(),g.stepMetres(),g.width());
        int iz0=cellIndex(b.minZ(),g.minZ(),g.stepMetres(),g.depth()),iz1=cellIndex(lastZ(b),g.minZ(),g.stepMetres(),g.depth());
        for(int z=iz0;z<=iz1;z++)for(int x=ix0;x<=ix1;x++){
            var part=bounds(Math.max(b.minX(),Math.toIntExact(g.minX()+(long)x*g.stepMetres())),
                    Math.max(b.minZ(),Math.toIntExact(g.minZ()+(long)z*g.stepMetres())),
                    Math.min(lastX(b),Math.toIntExact(g.minX()+(x+1L)*g.stepMetres())),
                    Math.min(lastZ(b),Math.toIntExact(g.minZ()+(z+1L)*g.stepMetres())));
            var r=corners(common,part,budget);min=Math.min(min,r.minimumMetres());max=Math.max(max,r.maximumMetres());
        }
        return new AltitudeRange(min,max);
    }
    private static AltitudeRange corners(MetreRegionalEnvironment common,StagedMetrePatch.Bounds b,FieldBudget budget) {
        double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
        for(int z:new int[]{b.minZ(),lastZ(b)})for(int x:new int[]{b.minX(),lastX(b)}){
            budget.sample();double a=common.reference().altitude(common.height(x,z));min=Math.min(min,a);max=Math.max(max,a);
        }
        return new AltitudeRange(min,max);
    }
    private static int cellIndex(int value,int start,int step,int controls) {
        return Math.min(Math.toIntExact(((long)value-start)/step),controls-2);
    }
    private static int lastX(StagedMetrePatch.Bounds b){return Math.toIntExact(b.minX()+b.width()-1L);}
    private static int lastZ(StagedMetrePatch.Bounds b){return Math.toIntExact(b.minZ()+b.depth()-1L);}
    private static StagedMetrePatch.Bounds bounds(int x,int z,int right,int top){return new StagedMetrePatch.Bounds(x,z,Math.toIntExact((long)right-x+1),Math.toIntExact((long)top-z+1));}
    private static StagedMetrePatch.Bounds halo(StagedMetrePatch.Bounds b){return new StagedMetrePatch.Bounds(Math.subtractExact(b.minX(),1),Math.subtractExact(b.minZ(),1),Math.addExact(b.width(),2),Math.addExact(b.depth(),2));}
    private static IllegalStateException unknown(String reason){return new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: "+reason);}
    private static final class FieldBudget {
        final int maximum;int used;
        FieldBudget(int maximum){this.maximum=maximum;}
        void sample(){if(used>=maximum)throw unknown("complete macro-field range survey");used++;}
    }
}
