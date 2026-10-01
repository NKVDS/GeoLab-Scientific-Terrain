package com.geolab.worldgen.metre;

/** Bounded native-metre static geometry proxies. No V3 teaching window,
 * scatter quota, impact dynamics or calibrated sediment law is implied. */
public final class MetreDebrisGeometry {
    private MetreDebrisGeometry() {}
    public enum Shape { SOURCE_SCAR, CONE, APRON, ANGULAR_BLOCK, CONFINED_TONGUE, VALLEY_FILL }
    public record Point(int x, int z) {}
    public record Footprint(Point centre, double axisRadians, double halfLengthMetres, double halfWidthMetres, Shape shape) {
        public Footprint {
            java.util.Objects.requireNonNull(centre); java.util.Objects.requireNonNull(shape);
            if (!Double.isFinite(axisRadians) || !Double.isFinite(halfLengthMetres) || halfLengthMetres <= 0
                    || !Double.isFinite(halfWidthMetres) || halfWidthMetres <= 0)
                throw new IllegalArgumentException("Invalid bounded native debris footprint");
        }
        public double weight(int x, int z) {
            double dx=(double)x-centre.x(), dz=(double)z-centre.z();
            double u=(Math.cos(axisRadians)*dx+Math.sin(axisRadians)*dz)/halfLengthMetres;
            double v=(-Math.sin(axisRadians)*dx+Math.cos(axisRadians)*dz)/halfWidthMetres;
            if (Math.abs(u)>=1 || Math.abs(v)>=1) return 0;
            if (shape==Shape.ANGULAR_BLOCK) return Math.max(0,1-.45*Math.abs(u)-.35*Math.abs(v));
            if (shape==Shape.CONFINED_TONGUE) return (1-u*u)*(1-u*u)*(1-v*v);
            if (shape==Shape.VALLEY_FILL) return (1-u*u)*(1-v*v)*(1-v*v);
            double r=u*u+v*v;
            if (r>=1) return 0;
            if (shape==Shape.CONE) return (1-Math.sqrt(r))*(1-.25*u);
            return (1-r)*(1-r);
        }
        /** Conservative complete rotated support, including zero-weight boundary columns. */
        public StagedMetrePatch.Bounds bounds() {
            double ex=Math.abs(Math.cos(axisRadians))*halfLengthMetres+Math.abs(Math.sin(axisRadians))*halfWidthMetres;
            double ez=Math.abs(Math.sin(axisRadians))*halfLengthMetres+Math.abs(Math.cos(axisRadians))*halfWidthMetres;
            long x0=floor(centre.x()-ex), z0=floor(centre.z()-ez), x1=ceil(centre.x()+ex), z1=ceil(centre.z()+ez);
            if (x0<Integer.MIN_VALUE || z0<Integer.MIN_VALUE || x1>=Integer.MAX_VALUE || z1>=Integer.MAX_VALUE
                    || x1-x0+1>Integer.MAX_VALUE || z1-z0+1>Integer.MAX_VALUE)
                throw new IllegalArgumentException("Native debris footprint outside integer support");
            return new StagedMetrePatch.Bounds((int)x0,(int)z0,(int)(x1-x0+1),(int)(z1-z0+1));
        }
    }
    static boolean contains(StagedMetrePatch.Bounds b, Point p) {
        return p.x()>=b.minX() && p.x()<(long)b.minX()+b.width() && p.z()>=b.minZ() && p.z()<(long)b.minZ()+b.depth();
    }
    static boolean contains(StagedMetrePatch.Bounds outer, StagedMetrePatch.Bounds inner) {
        return inner.minX()>=outer.minX() && inner.minZ()>=outer.minZ()
                && (long)inner.minX()+inner.width()<=(long)outer.minX()+outer.width()
                && (long)inner.minZ()+inner.depth()<=(long)outer.minZ()+outer.depth();
    }
    static boolean overlaps(StagedMetrePatch.Bounds a, StagedMetrePatch.Bounds b) {
        return a.minX()<(long)b.minX()+b.width() && b.minX()<(long)a.minX()+a.width()
                && a.minZ()<(long)b.minZ()+b.depth() && b.minZ()<(long)a.minZ()+a.depth();
    }
    static long key(Point p) { return ((long)p.x()<<32)^(p.z()&0xffffffffL); }
    private static long floor(double v) { if(!Double.isFinite(v))throw new IllegalArgumentException("Unbounded footprint");return (long)Math.floor(v); }
    private static long ceil(double v) { if(!Double.isFinite(v))throw new IllegalArgumentException("Unbounded footprint");return (long)Math.ceil(v); }
}
