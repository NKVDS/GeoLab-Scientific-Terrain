package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.metre.MetreRegionalEnvironment;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Global virtual host, not a DEM or a certified drainage topology. Absolute
 * seed-addressed control sites are independent of publication regions. Compact
 * C2 partition-of-unity reconstruction makes the height and gradient continuous;
 * its planning lattice does not prescribe a repeating landform or basin graph. */
public final class NaturalTerrainField implements MetreRegionalEnvironment.ContinuousFields {
    public static final String VERSION="natural-jittered-sites-c2-host-v2";
    public static final double SITE_SPACING_METRES=4096;
    public static final double SITE_JITTER_FRACTION=.1;
    public static final double MINIMUM_ALTITUDE_METRES=600;
    public static final double MAXIMUM_ALTITUDE_METRES=3500;
    private static final double RESIDUAL_SPACING_METRES=256;
    private static final int SITE_CACHE_SIDE=64;
    private static final boolean SUPPORT_PRUNING=Boolean.parseBoolean(System.getProperty("geolab.hostSupportPruning","true"));
    private final long seed;
    private final boolean regional;
    private final double siteSpacing;
    private final boolean remediation;
    private final boolean supportPruning;
    private final String fingerprint;
    // A bounded cyclic cache of immutable, absolute seed-addressed sites. The
    // complete key is checked on every hit; eviction cannot change a value.
    private final AtomicReferenceArray<Site> sites=new AtomicReferenceArray<>(SITE_CACHE_SIDE*SITE_CACHE_SIDE);
    private record ResidualSite(long ix,long iz,double x,double z,double value) {}
    private final AtomicReferenceArray<ResidualSite> residualSites=new AtomicReferenceArray<>(SITE_CACHE_SIDE*SITE_CACHE_SIDE);
    public record SiteKey(long x,long z) {}
    public record Site(SiteKey key,double x,double z,MetreRegionalEnvironment.Control control,String fingerprint) {}
    public record Gradient(double x,double z) {}
    private record Scalar(double value,double dx,double dz) {}

    public NaturalTerrainField(long seed){this(seed,true);}
    public NaturalTerrainField(long seed,boolean regional) {
        this(seed,regional,false);
    }
    /** Explicit inherited-scale experiment; legacy constructors retain their exact field. */
    public NaturalTerrainField(long seed,boolean regional,boolean remediation) {
        this(seed,regional,remediation,SUPPORT_PRUNING);
    }
    NaturalTerrainField(long seed,boolean regional,boolean remediation,boolean supportPruning) {
        this.seed=seed;this.regional=regional;
        this.supportPruning=supportPruning;
        this.remediation=remediation;siteSpacing=remediation?1024:SITE_SPACING_METRES;
        String legacy=NaturalDigests.digest(ScientificGenerationOptions.NATURAL_MODEL,VERSION,Long.toString(seed),
                Boolean.toString(regional),Double.toHexString(SITE_SPACING_METRES),
                Double.toHexString(SITE_JITTER_FRACTION),Double.toHexString(MINIMUM_ALTITUDE_METRES),
                Double.toHexString(MAXIMUM_ALTITUDE_METRES),"Wendland-C2 radius=2*spacing; residual<=1.5m");
        fingerprint=remediation?NaturalDigests.digest(legacy,"inherited-scale-experiment-1024m-v1",Double.toHexString(siteSpacing)):legacy;
    }
    public long seed(){return seed;}
    public static boolean supportPruningEnabled(){return SUPPORT_PRUNING;}
    public boolean remediation(){return remediation;}
    public String fingerprint(){return fingerprint;}

    public Site site(SiteKey key) {return site(key.x(),key.z());}
    private Site site(long x,long z) {
        int slot=((int)x&(SITE_CACHE_SIDE-1))+(((int)z&(SITE_CACHE_SIDE-1))*SITE_CACHE_SIDE);
        Site cached=sites.get(slot);
        if(cached!=null&&cached.key().x()==x&&cached.key().z()==z)return cached;
        Site created=createSite(new SiteKey(x,z));
        sites.set(slot,created);
        return created;
    }
    private Site createSite(SiteKey key) {
        double x=siteSpacing*(key.x()+jitter(key.x(),key.z(),1));
        double z=siteSpacing*(key.z()+jitter(key.x(),key.z(),2));
        double altitude=MINIMUM_ALTITUDE_METRES+(MAXIMUM_ALTITUDE_METRES-MINIMUM_ALTITUDE_METRES)*unit(key.x(),key.z(),3);
        var control=new MetreRegionalEnvironment.Control(altitude,.4+.5*unit(key.x(),key.z(),4),
                .15+.4*unit(key.x(),key.z(),5),2*Math.PI*unit(key.x(),key.z(),6),
                .08+.22*unit(key.x(),key.z(),7),.24*(unit(key.x(),key.z(),8)-.5),
                .15+.8*unit(key.x(),key.z(),9),14+8*unit(key.x(),key.z(),10),
                .005+.002*unit(key.x(),key.z(),11),4e-8+8e-8*unit(key.x(),key.z(),12),
                .15+.7*unit(key.x(),key.z(),13),2*Math.PI*unit(key.x(),key.z(),14));
        return new Site(key,x,z,control,NaturalDigests.digest(VERSION,Long.toString(seed),key.toString(),
                Double.toHexString(x),Double.toHexString(z),control.toString()));
    }

