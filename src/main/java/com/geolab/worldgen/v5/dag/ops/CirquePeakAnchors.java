package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2InheritedRelief;
import java.util.ArrayList;
import java.util.List;

/** Keeps the position of fine rock maxima separate from the cells carrying ice receipts. */
final class CirquePeakAnchors {
    static final int NEIGHBOUR_RINGS = 2;
    private static final int FINE = 4, STRIDE = CirqueWallHistory.SPACING / FINE, RINGS = NEIGHBOUR_RINGS;
    record Anchor(int nodeX, int nodeZ, int worldX, int worldZ, double rockY) {}

    @FunctionalInterface
    interface Surface { double rock(int x4, int z4); }

    static List<Anchor> find(SeededCirqueHistory.Window window, int left, int top, int width, int height,
                             S2InheritedRelief relief, Runnable checkpoint) {
        return find(window, left, top, width, height, relief, null, checkpoint);
    }

    static List<Anchor> find(SeededCirqueHistory.Window window, int left, int top, int width, int height,
                             S2InheritedRelief relief, Surface wallCorrection, Runnable checkpoint) {
        int coarseSide = Math.max(width, height) + 2 * RINGS + 2;
        int firstX = left - RINGS - 1, firstZ = top - RINGS - 1;
        int x4 = (window.minNodeX() + firstX) * STRIDE, z4 = (window.minNodeZ() + firstZ) * STRIDE;
        int fineSide = (coarseSide - 1) * STRIDE + 1;
        double[] inherited = new double[fineSide * fineSide], change = new double[coarseSide * coarseSide];
        relief.fillWindow4m(x4, z4, fineSide, inherited);
        var in = window.input();
        var out = window.result();
        for (int z = 0; z < coarseSide; z++) {
            checkpoint.run();
            for (int x = 0; x < coarseSide; x++) {
                int i = (z + firstZ) * in.side() + x + firstX;
                change[z * coarseSide + x] = in.bed()[i] - inherited[z * STRIDE * fineSide + x * STRIDE]
                        - out.wallCut()[i] - out.bedCut()[i];
            }
        }
        return select(window.minNodeX() + left, window.minNodeZ() + top, width, height, (x, z) -> {
            int dx = x - x4, dz = z - z4;
            int i = dz / STRIDE * coarseSide + dx / STRIDE;
            double fx = dx % STRIDE / (double) STRIDE, fz = dz % STRIDE / (double) STRIDE;
            double north = (1 - fx) * change[i] + fx * change[i + 1];
            double south = (1 - fx) * change[i + coarseSide] + fx * change[i + coarseSide + 1];
            return inherited[dz * fineSide + dx] + (1 - fz) * north + fz * south
                    - (wallCorrection == null ? 0 : wallCorrection.rock(x, z));
        }, checkpoint);
    }

    static List<Anchor> select(int left, int top, int width, int height, Surface surface, Runnable checkpoint) {
        int columns = width + 2 * RINGS, rows = height + 2 * RINGS;
        var maxima = new Anchor[columns * rows];
        for (int z = 0; z < rows; z++) {
            checkpoint.run();
            for (int x = 0; x < columns; x++) {
                int nodeX = left + x - RINGS, nodeZ = top + z - RINGS;
                int firstX4 = nodeX * STRIDE - STRIDE / 2, firstZ4 = nodeZ * STRIDE - STRIDE / 2;
                double highest = Double.NEGATIVE_INFINITY;
                int bx = firstX4, bz = firstZ4;
                for (int dz = 0; dz < STRIDE; dz++) for (int dx = 0; dx < STRIDE; dx++) {
                    double y = surface.rock(firstX4 + dx, firstZ4 + dz);
                    if (y > highest) {
                        highest = y;
                        bx = firstX4 + dx;
                        bz = firstZ4 + dz;
                    }
                }
                maxima[z * columns + x] = new Anchor(nodeX, nodeZ, bx * FINE, bz * FINE, highest);
            }
        }
        var found = new ArrayList<Anchor>();
        for (int z = RINGS; z < rows - RINGS; z++) for (int x = RINGS; x < columns - RINGS; x++) {
            Anchor centre = maxima[z * columns + x];
            boolean highest = true;
            for (int dz = -RINGS; dz <= RINGS && highest; dz++) for (int dx = -RINGS; dx <= RINGS; dx++) {
                Anchor other = maxima[(z + dz) * columns + x + dx];
                if (other.rockY() > centre.rockY() || other.rockY() == centre.rockY()
                        && (other.worldZ() < centre.worldZ() || other.worldZ() == centre.worldZ()
                        && other.worldX() < centre.worldX())) {
                    highest = false;
                    break;
                }
            }
            if (highest) found.add(centre);
        }
        return List.copyOf(found);
    }

    private CirquePeakAnchors() {}
}
