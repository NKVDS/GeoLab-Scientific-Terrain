package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;
import java.util.List;

/** Repeated same-datum measurements on three independently sourced cirque faces. */
final class HornContourBand {
    private static final int FIRST_DEPTH = 16;
    private static final int LEVELS = 9;
    private static final double MIN_RETREAT = 2;

    @FunctionalInterface
    interface Rock { double elevation(int x, int z); }

    record Evidence(int lowY, int highY, int side, int reference, int supported, int resolved) {
        boolean persistent() { return resolved == LEVELS && supported > LEVELS / 2; }
    }

    static Evidence measure(int x, int z, List<CirqueCrownProfile.Side> sides,
                            Rock control, Rock terrain, Runnable checkpoint) {
        int datum = (int) Math.min(Math.round(control.elevation(x, z)), Math.round(terrain.elevation(x, z))) - FIRST_DEPTH;
        double[][] moves = new double[LEVELS][3];
        for (int d = 0; d < sides.size(); d++) {
            checkpoint.run();
            var toe = sides.get(d).source();
            int dx = toe.toeX() - x, dz = toe.toeZ() - z;
            double[] old = radii(control, x, z, dx, dz, datum, LEVELS);
            double[] now = radii(terrain, x, z, dx, dz, datum, LEVELS);
            for (int i = 0; i < LEVELS; i++) moves[i][d] = old[i] - now[i];
        }
        return compare(datum, moves);
    }

    static Evidence compare(int highY, double[][] retreat) {
        int resolved = 0;
        int[][] support = new int[3][3];
        for (double[] level : retreat) {
            if (Arrays.stream(level).anyMatch(d -> !Double.isFinite(d))) continue;
            resolved++;
            for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
                if (level[i] >= MIN_RETREAT && level[i] - level[j] >= MIN_RETREAT) support[i][j]++;
            }
        }
        int most = 0, side = -1, reference = -1;
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
            if (support[i][j] > most) {
                most = support[i][j];
                side = i;
                reference = j;
            }
        }
        return new Evidence(highY - retreat.length + 1, highY, side, reference, most, resolved);
    }

    static double[] radii(Rock rock, int x, int z, int dx, int dz, int highY, int count) {
        double[] crossing = new double[count];
        Arrays.fill(crossing, Double.NaN);
        double length = Math.hypot(dx, dz), top = rock.elevation(x, z), previous = top;
        if (!(top > highY)) return crossing;
        int level = 0;
        // Interpolate the unrounded 1 m columns and locate the first downhill crossing.
        for (int step = 1; step <= 4 * length && level < count; step++) {
            double r = step * .25, u = x + dx * r / length, v = z + dz * r / length;
            int i = (int) Math.floor(u), j = (int) Math.floor(v);
            double fx = u - i, fz = v - j;
            double h = (1 - fx) * (1 - fz) * rock.elevation(i, j) + fx * (1 - fz) * rock.elevation(i + 1, j)
                    + (1 - fx) * fz * rock.elevation(i, j + 1) + fx * fz * rock.elevation(i + 1, j + 1);
            if (h > top + .00001) break;
            while (level < count && h <= highY - level) {
                crossing[level] = r - .25 * (highY - level - h) / (previous - h);
                level++;
            }
            previous = h;
        }
        return crossing;
    }

    private HornContourBand() {}
}
