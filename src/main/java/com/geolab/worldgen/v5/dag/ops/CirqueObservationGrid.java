package com.geolab.worldgen.v5.dag.ops;

import java.util.Objects;
import java.util.function.BiFunction;

/** Compact copy of causally supported process cells, used only for cirque observations. */
final class CirqueObservationGrid {
    private final int minX, minZ, side;
    private final double[] bed, wall, basal, deposit, alluvium, transport, receipts;
    private final CirqueFlowEvidence phase;

    private CirqueObservationGrid(int minX, int minZ, int side) {
        this.minX = minX;
        this.minZ = minZ;
        this.side = side;
        int cells = side * side;
        bed = new double[cells];
        wall = new double[cells];
        basal = new double[cells];
        deposit = new double[cells];
        alluvium = new double[cells];
        transport = new double[cells];
        receipts = new double[cells * 8];
        phase = new CirqueFlowEvidence(cells);
    }

    static CirqueObservationGrid crop(SeededCirqueHistory.Window source, int minX, int minZ, int side) {
        var grid = new CirqueObservationGrid(minX, minZ, side);
        var result = source.result();
        for (int z = 0; z < side; z++) {
            int start = (minZ - source.minNodeZ() + z) * source.input().side() + minX - source.minNodeX();
            int to = z * side;
            copyRow(side, start, to, source.input().bed(), result.wallCut(), result.bedCut(),
                    result.depositedSolid(), result.remainingAlluvialSolid(), result.transportedIce(),
                    result.wallByToeDirection(), result.flowEvidence(), grid);
        }
        return grid;
    }

    CirqueObservationGrid complete(int centreX, int centreZ, int radius,
                                   BiFunction<Integer,Integer,CirqueObservationGrid> outer, Runnable checkpoint) {
        checkpoint.run();
        if (contains(centreX - radius, centreZ - radius) && contains(centreX + radius, centreZ + radius)) return this;
        var joined = new CirqueObservationGrid(centreX - radius, centreZ - radius, radius * 2 + 1);
        for (int z = 0; z < joined.side; z++) {
            checkpoint.run();
            int worldZ = joined.minZ + z;
            for (int x = 0; x < joined.side;) {
                int worldX = joined.minX + x;
                var source = contains(worldX, worldZ) ? this : Objects.requireNonNull(outer.apply(worldX, worldZ));
                if (!source.contains(worldX, worldZ)) throw new IllegalArgumentException("observation coverage gap");
                int count = Math.min(joined.side - x, source.minX + source.side - worldX);
                if (source != this && worldZ >= minZ && worldZ < minZ + side && worldX < minX)
                    count = Math.min(count, minX - worldX);
                int from = (worldZ - source.minZ) * source.side + worldX - source.minX;
                copyRow(count, from, z * joined.side + x, source.bed, source.wall, source.basal, source.deposit,
                        source.alluvium, source.transport, source.receipts, source.phase, joined);
                x += count;
            }
        }
        return joined;
    }

    private static void copyRow(int length, int from, int to, double[] bed, double[] wall, double[] basal,
                                double[] deposit, double[] alluvium, double[] transport, double[] receipts,
                                CirqueFlowEvidence phase, CirqueObservationGrid target) {
        System.arraycopy(bed, from, target.bed, to, length);
        System.arraycopy(wall, from, target.wall, to, length);
        System.arraycopy(basal, from, target.basal, to, length);
        System.arraycopy(deposit, from, target.deposit, to, length);
        System.arraycopy(alluvium, from, target.alluvium, to, length);
        System.arraycopy(transport, from, target.transport, to, length);
        System.arraycopy(receipts, from * 8, target.receipts, to * 8, length * 8);
        System.arraycopy(phase.flow(), from, target.phase.flow(), to, length);
        System.arraycopy(phase.wallStages(), from * 8, target.phase.wallStages(), to * 8, length * 8);
    }

    private boolean contains(int x, int z) {
        return x >= minX && x < minX + side && z >= minZ && z < minZ + side;
    }

    SeededCirqueHistory.Window window() {
        var input = new CirqueWallHistory.Input(side, bed, null, null, null, null, null);
        var result = new CirqueWallHistory.Result(wall, basal, deposit, null, transport, null, null,
                receipts, null, null, null, alluvium, phase);
        return new SeededCirqueHistory.Window(minX, minZ, input, result);
    }
}
