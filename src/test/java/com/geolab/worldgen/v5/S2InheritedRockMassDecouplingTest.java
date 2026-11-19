package com.geolab.worldgen.v5;

import java.util.Random;

public final class S2InheritedRockMassDecouplingTest {
    private static int checks;

    public static void main(String[] args) {
        testDecoupledPropertiesInvariant();
        testColumnThicknessBounds();
        testIndependenceFromMetricElevation();
        System.out.println("S2InheritedRockMassDecouplingTest passed: " + checks + " checks");
    }

    private static void testDecoupledPropertiesInvariant() {
        for (long seed : new long[]{42L, 73L, 1000L, Long.MAX_VALUE}) {
            var rock = new S2InheritedRockMass(seed);
            Random rng = new Random(seed);

            for (int i = 0; i < 1000; i++) {
                double x = (rng.nextDouble() - 0.5) * 40_000.0;
                double z = (rng.nextDouble() - 0.5) * 40_000.0;
                var prop = rock.sample(x, z);

                // Thickness strictly in (1.0, 4.0) m
                check(prop.verticalThicknessMetres() > 1.0 && prop.verticalThicknessMetres() < 4.0,
                        "thickness in (1.0, 4.0): " + prop.verticalThicknessMetres());

                // Cohesion strictly in (5000, 20000) Pa
                check(prop.cohesionPa() > 5000.0 && prop.cohesionPa() < 20000.0,
                        "cohesion in (5000, 20000): " + prop.cohesionPa());

                // Product strictly invariant: thickness * cohesion == 20000 Pa*m
                near(prop.verticalThicknessMetres() * prop.cohesionPa(), 20000.0, 1e-7,
                        "thickness * cohesion product invariant");
            }
        }
    }

    private static void testColumnThicknessBounds() {
        var rock = new S2InheritedRockMass(73L);
        for (int z = -32; z <= 32; z += 4) {
            for (int x = -32; x <= 32; x += 4) {
                double depth = rock.columnThickness(x, z);
                check(depth > 1.0 && depth < 4.0, "column thickness in (1.0, 4.0): " + depth);
            }
        }
    }

    private static void testIndependenceFromMetricElevation() {
        // Even when terrain elevation is high in alpine container (e.g. Y > 2500),
        // rock mass properties remain in calibrated physical ranges [1, 4]m and [5000, 20000]Pa.
        var relief = new S2InheritedRelief(73L, 976, 3576);
        var rock = new S2InheritedRockMass(73L);

        double highTerrainY = relief.elevation(1000.0, 1000.0);
        check(highTerrainY > 1500.0, "high terrain elevation: " + highTerrainY);

        var prop = rock.sample(1000.0, 1000.0);
        check(prop.verticalThicknessMetres() < 4.0, "thickness not blown up by high metric elevation");
        check(prop.cohesionPa() > 5000.0, "cohesion not dissolved by high metric elevation");
    }

    private static void near(double a, double b, double eps, String msg) {
        check(Math.abs(a - b) <= eps, msg + ": " + a + " vs " + b);
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError(msg);
    }
}
