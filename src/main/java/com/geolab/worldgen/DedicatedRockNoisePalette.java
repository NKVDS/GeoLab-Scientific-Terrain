package com.geolab.worldgen;

import com.geolab.worldgen.metre.NativeMetreColumnSource;
import java.util.List;

/** V3-only rock override of the unchanged v2 occupancy plan. Deposits/snow remain STONE.
 * Compile before writes; cursors retain no registry state and grant no write authority. */
final class DedicatedRockNoisePalette {
    private record Run(int minY, int maxY, ScientificNativeChunkFill.NoiseMaterial material) {}
    private final List<List<Run>> columns;

    private DedicatedRockNoisePalette(List<List<Run>> columns) { this.columns = columns; }

    static DedicatedRockNoisePalette compile(List<NativeMetreColumnSource.Column> input) {
        if (input.size() != 256) throw new IllegalArgumentException("Rock palette needs 256 frozen columns");
        return new DedicatedRockNoisePalette(input.stream().map(column -> column.rocks().stream()
                .map(rock -> new Run(rock.minY(), rock.maxY(), ScientificNativeChunkFill.rockMaterial(rock.material(), true)))
                .toList()).toList());
    }

    /** A uniform vanilla proxy may hide several lithologies or normals. Never bulk-write that proxy in v3. */
    ScientificNativeChunkFill.NoiseMaterial uniformMaterial(int firstY, ScientificNativeChunkFill.NoiseMaterial legacy) {
        ScientificNativeChunkFill.NoiseMaterial same = null;
        for (var runs : columns) {
            var value = legacy;
            for (var run : runs) {
                if (run.maxY() < firstY || run.minY() > firstY + 15) continue;
                if (run.minY() > firstY || run.maxY() < firstY + 15) return null;
                value = run.material();
                break;
            }
            if (same != null && same != value) return null;
            same = value;
        }
        return same;
    }

    DescendingCursor cursor(int column) { return new DescendingCursor(columns.get(column)); }

    static final class DescendingCursor {
        private final List<Run> runs;
        private int index;
        private long priorY = Long.MAX_VALUE;
        private DescendingCursor(List<Run> runs) { this.runs = runs; index = runs.size() - 1; }

        ScientificNativeChunkFill.NoiseMaterial at(int y, ScientificNativeChunkFill.NoiseMaterial legacy) {
            if (y > priorY) throw new IllegalArgumentException("Rock cursor cannot move upward");
            priorY = y;
            if (runs.isEmpty() || y > runs.getLast().maxY()) return legacy;
            while (index > 0 && y < runs.get(index).minY()) index--;
            var run = runs.get(index);
            if (y < run.minY() || y > run.maxY()) throw new IllegalArgumentException("Outside frozen rock support");
            return run.material();
        }
    }
}
