package com.geolab.worldgen.v5;

import java.util.function.DoubleUnaryOperator;

public final class S2GlenShearTest {
    private static final double A = 2.4e-24;
    private static int checks;

    public static void main(String[] args) {
        vectors();
        slabIntegration();
        controls();
        invalidInputs();
        rangeRefusals();
        System.out.println("S2GlenShearTest checks=" + checks);
    }

    private static void vectors() {
        // Independent 3-4-5 stress fixture: norm = 50,000 Pa.
        var gradient = S2GlenShear.gradient(A, 30_000, 40_000);
        near(gradient.lateralPerSecond(), 3.6e-10, 3e-14, "fixture lateral gradient");
        near(gradient.verticalPerSecond(), 4.8e-10, 3e-14, "fixture vertical gradient");
        var stress = S2GlenShear.stress(A, 3.6e-10, 4.8e-10);
        near(stress.lateralPascals(), 30_000, 3e-14, "fixture lateral stress");
        near(stress.verticalPascals(), 40_000, 3e-14, "fixture vertical stress");
        double[][] samples = {{7e-10, -2e-10}, {-9e-11, 5e-12}, {0, -3e-9}};
        for (double[] sample : samples) {
            var s = S2GlenShear.stress(A, sample[0], sample[1]);
            var g = S2GlenShear.gradient(A, s.lateralPascals(), s.verticalPascals());
            near(g.lateralPerSecond(), sample[0], 1e-13, "inverse lateral");
            near(g.verticalPerSecond(), sample[1], 1e-13, "inverse vertical");
            var rotated = S2GlenShear.stress(A, -sample[1], sample[0]);
            near(rotated.lateralPascals(), -s.verticalPascals(), 1e-13, "rotated lateral stress");
            near(rotated.verticalPascals(), s.lateralPascals(), 1e-13, "rotated vertical stress");
            var reflected = S2GlenShear.stress(A, -sample[0], sample[1]);
            near(reflected.lateralPascals(), -s.lateralPascals(), 1e-13, "reflected lateral stress");
            near(reflected.verticalPascals(), s.verticalPascals(), 1e-13, "reflected vertical stress");
            var rg = S2GlenShear.gradient(A, -s.verticalPascals(), s.lateralPascals());
            near(rg.lateralPerSecond(), -g.verticalPerSecond(), 1e-13, "rotated lateral gradient");
            near(rg.verticalPerSecond(), g.lateralPerSecond(), 1e-13, "rotated vertical gradient");
            var fg = S2GlenShear.gradient(A, -s.lateralPascals(), s.verticalPascals());
            near(fg.lateralPerSecond(), -g.lateralPerSecond(), 1e-13, "reflected lateral gradient");
            near(fg.verticalPerSecond(), g.verticalPerSecond(), 1e-13, "reflected vertical gradient");
        }
        var axial = S2GlenShear.stress(A, 3.6e-10, 0);
        check(stress.lateralPascals() < axial.lateralPascals(), "cross gradient must change lateral stress");
        var coupled = S2GlenShear.gradient(A, 30_000, 0);
        check(gradient.lateralPerSecond() > coupled.lateralPerSecond(), "cross stress must change lateral gradient");
        var zeroStress = S2GlenShear.stress(A, 0, 0);
        var zeroGradient = S2GlenShear.gradient(A, 0, 0);
        check(zeroStress.lateralPascals() == 0 && zeroStress.verticalPascals() == 0, "zero stress");
        check(zeroGradient.lateralPerSecond() == 0 && zeroGradient.verticalPerSecond() == 0, "zero gradient");
    }

    private static void slabIntegration() {
        double f = 87, h = 120, basal = 1.7e-6;
        DoubleUnaryOperator derivative = z -> {
            double shear = f * (h - z);
            return 2 * A * shear * shear * shear;
        };
        for (double z : new double[]{0, 7, 41, 93, h}) {
            var slab = S2GlenShear.slab(A, f, h, basal, z);
            near(slab.internalSpeedMetresPerSecond(), simpson(derivative, 0, z, 64), 2e-13,
                    "slab speed from integrated shear derivative");
            near(slab.totalSpeedMetresPerSecond(), basal + slab.internalSpeedMetresPerSecond(),
                    2e-14, "total speed");
            near(slab.shearPascals(), f * (h - z), 2e-14, "force balance shear");
        }
        // Nested quadrature uses the local derivative rather than the closed-form speed/flux.
        DoubleUnaryOperator totalVelocity = z -> basal + simpson(derivative, 0, z, 16);
        double flux = S2GlenShear.slab(A, f, h, basal, 0).fluxPerUnitWidthSquareMetresPerSecond();
        double previousError = Double.POSITIVE_INFINITY;
        for (int intervals : new int[]{16, 32, 64}) {
            double error = Math.abs(simpson(totalVelocity, 0, h, intervals) - flux);
            check(error < previousError / 10, "Simpson flux refinement must converge");
            previousError = error;
        }
        near(simpson(totalVelocity, 0, h, 64), flux, 2e-8, "integrated slab flux");
    }

