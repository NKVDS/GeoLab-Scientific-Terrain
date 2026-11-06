package com.geolab.worldgen.v5;

/** Seeded inherited weakened-layer hypothesis, not a lithology or weathering-history solution.
 * The existing stationary marked-Poisson field supplies a dimensionless correlated weakness;
 * its height output is normalized solely as a random field, never added to terrain height.
 * Thicker weak layers have lower effective cohesion. These ranges are uncalibrated. */
public final class S2InheritedRockMass {
    public static final String VERSION = "s2-variable-rock-slab-talus-v11";
    private static final long MATERIAL_SALT = 0x524f434b4d415353L;
    private final S2InheritedRelief weakness;
    public record Properties(double verticalThicknessMetres, double cohesionPa) {}
    public S2InheritedRockMass(long seed) { weakness = new S2InheritedRelief(seed ^ MATERIAL_SALT); }
    public Properties sample(double x,double z) { return properties(weakness.elevation(x,z)); }
    Properties sampleSupport(double x,double z) { return properties(weakness.supportElevation(x,z)); }
    private static Properties properties(double field) {
        double normalized=(field-128)/176;
        double factor=StrictMath.exp(StrictMath.log(2)*normalized);
        return new Properties(2*factor,10_000/factor);
    }
    /** Same continuous bilinear thickness support used by the four-metre process reconstruction. */
    public double columnThickness(int x,int z) {
        int gx=Math.floorDiv(x,4),gz=Math.floorDiv(z,4);
        double tx=Math.floorMod(x,4)/4.,tz=Math.floorMod(z,4)/4.,depth=0;
        for(int dz=0;dz<2;dz++)for(int dx=0;dx<2;dx++)
            depth+=(dx==0?1-tx:tx)*(dz==0?1-tz:tz)
                    *sampleSupport((gx+dx)*4.,(gz+dz)*4.).verticalThicknessMetres();
        return depth;
    }
}
