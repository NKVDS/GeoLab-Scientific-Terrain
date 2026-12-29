package com.geolab.worldgen.v6.core;

/**
 * Deterministic, allocation-free spatial hashing, 2D/3D gradient noise, and C2 interpolation
 * primitives for V6 single-pass geophysical field sampling and parametric landform synthesis.
 *
 * <p>Zero time-stepping or iterative evolution loops are permitted in V6.</p>
 */
public final class V6DeterministicHash {
    private V6DeterministicHash() {}

    public static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public static long hashCoords(long seed, long x, long z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL);
        return mix64(h);
    }

    public static long hashCoords3D(long seed, long x, long y, long z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xBF58476D1CE4E5B9L) ^ (z * 0xC2B2AE3D27D4EB4FL);
        return mix64(h);
    }

    /** Uniform double in [0, 1). */
    public static double unitDouble(long hash) {
        return ((hash >>> 11) * 0x1.0p-53);
    }

    /** Uniform double in [-1, 1). */
    public static double signedDouble(long hash) {
        return unitDouble(hash) * 2.0 - 1.0;
    }

    /** C2-continuous quintic Hermite curve: 6t^5 - 15t^4 + 10t^3 for t clamped to [0, 1]. */
    public static double quinticSmoothstep(double t) {
        if (t <= 0.0) return 0.0;
        if (t >= 1.0) return 1.0;
        return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
    }

    /** C2 smoothstep mapping [edge0, edge1] -> [0, 1]. */
    public static double smoothRamp(double edge0, double edge1, double x) {
        if (edge1 <= edge0) return x >= edge1 ? 1.0 : 0.0;
        return quinticSmoothstep((x - edge0) / (edge1 - edge0));
    }

    public static double clamp(double v, double min, double max) {
        return v < min ? min : (v > max ? max : v);
    }

    public static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** Continuous C2 2D gradient noise in approximately [-1, 1]. */
    public static double gradientNoise2D(long seed, double x, double z) {
        long ix = (long) Math.floor(x);
        long iz = (long) Math.floor(z);
        double fx = x - ix;
        double fz = z - iz;
        double u = quinticSmoothstep(fx);
        double v = quinticSmoothstep(fz);

        double n00 = gradDot2D(hashCoords(seed, ix, iz), fx, fz);
        double n10 = gradDot2D(hashCoords(seed, ix + 1, iz), fx - 1.0, fz);
        double n01 = gradDot2D(hashCoords(seed, ix, iz + 1), fx, fz - 1.0);
        double n11 = gradDot2D(hashCoords(seed, ix + 1, iz + 1), fx - 1.0, fz - 1.0);

        return lerp(lerp(n00, n10, u), lerp(n01, n11, u), v) * 1.41421356237;
    }

    /** Multi-octave fBm 2D noise normalized to [-1, 1]. */
    public static double fbm2D(long seed, double x, double z, int octaves, double lacunarity, double gain) {
        double sum = 0.0;
        double amp = 1.0;
        double norm = 0.0;
        double freq = 1.0;
        for (int i = 0; i < octaves; i++) {
            sum += amp * gradientNoise2D(seed + i * 0x6A09E667F3BCC908L, x * freq, z * freq);
            norm += amp;
            amp *= gain;
            freq *= lacunarity;
        }
        return norm > 0.0 ? clamp(sum / norm, -1.0, 1.0) : 0.0;
    }

    /** Ridge-folded fBm in [0, 1] for tectonic fault corridors and sharp crest envelopes. */
    public static double ridgedFbm2D(long seed, double x, double z, int octaves) {
        double sum = 0.0;
        double amp = 0.55;
        double norm = 0.0;
        double freq = 1.0;
        for (int i = 0; i < octaves; i++) {
            double n = 1.0 - Math.abs(gradientNoise2D(seed + i * 0xBB67AE8584CAA73BL, x * freq, z * freq));
            sum += amp * (n * n);
            norm += amp;
            amp *= 0.5;
            freq *= 2.03;
        }
        return norm > 0.0 ? clamp(sum / norm, 0.0, 1.0) : 0.0;
    }

    /** Continuous C2 3D gradient noise in approximately [-1, 1]. */
    public static double gradientNoise3D(long seed, double x, double y, double z) {
        long ix = (long) Math.floor(x);
        long iy = (long) Math.floor(y);
        long iz = (long) Math.floor(z);
        double fx = x - ix;
        double fy = y - iy;
        double fz = z - iz;
        double u = quinticSmoothstep(fx);
        double v = quinticSmoothstep(fy);
        double w = quinticSmoothstep(fz);

        double n000 = gradDot3D(hashCoords3D(seed, ix, iy, iz), fx, fy, fz);
        double n100 = gradDot3D(hashCoords3D(seed, ix + 1, iy, iz), fx - 1.0, fy, fz);
        double n010 = gradDot3D(hashCoords3D(seed, ix, iy + 1, iz), fx, fy - 1.0, fz);
        double n110 = gradDot3D(hashCoords3D(seed, ix + 1, iy + 1, iz), fx - 1.0, fy - 1.0, fz);
        double n001 = gradDot3D(hashCoords3D(seed, ix, iy, iz + 1), fx, fy, fz - 1.0);
        double n101 = gradDot3D(hashCoords3D(seed, ix + 1, iy, iz + 1), fx - 1.0, fy, fz - 1.0);
        double n011 = gradDot3D(hashCoords3D(seed, ix, iy + 1, iz + 1), fx, fy - 1.0, fz - 1.0);
        double n111 = gradDot3D(hashCoords3D(seed, ix + 1, iy + 1, iz + 1), fx - 1.0, fy - 1.0, fz - 1.0);

        double x00 = lerp(n000, n100, u);
        double x10 = lerp(n010, n110, u);
        double x01 = lerp(n001, n101, u);
        double x11 = lerp(n011, n111, u);
        return clamp(lerp(lerp(x00, x10, v), lerp(x01, x11, v), w) * 1.15, -1.0, 1.0);
    }

    private static double gradDot2D(long hash, double dx, double dz) {
        int h = (int) (hash & 7L);
        return switch (h) {
            case 0 -> dx + dz;
            case 1 -> -dx + dz;
            case 2 -> dx - dz;
            case 3 -> -dx - dz;
            case 4 -> dx * 1.41421356237;
            case 5 -> -dx * 1.41421356237;
            case 6 -> dz * 1.41421356237;
            default -> -dz * 1.41421356237;
        } * 0.70710678118;
    }

    private static double gradDot3D(long hash, double dx, double dy, double dz) {
        int h = (int) (hash & 15L);
        double u = h < 8 ? dx : dy;
        double v = h < 4 ? dy : (h == 12 || h == 14 ? dx : dz);
        return (((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v)) * 0.70710678118;
    }
}
