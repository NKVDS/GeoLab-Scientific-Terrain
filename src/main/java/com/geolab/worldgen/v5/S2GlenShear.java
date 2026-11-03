package com.geolab.worldgen.v5;

/**
 * Unregularized Glen n=3 shear for straight, unidirectional valley flow.
 * Both shear components share one invariant: grad(u)=2 A |tau|^2 tau.
 * This is a constitutive kernel and analytic slab reference, not a section
 * solver, glacier-presence inference, erosion law or world-generation stage.
 * Source: Seddik et al. (2009), https://arxiv.org/abs/0901.1177 .
 * A is in Pa^-3 s^-1, velocity gradients in s^-1, stresses in Pa.
 */
public final class S2GlenShear {
    private S2GlenShear() {}

    public record Stress(double lateralPascals, double verticalPascals) {}
    public record Gradient(double lateralPerSecond, double verticalPerSecond) {}
    public record Slab(double shearPascals, double internalSpeedMetresPerSecond,
                       double totalSpeedMetresPerSecond,
                       double fluxPerUnitWidthSquareMetresPerSecond) {}

    public static Stress stress(double a, double gy, double gz) {
        positive(a); finite(gy); finite(gz);
        double norm = Math.hypot(gy, gz);
        if (norm == 0) return new Stress(0, 0);
        representable(norm);
        // Logarithms avoid overflowing norm/(2*A) before taking its cube root.
        double magnitude = exp((Math.log(norm) - Math.log(2) - Math.log(a)) / 3);
        return new Stress(component(magnitude, gy / norm, gy), component(magnitude, gz / norm, gz));
    }

    public static Gradient gradient(double a, double ty, double tz) {
        positive(a); finite(ty); finite(tz);
        double norm = Math.hypot(ty, tz);
        if (norm == 0) return new Gradient(0, 0);
        representable(norm);
        double magnitude = exp(Math.log(2) + Math.log(a) + 3 * Math.log(norm));
        return new Gradient(component(magnitude, ty / norm, ty), component(magnitude, tz / norm, tz));
    }

    /**
     * Infinite-width uniform slab reference, with z measured normal to its bed.
     * f=rho*g*sin(alpha) is supplied; H and z use the same normal coordinate.
     * Prescribed ub is a boundary datum, not a solved sliding/thermal state.
     * No sidewall drag is present in this analytic reference.
     */
    public static Slab slab(double a, double f, double h, double ub, double z) {
        positive(a); nonnegative(f); nonnegative(h); nonnegative(ub); nonnegative(z);
        if (z > h) throw new IllegalArgumentException("Sample lies outside slab");
        if (h == 0) return new Slab(0, 0, ub, 0);
        double remaining = h - z;
        double tau = product(f, remaining);
        double deformation = 0, deformationFlux = 0;
        if (f > 0) {
            double logBase = Math.log(a) + 3 * Math.log(f);
            // H^4-(H-z)^4 factored to avoid cancellation near the bed.
            double r = remaining / h;
            if (z > 0) deformation = exp(logBase - Math.log(2) + Math.log(z)
                    + 3 * Math.log(h) + Math.log((1 + r) * (1 + r * r)));
            deformationFlux = exp(Math.log(.4) + logBase + 5 * Math.log(h));
        }
        double total = ub + deformation;
        double flux = product(ub, h) + deformationFlux;
        finiteComputed(total); finiteComputed(flux);
        return new Slab(tau, deformation, total, flux);
    }

    private static double product(double a, double b) {
        if (a == 0 || b == 0) return 0;
        double result = a * b;
        representable(result);
        return result;
    }
    private static double component(double magnitude, double direction, double original) {
        if (original == 0) return 0;
        double result = magnitude * direction;
        if (result == 0 || !Double.isFinite(result))
            throw new ArithmeticException("Shear component outside representable range");
        return result;
    }
    private static double exp(double logarithm) {
        double value = Math.exp(logarithm);
        representable(value);
        return value;
    }
    private static void representable(double value) {
        if (!(value > 0) || !Double.isFinite(value))
            throw new ArithmeticException("Positive physical quantity outside representable range");
    }
    private static void finiteComputed(double value) {
        if (!Double.isFinite(value)) throw new ArithmeticException("Computed quantity is nonfinite");
    }
    private static void finite(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite physical input");
    }
    private static void positive(double value) {
        finite(value);
        if (value <= 0) throw new IllegalArgumentException("Positive Glen coefficient required");
    }
    private static void nonnegative(double value) {
        finite(value);
        if (value < 0) throw new IllegalArgumentException("Negative slab input");
    }
}
