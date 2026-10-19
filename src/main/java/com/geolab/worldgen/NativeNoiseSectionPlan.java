package com.geolab.worldgen;

import com.geolab.worldgen.metre.NativeMetreColumnSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Exact NOISE block runs derived from frozen columns, never an approval or write permit. */
final class NativeNoiseSectionPlan {
    record Run(int minY, int maxY, ScientificNativeChunkFill.NoiseMaterial material) {}
    record Statistics(int airSections, int uniformOccupiedSections, int mixedSections, int runs) {}
    private final List<List<Run>> columns;
    private final ScientificNativeChunkFill.NoiseMaterial[] uniform;
    private final int minY, maxYExclusive;
    private final Statistics statistics;

    static NativeNoiseSectionPlan compile(List<NativeMetreColumnSource.Column> input, int minY, int maxYExclusive, int seaLevel) {
        if (input.size() != 256 || minY >= maxYExclusive || Math.floorMod(minY, 16) != 0
                || Math.floorMod(maxYExclusive, 16) != 0)
            throw new IllegalArgumentException("Exact NOISE plan requires 256 columns and aligned storage");
        var columns = new ArrayList<List<Run>>(256);
        for (var column : input) {
            Objects.requireNonNull(column);
            var runs = new ArrayList<Run>();
            if (column.rocks().isEmpty()) {
                long firstAbove = (long) column.solidTopY() + 1;
                int lavaBoundary = Math.min(-54, seaLevel);
                append(runs, minY, column.solidTopY(), ScientificNativeChunkFill.NoiseMaterial.STONE, minY, maxYExclusive);
                append(runs, firstAbove, (long) lavaBoundary - 1, ScientificNativeChunkFill.NoiseMaterial.LAVA, minY, maxYExclusive);
                append(runs, Math.max(firstAbove, lavaBoundary), (long) seaLevel - 1, ScientificNativeChunkFill.NoiseMaterial.WATER, minY, maxYExclusive);
                append(runs, Math.max(firstAbove, seaLevel), (long) maxYExclusive - 1, ScientificNativeChunkFill.NoiseMaterial.AIR, minY, maxYExclusive);
            } else {
                for (var interval : column.rocks())
                    append(runs, interval.minY(), interval.maxY(), ScientificNativeChunkFill.rockMaterial(interval.material()), minY, maxYExclusive);
                // Deposits and snow remain exact STONE placeholders; approved water belongs to FEATURES.
                append(runs, (long) column.substrateTopY() + 1, column.solidTopY(), ScientificNativeChunkFill.NoiseMaterial.STONE, minY, maxYExclusive);
                append(runs, (long) column.solidTopY() + 1, (long) maxYExclusive - 1, ScientificNativeChunkFill.NoiseMaterial.AIR, minY, maxYExclusive);
            }
            if (runs.isEmpty() || runs.getFirst().minY() != minY || runs.getLast().maxY() != maxYExclusive - 1)
                throw new IllegalArgumentException("Frozen geological substrate does not cover NOISE storage");
            columns.add(List.copyOf(runs));
        }
        return new NativeNoiseSectionPlan(List.copyOf(columns), minY, maxYExclusive);
    }

    private static void append(List<Run> runs, long low, long high, ScientificNativeChunkFill.NoiseMaterial material,
            int minY, int maxYExclusive) {
        int first = (int) Math.max(low, minY), last = (int) Math.min(high, (long) maxYExclusive - 1);
        if (low > (long) maxYExclusive - 1 || high < minY || first > last) return;
        if (!runs.isEmpty()) {
            var prior = runs.getLast();
            if ((long) prior.maxY() + 1 != first) throw new IllegalArgumentException("Gapped or overlapping NOISE runs");
            // Only final BlockState semantics merge. Geological evidence stays in the original snapshot.
            if (prior.material() == material) {
                runs.set(runs.size() - 1, new Run(prior.minY(), last, material));
                return;
            }
        }
        runs.add(new Run(first, last, material));
    }

    private NativeNoiseSectionPlan(List<List<Run>> columns, int minY, int maxYExclusive) {
        this.columns = columns;
        this.minY = minY;
        this.maxYExclusive = maxYExclusive;
        uniform = new ScientificNativeChunkFill.NoiseMaterial[(maxYExclusive - minY) / 16];
        int air = 0, occupied = 0, mixed = 0, runs = 0;
        for (var column : columns) runs += column.size();
        int[] cursor = new int[256];
        for (int firstY = minY; firstY < maxYExclusive; firstY += 16) {
            ScientificNativeChunkFill.NoiseMaterial same = null;
            boolean exactUniform = true;
            for (int column = 0; column < 256; column++) {
                var intervals = columns.get(column);
                int index = cursor[column];
                while (intervals.get(index).maxY() < firstY) index++;
                cursor[column] = index;
                var interval = intervals.get(index);
                if (interval.maxY() < firstY + 15 || same != null && same != interval.material()) exactUniform = false;
                if (same == null) same = interval.material();
            }
            if (exactUniform) {
                uniform[(firstY - minY) / 16] = same;
                if (same == ScientificNativeChunkFill.NoiseMaterial.AIR) air++; else occupied++;
            } else mixed++;
        }
        statistics = new Statistics(air, occupied, mixed, runs);
    }

    /** null means genuinely mixed; AIR is distinct and must never overwrite existing blocks. */
    ScientificNativeChunkFill.NoiseMaterial uniformMaterial(int firstY) {
        if (firstY < minY || firstY >= maxYExclusive || Math.floorMod(firstY, 16) != 0)
            throw new IllegalArgumentException("NOISE section outside compiled storage");
        return uniform[(firstY - minY) / 16];
    }

    Statistics statistics() { return statistics; }

    DescendingCursor cursor(int column) { return new DescendingCursor(columns.get(column)); }

    static final class DescendingCursor {
        private final List<Run> runs;
        private int index;
        private long priorY = Long.MAX_VALUE;
        private DescendingCursor(List<Run> runs) { this.runs = runs; index = runs.size() - 1; }

        ScientificNativeChunkFill.NoiseMaterial at(int y) {
            if (y > priorY) throw new IllegalArgumentException("NOISE cursor cannot move upward");
            while (index > 0 && y < runs.get(index).minY()) index--;
            var run = runs.get(index);
            if (y < run.minY() || y > run.maxY()) throw new IllegalArgumentException("NOISE cursor outside compiled storage");
            priorY = y;
            return run.material();
        }
    }
}
