package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Immutable hypothetical inherited initial condition for stream erodibility and
 * dry-failure cohesion proxies. This does not simulate fault genesis, prove
 * actual fractures, paint geometry, or change density, friction, weathering,
 * runoff or drainage. The K and cohesion sensitivities are not calibrated.
 */
public final class V5S1InheritedWeakBand {
    public static final String MODEL = "v5-s1-inherited-weak-band-capsule-v2";
    public static final String EVIDENCE = "engineering-only; hypothetical-inherited-initial-condition; no-reconstructed-fault; no-fault-genesis; "
            + "no-actual-fracture-proof; stream-erodibility-and-dry-cohesion-proxies; "
            + "K-sensitivity-not-calibrated; cohesion-sensitivity-not-calibrated; "
            + "fixed-multiplier-not-fitted-to-channel-count";
    public static final double PEAK_STREAM_MULTIPLIER = 2.0;

    /** Metre coordinates are admitted within +/- 1e9, with at least 1m per axis. */
    public record Bounds(double minXMetres, double minZMetres, double maxXMetres, double maxZMetres) {
        public Bounds {
            for (double value : new double[]{minXMetres, minZMetres, maxXMetres, maxZMetres})
                if (!Double.isFinite(value) || Math.abs(value) > 1_000_000_000)
                    throw new IllegalArgumentException("Weak-band coordinates exceed bounded metre arithmetic");
            if (maxXMetres - minXMetres < 1 || maxZMetres - minZMetres < 1)
                throw new IllegalArgumentException("Weak-band bounds require at least one metre per axis");
        }
    }

    /** Closed capsule support; the multiplier equals one on its boundary. */
    public record Support(double centerXMetres, double centerZMetres,
                          double axisX, double axisZ, double halfLengthMetres, double radiusMetres) {
        public Support {
            for (double value : new double[]{centerXMetres, centerZMetres, axisX, axisZ,
                    halfLengthMetres, radiusMetres})
                if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite capsule support");
            if (halfLengthMetres <= 0 || radiusMetres <= 0
                    || Math.abs(StrictMath.hypot(axisX, axisZ) - 1) > 1e-12)
                throw new IllegalArgumentException("Invalid capsule support");
        }
    }

    private final V5S1SceneRequest request;
    private final Bounds bounds;
    private final Support support;
    private final String fingerprint;

    private V5S1InheritedWeakBand(V5S1SceneRequest request, Bounds bounds) {
        this.request = Objects.requireNonNull(request, "request");
        this.bounds = Objects.requireNonNull(bounds, "bounds");
        double width = bounds.maxXMetres() - bounds.minXMetres();
        double depth = bounds.maxZMetres() - bounds.minZMetres();
        double span = Math.min(width, depth);
        long seed = request.seed();
        double angle = unit(seed ^ 0x24A19947B3916CF7L) * (2 * StrictMath.PI);
        // Margins of >= .4 span exceed half-length + radius (.275 span).
        support = new Support(bounds.minXMetres() + width * (.4 + .2 * unit(seed)),
                bounds.minZMetres() + depth * (.4 + .2 * unit(seed ^ 0x9E3779B97F4A7C15L)),
                StrictMath.cos(angle), StrictMath.sin(angle), .2 * span, .075 * span);
        fingerprint = digest(MODEL, request.toString(), Long.toString(seed), bounds.toString(),
                support.toString(), Double.toHexString(PEAK_STREAM_MULTIPLIER), EVIDENCE);
    }

    public static V5S1InheritedWeakBand create(V5S1SceneRequest request) {
        Objects.requireNonNull(request, "request");
        return create(request, new Bounds(0, 0, (request.width() - 1) * request.cellSizeMetres(),
                (request.depth() - 1) * request.cellSizeMetres()));
    }

    public static V5S1InheritedWeakBand create(V5S1SceneRequest request, Bounds bounds) {
        return new V5S1InheritedWeakBand(request, bounds);
    }

    public V5S1SceneRequest request() { return request; }
    public Bounds bounds() { return bounds; }
    public Support support() { return support; }
    public String fingerprint() { return fingerprint; }

    /**
     * A compact C1 taper (1 - r^2)^2 from 2 on the axis to exactly 1 outside.
     * Floating-point interior values retain at least one ulp above 1; the
     * continuum taper has zero normal derivative at both axis and boundary.
     */
    public double streamMultiplierAt(double xMetres, double zMetres) {
        if (!Double.isFinite(xMetres) || !Double.isFinite(zMetres))
            throw new IllegalArgumentException("Nonfinite weak-band query");
        if (xMetres <= bounds.minXMetres() || xMetres >= bounds.maxXMetres()
                || zMetres <= bounds.minZMetres() || zMetres >= bounds.maxZMetres()) return 1;
        double dx = xMetres - support.centerXMetres(), dz = zMetres - support.centerZMetres();
        double along = Math.max(-support.halfLengthMetres(), Math.min(support.halfLengthMetres(),
                dx * support.axisX() + dz * support.axisZ()));
        double r = StrictMath.hypot(dx - along * support.axisX(), dz - along * support.axisZ())
                / support.radiusMetres();
        if (r >= 1) return 1;
        double taper = 1 - r * r;
        return Math.max(Math.nextUp(1.0), 1 + (PEAK_STREAM_MULTIPLIER - 1) * taper * taper);
    }

    /** Reciprocal strength proxy: at most halves host cohesion; not a measured fracture law. */
    double cohesionMultiplierAt(double xMetres, double zMetres) {
        return 1 / streamMultiplierAt(xMetres, zMetres);
    }

    private static double unit(long seed) {
        long h = (seed ^ (seed >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return ((h ^ (h >>> 31)) >>> 11) * 0x1.0p-53;
    }

    private static String digest(String... components) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            for (String component : components) {
                byte[] bytes = component.getBytes(StandardCharsets.UTF_8);
                digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
                digest.update(bytes);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