    public double macroHeight(double x,double z) {finite(x,z);return regional?-1024+sample(x,z,0).value():-324;}
    public double height(double x,double z) {finite(x,z);return regional?-1024+(sample(x,z,0).value()+residual(x,z)):-324;}
    @Override public double groundAltitude(double x,double z) {
        finite(x,z);return regional?sample(x,z,0,false).value()+residualField(x,z,false).value():700;
    }
    public double residual(double x,double z) {finite(x,z);return regional?residualField(x,z,false).value():0;}
    public Gradient gradient(double x,double z) {
        finite(x,z);if(!regional)return new Gradient(0,0);
        var macro=sample(x,z,0);var residual=residualField(x,z,true);
        return new Gradient(macro.dx()+residual.dx(),macro.dz()+residual.dz());
    }
    @Override public MetreRegionalEnvironment.Control at(double x,double z) {
        finite(x,z);
        return sampleControls(x,z);
    }

    /**
     * Samples all control components with one common geometric scan.  The
     * component accumulators still receive sites in the same order as the
     * former one-component-at-a-time evaluator, so their floating-point
     * results remain bit-identical while the shared weights and site lookups
     * remove the repeated work.
     */
    private MetreRegionalEnvironment.Control sampleControls(double x,double z) {
        long ix=index(x,siteSpacing),iz=index(z,siteSpacing);
        int xr=supportOffsets(x,ix,siteSpacing),zr=supportOffsets(z,iz,siteSpacing);
        double sum=0,ground=0,resistance=0,joints=0,strike=0,permeability=0,contrast=0;
        double ice=0,temperature=0,lapse=0,precipitation=0,snow=0,wind=0;
        double radius=2*siteSpacing;
        for(long sz=iz-3+(zr&7);sz<=iz-3+(zr>>>3);sz++)for(long sx=ix-3+(xr&7);sx<=ix-3+(xr>>>3);sx++) {
            var site=site(sx,sz);
            double dx=x-site.x(),dz=z-site.z();
            // If either axis already reaches the support radius, the radial
            // distance is necessarily outside support and hypot is avoided.
            if(Math.abs(dx)>=radius||Math.abs(dz)>=radius)continue;
            double distance=Math.hypot(dx,dz),r=distance/radius;
            if(r>=1)continue;
            double weight=weight(r);
            sum+=weight;
            var control=site.control();
            ground+=weight*control.groundAltitudeMetres();
            resistance+=weight*control.rockResistance();
            joints+=weight*control.jointDensity();
            strike+=weight*control.jointStrike();
            permeability+=weight*control.permeability();
            contrast+=weight*control.lateralContrast();
            ice+=weight*control.ancientIce();
            temperature+=weight*control.temperatureAtSeaLevelC();
            lapse+=weight*control.lapseCPerMetre();
            precipitation+=weight*control.precipitationMetresPerSecond();
            snow+=weight*control.snowSupply();
            wind+=weight*control.windAxis();
        }
        if(!(sum>0))throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: uncovered global host controls");
        return new MetreRegionalEnvironment.Control(regional?ground/sum+residualField(x,z,false).value():700,
                resistance/sum,joints/sum,strike/sum,permeability/sum,contrast/sum,ice/sum,
                temperature/sum,lapse/sum,precipitation/sum,snow/sum,wind/sum);
    }