    private static void controls() {
        double f = 80, h = 100, basal = 2e-6;
        var fixed = S2GlenShear.slab(A, f, h, 0, 37);
        var sliding = S2GlenShear.slab(A, f, h, basal, 37);
        near(sliding.shearPascals(), fixed.shearPascals(), 0, "basal shift preserves stress");
        near(sliding.internalSpeedMetresPerSecond(), fixed.internalSpeedMetresPerSecond(), 0,
                "basal shift preserves deformation");
        near(sliding.totalSpeedMetresPerSecond() - fixed.totalSpeedMetresPerSecond(), basal, 1e-14,
                "basal shift changes total speed");
        near(sliding.fluxPerUnitWidthSquareMetresPerSecond()
                - fixed.fluxPerUnitWidthSquareMetresPerSecond(), basal * h, 1e-14, "basal shift changes flux");
        var flat = S2GlenShear.slab(A, 0, h, basal, 37);
        check(flat.shearPascals() == 0 && flat.internalSpeedMetresPerSecond() == 0, "no driving force deformation");
        near(flat.totalSpeedMetresPerSecond(), basal, 0, "flat slab basal speed");
        near(flat.fluxPerUnitWidthSquareMetresPerSecond(), basal * h, 1e-14, "flat slab basal flux");
        var empty = S2GlenShear.slab(A, f, 0, basal, 0);
        check(empty.shearPascals() == 0 && empty.internalSpeedMetresPerSecond() == 0
                && empty.fluxPerUnitWidthSquareMetresPerSecond() == 0, "empty slab");
    }

    private static void invalidInputs() {
        for (double badA : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            invalid(() -> S2GlenShear.stress(badA, 0, 0));
            invalid(() -> S2GlenShear.gradient(badA, 0, 0));
            invalid(() -> S2GlenShear.slab(badA, 1, 1, 0, 0));
        }
        for (double bad : new double[]{Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY}) {
            invalid(() -> S2GlenShear.stress(A, bad, 0));
            invalid(() -> S2GlenShear.stress(A, 0, bad));
            invalid(() -> S2GlenShear.gradient(A, bad, 0));
            invalid(() -> S2GlenShear.gradient(A, 0, bad));
        }
        for (double bad : new double[]{-1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            invalid(() -> S2GlenShear.slab(A, bad, 1, 0, 0));
            invalid(() -> S2GlenShear.slab(A, 1, bad, 0, 0));
            invalid(() -> S2GlenShear.slab(A, 1, 1, bad, 0));
            invalid(() -> S2GlenShear.slab(A, 1, 1, 0, bad));
        }
        invalid(() -> S2GlenShear.slab(A, 1, 1, 0, 1.01));
    }

    private static void rangeRefusals() {
        arithmetic(() -> S2GlenShear.gradient(Double.MAX_VALUE, Double.MAX_VALUE, 1));
        arithmetic(() -> S2GlenShear.gradient(Double.MIN_VALUE, Double.MIN_VALUE, 0));
        arithmetic(() -> S2GlenShear.slab(A, Double.MAX_VALUE, 2, 0, 0));
        arithmetic(() -> S2GlenShear.slab(A, 0, Double.MAX_VALUE, Double.MAX_VALUE, 0));
    }

    private static double simpson(DoubleUnaryOperator function, double lo, double hi, int intervals) {
        double step = (hi - lo) / intervals;
        double sum = function.applyAsDouble(lo) + function.applyAsDouble(hi);
        for (int i = 1; i < intervals; i++) {
            sum += (i % 2 == 0 ? 2 : 4) * function.applyAsDouble(lo + i * step);
        }
        return sum * step / 3;
    }

    private static void near(double actual, double expected, double relativeTolerance, String message) {
        check(Double.isFinite(actual) && Math.abs(actual - expected) <= relativeTolerance * Math.abs(expected),
                message + ": expected=" + expected + ", actual=" + actual);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    private static void invalid(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { checks++; return; }
        throw new AssertionError("invalid input accepted");
    }

    private static void arithmetic(Runnable action) {
        try { action.run(); } catch (ArithmeticException expected) { checks++; return; }
        throw new AssertionError("unrepresentable result accepted");
    }
}
