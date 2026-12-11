package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.IntBinaryOperator;

/** Same summit, same rays, and same absolute contours for every measured surface. */
final class FixedHornContours {
    static void report(S2MacroPatchEngine bare, S2MacroPatchEngine secondBare, S2MacroPatchEngine baseline,
                       S2MacroPatchEngine trial, int x, int z, int[][] toes) {
        var control = new Rock(bare);
        var otherControl = new Rock(secondBare);
        var old = new Rock(baseline);
        var now = new Rock(trial);
        var surfaces = List.of(control, old, now);
        int datum = surfaces.stream().mapToInt(rock -> rock.voxel(x, z)).min().orElseThrow();
        System.out.printf(Locale.ROOT, "FIXED_CONTOUR_TOP x=%d z=%d voxel=%d,%d,%d continuous=%.3f,%.3f,%.3f%n",
                x, z, control.voxel(x, z), old.voxel(x, z), now.voxel(x, z), control.metres(x, z), old.metres(x, z), now.metres(x, z));
        for (int depth = 12; depth <= 24; depth++) {
            int y = datum - depth;
            for (int[] toe : toes) {
                int dx = toe[0] - x, dz = toe[1] - z;
                int[] voxel = surfaces.stream().mapToInt(rock -> CirqueCrownProfile.radiusAt(
                        rock::voxel, x, z, dx, dz, rock.voxel(x, z), y)).toArray();
                double[] metres = surfaces.stream().mapToDouble(rock -> HornContourBand.radii(rock::metres, x, z, dx, dz, y, 1)[0]).toArray();
                System.out.printf(Locale.ROOT, "FIXED_CONTOUR y=%d toe=%d,%d voxel=%d,%d,%d metres=%.3f,%.3f,%.3f%n",
                        y, toe[0], toe[1], voxel[0], voxel[1], voxel[2], metres[0], metres[1], metres[2]);
            }
        }
        control.columns.forEach((p, h) -> {
            if (Double.doubleToLongBits(h) != Double.doubleToLongBits(otherControl.metres(p.x(), p.z())))
                throw new AssertionError("No-ice surfaces differ at " + p);
        });
        System.out.printf("FIXED_CONTOUR_CONTROLS_OK checked=%d rounded_columns=%d%n", control.columns.size(),
                surfaces.stream().mapToInt(rock -> rock.columns.size()).sum());
    }

    static void verifyBand() {
        double[][] repeated = new double[9][3], spike = new double[9][3], switching = new double[9][3], uniform = new double[9][3];
        for (int i = 0; i < 9; i++) {
            repeated[i][1] = i == 2 || i == 3 ? 1.9 : 2.01;
            spike[i][1] = i == 2 ? 4 : 0;
            switching[i][i / 4] = 3;
            java.util.Arrays.fill(uniform[i], 3);
        }
        var result = HornContourBand.compare(2600, repeated);
        if (!result.persistent() || result.supported() != 7 || result.side() != 1 || result.lowY() != 2592
                || HornContourBand.compare(2600, spike).persistent() || HornContourBand.compare(2600, switching).persistent()
                || HornContourBand.compare(2600, uniform).persistent()) throw new AssertionError("Incorrect band evidence");
        repeated[0][2] = Double.NaN;
        if (HornContourBand.compare(2600, repeated).persistent()) throw new AssertionError("Unresolved band accepted");
        double[] linear = HornContourBand.radii((x, z) -> 100 - 2 * x, 0, 0, 10, 0, 93, 3);
        if (!java.util.Arrays.equals(linear, new double[]{3.5, 4, 4.5})) throw new AssertionError("Contour interpolation");
        System.out.println("HORN_CONTOUR_BAND_OK repeated=true spike=false switching=false parallel=false censored=false");
    }

    private record Column(int x, int z) {}

    private static final class Rock {
        private final S2MacroPatchEngine engine;
        private final HashMap<Column, Double> columns = new HashMap<>();

        private Rock(S2MacroPatchEngine engine) { this.engine = engine; }
        int voxel(int x, int z) { return (int) StrictMath.round(metres(x, z)); }

        double metres(int x, int z) {
            return columns.computeIfAbsent(new Column(x, z), p -> {
                double h = engine.continuousBedrock(x, z);
                if (StrictMath.round(h) != engine.projectColumn(x, z).bedrockTop())
                    throw new AssertionError("Continuous reconstruction rounds differently at " + p);
                return h;
            });
        }

    }

    private FixedHornContours() {}
}