    private Scalar sample(double x,double z,int component) {
        return sample(x,z,component,true);
    }
    private Scalar sample(double x,double z,int component,boolean gradient) {
        long ix=index(x,siteSpacing),iz=index(z,siteSpacing);
        int xr=supportOffsets(x,ix,siteSpacing),zr=supportOffsets(z,iz,siteSpacing);
        double sum=0,weighted=0,wx=0,wz=0,vx=0,vz=0;
        for(long sz=iz-3+(zr&7);sz<=iz-3+(zr>>>3);sz++)for(long sx=ix-3+(xr&7);sx<=ix-3+(xr>>>3);sx++) {
            var site=site(sx,sz);
            double dx=x-site.x(),dz=z-site.z(),radius=2*siteSpacing;
            if(Math.abs(dx)>=radius||Math.abs(dz)>=radius)continue;
            double distance=Math.hypot(dx,dz);
            double r=distance/radius;if(r>=1)continue;
            double weight=weight(r);
            double value=component(site.control(),component);
            sum+=weight;weighted+=weight*value;
            if(gradient){
                double derivative=weightDerivative(r)/radius;
                double gx=distance==0?0:derivative*dx/distance,gz=distance==0?0:derivative*dz/distance;
                wx+=gx;wz+=gz;vx+=gx*value;vz+=gz*value;
            }
        }
        if(!(sum>0))throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: uncovered global host controls");
        double value=weighted/sum;return gradient?new Scalar(value,(vx-value*wx)/sum,(vz-value*wz)/sum):new Scalar(value,0,0);
    }
    private Scalar residualField(double x,double z,boolean gradient) {
        long ix=index(x,RESIDUAL_SPACING_METRES),iz=index(z,RESIDUAL_SPACING_METRES);
        int xr=supportOffsets(x,ix,RESIDUAL_SPACING_METRES),zr=supportOffsets(z,iz,RESIDUAL_SPACING_METRES);
        double sum=0,weighted=0,wx=0,wz=0,vx=0,vz=0,radius=2*RESIDUAL_SPACING_METRES;
        for(long sz=iz-3+(zr&7);sz<=iz-3+(zr>>>3);sz++)for(long sx=ix-3+(xr&7);sx<=ix-3+(xr>>>3);sx++) {
            var site=residualSite(sx,sz);
            double dx=x-site.x(),dz=z-site.z();
            if(Math.abs(dx)>=radius||Math.abs(dz)>=radius)continue;
            double distance=Math.hypot(dx,dz),r=distance/radius;if(r>=1)continue;
            double weight=weight(r);
            double value=site.value();
            sum+=weight;weighted+=weight*value;
            if(gradient){
                double derivative=weightDerivative(r)/radius;
                double gx=distance==0?0:derivative*dx/distance,gz=distance==0?0:derivative*dz/distance;
                wx+=gx;wz+=gz;vx+=gx*value;vz+=gz*value;
            }
        }
        double value=weighted/sum;return gradient?new Scalar(value,(vx-value*wx)/sum,(vz-value*wz)/sum):new Scalar(value,0,0);
    }
    private int supportOffsets(double coordinate,long center,double spacing) {
        if(!supportPruning)return 6<<3;
        int first=0,last=6;
        while(first<last&&outsideSupportEnvelope(coordinate,center-3+first,spacing))first++;
        while(last>first&&outsideSupportEnvelope(coordinate,center-3+last,spacing))last--;
        return first|(last<<3);
    }
    private static boolean outsideSupportEnvelope(double coordinate,long siteIndex,double spacing) {
        // Same rounded operations as site creation. Monotonic +/- jitter bounds
        // contain every seed's actual site, including offset +3 near cell edges.
        double lower=spacing*(siteIndex-SITE_JITTER_FRACTION);
        double upper=spacing*(siteIndex+SITE_JITTER_FRACTION);
        double radius=2*spacing;
        return coordinate-upper>=radius||lower-coordinate>=radius;
    }
    private ResidualSite residualSite(long x,long z) {
        int slot=((int)x&(SITE_CACHE_SIDE-1))+(((int)z&(SITE_CACHE_SIDE-1))*SITE_CACHE_SIDE);
        var cached=residualSites.get(slot);
        if(cached!=null&&cached.ix()==x&&cached.iz()==z)return cached;
        var created=new ResidualSite(x,z,RESIDUAL_SPACING_METRES*(x+jitter(x,z,101)),
                RESIDUAL_SPACING_METRES*(z+jitter(x,z,102)),3*(unit(x,z,103)-.5));
        residualSites.set(slot,created);return created;
    }
    private static double component(MetreRegionalEnvironment.Control c,int component) {
        return switch(component) {
            case 0->c.groundAltitudeMetres();case 1->c.rockResistance();case 2->c.jointDensity();case 3->c.jointStrike();
            case 4->c.permeability();case 5->c.lateralContrast();case 6->c.ancientIce();case 7->c.temperatureAtSeaLevelC();
            case 8->c.lapseCPerMetre();case 9->c.precipitationMetresPerSecond();case 10->c.snowSupply();case 11->c.windAxis();
            default->throw new IllegalArgumentException("Unknown field component");
        };
    }
    private static double weight(double r) {double a=1-r;return a*a*a*a*(4*r+1);}
    private static double weightDerivative(double r) {double a=1-r;return -20*r*a*a*a;}
    private double jitter(long x,long z,long salt) {return SITE_JITTER_FRACTION*(2*unit(x,z,salt)-1);}
    private double unit(long x,long z,long salt) {
        long h=mix(seed^mix(x+0x9E3779B97F4A7C15L)^Long.rotateLeft(mix(z+0xD1B54A32D192ED03L),29)^mix(salt));
        return (h>>>11)*0x1.0p-53;
    }
    private static long mix(long h) {h=(h^(h>>>30))*0xBF58476D1CE4E5B9L;h=(h^(h>>>27))*0x94D049BB133111EBL;return h^(h>>>31);}
    private static long index(double coordinate,double spacing) {
        double value=Math.floor(coordinate/spacing);if(value<Long.MIN_VALUE+4.0||value>Long.MAX_VALUE-4.0)
            throw new IllegalArgumentException("Natural host coordinate outside bounded site addressing");return (long)value;
    }
    private static void finite(double x,double z) {
        com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
        if(!Double.isFinite(x)||!Double.isFinite(z))throw new IllegalArgumentException("Nonfinite natural field position");
    }
}
